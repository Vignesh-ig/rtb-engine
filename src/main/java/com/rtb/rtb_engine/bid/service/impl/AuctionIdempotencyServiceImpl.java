package com.rtb.rtb_engine.bid.service.impl;

import com.rtb.rtb_engine.bid.service.AuctionIdempotencyService;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuctionIdempotencyServiceImpl implements AuctionIdempotencyService {

    private final StringRedisTemplate redisTemplate;

    @Value("${rtb.redis.auction-idempotency-prefix}")
    private String idempotencyPrefix;

    @Value("${rtb.redis.auction-idempotency-ttl-seconds}")
    private long ttlSeconds;

    @Override
    public boolean tryRegister(String auctionId) {
        Boolean created = redisTemplate.opsForValue().setIfAbsent(
                idempotencyPrefix + auctionId, "PROCESSING", Duration.ofSeconds(ttlSeconds));
        return Boolean.TRUE.equals(created);
    }

    @Override
    public void markCompleted(String auctionId) {
        redisTemplate.opsForValue().set(
                idempotencyPrefix + auctionId, "DONE", Duration.ofSeconds(ttlSeconds));
    }
}
