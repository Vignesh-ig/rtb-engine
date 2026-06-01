package com.rtb.rtb_engine.auctionlog.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "auction_log")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuctionLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String auctionId;

    private String impressionId;

    private Double bidPrice;

    private String domain;

    @Column(nullable = false)
    private String status;

    private String campaignId;

    private Long processingTimeMs;

    @Builder.Default
    private Instant createdAt = Instant.now();
}
