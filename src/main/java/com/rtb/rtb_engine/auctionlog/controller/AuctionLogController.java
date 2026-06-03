package com.rtb.rtb_engine.auctionlog.controller;

import com.rtb.rtb_engine.auctionlog.entity.AuctionLog;
import com.rtb.rtb_engine.auctionlog.service.AuctionLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auctions")
@RequiredArgsConstructor
@Validated
@Tag(name = "Ad Server — Auction Log",
     description = "Component 5 (Query) — Answers 'Which ad won?' queries. " +
                   "Reads from PostgreSQL auction_log table persisted by the Kafka consumer pipeline. " +
                   "In a real RTB system this feeds the ad renderer choosing which creative to display.")
public class AuctionLogController {

    private final AuctionLogService auctionLogService;

    @Operation(
        summary = "Get auction result by ID",
        description = "Returns the persisted AuctionLog record for the given auction/impression ID. " +
                      "Status will be BID, NO_BID, or WIN. Useful for verifying the full RTB flow end-to-end.",
        parameters = @Parameter(name = "auctionId", description = "Auction/impression ID", example = "imp-abc-123"),
        responses = {
            @ApiResponse(responseCode = "200", description = "Auction record found"),
            @ApiResponse(responseCode = "404", description = "No record for this auction ID")
        }
    )
    @GetMapping("/{auctionId}")
    public ResponseEntity<AuctionLog> getByAuctionId(
            @PathVariable @NotBlank @Size(max = 128) String auctionId) {
        return auctionLogService.findByAuctionId(auctionId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }
}
