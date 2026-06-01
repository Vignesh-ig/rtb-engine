package com.rtb.rtb_engine.netty.handler;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rtb.rtb_engine.bid.service.BiddingService;
import com.rtb.rtb_engine.common.exception.DuplicateAuctionException;
import com.rtb.rtb_engine.common.exception.SlaExceededException;
import com.rtb.rtb_engine.openrtb.model.BidRequest;
import com.rtb.rtb_engine.openrtb.model.BidResponse;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.handler.codec.http.QueryStringDecoder;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@ChannelHandler.Sharable
@RequiredArgsConstructor
@Slf4j
public class BidHttpHandler extends SimpleChannelInboundHandler<FullHttpRequest> {

    private final BiddingService biddingService;
    private final ObjectMapper objectMapper;
    private final Validator validator;

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, FullHttpRequest request) {
        String path = new QueryStringDecoder(request.uri()).path();
        if (!"/bid".equals(path) || !request.method().name().equals("POST")) {
            writeResponse(ctx, HttpResponseStatus.NOT_FOUND, "Not Found");
            return;
        }

        long start = System.currentTimeMillis();
        try {
            String body = request.content().toString(StandardCharsets.UTF_8);
            BidRequest bidRequest = objectMapper.readValue(body, BidRequest.class);

            var violations = validator.validate(bidRequest);
            if (!violations.isEmpty()) {
                String msg = violations.stream()
                        .map(ConstraintViolation::getMessage)
                        .collect(Collectors.joining("; "));
                writeJson(ctx, HttpResponseStatus.BAD_REQUEST,
                        "{\"error\":\"validation_failed\",\"message\":\"" + escapeJson(msg) + "\"}");
                return;
            }

            Optional<BidResponse> response = biddingService.evaluate(bidRequest);
            long elapsed = System.currentTimeMillis() - start;
            log.info("Netty auction {} processed in {}ms", bidRequest.getId(), elapsed);

            if (response.isPresent()) {
                String json = objectMapper.writeValueAsString(response.get());
                writeJson(ctx, HttpResponseStatus.OK, json);
            } else {
                writeJson(ctx, HttpResponseStatus.NO_CONTENT, "");
            }
        } catch (DuplicateAuctionException ex) {
            writeJson(ctx, HttpResponseStatus.CONFLICT,
                    "{\"error\":\"duplicate_auction\",\"message\":\"" + escapeJson(ex.getMessage()) + "\"}");
        } catch (SlaExceededException ex) {
            writeJson(ctx, HttpResponseStatus.NO_CONTENT, "");
        } catch (Exception e) {
            log.error("Netty bid handler error", e);
            writeJson(ctx, HttpResponseStatus.BAD_REQUEST, "{\"error\":\"invalid_request\"}");
        }
    }

    private static String escapeJson(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private void writeJson(ChannelHandlerContext ctx, HttpResponseStatus status, String body) {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        FullHttpResponse response = new DefaultFullHttpResponse(
                HttpVersion.HTTP_1_1, status, Unpooled.wrappedBuffer(bytes));
        response.headers().set(HttpHeaderNames.CONTENT_TYPE, "application/json; charset=UTF-8");
        response.headers().set(HttpHeaderNames.CONTENT_LENGTH, bytes.length);
        response.headers().set(HttpHeaderNames.CONNECTION, "close");
        ctx.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE);
    }

    private void writeResponse(ChannelHandlerContext ctx, HttpResponseStatus status, String body) {
        writeJson(ctx, status, body);
    }
}
