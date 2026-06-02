package com.rtb.rtb_engine.event.consumer;

import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.rtb.rtb_engine.auctionlog.service.AuctionLogService;
import com.rtb.rtb_engine.event.model.AuctionEvent;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Unit tests for {@link AuctionEventConsumer}.
 *
 * <p>Verifies the error-handling contract — specifically that business-logic errors
 * ({@link IllegalArgumentException}) are swallowed (not re-thrown), while unexpected
 * infrastructure errors ARE re-thrown so Kafka can retry/DLT.
 */
@ExtendWith(MockitoExtension.class)
class AuctionEventConsumerTest {

    @Mock private AuctionLogService auctionLogService;
    @InjectMocks private AuctionEventConsumer consumer;

    private AuctionEvent event(AuctionEvent.EventType type, String auctionId) {
        return AuctionEvent.builder()
                .eventType(type)
                .auctionId(auctionId)
                .bidPrice(1.5)
                .status(type.name())
                .build();
    }

    @Test
    void onAuctionEvent_BID_delegatesToSaveFromEvent() {
        AuctionEvent event = event(AuctionEvent.EventType.BID, "a-001");
        consumer.onAuctionEvent(event);
        verify(auctionLogService).saveFromEvent(event);
    }

    @Test
    void onAuctionEvent_NO_BID_delegatesToSaveFromEvent() {
        AuctionEvent event = event(AuctionEvent.EventType.NO_BID, "a-002");
        consumer.onAuctionEvent(event);
        verify(auctionLogService).saveFromEvent(event);
    }

    @Test
    void onAuctionEvent_WIN_existingRecord_callsUpdateWin() {
        AuctionEvent event = event(AuctionEvent.EventType.WIN, "a-003");
        given(auctionLogService.findByAuctionId("a-003"))
                .willReturn(Optional.of(new com.rtb.rtb_engine.auctionlog.entity.AuctionLog()));

        consumer.onAuctionEvent(event);

        verify(auctionLogService).updateWin("a-003", 1.5);
        verify(auctionLogService, never()).saveFromEvent(event);
    }

    @Test
    void onAuctionEvent_WIN_noExistingRecord_callsSaveFromEvent() {
        AuctionEvent event = event(AuctionEvent.EventType.WIN, "a-004");
        given(auctionLogService.findByAuctionId("a-004")).willReturn(Optional.empty());

        consumer.onAuctionEvent(event);

        verify(auctionLogService).saveFromEvent(event);
        verify(auctionLogService, never()).updateWin(anyString(), anyDouble());
    }

    @Test
    void onAuctionEvent_WIN_updateWinThrowsIllegalArgument_doesNotRethrow() {
        // Previously this would propagate out and cause infinite Kafka retry.
        AuctionEvent event = event(AuctionEvent.EventType.WIN, "a-005");
        given(auctionLogService.findByAuctionId("a-005"))
                .willReturn(Optional.of(new com.rtb.rtb_engine.auctionlog.entity.AuctionLog()));
        willThrow(new IllegalArgumentException("Auction not found: a-005"))
                .given(auctionLogService).updateWin(anyString(), anyDouble());

        // Should NOT throw — the consumer swallows business-logic errors.
        consumer.onAuctionEvent(event);
    }

    @Test
    void onAuctionEvent_unexpectedRuntimeException_isRethrown() {
        // Infrastructure errors (e.g. DB down) should propagate so Kafka can retry.
        AuctionEvent event = event(AuctionEvent.EventType.BID, "a-006");
        willThrow(new RuntimeException("DB connection lost"))
                .given(auctionLogService).saveFromEvent(event);

        org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class,
                () -> consumer.onAuctionEvent(event));
    }
}
