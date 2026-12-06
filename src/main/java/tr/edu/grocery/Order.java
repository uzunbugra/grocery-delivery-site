package tr.edu.grocery;

import java.time.Instant;
import java.util.List;

/** A committed order. Totals are computed from server prices in integer minor units (SR-08). */
public record Order(String reference, String ownerId, String slotId, Instant slotStart,
                    List<OrderLine> lines, long totalMinor, String currency, Status status) {
    public enum Status {
        PLACED, CANCELLED
    }

    public Order {
        lines = List.copyOf(lines);
    }
}
