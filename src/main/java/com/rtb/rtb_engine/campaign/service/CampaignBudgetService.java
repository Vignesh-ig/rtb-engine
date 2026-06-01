package com.rtb.rtb_engine.campaign.service;

import java.util.Optional;

public interface CampaignBudgetService {

    void seedCampaignsIfEmpty();

    Optional<String> tryDeductBudget(String campaignId, long amountCents);
}
