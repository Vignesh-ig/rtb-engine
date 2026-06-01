package com.rtb.rtb_engine.event.model;

import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuctionEvent {

    public enum EventType {
        BID,
        NO_BID,
        WIN
    }

    private EventType eventType;
    private String auctionId;
    private String impressionId;
    private Double bidPrice;
    private String domain;
    private String campaignId;
    private String status;
    private Long processingTimeMs;
    @Builder.Default
    private Instant timestamp = Instant.now();
}
