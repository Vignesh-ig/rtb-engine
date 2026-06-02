package com.rtb.rtb_engine.netty;

import com.rtb.rtb_engine.netty.handler.BidHttpHandler;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Netty-based HTTP server dedicated to the bid hot path (port 8080).
 *
 * <p>Key tuning decisions:
 * <ul>
 *   <li>{@code TCP_NODELAY=true} — disables Nagle's algorithm. Without this, the OS
 *       may buffer small packets (typical for JSON bid responses) for up to 200ms,
 *       which would by itself blow the 100ms SLA.</li>
 *   <li>{@code SO_BACKLOG=1024} — allows the OS to queue up to 1024 TCP connections
 *       during bursts before the Netty accept loop picks them up.</li>
 *   <li>Worker threads default to {@code availableProcessors * 2} when the configured
 *       value is {@code 0}, following the standard Netty recommendation.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class NettyBidServer {

    private final BidHttpHandler bidHttpHandler;

    @Value("${rtb.netty.port}")
    private int port;

    @Value("${rtb.netty.boss-threads}")
    private int bossThreads;

    /**
     * Worker thread count from config. Use {@code 0} to let Netty default to
     * {@code availableProcessors * 2}, which is optimal for I/O-bound handlers.
     */
    @Value("${rtb.netty.worker-threads}")
    private int workerThreads;

    private EventLoopGroup bossGroup;
    private EventLoopGroup workerGroup;
    private Channel serverChannel;

    public void start() throws InterruptedException {
        // If workerThreads == 0, NioEventLoopGroup uses availableProcessors*2 internally.
        int effectiveWorkers = workerThreads > 0 ? workerThreads : 0;
        bossGroup = new NioEventLoopGroup(bossThreads);
        workerGroup = new NioEventLoopGroup(effectiveWorkers);

        ServerBootstrap bootstrap = new ServerBootstrap()
                .group(bossGroup, workerGroup)
                .channel(NioServerSocketChannel.class)
                // Server-side: connection accept queue size
                .option(ChannelOption.SO_BACKLOG, 1024)
                // Per-connection options
                .childOption(ChannelOption.SO_KEEPALIVE, true)
                // CRITICAL for low latency: disable Nagle's algorithm so small
                // bid-response packets are sent immediately, not batched.
                .childOption(ChannelOption.TCP_NODELAY, true)
                .childHandler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ch.pipeline()
                                .addLast(new HttpServerCodec())
                                .addLast(new HttpObjectAggregator(65_536))
                                .addLast(bidHttpHandler);
                    }
                });

        serverChannel = bootstrap.bind(port).sync().channel();
        log.info("Netty bid server listening on port {} (boss={}, workers={})",
                port, bossThreads, effectiveWorkers == 0
                        ? Runtime.getRuntime().availableProcessors() * 2
                        : effectiveWorkers);
    }

    @PreDestroy
    public void stop() {
        if (serverChannel != null) {
            serverChannel.close();
        }
        if (bossGroup != null) {
            bossGroup.shutdownGracefully();
        }
        if (workerGroup != null) {
            workerGroup.shutdownGracefully();
        }
        log.info("Netty bid server stopped");
    }
}
