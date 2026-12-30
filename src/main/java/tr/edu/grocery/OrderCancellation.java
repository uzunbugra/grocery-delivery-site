package tr.edu.grocery;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

/** Checks ownership and eligibility and releases an order's reservations in one transaction. */
final class OrderCancellation {
    sealed interface Result permits Cancelled, Rejected {
    }

    record Cancelled(Order order) implements Result {
    }

    record Rejected(ErrorCode code) implements Result {
    }

    private final ReservationStore store;
    private final Clock clock;

    OrderCancellation(ReservationStore store, Clock clock) {
        this.store = Objects.requireNonNull(store);
        this.clock = Objects.requireNonNull(clock);
    }

    /** The caller ID must come from the server's verified session context. */
    Result cancel(String verifiedOwnerId, String reference) {
        if (verifiedOwnerId == null || verifiedOwnerId.isBlank() || reference == null || reference.isBlank()) {
            return new Rejected(ErrorCode.ORDER_NOT_FOUND);
        }

        return store.inTransaction(tx -> {
            Optional<Order> order = tx.findOrder(reference);
            var decision = CancellationPolicy.evaluate(
                    verifiedOwnerId, order.map(OrderCancellation::toPolicySnapshot), clock.instant());

            return switch (decision) {
                case ORDER_NOT_FOUND -> new Rejected(ErrorCode.ORDER_NOT_FOUND);
                case CANCELLATION_NOT_ALLOWED -> new Rejected(ErrorCode.CANCELLATION_NOT_ALLOWED);
                case ALREADY_CANCELLED -> new Cancelled(order.orElseThrow());
                case CANCEL -> new Cancelled(releaseOrder(tx, order.orElseThrow()));
            };
        });
    }

    private static CancellationPolicy.OrderSnapshot toPolicySnapshot(Order order) {
        var status = CancellationPolicy.OrderStatus.valueOf(order.status().name());
        return new CancellationPolicy.OrderSnapshot(order.ownerId(), status, order.slotStart());
    }

    private static Order releaseOrder(ReservationStore.StoreTransaction tx, Order order) {
        tx.markCancelled(order.reference());
        for (OrderLine line : order.lines()) {
            tx.restoreStock(line.productId(), line.quantity());
        }
        tx.releaseSlot(order.slotId());
        return order.asCancelled();
    }
}
