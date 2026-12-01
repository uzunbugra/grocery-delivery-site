package tr.edu.grocery;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static tr.edu.grocery.CancellationPolicy.Decision.ALREADY_CANCELLED;
import static tr.edu.grocery.CancellationPolicy.Decision.CANCEL;
import static tr.edu.grocery.CancellationPolicy.Decision.CANCELLATION_NOT_ALLOWED;
import static tr.edu.grocery.CancellationPolicy.Decision.ORDER_NOT_FOUND;
import static tr.edu.grocery.CancellationPolicy.OrderStatus.CANCELLED;
import static tr.edu.grocery.CancellationPolicy.OrderStatus.PLACED;

class CancellationPolicyTest {
    private static final String OWNER = "customer-1";
    private static final Instant SLOT_START = Instant.parse("2026-12-14T12:00:00Z");

    @Test
    void allowsOwnerToCancelJustBeforeSlotStart() {
        assertEquals(CANCEL, CancellationPolicy.evaluate(OWNER, order(PLACED), SLOT_START.minusNanos(1)));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, 1})
    void rejectsPlacedOrderAtOrAfterSlotStart(long secondsAfterStart) {
        assertEquals(CANCELLATION_NOT_ALLOWED,
                CancellationPolicy.evaluate(OWNER, order(PLACED), SLOT_START.plusSeconds(secondsAfterStart)));
    }

    @Test
    void returnsExistingCancellationEvenAfterSlotStart() {
        assertEquals(ALREADY_CANCELLED,
                CancellationPolicy.evaluate(OWNER, order(CANCELLED), SLOT_START.plusSeconds(1)));
    }

    @Test
    void returnsNotFoundForAnUnknownOrder() {
        assertEquals(ORDER_NOT_FOUND,
                CancellationPolicy.evaluate(OWNER, Optional.empty(), SLOT_START.minusSeconds(1)));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "customer-2"})
    void hidesOrdersFromUnverifiedCallersAndOtherCustomers(String requesterId) {
        Instant beforeStart = SLOT_START.minusSeconds(1);
        assertEquals(ORDER_NOT_FOUND, CancellationPolicy.evaluate(requesterId, order(PLACED), beforeStart));
        assertEquals(ORDER_NOT_FOUND, CancellationPolicy.evaluate(requesterId, order(CANCELLED), beforeStart));
    }

    private Optional<CancellationPolicy.OrderSnapshot> order(CancellationPolicy.OrderStatus status) {
        return Optional.of(new CancellationPolicy.OrderSnapshot(OWNER, status, SLOT_START));
    }
}
