package com.rtb.rtb_engine.campaign.dto;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TargetingPreviewResponse {

    private String auctionId;
    private List<String> eligibleCampaignsInOrder;
    private String note;
}
