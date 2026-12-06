package tr.edu.grocery;

import java.time.Instant;
import java.util.List;

/**
 * A committed order. Totals are computed from server prices in integer minor units (SR-08).
 * {@code createdAt}, {@code slotEnd} and {@code contact} are null only for orders saved by schema
 * version 1, before they were stored (docs/ORDERS.md).
 */
public record Order(String reference, String ownerId, String slotId, Instant slotStart, Instant slotEnd,
                    Instant createdAt, DeliveryContact contact,
                    List<OrderLine> lines, long totalMinor, String currency, Status status) {
    public enum Status {
        PLACED, CANCELLED
    }

    public Order {
        lines = List.copyOf(lines);
    }

    Order asCancelled() {
        return new Order(reference, ownerId, slotId, slotStart, slotEnd, createdAt, contact,
                lines, totalMinor, currency, Status.CANCELLED);
    }
}
