package com.rtb.rtb_engine.bid.controller;

import com.rtb.rtb_engine.bid.service.BiddingService;
import com.rtb.rtb_engine.openrtb.model.BidRequest;
import com.rtb.rtb_engine.openrtb.model.BidResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/bid")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Auction Engine — Bid",
     description = "Component 4 — OpenRTB 2.x bid endpoint. Receives BidRequests from SSPs, " +
                   "runs targeting + budget deduction, and returns a BidResponse within the SLA (100ms). " +
                   "Also served on port 8080 via the Netty NIO server for ultra-low latency.")
public class BidController {

    private final BiddingService biddingService;

    @Operation(
        summary = "Submit an OpenRTB BidRequest",
        description = "Evaluates the bid request against active campaigns. Checks Redis idempotency, " +
                      "runs campaign targeting, atomically deducts budget via Lua script, caches the " +
                      "BidResponse in Redis, and publishes an async Kafka event. SLA: 100ms.",
        requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
            content = @Content(mediaType = "application/json",
                examples = @ExampleObject(value = """
                    {
                      "id": "auction-001",
                      "imp": [{"id": "imp-001", "banner": {"w": 300, "h": 250}, "bidfloor": 0.5}],
                      "site": {"domain": "sports.news.com"},
                      "device": {"ua": "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0)"},
                      "tmax": 100
                    }"""))
        ),
        responses = {
            @ApiResponse(responseCode = "200", description = "Bid placed — BidResponse returned"),
            @ApiResponse(responseCode = "204", description = "No-bid (no eligible campaign / SLA exceeded)"),
            @ApiResponse(responseCode = "409", description = "Duplicate auction ID")
        }
    )
    @PostMapping(consumes = "application/json", produces = "application/json")
    public ResponseEntity<BidResponse> bid(@Valid @RequestBody BidRequest request) {
        long start = System.currentTimeMillis();
        Optional<BidResponse> response = biddingService.evaluate(request);
        long elapsed = System.currentTimeMillis() - start;
        log.info("REST auction {} processed in {}ms", request.getId(), elapsed);
        return response.map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }
}
