 package com.rtb.rtb_engine.campaign.controller;

import com.rtb.rtb_engine.campaign.dto.CampaignBudgetView;
import com.rtb.rtb_engine.campaign.dto.TargetingPreviewResponse;
import com.rtb.rtb_engine.campaign.service.CampaignBudgetService;
import com.rtb.rtb_engine.campaign.service.CampaignTargetingService;
import com.rtb.rtb_engine.openrtb.model.BidRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Operational APIs for campaigns (budgets, targeting preview).
 * Targeting and budget deduction on the bid path stay internal — see {@link CampaignTargetingService}.
 */
@RestController
@RequestMapping("/campaigns")
@RequiredArgsConstructor
@Tag(name = "Campaign Management",
     description = "Operational APIs for campaign budgets and targeting preview. " +
                   "Budgets are stored in Redis and decremented atomically via Lua script on each won auction. " +
                   "Three campaigns are pre-seeded: camp-001 ($500), camp-002 ($300), camp-003 ($150).")
public class CampaignController {

    private final CampaignBudgetService campaignBudgetService;
    private final CampaignTargetingService campaignTargetingService;

    @Operation(
        summary = "List all campaign budgets",
        description = "Returns remaining budgets for all active campaigns in USD and cents. " +
                      "Budgets are stored in Redis; each won auction atomically deducts the bid price.",
        responses = @ApiResponse(responseCode = "200", description = "Budget list returned")
    )
    @GetMapping("/budgets")
    public ResponseEntity<List<CampaignBudgetView>> listBudgets() {
        return ResponseEntity.ok(campaignBudgetService.getRemainingBudgets());
    }

    @Operation(
        summary = "Get single campaign budget",
        parameters = @Parameter(name = "campaignId", description = "Campaign ID", example = "camp-001"),
        responses = {
            @ApiResponse(responseCode = "200", description = "Budget found"),
            @ApiResponse(responseCode = "404", description = "Campaign not found")
        }
    )
    @GetMapping("/{campaignId}/budget")
    public ResponseEntity<CampaignBudgetView> getBudget(@PathVariable String campaignId) {
        return campaignBudgetService.getRemainingBudgetCents(campaignId)
                .map(cents -> ResponseEntity.ok(CampaignBudgetView.builder()
                        .campaignId(campaignId)
                        .remainingBudgetCents(cents)
                        .remainingBudgetUsd(cents / 100.0)
                        .build()))
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Dry-run: which campaigns would be considered for this bid request (same logic as POST /bid).
     */
    @Operation(
        summary = "Preview campaign targeting",
        description = "Dry-run: evaluates which campaigns would be eligible for this BidRequest " +
                      "using the same targeting logic as POST /bid. Does NOT deduct budget or publish events.",
        responses = {
            @ApiResponse(responseCode = "200", description = "Eligible campaigns returned in priority order"),
            @ApiResponse(responseCode = "400", description = "No impressions in request")
        }
    )
    @PostMapping("/targeting/preview")
    public ResponseEntity<TargetingPreviewResponse> previewTargeting(@Valid @RequestBody BidRequest request) {
        if (request.getImp() == null || request.getImp().isEmpty()) {
            return ResponseEntity.badRequest().build();
        }
        List<String> eligible = campaignTargetingService.resolveEligibleCampaigns(
                request, request.getImp().get(0));
        return ResponseEntity.ok(TargetingPreviewResponse.builder()
                .auctionId(request.getId())
                .eligibleCampaignsInOrder(eligible)
                .note("Preview only — does not deduct budget or publish Kafka events")
                .build());
    }
}
