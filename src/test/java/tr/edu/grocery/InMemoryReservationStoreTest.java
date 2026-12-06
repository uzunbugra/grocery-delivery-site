package tr.edu.grocery;

import org.junit.jupiter.api.Nested;

import java.util.List;

/** Runs the store contracts against {@link InMemoryReservationStore}. */
class InMemoryReservationStoreTest {

    @Nested
    class Transactions extends ReservationStoreContract {
        @Override
        ReservationStore newStore(Catalogue catalogue, List<DeliverySlot> slots) {
            return InMemoryReservationStore.from(catalogue, slots);
        }
    }

    @Nested
    class Placement extends OrderPlacementContract {
        @Override
        ReservationStore newStore(Catalogue catalogue, List<DeliverySlot> slots) {
            return InMemoryReservationStore.from(catalogue, slots);
        }
    }

    @Nested
    class Cancellation extends OrderCancellationContract {
        @Override
        ReservationStore newStore(Catalogue catalogue, List<DeliverySlot> slots) {
            return InMemoryReservationStore.from(catalogue, slots);
        }
    }

    @Nested
    class Contention extends OrderPlacementConcurrencyContract {
        @Override
        ReservationStore newStore(Catalogue catalogue, List<DeliverySlot> slots) {
            return InMemoryReservationStore.from(catalogue, slots);
        }
    }
}
