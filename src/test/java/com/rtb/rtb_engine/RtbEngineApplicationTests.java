package com.rtb.rtb_engine;

import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Integration smoke test — verifies the Spring application context loads correctly
 * with the {@code test} profile (Kafka/Redis auto-configuration excluded).
 *
 * <h3>Why @MockitoBean with RETURNS_DEEP_STUBS for StringRedisTemplate?</h3>
 * <p>{@code CampaignBudgetServiceImpl.seedCampaignsIfEmpty()} fires on
 * {@code ApplicationReadyEvent} and chains {@code redisTemplate.opsForValue().setIfAbsent(...)}.
 * A plain Mockito mock returns {@code null} from {@code opsForValue()}, causing a
 * {@code NullPointerException} before the context finishes starting.
 * {@code RETURNS_DEEP_STUBS} makes all chained calls return further mocks instead of
 * {@code null}, so the seed logic runs without errors (it just doesn't seed anything,
 * which is fine for a context-load test).
 *
 * <h3>Why @MockBean for KafkaTemplate?</h3>
 * <p>Our manual {@code KafkaConfig} (not auto-configured) creates a
 * {@code KafkaTemplate<String, AuctionEvent>}. {@code @MockBean} replaces that bean
 * with a Mockito mock, preventing any attempt to connect to a Kafka broker at startup.
 */
@SpringBootTest
@ActiveProfiles("test")
class RtbEngineApplicationTests {

    @MockitoBean(answers = Answers.RETURNS_DEEP_STUBS)
    private StringRedisTemplate stringRedisTemplate;

    @MockBean
    @SuppressWarnings("rawtypes")
    private KafkaTemplate kafkaTemplate;

    @Test
    void contextLoads() {
        // Passes if the Spring application context starts without errors.
    }
}
