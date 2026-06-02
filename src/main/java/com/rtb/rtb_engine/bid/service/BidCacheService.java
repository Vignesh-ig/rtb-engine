package com.rtb.rtb_engine.bid.service;

import com.rtb.rtb_engine.openrtb.model.BidResponse;
import java.util.Optional;

/**
 * Port for reading and writing bid responses from the cache.
 *
 * <p>Decoupling the bid hot path from {@code StringRedisTemplate} directly serves two purposes:
 * <ol>
 *   <li>Unit tests can mock this interface without needing to instrument Spring's Redis
 *       class hierarchy (which is problematic on Java 21+ with Mockito's inline mock maker).</li>
 *   <li>The cache implementation can be swapped (e.g. local in-memory for dev, Redis for prod)
 *       without touching the core bidding logic.</li>
 * </ol>
 *
 * <p>This follows the same pattern as {@link AuctionIdempotencyService}.
 */
public interface BidCacheService {

    /**
     * Returns the cached {@link BidResponse} for the given auction ID, if one exists.
     *
     * @param auctionId the unique auction identifier
     * @return an {@code Optional} containing the cached response, or empty if not cached
     */
    Optional<BidResponse> get(String auctionId);

    /**
     * Stores the given bid response in the cache, associated with the given auction ID.
     * Implementations should apply a TTL appropriate for the bid freshness window.
     *
     * @param auctionId the unique auction identifier
     * @param response  the response to cache
     */
    void put(String auctionId, BidResponse response);
}
