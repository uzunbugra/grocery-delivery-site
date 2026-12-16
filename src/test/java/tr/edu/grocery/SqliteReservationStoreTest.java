package tr.edu.grocery;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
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
    class Cancellation extends OrderCancellationContract {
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
    void committedCancellationSurvivesRestartAndDoesNotReleaseAgain() {
        Path file = dir.resolve("cancellation-restart.db");
        Catalogue catalogue = OrderPlacementContract.CATALOGUE;
        var store = SqliteReservationStore.open(file, catalogue, SLOTS);
        Order order = placeOne(store, "P1", 2);
        Clock cutoff = Clock.fixed(OrderPlacementContract.NOW, ZoneOffset.UTC);
        var cancelled = new OrderCancellation.Cancelled(order.asCancelled());
        assertEquals(cancelled, new OrderCancellation(store, cutoff).cancel(order.ownerId(), order.reference()));

        var reopened = SqliteReservationStore.open(file, catalogue, SLOTS);
        var after = reopened.snapshot();

        assertEquals(cancelled.order(), reopened.findOrder(order.reference()).orElseThrow());
        assertEquals(2, reopened.availableStock("P1"));
        assertEquals(0, reopened.slotUsage(order.slotId()));
        assertEquals(cancelled, new OrderCancellation(reopened, cutoff).cancel(order.ownerId(), order.reference()));
        assertEquals(after, reopened.snapshot());
    }

    /** A file written by schema version 1, before orders stored creation time, slot end and contact. */
    private static final String[] VERSION_1_FILE = {
        "CREATE TABLE schema_version (version INTEGER PRIMARY KEY)",
        "CREATE TABLE product_stock (product_id TEXT PRIMARY KEY, available INTEGER NOT NULL CHECK (available >= 0))",
        "CREATE TABLE delivery_slot (slot_id TEXT PRIMARY KEY, starts_at TEXT NOT NULL, ends_at TEXT NOT NULL,"
                + " capacity INTEGER NOT NULL CHECK (capacity >= 0),"
                + " used INTEGER NOT NULL DEFAULT 0 CHECK (used >= 0 AND used <= capacity))",
        "CREATE TABLE counter (name TEXT PRIMARY KEY, value INTEGER NOT NULL)",
        "CREATE TABLE customer_order (reference TEXT PRIMARY KEY, owner_id TEXT NOT NULL,"
                + " slot_id TEXT NOT NULL REFERENCES delivery_slot (slot_id), slot_start TEXT NOT NULL,"
                + " total_minor INTEGER NOT NULL CHECK (total_minor >= 0), currency TEXT NOT NULL,"
                + " status TEXT NOT NULL CHECK (status IN ('PLACED', 'CANCELLED')))",
        "CREATE TABLE order_line (reference TEXT NOT NULL REFERENCES customer_order (reference),"
                + " line_no INTEGER NOT NULL, product_id TEXT NOT NULL, product_name TEXT NOT NULL,"
                + " quantity INTEGER NOT NULL CHECK (quantity > 0),"
                + " unit_price_minor INTEGER NOT NULL CHECK (unit_price_minor >= 0), PRIMARY KEY (reference, line_no))",
        "INSERT INTO schema_version (version) VALUES (1)",
        "INSERT INTO counter (name, value) VALUES ('order_reference', 1)",
        "INSERT INTO product_stock (product_id, available) VALUES ('P1', 2), ('P2', 0), ('P3', 19)",
        "INSERT INTO delivery_slot (slot_id, starts_at, ends_at, capacity, used)"
                + " VALUES ('S1', '2026-12-10T10:00:00Z', '2026-12-10T11:00:00Z', 2, 1)",
        "INSERT INTO customer_order (reference, owner_id, slot_id, slot_start, total_minor, currency, status)"
                + " VALUES ('ORD-000001', 'customer', 'S1', '2026-12-10T10:00:00Z', 1100, 'TRY', 'PLACED')",
        "INSERT INTO order_line (reference, line_no, product_id, product_name, quantity, unit_price_minor)"
                + " VALUES ('ORD-000001', 1, 'P3', 'Rice', 1, 1100)",
    };

    private static void writeVersion1File(Path file) throws Exception {
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
             Statement statement = connection.createStatement()) {
            for (String sql : VERSION_1_FILE) {
                statement.execute(sql);
            }
        }
    }

    @Test
    void upgradesAVersion1FileAndKeepsItsOrders() throws Exception {
        Path file = dir.resolve("v1.db");
        writeVersion1File(file);

        SqliteReservationStore store = SqliteReservationStore.open(file, OrderPlacementContract.CATALOGUE, SLOTS);

        assertEquals(2, store.schemaVersion());
        Order legacy = store.findOrder("ORD-000001").orElseThrow();
        assertEquals(List.of(new OrderLine("P3", "Rice", 1, 1100)), legacy.lines());
        assertEquals(null, legacy.createdAt(), "version 1 did not record it");
        assertEquals(null, legacy.contact());
        assertEquals(19, store.availableStock("P3"));
        assertEquals(1, store.slotUsage("S1"));

        Order placed = placeOne(store, "P3", 1);
        assertEquals("ORD-000002", placed.reference());
        assertEquals(OrderPlacementContract.CONTACT, store.findOrder("ORD-000002").orElseThrow().contact());
    }

    /** ADR-0001: only additive changes, so the previous release can still write to an upgraded file. */
    @Test
    void anUpgradedFileStillAcceptsAVersion1OrderInsert() throws Exception {
        Path file = dir.resolve("rollback-compatible.db");
        writeVersion1File(file);
        SqliteReservationStore.open(file, OrderPlacementContract.CATALOGUE, SLOTS);

        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
             Statement statement = connection.createStatement()) {
            statement.execute("INSERT INTO customer_order (reference, owner_id, slot_id, slot_start, total_minor,"
                    + " currency, status) VALUES ('ORD-000009', 'customer', 'S1', '2026-12-10T10:00:00Z', 0, 'TRY',"
                    + " 'PLACED')");
        }
    }

    @Test
    void reopeningAnUpgradedFileKeepsVersion2() throws Exception {
        Path file = dir.resolve("v2-reopen.db");
        writeVersion1File(file);
        SqliteReservationStore.open(file, OrderPlacementContract.CATALOGUE, SLOTS);

        assertEquals(2, SqliteReservationStore.open(file, OrderPlacementContract.CATALOGUE, SLOTS).schemaVersion());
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

    /**
     * RF-03 (#60): every connection the store opens, for writes and for reads, uses WAL with
     * synchronous=FULL, so a commit is synced to storage before it returns.
     */
    @Test
    void everyConnectionSyncsCommitsToStorage() {
        SqliteReservationStore store = SqliteReservationStore.open(dir.resolve("durability.db"),
                OrderPlacementContract.CATALOGUE, SLOTS);

        for (boolean write : new boolean[] {true, false}) {
            SqliteReservationStore.DurabilitySettings settings = store.durabilitySettings(write);
            assertEquals("wal", settings.journalMode(), "journal mode, write=" + write);
            assertEquals(2, settings.synchronous(), "PRAGMA synchronous (2 = FULL), write=" + write);
        }
    }

    /**
     * RF-03 (#60): placement returns only after its commit. Another connection that opens the file
     * straight afterwards, without the store, already sees the order, stock and slot usage.
     */
    @Test
    void aPlacedOrderIsCommittedBeforePlacementReturns() throws Exception {
        Path file = dir.resolve("committed.db");
        Order order = placeOne(SqliteReservationStore.open(file, OrderPlacementContract.CATALOGUE, SLOTS), "P1", 2);

        try (Connection other = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
             Statement statement = other.createStatement()) {
            var rows = statement.executeQuery("SELECT status FROM customer_order WHERE reference = '"
                    + order.reference() + "'");
            assertTrue(rows.next(), "order row visible to another connection");
            assertEquals("PLACED", rows.getString(1));
            rows.close();
            rows = statement.executeQuery("SELECT available FROM product_stock WHERE product_id = 'P1'");
            rows.next();
            assertEquals(0, rows.getInt(1));
            rows.close();
            rows = statement.executeQuery("SELECT used FROM delivery_slot WHERE slot_id = 'S1'");
            rows.next();
            assertEquals(1, rows.getInt(1));
        }
    }

    private static Order placeOne(ReservationStore store, String productId, int quantity) {
        OrderPlacement placement = new OrderPlacement(OrderPlacementContract.CATALOGUE, store,
                Clock.fixed(OrderPlacementContract.NOW, ZoneOffset.UTC));
        return OrderPlacementContract.placed(placement.place("customer", List.of(new CartLine(productId, quantity)), "S1", OrderPlacementContract.CONTACT));
    }
    @Test
    void expandingPackagedSeedAddsEightyProductsWithoutResettingExistingStock() {
        Catalogue expanded = Catalogue.seeded();
        Catalogue original = new Catalogue(expanded.currency(), expanded.products().subList(0, 20));
        Path file = dir.resolve("expanded-catalogue.db");
        var store = SqliteReservationStore.open(file, original, List.of());
        store.inTransaction(tx -> { tx.reserveStock("P01", 4); return null; });
        var before = store.snapshot();

        var reopened = SqliteReservationStore.open(file, expanded, List.of());
        assertEquals(100, reopened.stockLevels().size());
        before.stock().forEach((id, stock) -> assertEquals(stock.intValue(), reopened.availableStock(id)));
        assertEquals(before.orders(), reopened.snapshot().orders());
        assertEquals(before.slotUsage(), reopened.snapshot().slotUsage());
        for (Product product : expanded.products().subList(20, 100)) {
            assertEquals(product.availableStock(), reopened.availableStock(product.productId()));
        }
        assertEquals(reopened.snapshot(), SqliteReservationStore.open(file, expanded, List.of()).snapshot());
    }

}
