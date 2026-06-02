package com.rtb.rtb_engine.event.consumer;

import com.rtb.rtb_engine.auctionlog.service.AuctionLogService;
import com.rtb.rtb_engine.event.model.AuctionEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consumes {@link AuctionEvent} messages from Kafka and persists them to PostgreSQL
 * via {@link AuctionLogService}.
 *
 * <p><b>Error handling:</b> {@link IllegalArgumentException} is caught and logged rather
 * than re-thrown. Re-throwing would cause the Kafka container to retry the message
 * indefinitely (or until the retry/DLT policy kicks in), which is not desirable for
 * business-logic validation errors (e.g. a WIN arriving for an unknown auction ID).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AuctionEventConsumer {

    private final AuctionLogService auctionLogService;

    @KafkaListener(topics = "${rtb.kafka.topic.auction-events}", groupId = "${spring.kafka.consumer.group-id}")
    public void onAuctionEvent(AuctionEvent event) {
        log.info("Consuming {} event for auction {}", event.getEventType(), event.getAuctionId());
        try {
            switch (event.getEventType()) {
                case BID, NO_BID -> auctionLogService.saveFromEvent(event);
                case WIN -> auctionLogService.findByAuctionId(event.getAuctionId())
                        .ifPresentOrElse(
                                ignored -> auctionLogService.updateWin(event.getAuctionId(), event.getBidPrice()),
                                () -> auctionLogService.saveFromEvent(event));
                default -> log.warn("Unknown event type: {}", event.getEventType());
            }
        } catch (IllegalArgumentException ex) {
            // Log and discard — do NOT re-throw. Re-throwing would cause Kafka to retry
            // this message indefinitely, which is undesirable for validation errors.
            log.error("Business validation error processing {} event for auction {}: {}",
                    event.getEventType(), event.getAuctionId(), ex.getMessage());
        } catch (Exception ex) {
            // Unexpected errors (e.g. DB connectivity) — re-throw so Kafka retries / DLT.
            log.error("Unexpected error processing {} event for auction {}",
                    event.getEventType(), event.getAuctionId(), ex);
            throw ex;
        }
    }
}
