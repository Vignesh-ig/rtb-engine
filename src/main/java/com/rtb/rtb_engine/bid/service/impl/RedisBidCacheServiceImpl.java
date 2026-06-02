package com.rtb.rtb_engine.bid.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rtb.rtb_engine.bid.service.BidCacheService;
import com.rtb.rtb_engine.openrtb.model.BidResponse;
import java.time.Duration;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Redis-backed implementation of {@link BidCacheService}.
 *
 * <p>Serializes {@link BidResponse} to JSON using Jackson, stores it under a
 * prefixed key with a configurable TTL, and deserializes on read.
 * Write failures are logged as warnings (cache miss on next read is acceptable).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RedisBidCacheServiceImpl implements BidCacheService {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @Value("${rtb.redis.bid-cache-prefix}")
    private String prefix;

    @Value("${rtb.redis.bid-cache-ttl-seconds}")
    private long ttlSeconds;

    @Override
    public Optional<BidResponse> get(String auctionId) {
        String json = redisTemplate.opsForValue().get(prefix + auctionId);
        if (json == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(json, BidResponse.class));
        } catch (JsonProcessingException e) {
            log.warn("Invalid bid cache entry for auction {}: {}", auctionId, e.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public void put(String auctionId, BidResponse response) {
        try {
            String json = objectMapper.writeValueAsString(response);
            redisTemplate.opsForValue().set(prefix + auctionId, json, Duration.ofSeconds(ttlSeconds));
        } catch (JsonProcessingException e) {
            log.warn("Failed to cache bid response for auction {}: {}", auctionId, e.getMessage());
        }
    }
}
