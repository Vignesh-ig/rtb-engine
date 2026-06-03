package com.rtb.rtb_engine.auction.engine;

import com.rtb.rtb_engine.auction.service.AuctionWindowService;
import com.rtb.rtb_engine.bid.service.BidCacheService;
import com.rtb.rtb_engine.bidder.model.BidSubmission;
import com.rtb.rtb_engine.event.model.AuctionEvent;
import com.rtb.rtb_engine.event.producer.AuctionEventPublisher;
import com.rtb.rtb_engine.openrtb.model.BidResponse;
import jakarta.annotation.PreDestroy;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Bid Aggregator Engine — Component 4 of the RTB architecture.
 *
 * <p>Implements the <b>timed-window auction pattern</b> described in the article:
 * <ol>
 *   <li>Consumes {@link BidSubmission} messages from the {@code rtb.bids} Kafka topic
 *       (all DSP bids converge here — direct/single-queue pattern).</li>
 *   <li>On the <b>first bid</b> for a given {@code impressionId}, a 100ms timer is
 *       scheduled via {@link ScheduledExecutorService}. The timer is registered in a
 *       {@link ConcurrentHashMap} so concurrent bids for the same impression never
 *       schedule a second timer — {@code computeIfAbsent} guarantees atomicity.</li>
 *   <li>Subsequent bids within the window are appended to the Redis List via
 *       {@link AuctionWindowService#addBid}.</li>
 *   <li>When the timer fires ({@link #closeWindow}): all buffered bids are read and
 *       cleared atomically from Redis, the highest bid is selected as the winner, its
 *       {@link BidResponse} is cached in Redis (compatible with the existing
 *       {@code bid:cache:*} prefix used by {@link com.rtb.rtb_engine.win.service.WinService}),
 *       and an {@link AuctionEvent} is published to {@code rtb.auction.events} for
 *       async persistence to PostgreSQL by the existing
 *       {@link com.rtb.rtb_engine.event.consumer.AuctionEventConsumer}.</li>
 * </ol>
 *
 * <p><b>Thread safety:</b>
 * <ul>
 *   <li>{@link #pendingWindows} is a {@link ConcurrentHashMap}; {@code computeIfAbsent}
 *       ensures exactly one timer per impression.</li>
 *   <li>Redis {@code RPUSH} is atomic — concurrent DSP bids never corrupt the list.</li>
 *   <li>{@code closeWindow} removes the map entry before processing, so any late bid
 *       (after window close) that lands in Kafka would create a new window entry — a
 *       deliberate design choice to handle Kafka redelivery gracefully.</li>
 * </ul>
 *
 * <p><b>Integration with existing pipeline:</b>
 * After the winner is determined, the winning bid is stored in {@code bid:cache:{impressionId}}
 * via {@link BidCacheService}. This means the existing {@code POST /win/{auctionId}} endpoint
 * in {@link com.rtb.rtb_engine.win.controller.WinController} works seamlessly to record the
 * clearing price and persist the WIN event.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class BidAggregatorEngine {

    private final AuctionWindowService windowService;
    private final AuctionEventPublisher eventPublisher;
    private final BidCacheService bidCacheService;

    @Value("${rtb.auction.window-ms:100}")
    private long windowMs;

    /**
     * Tracks one scheduled {@link ScheduledFuture} per active impression window.
     * {@code computeIfAbsent} guarantees only the first bid schedules the timer.
     */
    private final ConcurrentHashMap<String, ScheduledFuture<?>> pendingWindows =
            new ConcurrentHashMap<>();

    /**
     * Dedicated thread pool for window-close tasks.
     * 4 threads handle concurrent auctions without blocking Kafka consumer threads.
     */
    private final ScheduledExecutorService scheduler =
            Executors.newScheduledThreadPool(4, r -> {
                Thread t = new Thread(r, "rtb-auction-window-%d".formatted(r.hashCode()));
                t.setDaemon(true);
                return t;
            });

    // ─── Kafka consumer ───────────────────────────────────────────────────────

    /**
     * Receives all DSP bids from the {@code rtb.bids} converge channel.
     *
     * <p>All 3 DSPs (Alpha, Beta, Gamma) publish to this single topic; all bids
     * land in the same Kafka consumer group {@code rtb-auction-aggregator}, which is
     * the correct "converge" pattern — one queue, one consumer, deterministic ordering.
     *
     * @param bid the incoming DSP bid
     */
    @KafkaListener(
            topics = "${rtb.kafka.topic.bids}",
            groupId = "rtb-auction-aggregator",
            containerFactory = "bidListenerFactory")
    public void onBid(BidSubmission bid) {
        String impressionId = bid.getImpressionId();

        log.debug("[BidAggregator] Received bid: impression={} dsp={} price={}¢ latency={}ms",
                impressionId, bid.getDspId(), bid.getBidPriceCents(), bid.getResponseLatencyMs());

        // Always store the bid first — RPUSH is atomic in Redis
        windowService.addBid(impressionId, bid);

        // Schedule window-close timer ONLY for the first bid per impression.
        // ConcurrentHashMap.computeIfAbsent is atomic: subsequent calls for the
        // same key are no-ops, so exactly one ScheduledFuture is created per impression.
        pendingWindows.computeIfAbsent(impressionId, id ->
                scheduler.schedule(() -> closeWindow(id), windowMs, TimeUnit.MILLISECONDS));
    }

    // ─── Window close ─────────────────────────────────────────────────────────

    /**
     * Called when the 100ms auction window expires for a given impression.
     *
     * <p>Selects the winner (highest bid), caches the result in Redis,
     * and publishes an {@link AuctionEvent} for async persistence.
     *
     * @param impressionId the auction window that has closed
     */
    private void closeWindow(String impressionId) {
        // Remove entry before processing — any Kafka redelivery after this point
        // will open a fresh window (correct behaviour).
        pendingWindows.remove(impressionId);

        List<BidSubmission> bids = windowService.collectAndClear(impressionId);

        if (bids.isEmpty()) {
            log.warn("[BidAggregator] Window closed for impression {} with NO bids — publishing NO_BID event",
                    impressionId);
            publishNoBid(impressionId);
            return;
        }

        // Select the winner: highest bidPriceCents, ties broken by submission order (stable)
        BidSubmission winner = bids.stream()
                .max(Comparator.comparingLong(BidSubmission::getBidPriceCents))
                .orElseThrow();

        double winPriceUsd = winner.getBidPriceCents() / 100.0;

        log.info("[BidAggregator] Auction closed: impression={} totalBids={} winner={} price=${} windowMs={}",
                impressionId, bids.size(), winner.getDspId(), winPriceUsd, windowMs);

        // Cache the winning BidResponse so POST /win/{impressionId} can enrich the WIN event
        BidResponse winBidResponse = buildBidResponse(impressionId, winner, winPriceUsd);
        bidCacheService.put(impressionId, winBidResponse);

        // Publish to rtb.auction.events → AuctionEventConsumer → PostgreSQL
        eventPublisher.publish(AuctionEvent.builder()
                .eventType(AuctionEvent.EventType.BID)
                .auctionId(impressionId)
                .impressionId(impressionId)
                .bidPrice(winPriceUsd)
                .domain(winner.getDomain())
                .campaignId(winner.getDspId())
                .status("BID")
                .processingTimeMs(windowMs)
                .build());
    }

    private void publishNoBid(String impressionId) {
        eventPublisher.publish(AuctionEvent.builder()
                .eventType(AuctionEvent.EventType.NO_BID)
                .auctionId(impressionId)
                .impressionId(impressionId)
                .bidPrice(0.0)
                .status("NO_BID")
                .processingTimeMs(windowMs)
                .build());
    }

    // ─── Response builder ─────────────────────────────────────────────────────

    /**
     * Builds an OpenRTB-compatible {@link BidResponse} from the winning {@link BidSubmission}.
     *
     * <p>Storing this in Redis means the existing {@link com.rtb.rtb_engine.win.service.WinService}
     * can later look up the {@code campaignId} (DSP ID) and {@code impressionId} without
     * hitting PostgreSQL on the win-notice hot path.
     */
    private BidResponse buildBidResponse(String impressionId, BidSubmission winner, double priceUsd) {
        return BidResponse.builder()
                .id(impressionId)
                .cur("USD")
                .seatbid(List.of(
                        BidResponse.SeatBid.builder()
                                .bid(List.of(
                                        BidResponse.Bid.builder()
                                                .id(UUID.randomUUID().toString())
                                                .impid(impressionId)
                                                .price(priceUsd)
                                                .adid(winner.getDspId())
                                                .crid("creative-" + winner.getDspId().toLowerCase())
                                                .adm(winner.getAdMarkup())
                                                .build()))
                                .build()))
                .build();
    }

    // ─── Lifecycle ────────────────────────────────────────────────────────────

    /**
     * Graceful shutdown: wait up to 2s for in-flight window tasks to complete.
     * Prevents partially-committed auction results on application stop.
     */
    @PreDestroy
    public void shutdown() {
        log.info("[BidAggregator] Shutting down auction window scheduler ({} pending windows)",
                pendingWindows.size());
        scheduler.shutdown();
        try {
            if (!scheduler.awaitTermination(2, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
        } catch (InterruptedException e) {
            scheduler.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
