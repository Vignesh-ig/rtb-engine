package com.rtb.rtb_engine.config;

import com.rtb.rtb_engine.netty.NettyBidServer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "rtb.netty.enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
public class NettyServerConfig {

    private final NettyBidServer nettyBidServer;

    @EventListener(ApplicationReadyEvent.class)
    public void startNetty() throws InterruptedException {
        nettyBidServer.start();
    }
}
