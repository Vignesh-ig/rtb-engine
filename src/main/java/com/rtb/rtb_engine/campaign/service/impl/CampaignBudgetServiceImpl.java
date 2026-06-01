package com.rtb.rtb_engine.campaign.service.impl;

import com.rtb.rtb_engine.campaign.dto.CampaignBudgetView;
import com.rtb.rtb_engine.campaign.service.CampaignBudgetService;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class CampaignBudgetServiceImpl implements CampaignBudgetService {

    private static final List<String> KNOWN_CAMPAIGNS = List.of("camp-001", "camp-002", "camp-003");

    private static final DefaultRedisScript<Long> DEDUCT_SCRIPT = new DefaultRedisScript<>(
            """
            local current = tonumber(redis.call('GET', KEYS[1]) or '0')
            local amount = tonumber(ARGV[1])
            if current >= amount then
              redis.call('DECRBY', KEYS[1], amount)
              return 1
            end
            return 0
            """,
            Long.class);

    private final StringRedisTemplate redisTemplate;

    @Value("${rtb.redis.campaign-budget-prefix}")
    private String budgetPrefix;

    @EventListener(ApplicationReadyEvent.class)
    @Override
    public void seedCampaignsIfEmpty() {
        List<CampaignSeed> seeds = List.of(
                new CampaignSeed("camp-001", 500_00L),
                new CampaignSeed("camp-002", 300_00L),
                new CampaignSeed("camp-003", 150_00L));

        for (CampaignSeed seed : seeds) {
            String key = budgetKey(seed.campaignId());
            Boolean created = redisTemplate.opsForValue().setIfAbsent(key, String.valueOf(seed.budgetCents()));
            if (Boolean.TRUE.equals(created)) {
                log.info("Seeded campaign {} with budget {} cents", seed.campaignId(), seed.budgetCents());
            }
        }
    }

    @Override
    public Optional<String> tryDeductBudget(String campaignId, long amountCents) {
        String key = budgetKey(campaignId);
        Long result = redisTemplate.execute(DEDUCT_SCRIPT, List.of(key), String.valueOf(amountCents));
        return Long.valueOf(1L).equals(result) ? Optional.of(campaignId) : Optional.empty();
    }

    @Override
    public List<CampaignBudgetView> getRemainingBudgets() {
        return KNOWN_CAMPAIGNS.stream()
                .map(this::toBudgetView)
                .toList();
    }

    @Override
    public Optional<Long> getRemainingBudgetCents(String campaignId) {
        String value = redisTemplate.opsForValue().get(budgetKey(campaignId));
        if (value == null) {
            return Optional.empty();
        }
        return Optional.of(Long.parseLong(value));
    }

    private CampaignBudgetView toBudgetView(String campaignId) {
        long cents = getRemainingBudgetCents(campaignId).orElse(0L);
        return CampaignBudgetView.builder()
                .campaignId(campaignId)
                .remainingBudgetCents(cents)
                .remainingBudgetUsd(cents / 100.0)
                .build();
    }

    private String budgetKey(String campaignId) {
        return budgetPrefix + campaignId;
    }

    private record CampaignSeed(String campaignId, long budgetCents) {}
}
