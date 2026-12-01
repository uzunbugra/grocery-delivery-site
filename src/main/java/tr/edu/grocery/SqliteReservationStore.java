package tr.edu.grocery;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/** Red-phase stub for the SQLite store proposed in ADR-0001. */
public final class SqliteReservationStore implements ReservationStore {
    public static final int SCHEMA_VERSION = 1;

    public static SqliteReservationStore open(Path databaseFile, Catalogue catalogue, List<DeliverySlot> slots) {
        return new SqliteReservationStore();
    }

    public int schemaVersion() {
        throw new UnsupportedOperationException("GDS-09 Red stub");
    }

    @Override
    public int availableStock(String productId) {
        throw new UnsupportedOperationException("GDS-09 Red stub");
    }

    @Override
    public int slotUsage(String slotId) {
        throw new UnsupportedOperationException("GDS-09 Red stub");
    }

    @Override
    public Optional<Order> findOrder(String reference) {
        throw new UnsupportedOperationException("GDS-09 Red stub");
    }

    @Override
    public Snapshot snapshot() {
        throw new UnsupportedOperationException("GDS-09 Red stub");
    }

    @Override
    public <T> T inTransaction(Function<StoreTransaction, T> work) {
        throw new UnsupportedOperationException("GDS-09 Red stub");
    }
}
