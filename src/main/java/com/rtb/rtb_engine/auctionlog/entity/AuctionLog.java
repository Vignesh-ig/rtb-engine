package com.rtb.rtb_engine.auctionlog.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(
        name = "auction_log",
        uniqueConstraints = @UniqueConstraint(name = "uk_auction_log_auction_id", columnNames = "auction_id"),
        indexes = @Index(name = "idx_auction_log_status", columnList = "status"))
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuctionLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Size(max = 128)
    @Column(name = "auction_id", nullable = false, unique = true, length = 128)
    private String auctionId;

    @Size(max = 64)
    @Column(length = 64)
    private String impressionId;

    private Double bidPrice;

    @Size(max = 255)
    @Column(length = 255)
    private String domain;

    @NotBlank
    @Size(max = 16)
    @Column(nullable = false, length = 16)
    private String status;

    @Size(max = 64)
    @Column(length = 64)
    private String campaignId;

    private Long processingTimeMs;

    @NotNull
    @Builder.Default
    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at")
    private Instant updatedAt;
}
