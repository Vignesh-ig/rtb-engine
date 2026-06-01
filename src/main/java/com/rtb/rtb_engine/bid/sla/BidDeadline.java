package com.rtb.rtb_engine.bid.sla;

/**
 * Nanosecond deadline for the bid hot path (min of OpenRTB tmax and configured SLA).
 */
public final class BidDeadline {

    private final long deadlineNanos;
    private final int budgetMs;

    private BidDeadline(long deadlineNanos, int budgetMs) {
        this.deadlineNanos = deadlineNanos;
        this.budgetMs = budgetMs;
    }

    public static BidDeadline fromTmaxAndSla(Integer tmaxMs, int defaultSlaMs) {
        int budgetMs = tmaxMs != null && tmaxMs > 0
                ? Math.min(tmaxMs, defaultSlaMs)
                : defaultSlaMs;
        long deadline = System.nanoTime() + budgetMs * 1_000_000L;
        return new BidDeadline(deadline, budgetMs);
    }

    public boolean isExpired() {
        return System.nanoTime() > deadlineNanos;
    }

    public int budgetMs() {
        return budgetMs;
    }

    public long elapsedMs(long startMillis) {
        return System.currentTimeMillis() - startMillis;
    }
}
