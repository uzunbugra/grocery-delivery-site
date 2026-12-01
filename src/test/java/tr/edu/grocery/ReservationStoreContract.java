package tr.edu.grocery;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Transaction behaviour that every {@link ReservationStore} implementation must satisfy. */
abstract class ReservationStoreContract {
    static final DeliverySlot SLOT = new DeliverySlot("S1",
            Instant.parse("2026-12-10T10:00:00Z"), Instant.parse("2026-12-10T11:00:00Z"), 3);
    static final Catalogue CATALOGUE = new Catalogue("TRY", List.of(new Product("P1", "Milk", 250, 4)));

    ReservationStore store;

    abstract ReservationStore newStore(Catalogue catalogue, List<DeliverySlot> slots);

    @BeforeEach
    void createStore() {
        store = newStore(CATALOGUE, List.of(SLOT));
    }

    @Test
    void commitsChangesWhenTheTransactionCompletes() {
        store.inTransaction(tx -> {
            tx.reserveStock("P1", 3);
            tx.reserveSlot("S1");
            return null;
        });

        assertEquals(1, store.availableStock("P1"));
        assertEquals(1, store.slotUsage("S1"));
    }

    @Test
    void rollsBackEveryChangeWhenTheTransactionIsMarkedRollbackOnly() {
        ReservationStore.Snapshot before = store.snapshot();

        store.inTransaction(tx -> {
            tx.reserveStock("P1", 3);
            tx.reserveSlot("S1");
            tx.setRollbackOnly();
            return null;
        });

        assertEquals(before, store.snapshot());
    }

    @Test
    void rollsBackEveryChangeWhenTheTransactionFails() {
        ReservationStore.Snapshot before = store.snapshot();

        assertThrows(IllegalStateException.class, () -> store.inTransaction(tx -> {
            tx.reserveStock("P1", 3);
            tx.reserveSlot("S1");
            throw new IllegalStateException("simulated failure after reserving");
        }));

        assertEquals(before, store.snapshot());
    }

    @Test
    void refusesToReserveMoreThanAvailable() {
        assertThrows(IllegalStateException.class, () -> store.inTransaction(tx -> {
            tx.reserveStock("P1", 5);
            return null;
        }));
        assertEquals(4, store.availableStock("P1"));
    }

    @Test
    void reportsCommittedStockLevels() {
        store.inTransaction(tx -> {
            tx.reserveStock("P1", 1);
            return null;
        });

        assertEquals(java.util.Map.of("P1", 3), store.stockLevels());
    }

    @Test
    void refusesToReserveAPlaceInAFullSlot() {
        assertThrows(IllegalStateException.class, () -> store.inTransaction(tx -> {
            for (int i = 0; i <= SLOT.capacity(); i++) {
                tx.reserveSlot("S1");
            }
            return null;
        }));
        assertEquals(0, store.slotUsage("S1"));
    }
}
