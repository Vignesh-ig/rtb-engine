package com.rtb.rtb_engine.bid.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.rtb.rtb_engine.bid.service.AuctionIdempotencyService;
import com.rtb.rtb_engine.bid.service.BidCacheService;
import com.rtb.rtb_engine.campaign.service.CampaignBudgetService;
import com.rtb.rtb_engine.campaign.service.CampaignTargetingService;
import com.rtb.rtb_engine.common.exception.DuplicateAuctionException;
import com.rtb.rtb_engine.event.producer.AuctionEventPublisher;
import com.rtb.rtb_engine.openrtb.model.BidRequest;
import com.rtb.rtb_engine.openrtb.model.BidResponse;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Unit tests for {@link BiddingServiceImpl}.
 *
 * <p>All external dependencies are mocked via interfaces — no Spring context, no bytecode
 * manipulation. Tests run in milliseconds.
 */
@ExtendWith(MockitoExtension.class)
class BiddingServiceImplTest {

    @Mock private CampaignBudgetService campaignBudgetService;
    @Mock private CampaignTargetingService campaignTargetingService;
    @Mock private AuctionIdempotencyService idempotencyService;
    @Mock private BidCacheService bidCacheService;
    @Mock private AuctionEventPublisher eventProducer;

    private BiddingServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new BiddingServiceImpl(
                campaignBudgetService, campaignTargetingService,
                idempotencyService, bidCacheService, eventProducer);
        ReflectionTestUtils.setField(service, "slaMs", 100);
    }

    // ─── Helpers ──────────────────────────────────────────────────────────────

    private BidRequest bidRequest(String id) {
        BidRequest req = new BidRequest();
        req.setId(id);
        BidRequest.Impression imp = new BidRequest.Impression();
        imp.setId("imp-1");
        BidRequest.Banner banner = new BidRequest.Banner();
        banner.setW(300);
        banner.setH(250);
        imp.setBanner(banner);
        imp.setBidfloor(0.5);
        req.setImp(List.of(imp));
        BidRequest.Site site = new BidRequest.Site();
        site.setDomain("news.example.com");
        req.setSite(site);
        req.setTmax(100);
        return req;
    }

    // ─── Tests ────────────────────────────────────────────────────────────────

    @Test
    void evaluate_successfulBid_returnsBidResponse() {
        BidRequest req = bidRequest("auction-001");
        given(idempotencyService.tryRegister("auction-001")).willReturn(true);
        given(bidCacheService.get("auction-001")).willReturn(Optional.empty());
        given(campaignTargetingService.resolveEligibleCampaigns(any(), any()))
                .willReturn(List.of("camp-001"));
        given(campaignBudgetService.tryDeductBudget(eq("camp-001"), anyLong()))
                .willReturn(Optional.of("camp-001"));

        Optional<BidResponse> result = service.evaluate(req);

        assertThat(result).isPresent();
        assertThat(result.get().getSeatbid()).hasSize(1);
        assertThat(result.get().getSeatbid().get(0).getBid().get(0).getAdid()).isEqualTo("camp-001");
        verify(idempotencyService).markCompleted("auction-001");
        verify(bidCacheService).put(eq("auction-001"), any());
        verify(eventProducer).publish(any());
    }

    @Test
    void evaluate_missingImp_returnsEmpty() {
        BidRequest req = new BidRequest();
        req.setId("auction-002");
        req.setImp(List.of());

        Optional<BidResponse> result = service.evaluate(req);

        assertThat(result).isEmpty();
        verify(idempotencyService, never()).tryRegister(anyString());
        verify(bidCacheService, never()).get(anyString());
    }

    @Test
    void evaluate_allCampaignsBudgetExhausted_returnsEmpty() {
        BidRequest req = bidRequest("auction-003");
        given(idempotencyService.tryRegister("auction-003")).willReturn(true);
        given(bidCacheService.get("auction-003")).willReturn(Optional.empty());
        given(campaignTargetingService.resolveEligibleCampaigns(any(), any()))
                .willReturn(List.of("camp-001", "camp-002"));
        given(campaignBudgetService.tryDeductBudget(anyString(), anyLong()))
                .willReturn(Optional.empty());

        Optional<BidResponse> result = service.evaluate(req);

        assertThat(result).isEmpty();
        verify(idempotencyService).markCompleted("auction-003");
        verify(bidCacheService, never()).put(anyString(), any());
    }

    @Test
    void evaluate_noCampaignsEligible_returnsEmpty() {
        BidRequest req = bidRequest("auction-004");
        given(idempotencyService.tryRegister("auction-004")).willReturn(true);
        given(bidCacheService.get("auction-004")).willReturn(Optional.empty());
        given(campaignTargetingService.resolveEligibleCampaigns(any(), any()))
                .willReturn(List.of());

        Optional<BidResponse> result = service.evaluate(req);

        assertThat(result).isEmpty();
        verify(campaignBudgetService, never()).tryDeductBudget(anyString(), anyLong());
    }

    @Test
    void evaluate_duplicateAuction_withNoCache_throwsDuplicateAuctionException() {
        BidRequest req = bidRequest("auction-005");
        given(idempotencyService.tryRegister("auction-005")).willReturn(false);
        given(bidCacheService.get("auction-005")).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.evaluate(req))
                .isInstanceOf(DuplicateAuctionException.class)
                .hasMessageContaining("auction-005");
    }

    @Test
    void evaluate_duplicateAuction_withCacheHit_returnsCachedResponse() {
        BidRequest req = bidRequest("auction-006");
        BidResponse cached = BidResponse.builder().id("auction-006").cur("USD").build();

        given(idempotencyService.tryRegister("auction-006")).willReturn(false);
        given(bidCacheService.get("auction-006")).willReturn(Optional.of(cached));

        Optional<BidResponse> result = service.evaluate(req);

        assertThat(result).isPresent();
        assertThat(result.get().getId()).isEqualTo("auction-006");
        verify(campaignTargetingService, never()).resolveEligibleCampaigns(any(), any());
    }
}
