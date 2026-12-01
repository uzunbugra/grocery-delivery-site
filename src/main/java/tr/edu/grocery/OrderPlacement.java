package tr.edu.grocery;

import java.time.Clock;
import java.util.List;

/** Red-phase stub for GDS-09. */
public final class OrderPlacement {
    public OrderPlacement(Catalogue catalogue, ReservationStore store, Clock clock) {
    }

    public PlacementResult place(String ownerId, List<CartLine> cart, String slotId) {
        return new PlacementResult.Rejected(ErrorCode.INVALID_CART, "not implemented", null);
    }
}
