package com.rtb.rtb_engine.impression.service;

import com.rtb.rtb_engine.impression.model.ImpressionEvent;
import com.rtb.rtb_engine.impression.publisher.ImpressionPublisher;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Generates and publishes {@link ImpressionEvent}s.
 *
 * <p>In a production system this service would be a separate microservice
 * receiving real page-load signals. Here it acts as a <b>simulator</b> for
 * interview/demo purposes, producing realistic synthetic impressions.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ImpressionService {

    private static final String[] SAMPLE_DOMAINS = {
        "sports.news.com", "tech.daily.io", "finance.report.net",
        "lifestyle.blog.com", "gaming.zone.gg", "travel.guide.co"
    };

    private static final String[] SAMPLE_USER_AGENTS = {
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0",
        "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) Mobile/15E148",
        "Mozilla/5.0 (Android 14; Mobile; rv:109.0) Gecko/109.0 Firefox/124.0",
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_4) AppleWebKit/605.1.15 Safari/604.1"
    };

    private static final int[][] AD_SLOT_SIZES = {
        {300, 250}, {728, 90}, {320, 50}, {160, 600}, {970, 250}
    };

    private final ImpressionPublisher publisher;

    /**
     * Publishes a caller-provided {@link ImpressionEvent} directly.
     *
     * @param event the impression to broadcast
     */
    public void publish(ImpressionEvent event) {
        log.info("Publishing custom impression: id={} domain={}", event.getImpressionId(), event.getDomain());
        publisher.publish(event);
    }

    /**
     * Generates {@code count} synthetic impressions and publishes each to
     * the {@code rtb.impressions} Kafka topic.
     *
     * <p>This simulates the real-world scenario where a user visiting a page
     * triggers an impression event that all DSP bidders see simultaneously.
     *
     * @param count number of impressions to simulate (1–100)
     * @return list of generated impression IDs
     */
    public List<String> simulate(int count) {
        int bounded = Math.min(Math.max(count, 1), 100);
        List<String> ids = new ArrayList<>(bounded);

        for (int i = 0; i < bounded; i++) {
            ImpressionEvent event = generateRandom();
            publisher.publish(event);
            ids.add(event.getImpressionId());
            log.info("Simulated impression [{}/{}]: id={} domain={} floor={}",
                    i + 1, bounded, event.getImpressionId(), event.getDomain(), event.getBidFloorCpm());
        }

        return ids;
    }

    // ─── Internal generator ───────────────────────────────────────────────────

    private ImpressionEvent generateRandom() {
        ThreadLocalRandom rng = ThreadLocalRandom.current();

        String domain = SAMPLE_DOMAINS[rng.nextInt(SAMPLE_DOMAINS.length)];
        String ua = SAMPLE_USER_AGENTS[rng.nextInt(SAMPLE_USER_AGENTS.length)];
        int[] slot = AD_SLOT_SIZES[rng.nextInt(AD_SLOT_SIZES.length)];
        double bidFloor = Math.round((0.3 + rng.nextDouble() * 2.7) * 100.0) / 100.0;

        return ImpressionEvent.builder()
                .impressionId(UUID.randomUUID().toString())
                .pageUrl("https://" + domain + "/article/" + UUID.randomUUID().toString().substring(0, 8))
                .domain(domain)
                .userAgent(ua)
                .userId("user-" + UUID.randomUUID().toString().substring(0, 12))
                .adSlotWidth(slot[0])
                .adSlotHeight(slot[1])
                .bidFloorCpm(bidFloor)
                .timestamp(Instant.now())
                .build();
    }
}
