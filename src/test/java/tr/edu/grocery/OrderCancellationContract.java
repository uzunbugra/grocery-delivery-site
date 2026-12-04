package tr.edu.grocery;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static tr.edu.grocery.OrderPlacementContract.CATALOGUE;
import static tr.edu.grocery.OrderPlacementContract.FUTURE;
import static tr.edu.grocery.OrderPlacementContract.NOW;

abstract class OrderCancellationContract {
    private static final String OWNER = "customer-1";
    private static final DeliveryContact CONTACT = new DeliveryContact("Demo address", "0000000000");
    private static final List<CartLine> CART = List.of(new CartLine("P1", 2), new CartLine("P3", 3));

    private ReservationStore store;

    abstract ReservationStore newStore(Catalogue catalogue, List<DeliverySlot> slots);

    @BeforeEach
    void setUp() {
        store = newStore(CATALOGUE, List.of(FUTURE));
    }

    @Test
    void cancelsAtTheExactCutoffAndFreesOneSlotPlace() {
        Order placed = place();
        Order other = assertInstanceOf(PlacementResult.Placed.class,
                new OrderPlacement(CATALOGUE, store, clock(NOW))
                        .place("customer-2", List.of(new CartLine("P3", 1)), FUTURE.slotId(), CONTACT)).order();

        Order result = assertInstanceOf(OrderCancellation.Cancelled.class,
                cancelAt(NOW, OWNER, placed.reference())).order();

        assertEquals(Order.Status.CANCELLED, result.status());
        assertEquals(placed.lines(), result.lines());
        assertEquals(placed.contact(), result.contact());
        assertEquals(placed.createdAt(), result.createdAt());
        assertEquals(placed.slotEnd(), result.slotEnd());
        assertEquals(result, store.findOrder(placed.reference()).orElseThrow());
        assertEquals(other, store.findOrder(other.reference()).orElseThrow());
        assertEquals(2, store.availableStock("P1"));
        assertEquals(19, store.availableStock("P3"));
        assertEquals(1, store.slotUsage(FUTURE.slotId()));
    }

    @Test
    void rejectsLateMissingAndUnauthorizedRequestsWithoutMutation() {
        Order placed = place();
        ReservationStore.Snapshot before = store.snapshot();

        assertEquals(new OrderCancellation.Rejected(ErrorCode.CANCELLATION_NOT_ALLOWED),
                cancelAt(NOW.plusNanos(1), OWNER, placed.reference()));
        assertEquals(new OrderCancellation.Rejected(ErrorCode.ORDER_NOT_FOUND),
                cancelAt(NOW, "another-customer", placed.reference()));
        assertEquals(new OrderCancellation.Rejected(ErrorCode.ORDER_NOT_FOUND),
                cancelAt(NOW, null, placed.reference()));
        assertEquals(new OrderCancellation.Rejected(ErrorCode.ORDER_NOT_FOUND),
                cancelAt(NOW, OWNER, "missing-order"));
        assertEquals(before, store.snapshot());
    }

    @Test
    void checksOwnershipBeforeReturningTheRepeatOutcome() {
        Order placed = place();
        OrderCancellation.Result first = cancelAt(NOW, OWNER, placed.reference());
        assertInstanceOf(OrderCancellation.Cancelled.class, first);
        ReservationStore.Snapshot after = store.snapshot();

        assertEquals(first, cancelAt(NOW.plusSeconds(5), OWNER, placed.reference()));
        assertEquals(new OrderCancellation.Rejected(ErrorCode.ORDER_NOT_FOUND),
                cancelAt(NOW.plusSeconds(5), "another-customer", placed.reference()));
        assertEquals(after, store.snapshot());
    }

    @RepeatedTest(100)
    void simultaneousOwnerRequestsReleaseStockAndSlotOnce() throws Exception {
        Order placed = place();
        OrderCancellation cancellation = new OrderCancellation(store, clock(NOW));
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> {
                start.await();
                return cancellation.cancel(OWNER, placed.reference());
            });
            var second = executor.submit(() -> {
                start.await();
                return cancellation.cancel(OWNER, placed.reference());
            });
            start.countDown();

            var expected = assertInstanceOf(OrderCancellation.Cancelled.class, first.get(5, TimeUnit.SECONDS));
            assertEquals(expected, second.get(5, TimeUnit.SECONDS));
            assertEquals(expected.order(), store.findOrder(placed.reference()).orElseThrow());
        }
        assertEquals(2, store.availableStock("P1"));
        assertEquals(20, store.availableStock("P3"));
        assertEquals(0, store.slotUsage(FUTURE.slotId()));
    }

    @Test
    void rollsBackRestoredStockAndStatusWhenSlotReleaseFails() {
        // Simulate an inconsistent reservation: the order and stock are present, but no slot place was reserved.
        Order broken = store.inTransaction(tx -> {
            tx.reserveStock("P1", 2);
            Order order = new Order(tx.nextReference(), OWNER, FUTURE.slotId(), FUTURE.start(),
                    FUTURE.end(), NOW, CONTACT, List.of(new OrderLine("P1", "Milk", 2, 250)),
                    500, "TRY", Order.Status.PLACED);
            tx.saveOrder(order);
            return order;
        });
        ReservationStore.Snapshot before = store.snapshot();

        assertThrows(IllegalStateException.class, () -> cancelAt(NOW, OWNER, broken.reference()));
        assertEquals(before, store.snapshot());
    }

    private Order place() {
        return assertInstanceOf(PlacementResult.Placed.class,
                new OrderPlacement(CATALOGUE, store, clock(NOW))
                        .place(OWNER, CART, FUTURE.slotId(), CONTACT)).order();
    }

    private OrderCancellation.Result cancelAt(Instant now, String verifiedOwnerId, String reference) {
        return new OrderCancellation(store, clock(now)).cancel(verifiedOwnerId, reference);
    }

    private static Clock clock(Instant instant) {
        return Clock.fixed(instant, ZoneOffset.UTC);
    }
}
