package com.rtb.rtb_engine.campaign.service.impl;

import com.rtb.rtb_engine.campaign.service.CampaignTargetingService;
import com.rtb.rtb_engine.openrtb.model.BidRequest;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Service;

@Service
public class CampaignTargetingServiceImpl implements CampaignTargetingService {

    private static final List<String> DEFAULT_ORDER = List.of("camp-001", "camp-002", "camp-003");

    @Override
    public List<String> resolveEligibleCampaigns(BidRequest request, BidRequest.Impression imp) {
        String domain = request.getSite() != null && request.getSite().getDomain() != null
                ? request.getSite().getDomain().toLowerCase(Locale.ROOT)
                : "";
        double floor = imp.getBidfloor() != null ? imp.getBidfloor() : 0.0;
        boolean mobile = isMobile(request);

        Set<String> ordered = new LinkedHashSet<>();

        if (domain.contains("news") || domain.contains("sport")) {
            ordered.add("camp-001");
        }
        if (floor >= 1.0 || (imp.getBanner() != null && imp.getBanner().getW() != null && imp.getBanner().getW() >= 728)) {
            ordered.add("camp-002");
        }
        if (mobile || domain.endsWith(".com")) {
            ordered.add("camp-003");
        }

        for (String camp : DEFAULT_ORDER) {
            ordered.add(camp);
        }

        return new ArrayList<>(ordered);
    }

    private boolean isMobile(BidRequest request) {
        if (request.getDevice() == null || request.getDevice().getUa() == null) {
            return false;
        }
        String ua = request.getDevice().getUa().toLowerCase(Locale.ROOT);
        return ua.contains("mobile") || ua.contains("android") || ua.contains("iphone");
    }
}
