package tr.edu.grocery;

import java.time.Clock;

final class OrderCancellation {
    sealed interface Result permits Cancelled, Rejected {}
    record Cancelled(Order order) implements Result {}
    record Rejected(ErrorCode code) implements Result {}

    OrderCancellation(ReservationStore store, Clock clock) {
    }

    Result cancel(String verifiedOwnerId, String reference) {
        throw new UnsupportedOperationException();
    }
}
