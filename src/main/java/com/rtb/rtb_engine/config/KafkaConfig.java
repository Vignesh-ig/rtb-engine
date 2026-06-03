package com.rtb.rtb_engine.config;

import com.rtb.rtb_engine.bidder.model.BidSubmission;
import com.rtb.rtb_engine.event.model.AuctionEvent;
import com.rtb.rtb_engine.impression.model.ImpressionEvent;
import java.util.HashMap;
import java.util.Map;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.support.serializer.JsonDeserializer;
import org.springframework.kafka.support.serializer.JsonSerializer;

/**
 * Central Kafka configuration for the RTB auction event pipeline.
 *
 * <p>Topics:
 * <ul>
 *   <li>{@code rtb.impressions} — broadcast channel: Impression Publisher → all DSP bidders (fanout via consumer groups)</li>
 *   <li>{@code rtb.bids}        — converge channel: all DSP bidders → Bid Aggregator Engine</li>
 *   <li>{@code rtb.auction.events} — persistence channel: Auction Engine → AuctionLog (PostgreSQL)</li>
 * </ul>
 *
 * <p>Each Kafka message type gets its own typed {@link KafkaTemplate} and
 * {@link ConsumerFactory} so the wire format is clean (no Kafka type headers)
 * and consumers are strongly typed without Spring's JsonDeserializer type-mapping.
 */
@Configuration
public class KafkaConfig {

    // ─── Topics ──────────────────────────────────────────────────────────────

    /** Broadcast channel: one impression → all DSP bidder groups. */
    @Bean
    public NewTopic impressionsTopic(@Value("${rtb.kafka.topic.impressions}") String topic) {
        return TopicBuilder.name(topic).partitions(3).replicas(1).build();
    }

    /** Converge channel: all DSP bids → single auction aggregator consumer. */
    @Bean
    public NewTopic bidsTopic(@Value("${rtb.kafka.topic.bids}") String topic) {
        return TopicBuilder.name(topic).partitions(3).replicas(1).build();
    }

    /** Persistence channel: auction results → AuctionLog (PostgreSQL). */
    @Bean
    public NewTopic auctionEventsTopic(@Value("${rtb.kafka.topic.auction-events}") String topic) {
        return TopicBuilder.name(topic).partitions(3).replicas(1).build();
    }

    // ─── AuctionEvent Producer (existing — unchanged) ─────────────────────────

    @Bean
    public ProducerFactory<String, AuctionEvent> auctionEventProducerFactory(
            @Value("${spring.kafka.bootstrap-servers}") String bootstrapServers) {
        return new DefaultKafkaProducerFactory<>(producerProps(bootstrapServers));
    }

    @Bean
    public KafkaTemplate<String, AuctionEvent> auctionEventKafkaTemplate(
            ProducerFactory<String, AuctionEvent> producerFactory) {
        return new KafkaTemplate<>(producerFactory);
    }

    // ─── ImpressionEvent Producer (Impression Publisher → rtb.impressions) ────

    @Bean
    public ProducerFactory<String, ImpressionEvent> impressionProducerFactory(
            @Value("${spring.kafka.bootstrap-servers}") String bootstrapServers) {
        return new DefaultKafkaProducerFactory<>(producerProps(bootstrapServers));
    }

    @Bean
    public KafkaTemplate<String, ImpressionEvent> impressionKafkaTemplate(
            ProducerFactory<String, ImpressionEvent> impressionProducerFactory) {
        return new KafkaTemplate<>(impressionProducerFactory);
    }

    // ─── ImpressionEvent Consumer (DSP Bidder Simulators ← rtb.impressions) ──

    @Bean
    public ConsumerFactory<String, ImpressionEvent> impressionConsumerFactory(
            @Value("${spring.kafka.bootstrap-servers}") String bootstrapServers) {
        Map<String, Object> config = new HashMap<>();
        config.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        config.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        JsonDeserializer<ImpressionEvent> deser = new JsonDeserializer<>(ImpressionEvent.class, false);
        deser.addTrustedPackages("com.rtb.rtb_engine.*");
        return new DefaultKafkaConsumerFactory<>(config, new StringDeserializer(), deser);
    }

    /**
     * Listener container factory for DSP bidder simulators.
     * Each DSP uses its own groupId so all 3 receive every impression (fanout).
     */
    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, ImpressionEvent> impressionListenerFactory(
            ConsumerFactory<String, ImpressionEvent> impressionConsumerFactory) {
        ConcurrentKafkaListenerContainerFactory<String, ImpressionEvent> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(impressionConsumerFactory);
        return factory;
    }

    // ─── BidSubmission Producer (DSP Bidders → rtb.bids) ─────────────────────

    @Bean
    public ProducerFactory<String, BidSubmission> bidSubmissionProducerFactory(
            @Value("${spring.kafka.bootstrap-servers}") String bootstrapServers) {
        return new DefaultKafkaProducerFactory<>(producerProps(bootstrapServers));
    }

    @Bean
    public KafkaTemplate<String, BidSubmission> bidSubmissionKafkaTemplate(
            ProducerFactory<String, BidSubmission> bidSubmissionProducerFactory) {
        return new KafkaTemplate<>(bidSubmissionProducerFactory);
    }

    // ─── BidSubmission Consumer (Bid Aggregator Engine ← rtb.bids) ───────────

    @Bean
    public ConsumerFactory<String, BidSubmission> bidConsumerFactory(
            @Value("${spring.kafka.bootstrap-servers}") String bootstrapServers) {
        Map<String, Object> config = new HashMap<>();
        config.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        config.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        JsonDeserializer<BidSubmission> deser = new JsonDeserializer<>(BidSubmission.class, false);
        deser.addTrustedPackages("com.rtb.rtb_engine.*");
        return new DefaultKafkaConsumerFactory<>(config, new StringDeserializer(), deser);
    }

    /** Listener container factory for the Bid Aggregator Engine. */
    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, BidSubmission> bidListenerFactory(
            ConsumerFactory<String, BidSubmission> bidConsumerFactory) {
        ConcurrentKafkaListenerContainerFactory<String, BidSubmission> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(bidConsumerFactory);
        return factory;
    }

    // ─── Shared producer props ────────────────────────────────────────────────

    private Map<String, Object> producerProps(String bootstrapServers) {
        Map<String, Object> config = new HashMap<>();
        config.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        config.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        config.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, JsonSerializer.class);
        config.put(ProducerConfig.ACKS_CONFIG, "all");
        config.put(ProducerConfig.RETRIES_CONFIG, 3);
        config.put(ProducerConfig.LINGER_MS_CONFIG, 0);
        config.put(JsonSerializer.ADD_TYPE_INFO_HEADERS, false);
        return config;
    }
}
