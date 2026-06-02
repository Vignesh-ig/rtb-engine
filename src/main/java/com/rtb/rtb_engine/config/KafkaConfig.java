package com.rtb.rtb_engine.config;

import com.rtb.rtb_engine.event.model.AuctionEvent;
import java.util.HashMap;
import java.util.Map;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.support.serializer.JsonSerializer;

/**
 * Kafka configuration for the RTB auction event pipeline.
 *
 * <p>The producer is configured manually (rather than relying on
 * {@code spring.kafka.producer.*} auto-configuration) so we can type the
 * {@link KafkaTemplate} to {@code <String, AuctionEvent>} and disable
 * {@link JsonSerializer#ADD_TYPE_INFO_HEADERS} to keep the wire format clean.
 *
 * <p>Note: Because we override auto-configuration with an explicit
 * {@link ProducerFactory} bean, properties set under {@code spring.kafka.producer}
 * in {@code application.yaml} are ignored for this template. All tuning must be
 * applied here directly.
 */
@Configuration
public class KafkaConfig {

    @Bean
    public NewTopic auctionEventsTopic(@Value("${rtb.kafka.topic.auction-events}") String topic) {
        return TopicBuilder.name(topic).partitions(3).replicas(1).build();
    }

    @Bean
    public ProducerFactory<String, AuctionEvent> auctionEventProducerFactory(
            @Value("${spring.kafka.bootstrap-servers}") String bootstrapServers) {
        Map<String, Object> config = new HashMap<>();
        config.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        config.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        config.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, JsonSerializer.class);
        // Durability: wait for all in-sync replicas to acknowledge.
        config.put(ProducerConfig.ACKS_CONFIG, "all");
        // Retry transient network errors up to 3 times before failing.
        config.put(ProducerConfig.RETRIES_CONFIG, 3);
        // Send immediately — do not batch. Auction events are latency-sensitive
        // for downstream analytics even though the publish is async.
        config.put(ProducerConfig.LINGER_MS_CONFIG, 0);
        // Suppress Kafka type headers — consumers use value.default.type instead.
        config.put(JsonSerializer.ADD_TYPE_INFO_HEADERS, false);
        return new DefaultKafkaProducerFactory<>(config);
    }

    @Bean
    public KafkaTemplate<String, AuctionEvent> auctionEventKafkaTemplate(
            ProducerFactory<String, AuctionEvent> producerFactory) {
        return new KafkaTemplate<>(producerFactory);
    }
}
