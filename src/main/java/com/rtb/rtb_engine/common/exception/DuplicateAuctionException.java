package com.rtb.rtb_engine.common.exception;

public class DuplicateAuctionException extends RuntimeException {

    public DuplicateAuctionException(String auctionId) {
        super("Auction already processed: " + auctionId);
    }
}
