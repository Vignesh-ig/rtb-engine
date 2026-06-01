package com.rtb.rtb_engine.auctionlog.repository;

import com.rtb.rtb_engine.auctionlog.entity.AuctionLog;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuctionLogRepository extends JpaRepository<AuctionLog, Long> {

    Optional<AuctionLog> findByAuctionId(String auctionId);

    boolean existsByAuctionId(String auctionId);
}
