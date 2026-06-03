package com.rtb.rtb_engine.bidder.simulator;

import com.rtb.rtb_engine.bidder.model.BidSubmission;
import com.rtb.rtb_engine.impression.model.ImpressionEvent;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * DSP (Demand-Side Platform) Bidder Simulator — Component 2 of the RTB architecture.
 *
 * <p>Three virtual DSPs each subscribe to the {@code rtb.impressions} topic with their
 * own <b>unique Kafka consumer-group-ID</b>. Because Kafka delivers all messages to all
 * consumer groups independently, each DSP sees every impression — this replicates the
 * <b>fanout (broadcast) pattern</b> described in the article, which uses a RabbitMQ
 * fanout exchange. Here Kafka consumer groups achieve the same semantics.
 *
 * <p>Each DSP implements a different bidding <b>strategy</b>:
 * <ul>
 *   <li><b>DSP-Alpha — Aggressive:</b> bids 1.8× the floor plus a random premium.
 *       Targets all impressions; spends budget fast but wins often.</li>
 *   <li><b>DSP-Beta — Conservative:</b> bids 1.1–1.3× the floor.
 *       Prefers large banner slots (≥728px); protects margin.</li>
 *   <li><b>DSP-Gamma — Contextual:</b> bids 2.0× the floor for known high-value
 *       domains (news, sports, finance); passes on low-value inventory.</li>
 * </ul>
 *
 * <p>Each DSP simulates real-world network + computation latency with a random
 * {@link Thread#sleep} (5–80ms). This runs on the Kafka consumer thread, which is
 * acceptable here since each DSP has its own listener container with its own thread pool.
 *
 * <p>All bids are published to the {@code rtb.bids} Kafka topic, keyed by
 * {@code impressionId} for partition affinity with the Bid Aggregator Engine.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class BidderSimulator {

    private static final String[] HIGH_VALUE_DOMAINS = {
        "sports", "news", "finance", "report", "daily"
    };

    private final KafkaTemplate<String, BidSubmission> bidSubmissionKafkaTemplate;

    @Value("${rtb.kafka.topic.bids}")
    private String bidsTopic;

    // ─── DSP-Alpha: Aggressive ────────────────────────────────────────────────

    /**
     * DSP-Alpha (Aggressive strategy).
     * Consumer group: {@code rtb-dsp-alpha} — receives every impression independently.
     */
    @KafkaListener(
            topics = "${rtb.kafka.topic.impressions}",
            groupId = "rtb-dsp-alpha",
            containerFactory = "impressionListenerFactory")
    public void onImpressionAlpha(ImpressionEvent impression) {
        long latencyMs = simulateLatency(5, 60);
        long bidCents = calculateAggressiveBid(impression);
        if (bidCents <= 0) return;

        submitBid("DSP-Alpha", impression, bidCents, latencyMs,
                "<img src='https://alpha-ads.example.com/" + impression.getImpressionId() + ".png'/>");
    }

    // ─── DSP-Beta: Conservative ───────────────────────────────────────────────

    /**
     * DSP-Beta (Conservative strategy).
     * Consumer group: {@code rtb-dsp-beta} — receives every impression independently.
     */
    @KafkaListener(
            topics = "${rtb.kafka.topic.impressions}",
            groupId = "rtb-dsp-beta",
            containerFactory = "impressionListenerFactory")
    public void onImpressionBeta(ImpressionEvent impression) {
        long latencyMs = simulateLatency(10, 80);
        long bidCents = calculateConservativeBid(impression);
        if (bidCents <= 0) return;

        submitBid("DSP-Beta", impression, bidCents, latencyMs,
                "<img src='https://beta-ads.example.com/" + impression.getImpressionId() + ".png'/>");
    }

    // ─── DSP-Gamma: Contextual ────────────────────────────────────────────────

    /**
     * DSP-Gamma (Contextual strategy).
     * Consumer group: {@code rtb-dsp-gamma} — receives every impression independently.
     */
    @KafkaListener(
            topics = "${rtb.kafka.topic.impressions}",
            groupId = "rtb-dsp-gamma",
            containerFactory = "impressionListenerFactory")
    public void onImpressionGamma(ImpressionEvent impression) {
        long latencyMs = simulateLatency(8, 70);
        long bidCents = calculateContextualBid(impression);
        if (bidCents <= 0) {
            log.debug("DSP-Gamma passing on impression {} (domain: {})",
                    impression.getImpressionId(), impression.getDomain());
            return;
        }

        submitBid("DSP-Gamma", impression, bidCents, latencyMs,
                "<img src='https://gamma-ads.example.com/" + impression.getImpressionId() + ".png'/>");
    }

    // ─── Bid strategies ───────────────────────────────────────────────────────

    /**
     * Aggressive: bids 1.6–2.2× the floor, regardless of context.
     * Always bids — maximum win rate, higher spend.
     */
    private long calculateAggressiveBid(ImpressionEvent imp) {
        double floor = Math.max(imp.getBidFloorCpm(), 0.10);
        double multiplier = 1.6 + ThreadLocalRandom.current().nextDouble(0.6); // 1.6–2.2×
        return Math.round(floor * multiplier * 100);
    }

    /**
     * Conservative: bids 1.1–1.3× the floor, but only for large banner slots
     * (width ≥ 300px) where inventory quality is typically higher.
     * Returns 0 for small slots (no-bid).
     */
    private long calculateConservativeBid(ImpressionEvent imp) {
        if (imp.getAdSlotWidth() < 300) return 0; // pass on mobile-small slots
        double floor = Math.max(imp.getBidFloorCpm(), 0.10);
        double multiplier = 1.1 + ThreadLocalRandom.current().nextDouble(0.2); // 1.1–1.3×
        return Math.round(floor * multiplier * 100);
    }

    /**
     * Contextual: bids 1.9–2.4× the floor for high-value contextual domains
     * (news, sports, finance). Passes on unrecognised domains (no-bid).
     * This yields the highest eCPM on relevant inventory.
     */
    private long calculateContextualBid(ImpressionEvent imp) {
        String domain = imp.getDomain() == null ? "" : imp.getDomain().toLowerCase(Locale.ROOT);
        boolean highValue = false;
        for (String keyword : HIGH_VALUE_DOMAINS) {
            if (domain.contains(keyword)) {
                highValue = true;
                break;
            }
        }
        if (!highValue) return 0; // pass on irrelevant inventory
        double floor = Math.max(imp.getBidFloorCpm(), 0.10);
        double multiplier = 1.9 + ThreadLocalRandom.current().nextDouble(0.5); // 1.9–2.4×
        return Math.round(floor * multiplier * 100);
    }

    // ─── Shared submit / latency ──────────────────────────────────────────────

    private void submitBid(String dspId, ImpressionEvent impression,
                           long bidCents, long latencyMs, String adMarkup) {
        BidSubmission bid = BidSubmission.builder()
                .impressionId(impression.getImpressionId())
                .dspId(dspId)
                .bidPriceCents(bidCents)
                .currency("USD")
                .adMarkup(adMarkup)
                .domain(impression.getDomain())
                .responseLatencyMs(latencyMs)
                .timestamp(Instant.now())
                .build();

        bidSubmissionKafkaTemplate.send(bidsTopic, impression.getImpressionId(), bid)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("[{}] Failed to submit bid for impression {}: {}",
                                dspId, impression.getImpressionId(), ex.getMessage());
                    } else {
                        log.info("[{}] Bid submitted: impression={} price={}¢ latency={}ms",
                                dspId, impression.getImpressionId(), bidCents, latencyMs);
                    }
                });
    }

    /**
     * Simulates real DSP processing latency (network RTT + bid calculation).
     * Runs on the Kafka consumer thread — acceptable because each DSP has its
     * own listener container thread pool and the window is 100ms.
     *
     * @param minMs minimum latency
     * @param maxMs maximum latency
     * @return actual sleep duration
     */
    private long simulateLatency(int minMs, int maxMs) {
        long latency = ThreadLocalRandom.current().nextLong(minMs, maxMs + 1);
        try {
            Thread.sleep(latency);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return latency;
    }
}
