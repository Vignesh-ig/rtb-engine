package com.rtb.rtb_engine.auctionlog.service.impl;

import com.rtb.rtb_engine.auctionlog.entity.AuctionLog;
import com.rtb.rtb_engine.auctionlog.repository.AuctionLogRepository;
import com.rtb.rtb_engine.auctionlog.service.AuctionLogService;
import com.rtb.rtb_engine.event.model.AuctionEvent;
import java.time.Instant;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuctionLogServiceImpl implements AuctionLogService {

    private final AuctionLogRepository repository;

    @Override
    @Transactional
    public AuctionLog saveFromEvent(AuctionEvent event) {
        validateEvent(event);
        return repository.findByAuctionId(event.getAuctionId())
                .map(existing -> mergeEvent(existing, event))
                .orElseGet(() -> insertNew(event));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AuctionLog> findByAuctionId(String auctionId) {
        return repository.findByAuctionId(auctionId);
    }

    @Override
    @Transactional
    public AuctionLog updateWin(String auctionId, double clearingPrice) {
        AuctionLog log = repository.findByAuctionId(auctionId)
                .orElseThrow(() -> new IllegalArgumentException("Auction not found: " + auctionId));
        if ("WIN".equals(log.getStatus())) {
            return log;
        }
        log.setStatus("WIN");
        log.setBidPrice(clearingPrice);
        log.setUpdatedAt(Instant.now());
        return repository.save(log);
    }

    private AuctionLog insertNew(AuctionEvent event) {
        AuctionLog row = buildFromEvent(event);
        try {
            return repository.save(row);
        } catch (DataIntegrityViolationException | OptimisticLockingFailureException ex) {
            // Two Kafka consumer threads raced to insert/update the same auction row.
            // Re-read the winner's record and apply our event as a merge.
            log.warn("Concurrent write for auction {} ({}), merging",
                    event.getAuctionId(), ex.getClass().getSimpleName());
            return repository.findByAuctionId(event.getAuctionId())
                    .map(existing -> mergeEvent(existing, event))
                    .orElseThrow(() -> new IllegalStateException(
                            "Auction " + event.getAuctionId() + " disappeared after concurrent write", ex));
        }
    }

    private AuctionLog mergeEvent(AuctionLog existing, AuctionEvent event) {
        if ("WIN".equals(existing.getStatus())) {
            return existing;
        }
        if ("WIN".equals(event.getStatus())) {
            existing.setStatus("WIN");
            existing.setBidPrice(event.getBidPrice());
        } else if (!"BID".equals(existing.getStatus())) {
            existing.setStatus(event.getStatus());
            existing.setBidPrice(event.getBidPrice());
            existing.setCampaignId(event.getCampaignId());
            existing.setImpressionId(event.getImpressionId());
            existing.setDomain(event.getDomain());
            existing.setProcessingTimeMs(event.getProcessingTimeMs());
        }
        existing.setUpdatedAt(Instant.now());
        return repository.save(existing);
    }

    private static AuctionLog buildFromEvent(AuctionEvent event) {
        return AuctionLog.builder()
                .auctionId(event.getAuctionId())
                .impressionId(event.getImpressionId())
                .bidPrice(event.getBidPrice())
                .domain(event.getDomain())
                .status(event.getStatus())
                .campaignId(event.getCampaignId())
                .processingTimeMs(event.getProcessingTimeMs())
                .createdAt(event.getTimestamp() != null ? event.getTimestamp() : Instant.now())
                .build();
    }

    private static void validateEvent(AuctionEvent event) {
        if (event.getAuctionId() == null || event.getAuctionId().isBlank()) {
            throw new IllegalArgumentException("auctionId is required on event");
        }
        if (event.getAuctionId().length() > 128) {
            throw new IllegalArgumentException("auctionId exceeds 128 characters");
        }
        if (event.getStatus() == null || event.getStatus().isBlank()) {
            throw new IllegalArgumentException("status is required on event");
        }
    }
}
