package tr.edu.grocery;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

final class CancellationPolicy {
    private static final Duration CANCELLATION_LEAD_TIME = Duration.ofHours(1);

    private CancellationPolicy() {
    }

    enum OrderStatus {
        PLACED, CANCELLED
    }

    enum Decision {
        CANCEL, ALREADY_CANCELLED, ORDER_NOT_FOUND, CANCELLATION_NOT_ALLOWED
    }

    record OrderSnapshot(String ownerId, OrderStatus status, Instant slotStart) {
        OrderSnapshot {
            Objects.requireNonNull(ownerId);
            Objects.requireNonNull(status);
            Objects.requireNonNull(slotStart);
        }
    }

    static Instant cutoff(Instant slotStart) {
        return slotStart.minus(CANCELLATION_LEAD_TIME);
    }

    static Decision evaluate(String requesterId, Optional<OrderSnapshot> existingOrder, Instant now) {
        if (requesterId == null || requesterId.isBlank() || existingOrder.isEmpty()) {
            return Decision.ORDER_NOT_FOUND;
        }

        OrderSnapshot order = existingOrder.orElseThrow();
        if (!order.ownerId().equals(requesterId)) {
            return Decision.ORDER_NOT_FOUND;
        }
        if (order.status() == OrderStatus.CANCELLED) {
            return Decision.ALREADY_CANCELLED;
        }
        Instant cutoff = cutoff(order.slotStart());
        return now.isAfter(cutoff) ? Decision.CANCELLATION_NOT_ALLOWED : Decision.CANCEL;
    }
}
