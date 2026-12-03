package tr.edu.grocery;

import java.time.Clock;
import java.util.List;
import java.util.function.ToIntFunction;

/** Bookable delivery windows (SRS A3, SR-06). Red stub: not implemented yet. */
final class SlotSchedule {
    static final int CAPACITY = 4;

    /** A bookable window and whether it still has a free place. */
    record Offer(DeliverySlot slot, boolean available) {
    }

    SlotSchedule(Clock clock, ToIntFunction<String> usage) {
    }

    List<DeliverySlot> bookableWindows() {
        return List.of();
    }

    List<Offer> offers() {
        return List.of();
    }

    String toJson() {
        return "{}";
    }
}
