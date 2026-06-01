package com.rtb.rtb_engine.event.consumer;

import com.rtb.rtb_engine.auctionlog.service.AuctionLogService;
import com.rtb.rtb_engine.event.model.AuctionEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class AuctionEventConsumer {

    private final AuctionLogService auctionLogService;

    @KafkaListener(topics = "${rtb.kafka.topic.auction-events}", groupId = "${spring.kafka.consumer.group-id}")
    public void onAuctionEvent(AuctionEvent event) {
        log.info("Consuming {} event for auction {}", event.getEventType(), event.getAuctionId());
        switch (event.getEventType()) {
            case BID, NO_BID -> auctionLogService.saveFromEvent(event);
            case WIN -> auctionLogService.findLatestByAuctionId(event.getAuctionId())
                    .ifPresentOrElse(
                            log -> auctionLogService.updateWin(event.getAuctionId(), event.getBidPrice()),
                            () -> auctionLogService.saveFromEvent(event));
            default -> log.warn("Unknown event type: {}", event.getEventType());
        }
    }
}
