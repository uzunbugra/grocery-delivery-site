package tr.edu.grocery;

import java.time.Instant;
import java.util.Objects;

/** A delivery window; {@code capacity} is the maximum number of active orders (SRS A3). */
public record DeliverySlot(String slotId, Instant start, Instant end, int capacity) {
    public DeliverySlot {
        if (slotId == null || slotId.isBlank()) {
            throw new IllegalArgumentException("Slot ID is required");
        }
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(end, "end");
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("Slot " + slotId + " must end after it starts");
        }
        if (capacity < 0) {
            throw new IllegalArgumentException("Slot capacity must not be negative for " + slotId);
        }
    }
}
