package com.rtb.rtb_engine.auctionlog.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Durable record of every auction processed by this DSP.
 *
 * <h3>DB Constraints &amp; Indexes</h3>
 * <ul>
 *   <li>{@code uk_auction_log_auction_id} — UNIQUE on {@code auction_id}: enforces one row
 *       per auction at the database level (complements the Redis idempotency guard).</li>
 *   <li>{@code idx_auction_log_status} — supports filtering by status (BID / NO_BID / WIN)
 *       for analytics and ops dashboards.</li>
 *   <li>{@code idx_auction_log_campaign_id} — supports per-campaign spend queries and
 *       reporting without a full table scan.</li>
 *   <li>{@code idx_auction_log_created_at} — supports time-range queries (e.g. last-hour
 *       auction volume) used by operational dashboards.</li>
 * </ul>
 *
 * <h3>Optimistic Locking</h3>
 * The {@code @Version} field ({@code row_version}) prevents concurrent overwrites when two
 * Kafka consumer threads race to merge the same auction record. The losing thread gets a
 * {@link jakarta.persistence.OptimisticLockException}, which Spring's {@code @Transactional}
 * converts to a {@link org.springframework.dao.OptimisticLockingFailureException}. The Kafka
 * listener should retry in this case (it is idempotent by design).
 */
@Entity
@Table(
        name = "auction_log",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_auction_log_auction_id",
                columnNames = "auction_id"),
        indexes = {
                @Index(name = "idx_auction_log_status",      columnList = "status"),
                @Index(name = "idx_auction_log_campaign_id", columnList = "campaign_id"),
                @Index(name = "idx_auction_log_created_at",  columnList = "created_at")
        })
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuctionLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Unique auction identifier from the OpenRTB BidRequest.
     * Also has a UNIQUE DB constraint — see table-level {@code uk_auction_log_auction_id}.
     */
    @NotBlank
    @Size(max = 128)
    @Column(name = "auction_id", nullable = false, unique = true, length = 128)
    private String auctionId;

    @Size(max = 64)
    @Column(name = "impression_id", length = 64)
    private String impressionId;

    /** Winning bid price in USD (CPM). For NO_BID events this is {@code 0.0}. */
    @Column(name = "bid_price")
    private Double bidPrice;

    @Size(max = 255)
    @Column(length = 255)
    private String domain;

    /**
     * Auction outcome: {@code BID}, {@code NO_BID}, or {@code WIN}.
     * Non-null, non-blank; max 16 chars to keep the index narrow.
     */
    @NotBlank
    @Size(max = 16)
    @Column(nullable = false, length = 16)
    private String status;

    @Size(max = 64)
    @Column(name = "campaign_id", length = 64)
    private String campaignId;

    /** Time taken to evaluate the bid, in milliseconds. */
    @Column(name = "processing_time_ms")
    private Long processingTimeMs;

    /**
     * Optimistic-locking version column.
     * Prevents concurrent Kafka consumer threads from overwriting each other's
     * updates when merging the same auction row.
     */
    @Version
    @Column(name = "row_version", nullable = false)
    @Builder.Default
    private Long rowVersion = 0L;

    @NotNull
    @Builder.Default
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at")
    private Instant updatedAt;
}
