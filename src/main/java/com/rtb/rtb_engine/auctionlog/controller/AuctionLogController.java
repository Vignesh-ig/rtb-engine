package com.rtb.rtb_engine.auctionlog.controller;

import com.rtb.rtb_engine.auctionlog.entity.AuctionLog;
import com.rtb.rtb_engine.auctionlog.service.AuctionLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auctions")
@RequiredArgsConstructor
public class AuctionLogController {

    private final AuctionLogService auctionLogService;

    @GetMapping("/{auctionId}")
    public ResponseEntity<AuctionLog> getLatest(@PathVariable String auctionId) {
        return auctionLogService.findLatestByAuctionId(auctionId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }
}
