/**
 * Bid feature: auction evaluation (hot path).
 * <p>
 * <b>HTTP:</b> {@link com.rtb.rtb_engine.bid.controller.BidController} (Spring) and Netty
 * {@link com.rtb.rtb_engine.netty.handler.BidHttpHandler} (port 8080).<br>
 * <b>Internal services</b> ({@link com.rtb.rtb_engine.bid.service.AuctionIdempotencyService},
 * {@link com.rtb.rtb_engine.bid.sla.BidDeadline}): no controller — not exposed over HTTP.
 */
package com.rtb.rtb_engine.bid;
