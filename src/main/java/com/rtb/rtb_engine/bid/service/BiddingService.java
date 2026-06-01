package com.rtb.rtb_engine.bid.service;

import com.rtb.rtb_engine.openrtb.model.BidRequest;
import com.rtb.rtb_engine.openrtb.model.BidResponse;
import java.util.Optional;

public interface BiddingService {

    Optional<BidResponse> evaluate(BidRequest request);
}
