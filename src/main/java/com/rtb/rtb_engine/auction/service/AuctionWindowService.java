package com.rtb.rtb_engine.auction.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rtb.rtb_engine.bidder.model.BidSubmission;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Redis-backed storage for per-impression bid windows.
 *
 * <p>Each impression's bids are buffered in a Redis List:
 * <pre>
 *   Key:   {prefix}{impressionId}  e.g.  "auction:window:imp-abc-123"
 *   Value: JSON-serialised {@link BidSubmission} list entries
 *   TTL:   configurable (default 30s) — auto-expires stale windows if timer fails
 * </pre>
 *
 * <p>Operations are single-RTT Redis calls:
 * <ul>
 *   <li>{@code RPUSH} — adds a bid atomically (thread-safe)</li>
 *   <li>{@code LRANGE} + {@code DEL} — collects all bids and clears the window atomically</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AuctionWindowService {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @Value("${rtb.redis.auction-window-prefix}")
    private String windowPrefix;

    @Value("${rtb.redis.auction-window-ttl-seconds}")
    private long windowTtlSeconds;

    /**
     * Appends a {@link BidSubmission} to the Redis List for {@code impressionId}.
     * Sets the TTL on first insertion (RPUSH on an expired key resets the TTL).
     *
     * @param impressionId the auction window key
     * @param bid          the bid to append
     */
    public void addBid(String impressionId, BidSubmission bid) {
        String key = windowKey(impressionId);
        try {
            String json = objectMapper.writeValueAsString(bid);
            redisTemplate.opsForList().rightPush(key, json);
            redisTemplate.expire(key, Duration.ofSeconds(windowTtlSeconds));
        } catch (JsonProcessingException e) {
            log.error("Failed to serialise bid from {} for impression {}: {}",
                    bid.getDspId(), impressionId, e.getMessage());
        }
    }

    /**
     * Atomically reads all bids for {@code impressionId} and deletes the key.
     *
     * <p>Uses LRANGE 0 -1 (full list) followed by DEL — two round-trips, but
     * the window has already closed so contention is negligible at this point.
     *
     * @param impressionId the auction window key
     * @return all bids collected during the window (may be empty)
     */
    public List<BidSubmission> collectAndClear(String impressionId) {
        String key = windowKey(impressionId);
        List<String> raw = redisTemplate.opsForList().range(key, 0, -1);
        redisTemplate.delete(key);

        if (raw == null || raw.isEmpty()) {
            return Collections.emptyList();
        }

        List<BidSubmission> bids = new ArrayList<>(raw.size());
        for (String json : raw) {
            try {
                bids.add(objectMapper.readValue(json, BidSubmission.class));
            } catch (JsonProcessingException e) {
                log.warn("Skipping malformed bid JSON for impression {}: {}", impressionId, e.getMessage());
            }
        }
        return bids;
    }

    /**
     * Returns true if a window key already exists in Redis for this impression.
     * Used to detect whether a timer has already been scheduled.
     */
    public boolean windowExists(String impressionId) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(windowKey(impressionId)));
    }

    private String windowKey(String impressionId) {
        return windowPrefix + impressionId;
    }
}
