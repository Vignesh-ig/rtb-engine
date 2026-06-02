package com.rtb.rtb_engine.event.producer;

import com.rtb.rtb_engine.event.model.AuctionEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Kafka-backed implementation of {@link AuctionEventPublisher}.
 *
 * <p>Publishes asynchronously via {@link KafkaTemplate#send} — the returned
 * {@link java.util.concurrent.CompletableFuture} is handled in a callback and
 * never awaited, so this method never blocks the calling (Netty IO) thread.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AuctionEventProducer implements AuctionEventPublisher {

    private final KafkaTemplate<String, AuctionEvent> kafkaTemplate;

    @Value("${rtb.kafka.topic.auction-events}")
    private String auctionEventsTopic;

    @Override
    public void publish(AuctionEvent event) {
        kafkaTemplate.send(auctionEventsTopic, event.getAuctionId(), event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to publish auction event {} for auction {}",
                                event.getEventType(), event.getAuctionId(), ex);
                    } else {
                        log.debug("Published {} for auction {}", event.getEventType(), event.getAuctionId());
                    }
                });
    }
}
