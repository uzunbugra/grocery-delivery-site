package tr.edu.grocery;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

final class CancellationPolicy {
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

    static Decision evaluate(String requesterId, Optional<OrderSnapshot> existingOrder, Instant now) {
        return Decision.ORDER_NOT_FOUND;
    }
}
