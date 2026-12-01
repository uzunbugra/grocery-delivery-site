package tr.edu.grocery;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class InMemoryReservationStoreTest {
    private static final DeliverySlot SLOT = new DeliverySlot("S1",
            Instant.parse("2026-12-10T10:00:00Z"), Instant.parse("2026-12-10T11:00:00Z"), 3);

    private final InMemoryReservationStore store = InMemoryReservationStore.from(
            new Catalogue("TRY", List.of(new Product("P1", "Milk", 250, 4))), List.of(SLOT));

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
        InMemoryReservationStore.Snapshot before = store.snapshot();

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
        InMemoryReservationStore.Snapshot before = store.snapshot();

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
}
