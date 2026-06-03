package com.rtb.rtb_engine.bidder.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * A bid submitted by a DSP (Demand-Side Platform) bidder simulator.
 *
 * <p>Published to the {@code rtb.bids} Kafka topic — all DSPs write to the
 * same topic (converge pattern), and the {@link com.rtb.rtb_engine.auction.engine.BidAggregatorEngine}
 * groups them by {@code impressionId} within a 100ms window before picking the winner.
 *
 * <p>Corresponds to OpenRTB 2.x {@code BidResponse.SeatBid.Bid} fields.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class BidSubmission {

    /** ID of the impression this bid responds to. Groups bids in the auction window. */
    private String impressionId;

    /** DSP identifier (e.g. "DSP-Alpha", "DSP-Beta", "DSP-Gamma"). */
    private String dspId;

    /**
     * Bid price in cents (integer). Using cents avoids floating-point precision
     * issues in Redis storage and comparison.
     * Example: 150 = $1.50 CPM.
     */
    private long bidPriceCents;

    /** ISO 4217 currency code. Always "USD" in this prototype. */
    @Builder.Default
    private String currency = "USD";

    /**
     * Ad creative markup (img tag, HTML). In production this would be a full
     * VAST/VPAID tag or HTML snippet returned by the DSP's ad server.
     */
    private String adMarkup;

    /** Site domain from the original impression. Used for logging and analytics. */
    private String domain;

    /** Simulated DSP response latency in milliseconds (for observability). */
    private long responseLatencyMs;

    /** When this bid was submitted. */
    @Builder.Default
    private Instant timestamp = Instant.now();
}
