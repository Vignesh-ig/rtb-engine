package com.rtb.rtb_engine.campaign.service;

import com.rtb.rtb_engine.campaign.dto.CampaignBudgetView;
import java.util.List;
import java.util.Optional;

public interface CampaignBudgetService {

    void seedCampaignsIfEmpty();

    Optional<String> tryDeductBudget(String campaignId, long amountCents);

    List<CampaignBudgetView> getRemainingBudgets();

    Optional<Long> getRemainingBudgetCents(String campaignId);
}
