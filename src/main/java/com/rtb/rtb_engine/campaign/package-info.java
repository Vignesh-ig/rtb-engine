/**
 * Campaign domain: targeting rules and Redis-backed budgets.
 * <p>
 * <b>HTTP:</b> {@link com.rtb.rtb_engine.campaign.controller.CampaignController} — ops / debug APIs.<br>
 * <b>Internal (no controller):</b> {@link com.rtb.rtb_engine.campaign.service.CampaignTargetingService}
 * and {@link com.rtb.rtb_engine.campaign.service.CampaignBudgetService} are invoked from
 * {@link com.rtb.rtb_engine.bid.service.impl.BiddingServiceImpl} on the bid hot path.<br>
 * <b>No JPA entity/repository:</b> campaign state lives in Redis, not PostgreSQL.
 */
package com.rtb.rtb_engine.campaign;
