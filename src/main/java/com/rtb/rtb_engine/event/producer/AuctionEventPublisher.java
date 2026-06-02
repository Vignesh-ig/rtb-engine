package com.rtb.rtb_engine.event.producer;

import com.rtb.rtb_engine.event.model.AuctionEvent;

/**
 * Port for publishing auction events to the message bus.
 *
 * <p>Abstracting over the concrete Kafka producer allows:
 * <ul>
 *   <li>Unit tests to mock this interface without bytecode manipulation.</li>
 *   <li>Alternative implementations (e.g. in-memory stub, metrics-wrapped) to be
 *       swapped in without changing call sites.</li>
 * </ul>
 */
public interface AuctionEventPublisher {

    /**
     * Publishes an auction event asynchronously (fire-and-forget).
     * Implementations must not block the calling thread.
     *
     * @param event the event to publish; must have a non-null {@code auctionId}
     */
    void publish(AuctionEvent event);
}
