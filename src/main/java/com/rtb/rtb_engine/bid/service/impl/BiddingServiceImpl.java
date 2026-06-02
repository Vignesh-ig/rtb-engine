package com.rtb.rtb_engine.bid.service.impl;

import com.rtb.rtb_engine.bid.service.AuctionIdempotencyService;
import com.rtb.rtb_engine.bid.service.BidCacheService;
import com.rtb.rtb_engine.bid.service.BiddingService;
import com.rtb.rtb_engine.bid.sla.BidDeadline;
import com.rtb.rtb_engine.campaign.service.CampaignBudgetService;
import com.rtb.rtb_engine.campaign.service.CampaignTargetingService;
import com.rtb.rtb_engine.common.exception.DuplicateAuctionException;
import com.rtb.rtb_engine.common.exception.SlaExceededException;
import com.rtb.rtb_engine.event.model.AuctionEvent;
import com.rtb.rtb_engine.event.producer.AuctionEventPublisher;
import com.rtb.rtb_engine.openrtb.model.BidRequest;
import com.rtb.rtb_engine.openrtb.model.BidResponse;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Hot-path bidding service. Every Redis call is a single network round-trip.
 * Kafka events are published asynchronously (fire-and-forget) to stay off the critical path.
 *
 * <p>SLA enforcement uses {@link BidDeadline} which tracks time via {@link System#nanoTime()}
 * exclusively — a single monotonic clock with no dependency on wall-clock adjustments.
 *
 * <p>Dependencies injected via interfaces ({@link BidCacheService}, {@link AuctionIdempotencyService},
 * {@link AuctionEventPublisher}) so all can be mocked without Mockito bytecode instrumentation.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BiddingServiceImpl implements BiddingService {

    private final CampaignBudgetService campaignBudgetService;
    private final CampaignTargetingService campaignTargetingService;
    private final AuctionIdempotencyService idempotencyService;
    private final BidCacheService bidCacheService;
    private final AuctionEventPublisher eventProducer;

    @Value("${rtb.bid.sla-ms}")
    private int slaMs;

    @Override
    public Optional<BidResponse> evaluate(BidRequest request) {
        String auctionId = request.getId();

        // BidDeadline captures startNanos at construction — use it for all timing.
        BidDeadline deadline = BidDeadline.fromTmaxAndSla(request.getTmax(), slaMs);

        if (request.getImp() == null || request.getImp().isEmpty()) {
            publishNoBid(request, null, deadline, "missing_imp");
            return Optional.empty();
        }

        BidRequest.Impression imp = request.getImp().get(0);

        // Redis SETNX — registers this auction or detects a duplicate in one RTT.
        if (!idempotencyService.tryRegister(auctionId)) {
            // Duplicate: serve from cache if available, otherwise reject.
            Optional<BidResponse> cached = bidCacheService.get(auctionId);
            if (cached.isPresent()) {
                log.info("Duplicate auction {} — returning cached bid ({}ms elapsed)",
                        auctionId, deadline.elapsedMs());
                return cached;
            }
            throw new DuplicateAuctionException(auctionId);
        }

        try {
            // Cache hit: a prior successful evaluation is still valid (e.g. retry from SSP).
            Optional<BidResponse> cached = bidCacheService.get(auctionId);
            if (cached.isPresent()) {
                return cached;
            }

            // Guard: idempotency + cache read may have consumed some of the budget.
            assertWithinSla(auctionId, deadline);

            List<String> campaigns = campaignTargetingService.resolveEligibleCampaigns(request, imp);

            for (String campaignId : campaigns) {
                assertWithinSla(auctionId, deadline);

                double bidPrice = calculateBidPrice(request, imp);
                long bidCents = Math.round(bidPrice * 100);

                Optional<String> winner = campaignBudgetService.tryDeductBudget(campaignId, bidCents);
                if (winner.isPresent()) {
                    BidResponse response = buildBidResponse(request, imp, campaignId, bidPrice);
                    bidCacheService.put(auctionId, response);
                    publishBid(request, imp, campaignId, bidPrice, deadline);
                    logTiming(auctionId, deadline, true);
                    idempotencyService.markCompleted(auctionId);
                    return Optional.of(response);
                }
            }

            publishNoBid(request, imp, deadline, "no_budget");
            idempotencyService.markCompleted(auctionId);
            logTiming(auctionId, deadline, false);
            return Optional.empty();

        } catch (SlaExceededException ex) {
            publishNoBid(request, imp, deadline, "sla_exceeded");
            idempotencyService.markCompleted(auctionId);
            throw ex;
        }
    }

    // ─── SLA helpers ──────────────────────────────────────────────────────────

    private void assertWithinSla(String auctionId, BidDeadline deadline) {
        if (deadline.isExpired()) {
            long elapsed = deadline.elapsedMs();
            log.warn("SLA exceeded for auction {}: {}ms (budget {}ms)", auctionId, elapsed, deadline.budgetMs());
            throw new SlaExceededException(auctionId, elapsed, deadline.budgetMs());
        }
    }

    private void logTiming(String auctionId, BidDeadline deadline, boolean bid) {
        long elapsed = deadline.elapsedMs();
        if (elapsed > deadline.budgetMs()) {
            log.warn("SLA breach: auction {} {} in {}ms (budget {}ms)",
                    auctionId, bid ? "BID" : "NO_BID", elapsed, deadline.budgetMs());
        } else {
            log.info("Auction {} {} in {}ms (budget {}ms)",
                    auctionId, bid ? "BID" : "NO_BID", elapsed, deadline.budgetMs());
        }
    }

    // ─── Kafka event publishing (async — never blocks the hot path) ───────────

    private void publishBid(BidRequest request, BidRequest.Impression imp,
                            String campaignId, double bidPrice, BidDeadline deadline) {
        eventProducer.publish(AuctionEvent.builder()
                .eventType(AuctionEvent.EventType.BID)
                .auctionId(request.getId())
                .impressionId(imp.getId())
                .bidPrice(bidPrice)
                .domain(domain(request))
                .campaignId(campaignId)
                .status("BID")
                .processingTimeMs(deadline.elapsedMs())
                .build());
    }

    private void publishNoBid(BidRequest request, BidRequest.Impression imp,
                              BidDeadline deadline, String reason) {
        eventProducer.publish(AuctionEvent.builder()
                .eventType(AuctionEvent.EventType.NO_BID)
                .auctionId(request.getId())
                .impressionId(imp != null ? imp.getId() : null)
                .bidPrice(0.0)
                .domain(domain(request))
                .status("NO_BID")
                .processingTimeMs(deadline.elapsedMs())
                .build());
        log.debug("No-bid for auction {} reason={}", request.getId(), reason);
    }

    // ─── Bid calculation & response building ──────────────────────────────────

    private String domain(BidRequest request) {
        return request.getSite() != null && request.getSite().getDomain() != null
                ? request.getSite().getDomain()
                : "unknown";
    }

    private double calculateBidPrice(BidRequest request, BidRequest.Impression imp) {
        double base = imp.getBidfloor() != null && imp.getBidfloor() > 0 ? imp.getBidfloor() : 0.5;
        double sizeMultiplier = 1.0;
        if (imp.getBanner() != null && imp.getBanner().getW() != null && imp.getBanner().getW() >= 300) {
            sizeMultiplier = 1.5;
        }
        if (request.getDevice() != null && request.getDevice().getUa() != null
                && request.getDevice().getUa().toLowerCase().contains("mobile")) {
            sizeMultiplier *= 1.1;
        }
        return Math.min(base * sizeMultiplier * 1.2, 5.0);
    }

    private BidResponse buildBidResponse(
            BidRequest request, BidRequest.Impression imp, String campaignId, double price) {
        int w = imp.getBanner() != null && imp.getBanner().getW() != null ? imp.getBanner().getW() : 300;
        int h = imp.getBanner() != null && imp.getBanner().getH() != null ? imp.getBanner().getH() : 250;

        return BidResponse.builder()
                .id(request.getId())
                .cur("USD")
                .seatbid(List.of(BidResponse.SeatBid.builder()
                        .bid(List.of(BidResponse.Bid.builder()
                                .id(UUID.randomUUID().toString())
                                .impid(imp.getId())
                                .price(price)
                                .adid(campaignId)
                                .crid("creative-" + campaignId)
                                .adm("<img src='https://ads.example.com/" + campaignId + ".png'/>")
                                .w(w)
                                .h(h)
                                .build()))
                        .build()))
                .build();
    }
}
