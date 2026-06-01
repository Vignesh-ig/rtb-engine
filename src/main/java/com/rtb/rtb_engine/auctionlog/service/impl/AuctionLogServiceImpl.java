package com.rtb.rtb_engine.auctionlog.service.impl;

import com.rtb.rtb_engine.auctionlog.entity.AuctionLog;
import com.rtb.rtb_engine.auctionlog.repository.AuctionLogRepository;
import com.rtb.rtb_engine.auctionlog.service.AuctionLogService;
import com.rtb.rtb_engine.event.model.AuctionEvent;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuctionLogServiceImpl implements AuctionLogService {

    private final AuctionLogRepository repository;

    @Override
    @Transactional
    public AuctionLog saveFromEvent(AuctionEvent event) {
        AuctionLog log = AuctionLog.builder()
                .auctionId(event.getAuctionId())
                .impressionId(event.getImpressionId())
                .bidPrice(event.getBidPrice())
                .domain(event.getDomain())
                .status(event.getStatus())
                .campaignId(event.getCampaignId())
                .processingTimeMs(event.getProcessingTimeMs())
                .createdAt(event.getTimestamp())
                .build();
        return repository.save(log);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AuctionLog> findLatestByAuctionId(String auctionId) {
        return repository.findTopByAuctionIdOrderByCreatedAtDesc(auctionId);
    }

    @Override
    @Transactional
    public AuctionLog updateWin(String auctionId, double clearingPrice) {
        AuctionLog log = repository.findTopByAuctionIdOrderByCreatedAtDesc(auctionId)
                .orElseThrow(() -> new IllegalArgumentException("Auction not found: " + auctionId));
        log.setStatus("WIN");
        log.setBidPrice(clearingPrice);
        return repository.save(log);
    }
}
