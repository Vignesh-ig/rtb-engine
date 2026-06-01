package com.rtb.rtb_engine.win.service.impl;

import com.rtb.rtb_engine.event.model.AuctionEvent;
import com.rtb.rtb_engine.event.producer.AuctionEventProducer;
import com.rtb.rtb_engine.win.service.WinService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class WinServiceImpl implements WinService {

    private final AuctionEventProducer eventProducer;

    @Override
    public void recordWin(String auctionId, double clearingPrice) {
        eventProducer.publish(AuctionEvent.builder()
                .eventType(AuctionEvent.EventType.WIN)
                .auctionId(auctionId)
                .bidPrice(clearingPrice)
                .status("WIN")
                .build());
    }
}
