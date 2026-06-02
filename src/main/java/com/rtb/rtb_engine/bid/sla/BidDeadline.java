package com.rtb.rtb_engine.bid.sla;

/**
 * Nanosecond deadline for the bid hot path (min of OpenRTB tmax and configured SLA).
 *
 * <p>All timing uses {@link System#nanoTime()} exclusively to avoid mixing two
 * independent clocks ({@code nanoTime} vs {@code currentTimeMillis}), which can
 * produce inconsistent elapsed readings under NTP adjustments or clock skew.
 */
public final class BidDeadline {

    private final long startNanos;
    private final long deadlineNanos;
    private final int budgetMs;

    private BidDeadline(long startNanos, long deadlineNanos, int budgetMs) {
        this.startNanos = startNanos;
        this.deadlineNanos = deadlineNanos;
        this.budgetMs = budgetMs;
    }

    public static BidDeadline fromTmaxAndSla(Integer tmaxMs, int defaultSlaMs) {
        int budgetMs = tmaxMs != null && tmaxMs > 0
                ? Math.min(tmaxMs, defaultSlaMs)
                : defaultSlaMs;
        long now = System.nanoTime();
        return new BidDeadline(now, now + (long) budgetMs * 1_000_000L, budgetMs);
    }

    /** @return true if the SLA deadline has been exceeded. */
    public boolean isExpired() {
        return System.nanoTime() > deadlineNanos;
    }

    /** Budget allocated for this auction in milliseconds. */
    public int budgetMs() {
        return budgetMs;
    }

    /**
     * Elapsed time since this deadline was created, in milliseconds.
     * Uses the same {@link System#nanoTime()} clock as {@link #isExpired()}.
     */
    public long elapsedMs() {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }
}
