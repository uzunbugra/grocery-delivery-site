package tr.edu.grocery;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Runs the store contracts against SQLite and checks SR-12 restart behaviour (ADR-0001). */
class SqliteReservationStoreTest {
    private static final List<DeliverySlot> SLOTS = List.of(OrderPlacementContract.FUTURE);

    @TempDir
    Path dir;
    private final AtomicInteger files = new AtomicInteger();

    ReservationStore openFresh(Catalogue catalogue, List<DeliverySlot> slots) {
        return SqliteReservationStore.open(dir.resolve("store-" + files.incrementAndGet() + ".db"), catalogue, slots);
    }

    @Nested
    class Transactions extends ReservationStoreContract {
        @Override
        ReservationStore newStore(Catalogue catalogue, List<DeliverySlot> slots) {
            return openFresh(catalogue, slots);
        }
    }

    @Nested
    class Placement extends OrderPlacementContract {
        @Override
        ReservationStore newStore(Catalogue catalogue, List<DeliverySlot> slots) {
            return openFresh(catalogue, slots);
        }
    }

    @Nested
    class Contention extends OrderPlacementConcurrencyContract {
        @Override
        ReservationStore newStore(Catalogue catalogue, List<DeliverySlot> slots) {
            return openFresh(catalogue, slots);
        }
    }

    @Test
    void committedOrdersStockAndSlotUsageSurviveARestart() {
        Path file = dir.resolve("restart.db");
        Order order = placeOne(SqliteReservationStore.open(file, OrderPlacementContract.CATALOGUE, SLOTS), "P1", 2);

        ReservationStore reopened = SqliteReservationStore.open(file, OrderPlacementContract.CATALOGUE, SLOTS);

        assertEquals(order, reopened.findOrder(order.reference()).orElseThrow());
        assertEquals(0, reopened.availableStock("P1"));
        assertEquals(1, reopened.slotUsage("S1"));
    }

    @Test
    void referencesStayUniqueAcrossARestart() {
        Path file = dir.resolve("refs.db");
        Order first = placeOne(SqliteReservationStore.open(file, OrderPlacementContract.CATALOGUE, SLOTS), "P3", 1);

        Order second = placeOne(SqliteReservationStore.open(file, OrderPlacementContract.CATALOGUE, SLOTS), "P3", 1);

        assertNotEquals(first.reference(), second.reference());
    }

    @Test
    void rolledBackChangesAreAbsentAfterARestart() {
        Path file = dir.resolve("rollback.db");
        ReservationStore store = SqliteReservationStore.open(file, OrderPlacementContract.CATALOGUE, SLOTS);
        assertThrows(IllegalStateException.class, () -> store.inTransaction(tx -> {
            tx.reserveStock("P3", 5);
            tx.reserveSlot("S1");
            throw new IllegalStateException("simulated crash before commit");
        }));

        ReservationStore reopened = SqliteReservationStore.open(file, OrderPlacementContract.CATALOGUE, SLOTS);

        assertEquals(20, reopened.availableStock("P3"));
        assertEquals(0, reopened.slotUsage("S1"));
        assertTrue(reopened.snapshot().orders().isEmpty());
    }

    @Test
    void reopeningKeepsExistingStockAndAddsNewSeedProducts() {
        Path file = dir.resolve("seed.db");
        placeOne(SqliteReservationStore.open(file, OrderPlacementContract.CATALOGUE, SLOTS), "P3", 4);
        Catalogue extended = new Catalogue("TRY", List.of(
                new Product("P1", "Milk", 250, 2),
                new Product("P2", "Olives", 900, 0),
                new Product("P3", "Rice", 1100, 20),
                new Product("P4", "Tea", 2100, 7)));

        ReservationStore reopened = SqliteReservationStore.open(file, extended, SLOTS);

        assertEquals(16, reopened.availableStock("P3"));
        assertEquals(7, reopened.availableStock("P4"));
    }

    @Test
    void createsMissingDirectoriesAndRecordsTheSchemaVersion() {
        Path file = dir.resolve("nested/data/grocery.db");

        SqliteReservationStore store = SqliteReservationStore.open(file, OrderPlacementContract.CATALOGUE, SLOTS);

        assertTrue(Files.exists(file));
        assertEquals(SqliteReservationStore.SCHEMA_VERSION, store.schemaVersion());
    }

    private static Order placeOne(ReservationStore store, String productId, int quantity) {
        OrderPlacement placement = new OrderPlacement(OrderPlacementContract.CATALOGUE, store,
                Clock.fixed(OrderPlacementContract.NOW, ZoneOffset.UTC));
        return OrderPlacementContract.placed(placement.place("customer", List.of(new CartLine(productId, quantity)), "S1", OrderPlacementContract.CONTACT));
    }
}
