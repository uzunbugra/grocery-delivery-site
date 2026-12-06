package tr.edu.grocery;

import org.sqlite.SQLiteConfig;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.function.Function;

/**
 * SQLite-backed store (ADR-0001). Each transaction runs on its own connection as
 * {@code BEGIN IMMEDIATE}, so writers are serialized by the database and a waiting writer sees the
 * committed state of the previous one. Committed data survives a restart (SR-12).
 */
public final class SqliteReservationStore implements ReservationStore {
    public static final int SCHEMA_VERSION = 2;
    private static final int BUSY_TIMEOUT_MS = 10_000;

    private static final String[] SCHEMA_V1 = {
        "CREATE TABLE IF NOT EXISTS schema_version (version INTEGER PRIMARY KEY)",
        "CREATE TABLE IF NOT EXISTS product_stock ("
                + " product_id TEXT PRIMARY KEY,"
                + " available INTEGER NOT NULL CHECK (available >= 0))",
        "CREATE TABLE IF NOT EXISTS delivery_slot ("
                + " slot_id TEXT PRIMARY KEY,"
                + " starts_at TEXT NOT NULL,"
                + " ends_at TEXT NOT NULL,"
                + " capacity INTEGER NOT NULL CHECK (capacity >= 0),"
                + " used INTEGER NOT NULL DEFAULT 0 CHECK (used >= 0 AND used <= capacity))",
        "CREATE TABLE IF NOT EXISTS counter (name TEXT PRIMARY KEY, value INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS customer_order ("
                + " reference TEXT PRIMARY KEY,"
                + " owner_id TEXT NOT NULL,"
                + " slot_id TEXT NOT NULL REFERENCES delivery_slot (slot_id),"
                + " slot_start TEXT NOT NULL,"
                + " total_minor INTEGER NOT NULL CHECK (total_minor >= 0),"
                + " currency TEXT NOT NULL,"
                + " status TEXT NOT NULL CHECK (status IN ('PLACED', 'CANCELLED')))",
        "CREATE TABLE IF NOT EXISTS order_line ("
                + " reference TEXT NOT NULL REFERENCES customer_order (reference),"
                + " line_no INTEGER NOT NULL,"
                + " product_id TEXT NOT NULL,"
                + " product_name TEXT NOT NULL,"
                + " quantity INTEGER NOT NULL CHECK (quantity > 0),"
                + " unit_price_minor INTEGER NOT NULL CHECK (unit_price_minor >= 0),"
                + " PRIMARY KEY (reference, line_no))",
        "INSERT OR IGNORE INTO schema_version (version) VALUES (1)",
        "INSERT OR IGNORE INTO counter (name, value) VALUES ('order_reference', 0)",
    };

    /**
     * Version 2 adds what the order API needs (#46). The columns are nullable so the change is
     * additive: orders from version 1 keep null values, and the previous release can still insert
     * into an upgraded file (ADR-0001, GDS-16 rollback).
     */
    private static final String[][] VERSION_2_ORDER_COLUMNS = {
        {"slot_end", "TEXT"},
        {"created_at", "TEXT"},
        {"delivery_address", "TEXT"},
        {"delivery_phone", "TEXT"},
    };

    private final String url;
    private final Properties writeProperties = connectionProperties(SQLiteConfig.TransactionMode.IMMEDIATE);
    private final Properties readProperties = connectionProperties(SQLiteConfig.TransactionMode.DEFERRED);

    private SqliteReservationStore(Path databaseFile) {
        this.url = "jdbc:sqlite:" + databaseFile.toAbsolutePath();
    }

    /** IMMEDIATE takes the write lock at BEGIN; DEFERRED reads a consistent WAL snapshot without it. */
    private static Properties connectionProperties(SQLiteConfig.TransactionMode mode) {
        SQLiteConfig config = new SQLiteConfig();
        config.setJournalMode(SQLiteConfig.JournalMode.WAL);
        config.setSynchronous(SQLiteConfig.SynchronousMode.FULL);
        config.setBusyTimeout(BUSY_TIMEOUT_MS);
        config.enforceForeignKeys(true);
        config.setTransactionMode(mode);
        return config.toProperties();
    }

    /**
     * Opens or creates the database file. Existing stock, slot usage and orders are kept; products
     * and slots that are new in the seed are added with their seeded values.
     */
    public static SqliteReservationStore open(Path databaseFile, Catalogue catalogue, List<DeliverySlot> slots) {
        try {
            Path parent = databaseFile.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot create database directory for " + databaseFile, e);
        }
        SqliteReservationStore store = new SqliteReservationStore(databaseFile);
        store.run(store.writeProperties, sql -> {
            for (String statement : SCHEMA_V1) {
                sql.execute(statement);
            }
            upgradeToVersion2(sql);
            for (Product product : catalogue.products()) {
                sql.update("INSERT OR IGNORE INTO product_stock (product_id, available) VALUES (?, ?)",
                        product.productId(), product.availableStock());
            }
            synchronizeSlots(sql, slots);
            return null;
        });
        return store;
    }

    /**
     * Seed new bookable windows and reconcile their configured capacity in one transaction.
     * CR-02 never deletes orders: a lower capacity that cannot fit existing usage aborts the
     * entire change. Call only with the current schedule's bookable windows, preserving history.
     */
    public void synchronizeSlots(List<DeliverySlot> slots) {
        run(writeProperties, sql -> {
            synchronizeSlots(sql, slots);
            return null;
        });
    }

    private static void synchronizeSlots(SqlTransaction sql, List<DeliverySlot> slots) {
        for (DeliverySlot slot : slots) {
            Optional<DeliverySlot> existing = sql.slot(slot.slotId());
            if (existing.isPresent() && (!existing.get().start().equals(slot.start())
                    || !existing.get().end().equals(slot.end()))) {
                throw new IllegalStateException("Slot times differ for " + slot.slotId());
            }
            if (sql.slotUsage(slot.slotId()) > slot.capacity()) {
                throw new IllegalStateException("Capacity change conflicts with existing reservations for "
                        + slot.slotId() + "; resolve with the Product Owner before retrying");
            }
            sql.update("INSERT OR IGNORE INTO delivery_slot (slot_id, starts_at, ends_at, capacity)"
                    + " VALUES (?, ?, ?, ?)", slot.slotId(), slot.start().toString(), slot.end().toString(),
                    slot.capacity());
            sql.update("UPDATE delivery_slot SET capacity = ? WHERE slot_id = ? AND capacity <> ?",
                    slot.capacity(), slot.slotId(), slot.capacity());
        }
    }

    /** Adds the version 2 order columns that are missing. Safe to run on every open. */
    private static void upgradeToVersion2(SqlTransaction sql) {
        List<String> existing = sql.query("PRAGMA table_info(customer_order)", rows -> {
            List<String> names = new ArrayList<>();
            while (rows.next()) {
                names.add(rows.getString("name"));
            }
            return names;
        });
        for (String[] column : VERSION_2_ORDER_COLUMNS) {
            if (!existing.contains(column[0])) {
                sql.execute("ALTER TABLE customer_order ADD COLUMN " + column[0] + " " + column[1]);
            }
        }
        sql.execute("INSERT OR IGNORE INTO schema_version (version) VALUES (2)");
    }

    public int schemaVersion() {
        return read(sql -> sql.queryInt("SELECT MAX(version) FROM schema_version"));
    }

    @Override
    public int availableStock(String productId) {
        return read(sql -> sql.availableStock(productId));
    }

    @Override
    public int slotUsage(String slotId) {
        return read(sql -> sql.slotUsage(slotId));
    }

    @Override
    public Optional<Order> findOrder(String reference) {
        return read(sql -> sql.findOrder(reference));
    }

    @Override
    public List<Order> ordersForOwner(String ownerId) {
        return read(tx -> tx.ordersForOwner(ownerId));
    }

    @Override
    public Map<String, Integer> stockLevels() {
        return read(sql -> Map.copyOf(sql.query("SELECT product_id, available FROM product_stock",
                SqlTransaction::toIntMap)));
    }

    @Override
    public Snapshot snapshot() {
        return read(SqlTransaction::snapshot);
    }

    @Override
    public <T> T inTransaction(Function<StoreTransaction, T> work) {
        return run(writeProperties, tx -> work.apply(tx));
    }

    /** The journal mode and {@code PRAGMA synchronous} level (2 = FULL) of a store connection. */
    record DurabilitySettings(String journalMode, int synchronous) {
    }

    /**
     * Reads the durability settings on a connection opened the way the store opens its own, for
     * writes or for reads. RF-03 (#60) relies on WAL with {@code synchronous=FULL}: a commit returns
     * only after the WAL is synced to storage, and a placement or cancellation is confirmed only after
     * its commit returns.
     */
    DurabilitySettings durabilitySettings(boolean write) {
        return run(write ? writeProperties : readProperties, sql -> {
            sql.setRollbackOnly();
            String journalMode = sql.query("PRAGMA journal_mode", rows -> {
                rows.next();
                return rows.getString(1);
            });
            return new DurabilitySettings(journalMode, sql.queryInt("PRAGMA synchronous"));
        });
    }

    private <T> T read(Function<SqlTransaction, T> query) {
        return run(readProperties, tx -> {
            tx.setRollbackOnly();
            return query.apply(tx);
        });
    }

    private <T> T run(Properties properties, Function<SqlTransaction, T> work) {
        try (Connection connection = DriverManager.getConnection(url, properties)) {
            connection.setAutoCommit(false);
            SqlTransaction tx = new SqlTransaction(connection);
            T result;
            try {
                result = work.apply(tx);
            } catch (RuntimeException e) {
                rollbackQuietly(connection, e);
                throw e;
            }
            if (tx.rollbackOnly) {
                connection.rollback();
            } else {
                connection.commit();
            }
            return result;
        } catch (SQLException e) {
            throw new ReservationStoreException("Database transaction failed", e);
        }
    }

    private static void rollbackQuietly(Connection connection, RuntimeException cause) {
        try {
            connection.rollback();
        } catch (SQLException rollbackFailure) {
            cause.addSuppressed(rollbackFailure);
        }
    }

    /** A database error, as opposed to a rule violation reported with {@link IllegalStateException}. */
    public static final class ReservationStoreException extends RuntimeException {
        ReservationStoreException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    private static final class SqlTransaction implements StoreTransaction {
        private final Connection connection;
        private boolean rollbackOnly;

        SqlTransaction(Connection connection) {
            this.connection = connection;
        }

        @Override
        public int availableStock(String productId) {
            return queryInt("SELECT COALESCE((SELECT available FROM product_stock WHERE product_id = ?), 0)",
                    productId);
        }

        @Override
        public void reserveStock(String productId, int quantity) {
            if (quantity < 1 || update("UPDATE product_stock SET available = available - ?"
                    + " WHERE product_id = ? AND available >= ?", quantity, productId, quantity) != 1) {
                throw new IllegalStateException("Cannot reserve " + quantity + " of " + productId
                        + " with " + availableStock(productId) + " available");
            }
        }

        @Override
        public void restoreStock(String productId, int quantity) {
            if (quantity < 1 || update("UPDATE product_stock SET available = available + ?"
                    + " WHERE product_id = ? AND available <= ?", quantity, productId,
                    Integer.MAX_VALUE - quantity) != 1) {
                throw new IllegalStateException("Cannot restore stock for " + productId);
            }
        }

        @Override
        public Optional<DeliverySlot> slot(String slotId) {
            return query("SELECT slot_id, starts_at, ends_at, capacity FROM delivery_slot WHERE slot_id = ?",
                    rows -> rows.next()
                            ? Optional.of(new DeliverySlot(rows.getString(1), Instant.parse(rows.getString(2)),
                                    Instant.parse(rows.getString(3)), rows.getInt(4)))
                            : Optional.empty(),
                    slotId);
        }

        @Override
        public int slotUsage(String slotId) {
            return queryInt("SELECT COALESCE((SELECT used FROM delivery_slot WHERE slot_id = ?), 0)", slotId);
        }

        @Override
        public void reserveSlot(String slotId) {
            if (update("UPDATE delivery_slot SET used = used + 1 WHERE slot_id = ? AND used < capacity",
                    slotId) != 1) {
                throw new IllegalStateException(slot(slotId).isPresent()
                        ? "Slot " + slotId + " is full" : "Unknown slot " + slotId);
            }
        }

        @Override
        public void releaseSlot(String slotId) {
            if (update("UPDATE delivery_slot SET used = used - 1 WHERE slot_id = ? AND used > 0", slotId) != 1) {
                throw new IllegalStateException("No reservation to release for slot " + slotId);
            }
        }

        @Override
        public void markCancelled(String reference) {
            if (update("UPDATE customer_order SET status = 'CANCELLED'"
                    + " WHERE reference = ? AND status = 'PLACED'", reference) != 1) {
                throw new IllegalStateException("Order is not placed: " + reference);
            }
        }

        @Override
        public String nextReference() {
            update("UPDATE counter SET value = value + 1 WHERE name = 'order_reference'");
            return String.format("ORD-%06d", queryInt("SELECT value FROM counter WHERE name = 'order_reference'"));
        }

        @Override
        public void saveOrder(Order order) {
            DeliveryContact contact = order.contact();
            update("INSERT INTO customer_order (reference, owner_id, slot_id, slot_start, total_minor, currency, status,"
                    + " slot_end, created_at, delivery_address, delivery_phone) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    order.reference(), order.ownerId(), order.slotId(), order.slotStart().toString(),
                    order.totalMinor(), order.currency(), order.status().name(), text(order.slotEnd()),
                    text(order.createdAt()), contact == null ? null : contact.address(),
                    contact == null ? null : contact.phone());
            for (int i = 0; i < order.lines().size(); i++) {
                OrderLine line = order.lines().get(i);
                update("INSERT INTO order_line (reference, line_no, product_id, product_name, quantity,"
                        + " unit_price_minor) VALUES (?, ?, ?, ?, ?, ?)", order.reference(), i + 1,
                        line.productId(), line.productNameSnapshot(), line.quantity(), line.unitPriceMinorSnapshot());
            }
        }

        @Override
        public void setRollbackOnly() {
            rollbackOnly = true;
        }

        @Override
        public Optional<Order> findOrder(String reference) {
            List<OrderLine> lines = query("SELECT product_id, product_name, quantity, unit_price_minor"
                    + " FROM order_line WHERE reference = ? ORDER BY line_no", rows -> {
                        List<OrderLine> result = new ArrayList<>();
                        while (rows.next()) {
                            result.add(new OrderLine(rows.getString(1), rows.getString(2), rows.getInt(3),
                                    rows.getLong(4)));
                        }
                        return result;
                    }, reference);
            return query("SELECT reference, owner_id, slot_id, slot_start, total_minor, currency, status,"
                    + " slot_end, created_at, delivery_address, delivery_phone"
                    + " FROM customer_order WHERE reference = ?", rows -> rows.next()
                            ? Optional.of(new Order(rows.getString(1), rows.getString(2), rows.getString(3),
                                    Instant.parse(rows.getString(4)), instant(rows.getString(8)),
                                    instant(rows.getString(9)), contact(rows.getString(10), rows.getString(11)),
                                    lines, rows.getLong(5), rows.getString(6),
                                    Order.Status.valueOf(rows.getString(7))))
                            : Optional.empty(),
                    reference);
        }

        private static String text(Instant instant) {
            return instant == null ? null : instant.toString();
        }

        private static Instant instant(String text) {
            return text == null ? null : Instant.parse(text);
        }

        /** Null for an order saved by schema version 1, which had no contact columns. */
        private static DeliveryContact contact(String address, String phone) {
            return address == null && phone == null ? null : new DeliveryContact(address, phone);
        }

        List<Order> ordersForOwner(String ownerId) {
            List<String> references = query("SELECT reference FROM customer_order WHERE owner_id = ?", rows -> {
                List<String> result = new ArrayList<>();
                while (rows.next()) {
                    result.add(rows.getString(1));
                }
                return result;
            }, ownerId);
            return references.stream().map(reference -> findOrder(reference).orElseThrow()).toList();
        }

        Snapshot snapshot() {
            Map<String, Integer> stock = query("SELECT product_id, available FROM product_stock",
                    SqlTransaction::toIntMap);
            Map<String, Integer> usage = query("SELECT slot_id, used FROM delivery_slot WHERE used > 0",
                    SqlTransaction::toIntMap);
            List<String> references = query("SELECT reference FROM customer_order", rows -> {
                List<String> result = new ArrayList<>();
                while (rows.next()) {
                    result.add(rows.getString(1));
                }
                return result;
            });
            Map<String, Order> orders = new HashMap<>();
            for (String reference : references) {
                orders.put(reference, findOrder(reference).orElseThrow());
            }
            return new Snapshot(stock, usage, orders);
        }

        void execute(String sql) {
            try (Statement statement = connection.createStatement()) {
                statement.execute(sql);
            } catch (SQLException e) {
                throw new ReservationStoreException("SQL failed: " + sql, e);
            }
        }

        int update(String sql, Object... parameters) {
            try (PreparedStatement statement = prepare(sql, parameters)) {
                return statement.executeUpdate();
            } catch (SQLException e) {
                throw new ReservationStoreException("SQL failed: " + sql, e);
            }
        }

        int queryInt(String sql, Object... parameters) {
            return query(sql, rows -> {
                rows.next();
                return rows.getInt(1);
            }, parameters);
        }

        <T> T query(String sql, RowMapper<T> mapper, Object... parameters) {
            try (PreparedStatement statement = prepare(sql, parameters);
                 ResultSet rows = statement.executeQuery()) {
                return mapper.map(rows);
            } catch (SQLException e) {
                throw new ReservationStoreException("SQL failed: " + sql, e);
            }
        }

        private PreparedStatement prepare(String sql, Object... parameters) throws SQLException {
            PreparedStatement statement = connection.prepareStatement(sql);
            for (int i = 0; i < parameters.length; i++) {
                statement.setObject(i + 1, parameters[i]);
            }
            return statement;
        }

        private static Map<String, Integer> toIntMap(ResultSet rows) throws SQLException {
            Map<String, Integer> result = new HashMap<>();
            while (rows.next()) {
                result.put(rows.getString(1), rows.getInt(2));
            }
            return result;
        }
    }

    @FunctionalInterface
    private interface RowMapper<T> {
        T map(ResultSet rows) throws SQLException;
    }
}
