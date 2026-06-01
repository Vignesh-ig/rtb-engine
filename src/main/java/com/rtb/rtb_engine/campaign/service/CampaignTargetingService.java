package com.rtb.rtb_engine.campaign.service;

import com.rtb.rtb_engine.openrtb.model.BidRequest;
import java.util.List;

public interface CampaignTargetingService {

    /**
     * Returns campaign ids in priority order for this request (domain, device, floor).
     */
    List<String> resolveEligibleCampaigns(BidRequest request, BidRequest.Impression imp);
}
