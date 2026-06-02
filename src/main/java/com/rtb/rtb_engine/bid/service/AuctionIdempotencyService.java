package com.rtb.rtb_engine.bid.service;

public interface AuctionIdempotencyService {

    /**
     * @return true if this auction id is new; false if already processed (duplicate)
     */
    boolean tryRegister(String auctionId);

    void markCompleted(String auctionId);
}
