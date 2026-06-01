package com.rtb.rtb_engine.auctionlog.controller;

import com.rtb.rtb_engine.auctionlog.entity.AuctionLog;
import com.rtb.rtb_engine.auctionlog.service.AuctionLogService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auctions")
@RequiredArgsConstructor
@Validated
public class AuctionLogController {

    private final AuctionLogService auctionLogService;

    @GetMapping("/{auctionId}")
    public ResponseEntity<AuctionLog> getByAuctionId(
            @PathVariable @NotBlank @Size(max = 128) String auctionId) {
        return auctionLogService.findByAuctionId(auctionId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }
}
