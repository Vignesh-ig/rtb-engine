package com.rtb.rtb_engine.win.controller;

import com.rtb.rtb_engine.win.service.WinService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/win")
@RequiredArgsConstructor
public class WinController {

    private final WinService winService;

    @PostMapping("/{auctionId}")
    public ResponseEntity<Void> winNotice(
            @PathVariable String auctionId, @RequestParam double price) {
        winService.recordWin(auctionId, price);
        return ResponseEntity.accepted().build();
    }
}
