package com.rtb.rtb_engine.impression.publisher;

import com.rtb.rtb_engine.impression.model.ImpressionEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Publishes {@link ImpressionEvent}s to the {@code rtb.impressions} Kafka topic.
 *
 * <p>This topic uses a <b>fanout pattern</b>: every DSP Bidder Service subscribes
 * with its own unique consumer-group-ID, so each DSP independently receives every
 * impression — mirroring the RabbitMQ fanout-exchange pattern described in the article.
 *
 * <p>Publish is fire-and-forget (async {@link KafkaTemplate#send} callback).
 * The hot path is never blocked.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ImpressionPublisher {

    private final KafkaTemplate<String, ImpressionEvent> impressionKafkaTemplate;

    @Value("${rtb.kafka.topic.impressions}")
    private String impressionsTopic;

    /**
     * Broadcasts an impression to all registered DSP bidder groups.
     *
     * @param event the impression to publish; must have a non-null {@code impressionId}
     */
    public void publish(ImpressionEvent event) {
        impressionKafkaTemplate.send(impressionsTopic, event.getImpressionId(), event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to publish impression {}: {}", event.getImpressionId(), ex.getMessage());
                    } else {
                        log.debug("Impression {} published to {} [partition={}, offset={}]",
                                event.getImpressionId(),
                                impressionsTopic,
                                result.getRecordMetadata().partition(),
                                result.getRecordMetadata().offset());
                    }
                });
    }
}
