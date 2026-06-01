package com.rtb.rtb_engine.common.exception;

public class SlaExceededException extends RuntimeException {

    private final String auctionId;
    private final long elapsedMs;
    private final int budgetMs;

    public SlaExceededException(String auctionId, long elapsedMs, int budgetMs) {
        super("SLA exceeded for auction " + auctionId + ": " + elapsedMs + "ms > " + budgetMs + "ms");
        this.auctionId = auctionId;
        this.elapsedMs = elapsedMs;
        this.budgetMs = budgetMs;
    }

    public String getAuctionId() {
        return auctionId;
    }

    public long getElapsedMs() {
        return elapsedMs;
    }

    public int getBudgetMs() {
        return budgetMs;
    }
}
