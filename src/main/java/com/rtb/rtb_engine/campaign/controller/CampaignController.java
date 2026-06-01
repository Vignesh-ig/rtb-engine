package com.rtb.rtb_engine.campaign.controller;

import com.rtb.rtb_engine.campaign.dto.CampaignBudgetView;
import com.rtb.rtb_engine.campaign.dto.TargetingPreviewResponse;
import com.rtb.rtb_engine.campaign.service.CampaignBudgetService;
import com.rtb.rtb_engine.campaign.service.CampaignTargetingService;
import com.rtb.rtb_engine.openrtb.model.BidRequest;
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
public class CampaignController {

    private final CampaignBudgetService campaignBudgetService;
    private final CampaignTargetingService campaignTargetingService;

    @GetMapping("/budgets")
    public ResponseEntity<List<CampaignBudgetView>> listBudgets() {
        return ResponseEntity.ok(campaignBudgetService.getRemainingBudgets());
    }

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
