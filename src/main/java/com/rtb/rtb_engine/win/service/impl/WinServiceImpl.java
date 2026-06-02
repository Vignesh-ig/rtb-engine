package com.rtb.rtb_engine.win.service.impl;

import com.rtb.rtb_engine.bid.service.BidCacheService;
import com.rtb.rtb_engine.event.model.AuctionEvent;
import com.rtb.rtb_engine.event.producer.AuctionEventPublisher;
import com.rtb.rtb_engine.openrtb.model.BidResponse;
import com.rtb.rtb_engine.win.service.WinService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Records a win notification from the SSP/exchange.
 *
 * <p>The WIN event must carry the original {@code campaignId} so that
 * {@link com.rtb.rtb_engine.auctionlog.service.impl.AuctionLogServiceImpl#mergeEvent}
 * does not null-out previously persisted bid fields when it processes the WIN event.
 * We look up the bid cache (via {@link BidCacheService}) to retrieve those fields
 * without hitting PostgreSQL on the hot path.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class WinServiceImpl implements WinService {

    private final AuctionEventPublisher eventProducer;
    private final BidCacheService bidCacheService;

    @Override
    public void recordWin(String auctionId, double clearingPrice) {
        AuctionEvent.AuctionEventBuilder builder = AuctionEvent.builder()
                .eventType(AuctionEvent.EventType.WIN)
                .auctionId(auctionId)
                .bidPrice(clearingPrice)
                .status("WIN");

        // Enrich WIN event with bid-time fields from cache so mergeEvent() does not
        // overwrite them with nulls in the AuctionLog record.
        bidCacheService.get(auctionId).ifPresentOrElse(
                cached -> {
                    if (cached.getSeatbid() != null && !cached.getSeatbid().isEmpty()) {
                        BidResponse.SeatBid sb = cached.getSeatbid().get(0);
                        if (sb.getBid() != null && !sb.getBid().isEmpty()) {
                            BidResponse.Bid bid = sb.getBid().get(0);
                            builder.campaignId(bid.getAdid());
                            builder.impressionId(bid.getImpid());
                        }
                    }
                },
                () -> log.debug("No bid cache found for WIN auction {} — event published without campaignId",
                        auctionId));

        eventProducer.publish(builder.build());
    }
}
