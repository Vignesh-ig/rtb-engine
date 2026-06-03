package com.rtb.rtb_engine.win.controller;

import com.rtb.rtb_engine.win.service.WinService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/win")
@RequiredArgsConstructor
@Tag(name = "Ad Server — Win Notice",
     description = "Component 5 — Receives win notifications from the SSP/exchange after the auction. " +
                   "Looks up the cached BidResponse from Redis, enriches the WIN event with campaign/impression " +
                   "fields, and publishes asynchronously to Kafka for PostgreSQL persistence.")
public class WinController {

    private final WinService winService;

    @Operation(
        summary = "Record a win notice",
        description = "Called by the SSP/exchange when this DSP wins the auction. Looks up the " +
                      "winning BidResponse from Redis cache, enriches with campaign data, and publishes " +
                      "a WIN event to rtb.auction.events for audit persistence.",
        parameters = {
            @Parameter(name = "auctionId", description = "The impression/auction ID from the original BidRequest", example = "imp-abc-123"),
            @Parameter(name = "price", description = "Clearing price in USD CPM (second-price auction)", example = "1.25")
        },
        responses = {
            @ApiResponse(responseCode = "202", description = "Win notice accepted and queued for processing")
        }
    )
    @PostMapping("/{auctionId}")
    public ResponseEntity<Void> winNotice(
            @PathVariable String auctionId, @RequestParam double price) {
        winService.recordWin(auctionId, price);
        return ResponseEntity.accepted().build();
    }
}
