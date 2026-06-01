package com.rtb.rtb_engine.event.producer;

import com.rtb.rtb_engine.event.model.AuctionEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class AuctionEventProducer {

    private final KafkaTemplate<String, AuctionEvent> kafkaTemplate;

    @Value("${rtb.kafka.topic.auction-events}")
    private String auctionEventsTopic;

    public void publish(AuctionEvent event) {
        kafkaTemplate.send(auctionEventsTopic, event.getAuctionId(), event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to publish auction event {} for {}", event.getEventType(), event.getAuctionId(), ex);
                    } else {
                        log.debug("Published {} for auction {}", event.getEventType(), event.getAuctionId());
                    }
                });
    }
}
