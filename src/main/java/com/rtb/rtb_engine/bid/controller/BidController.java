package com.rtb.rtb_engine.bid.controller;

import com.rtb.rtb_engine.bid.service.BiddingService;
import com.rtb.rtb_engine.openrtb.model.BidRequest;
import com.rtb.rtb_engine.openrtb.model.BidResponse;
import jakarta.validation.Valid;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/bid")
@RequiredArgsConstructor
@Slf4j
public class BidController {

    private final BiddingService biddingService;

    @PostMapping(consumes = "application/json", produces = "application/json")
    public ResponseEntity<BidResponse> bid(@Valid @RequestBody BidRequest request) {
        long start = System.currentTimeMillis();
        Optional<BidResponse> response = biddingService.evaluate(request);
        long elapsed = System.currentTimeMillis() - start;
        log.info("REST auction {} processed in {}ms", request.getId(), elapsed);
        return response.map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }
}
