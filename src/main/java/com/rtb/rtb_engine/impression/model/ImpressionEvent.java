package com.rtb.rtb_engine.impression.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a single ad-opportunity (impression) published to the
 * {@code rtb.impressions} Kafka topic.
 *
 * <p>Maps to OpenRTB 2.x BidRequest fields where applicable:
 * <ul>
 *   <li>{@code impressionId} → BidRequest.id / Imp.id</li>
 *   <li>{@code adSlotWidth/Height} → Imp.banner.w/h</li>
 *   <li>{@code bidFloorCpm} → Imp.bidfloor</li>
 *   <li>{@code domain/pageUrl} → Site.domain / Site.page</li>
 *   <li>{@code userAgent} → Device.ua</li>
 *   <li>{@code userId} → User.id</li>
 * </ul>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class ImpressionEvent {

    /** Unique impression identifier — becomes the OpenRTB auction ID. */
    private String impressionId;

    /** Full page URL where the ad slot appears. */
    private String pageUrl;

    /** Site domain (e.g. {@code "news.example.com"}). Used for DSP targeting. */
    private String domain;

    /** HTTP User-Agent header. Used by DSPs for device targeting. */
    private String userAgent;

    /** Anonymised user ID (cookie/device ID). */
    private String userId;

    /** Ad slot width in pixels. */
    private int adSlotWidth;

    /** Ad slot height in pixels. */
    private int adSlotHeight;

    /** Minimum acceptable bid price in USD CPM. */
    private double bidFloorCpm;

    /** When this impression opportunity was generated. */
    @Builder.Default
    private Instant timestamp = Instant.now();
}
