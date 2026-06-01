package com.rtb.rtb_engine.campaign.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CampaignBudgetView {

    private String campaignId;
    private long remainingBudgetCents;
    private double remainingBudgetUsd;
}
