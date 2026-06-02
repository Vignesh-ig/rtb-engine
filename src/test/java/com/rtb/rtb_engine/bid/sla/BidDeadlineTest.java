package com.rtb.rtb_engine.bid.sla;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link BidDeadline}.
 *
 * These are pure in-memory tests — no Spring context, no mocks.
 */
class BidDeadlineTest {

    @Test
    void fromTmaxAndSla_withNullTmax_usesDefaultSla() {
        BidDeadline deadline = BidDeadline.fromTmaxAndSla(null, 100);
        assertThat(deadline.budgetMs()).isEqualTo(100);
    }

    @Test
    void fromTmaxAndSla_withZeroTmax_usesDefaultSla() {
        BidDeadline deadline = BidDeadline.fromTmaxAndSla(0, 100);
        assertThat(deadline.budgetMs()).isEqualTo(100);
    }

    @Test
    void fromTmaxAndSla_withTmaxLessThanSla_usesTmax() {
        BidDeadline deadline = BidDeadline.fromTmaxAndSla(80, 100);
        assertThat(deadline.budgetMs()).isEqualTo(80);
    }

    @Test
    void fromTmaxAndSla_withTmaxGreaterThanSla_usesSla() {
        BidDeadline deadline = BidDeadline.fromTmaxAndSla(200, 100);
        assertThat(deadline.budgetMs()).isEqualTo(100);
    }

    @Test
    void isExpired_returnsFalse_immediately() {
        BidDeadline deadline = BidDeadline.fromTmaxAndSla(100, 100);
        // Just created — should not be expired
        assertThat(deadline.isExpired()).isFalse();
    }

    @Test
    void isExpired_returnsTrue_afterDeadlinePasses() throws InterruptedException {
        BidDeadline deadline = BidDeadline.fromTmaxAndSla(1, 1); // 1ms budget
        Thread.sleep(5); // wait 5ms — well past the 1ms budget
        assertThat(deadline.isExpired()).isTrue();
    }

    @Test
    void elapsedMs_returnsNonNegative_immediately() {
        BidDeadline deadline = BidDeadline.fromTmaxAndSla(100, 100);
        assertThat(deadline.elapsedMs()).isGreaterThanOrEqualTo(0L);
    }

    @Test
    void elapsedMs_increasesOverTime() throws InterruptedException {
        BidDeadline deadline = BidDeadline.fromTmaxAndSla(100, 100);
        long first = deadline.elapsedMs();
        Thread.sleep(10);
        long second = deadline.elapsedMs();
        assertThat(second).isGreaterThanOrEqualTo(first);
    }

    @Test
    void elapsedMs_usesConsistentClockWithIsExpired() throws InterruptedException {
        // When expired, elapsedMs() should report >= budgetMs (same clock)
        BidDeadline deadline = BidDeadline.fromTmaxAndSla(1, 1);
        Thread.sleep(5);
        assertThat(deadline.isExpired()).isTrue();
        assertThat(deadline.elapsedMs()).isGreaterThanOrEqualTo(1L);
    }
}
