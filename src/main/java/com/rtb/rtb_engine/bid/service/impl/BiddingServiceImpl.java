package com.rtb.rtb_engine.bid.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rtb.rtb_engine.bid.service.BiddingService;
import com.rtb.rtb_engine.campaign.service.CampaignBudgetService;
import com.rtb.rtb_engine.event.model.AuctionEvent;
import com.rtb.rtb_engine.event.producer.AuctionEventProducer;
import com.rtb.rtb_engine.openrtb.model.BidRequest;
import com.rtb.rtb_engine.openrtb.model.BidResponse;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class BiddingServiceImpl implements BiddingService {

    private static final List<String> CAMPAIGN_ORDER = List.of("camp-001", "camp-002", "camp-003");

    private final CampaignBudgetService campaignBudgetService;
    private final AuctionEventProducer eventProducer;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @Value("${rtb.bid.sla-ms}")
    private int slaMs;

    @Value("${rtb.redis.bid-cache-prefix}")
    private String bidCachePrefix;

    @Value("${rtb.redis.bid-cache-ttl-seconds}")
    private long bidCacheTtlSeconds;

    @Override
    public Optional<BidResponse> evaluate(BidRequest request) {
        long start = System.currentTimeMillis();

        if (request.getImp() == null || request.getImp().isEmpty()) {
            publishNoBid(request, null, start, "missing_imp");
            return Optional.empty();
        }

        BidRequest.Impression imp = request.getImp().get(0);
        Optional<BidResponse> cached = readCache(request.getId());
        if (cached.isPresent()) {
            log.debug("Bid cache hit for auction {}", request.getId());
            return cached;
        }

        for (String campaignId : CAMPAIGN_ORDER) {
            double bidPrice = calculateBidPrice(request, imp);
            long bidCents = Math.round(bidPrice * 100);

            Optional<String> winner = campaignBudgetService.tryDeductBudget(campaignId, bidCents);
            if (winner.isPresent()) {
                BidResponse response = buildBidResponse(request, imp, campaignId, bidPrice);
                cacheBid(request.getId(), response);
                publishBid(request, imp, campaignId, bidPrice, start);
                long elapsed = System.currentTimeMillis() - start;
                if (elapsed > slaMs) {
                    log.warn("SLA breach: auction {} took {}ms (tmax={})", request.getId(), elapsed, request.getTmax());
                }
                return Optional.of(response);
            }
        }

        publishNoBid(request, imp, start, "no_budget");
        return Optional.empty();
    }

    private void publishBid(BidRequest request, BidRequest.Impression imp, String campaignId, double bidPrice, long start) {
        eventProducer.publish(AuctionEvent.builder()
                .eventType(AuctionEvent.EventType.BID)
                .auctionId(request.getId())
                .impressionId(imp.getId())
                .bidPrice(bidPrice)
                .domain(domain(request))
                .campaignId(campaignId)
                .status("BID")
                .processingTimeMs(System.currentTimeMillis() - start)
                .build());
    }

    private void publishNoBid(BidRequest request, BidRequest.Impression imp, long start, String reason) {
        eventProducer.publish(AuctionEvent.builder()
                .eventType(AuctionEvent.EventType.NO_BID)
                .auctionId(request.getId())
                .impressionId(imp != null ? imp.getId() : null)
                .bidPrice(0.0)
                .domain(domain(request))
                .status("NO_BID")
                .processingTimeMs(System.currentTimeMillis() - start)
                .build());
        log.debug("No-bid for auction {} reason={}", request.getId(), reason);
    }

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

    private void cacheBid(String auctionId, BidResponse response) {
        try {
            String json = objectMapper.writeValueAsString(response);
            redisTemplate.opsForValue().set(
                    bidCachePrefix + auctionId, json, Duration.ofSeconds(bidCacheTtlSeconds));
        } catch (JsonProcessingException e) {
            log.warn("Failed to cache bid for {}", auctionId, e);
        }
    }

    private Optional<BidResponse> readCache(String auctionId) {
        String json = redisTemplate.opsForValue().get(bidCachePrefix + auctionId);
        if (json == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(json, BidResponse.class));
        } catch (JsonProcessingException e) {
            log.warn("Invalid bid cache for {}", auctionId, e);
            return Optional.empty();
        }
    }
}
