package com.rtb.rtb_engine.impression.controller;

import com.rtb.rtb_engine.impression.model.ImpressionEvent;
import com.rtb.rtb_engine.impression.service.ImpressionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Impression Publisher REST API.
 *
 * <p>Entry point for ad-opportunity events. In a real RTB system this would be
 * triggered by a page-load event from an ad tag. Here it exposes both a manual
 * publish endpoint and a bulk simulator for demo/interview purposes.
 *
 * <p>Each impression is broadcast to all DSP bidder groups via the
 * {@code rtb.impressions} Kafka topic (fanout via consumer groups).
 */
@RestController
@RequestMapping("/impressions")
@RequiredArgsConstructor
@Validated
@Tag(name = "Impression Publisher",
     description = "Component 1 — Broadcasts ad-opportunity events to all DSP bidders via Kafka. " +
                   "Each impression triggers a 100ms auction window in the Bid Aggregator Engine.")
public class ImpressionController {

    private final ImpressionService impressionService;

    @Operation(
        summary = "Publish a custom impression",
        description = "Accepts an ImpressionEvent and broadcasts it to the rtb.impressions Kafka topic. " +
                      "All 3 DSP bidder simulators will receive it and submit bids within their 100ms window.",
        requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
            content = @Content(
                mediaType = "application/json",
                examples = @ExampleObject(value = """
                    {
                      "impressionId": "imp-demo-001",
                      "pageUrl": "https://sports.news.com/article/breaking",
                      "domain": "sports.news.com",
                      "userAgent": "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0)",
                      "userId": "user-abc123",
                      "adSlotWidth": 320,
                      "adSlotHeight": 50,
                      "bidFloorCpm": 0.75
                    }""")
            )
        ),
        responses = {
            @ApiResponse(responseCode = "202", description = "Impression accepted and published to Kafka"),
            @ApiResponse(responseCode = "400", description = "Invalid impression payload")
        }
    )
    @PostMapping("/publish")
    public ResponseEntity<Map<String, Object>> publish(@RequestBody ImpressionEvent event) {
        impressionService.publish(event);
        return ResponseEntity.accepted().body(Map.of(
                "status", "published",
                "impressionId", event.getImpressionId(),
                "topic", "rtb.impressions",
                "message", "Impression broadcast to all DSP bidder groups. Auction window: 100ms."
        ));
    }

    @Operation(
        summary = "Simulate N random impressions",
        description = "Generates N synthetic impressions with random domains, ad slots, user agents, and bid floors, " +
                      "then publishes all to rtb.impressions. Each impression independently triggers the full RTB flow: " +
                      "DSP-Alpha, DSP-Beta, DSP-Gamma all receive and bid, then BidAggregatorEngine picks the winner after 100ms.",
        parameters = @Parameter(
            name = "count",
            description = "Number of impressions to simulate (1–100)",
            example = "5"
        ),
        responses = {
            @ApiResponse(responseCode = "202", description = "All impressions published",
                content = @Content(schema = @Schema(implementation = Map.class))),
            @ApiResponse(responseCode = "400", description = "count out of range")
        }
    )
    @PostMapping("/simulate")
    public ResponseEntity<Map<String, Object>> simulate(
            @RequestParam(defaultValue = "1") @Min(1) @Max(100) int count) {

        List<String> ids = impressionService.simulate(count);
        return ResponseEntity.accepted().body(Map.of(
                "status", "simulated",
                "count", ids.size(),
                "impressionIds", ids,
                "message", "Each impression was broadcast to DSP-Alpha, DSP-Beta, DSP-Gamma via Kafka consumer groups.",
                "auctionWindowMs", 100
        ));
    }
}
