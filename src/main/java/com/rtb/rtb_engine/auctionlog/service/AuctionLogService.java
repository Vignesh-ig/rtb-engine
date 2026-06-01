package com.rtb.rtb_engine.auctionlog.service;

import com.rtb.rtb_engine.auctionlog.entity.AuctionLog;
import com.rtb.rtb_engine.event.model.AuctionEvent;
import java.util.Optional;

public interface AuctionLogService {

    AuctionLog saveFromEvent(AuctionEvent event);

    Optional<AuctionLog> findLatestByAuctionId(String auctionId);

    AuctionLog updateWin(String auctionId, double clearingPrice);
}
