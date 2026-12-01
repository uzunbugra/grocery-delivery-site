package tr.edu.grocery;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Serializable in-memory store: one lock serializes transactions, and each transaction works on a
 * private copy that replaces the committed state only on success. State is lost on restart (SR-12 open).
 */
public final class InMemoryReservationStore implements ReservationStore {
    /** Immutable view of committed state, used to prove that rejections change nothing. */
    public record Snapshot(Map<String, Integer> stock, Map<String, Integer> slotUsage, Map<String, Order> orders) {
        public Snapshot {
            stock = Map.copyOf(stock);
            slotUsage = Map.copyOf(slotUsage);
            orders = Map.copyOf(orders);
        }
    }

    private final ReentrantLock lock = new ReentrantLock();
    private final Map<String, DeliverySlot> slots;
    private Map<String, Integer> stock;
    private Map<String, Integer> usage;
    private Map<String, Order> orders = new LinkedHashMap<>();
    private long sequence;

    private InMemoryReservationStore(Map<String, Integer> stock, Map<String, DeliverySlot> slots) {
        this.stock = stock;
        this.slots = Map.copyOf(slots);
        this.usage = new HashMap<>();
    }

    public static InMemoryReservationStore from(Catalogue catalogue, List<DeliverySlot> slots) {
        Map<String, Integer> stock = new HashMap<>();
        catalogue.products().forEach(product -> stock.put(product.productId(), product.availableStock()));
        Map<String, DeliverySlot> byId = new HashMap<>();
        for (DeliverySlot slot : slots) {
            if (byId.put(slot.slotId(), slot) != null) {
                throw new IllegalArgumentException("Duplicate slot ID " + slot.slotId());
            }
        }
        return new InMemoryReservationStore(stock, byId);
    }

    public int availableStock(String productId) {
        return read(() -> stock.getOrDefault(productId, 0));
    }

    public int slotUsage(String slotId) {
        return read(() -> usage.getOrDefault(slotId, 0));
    }

    public Optional<Order> findOrder(String reference) {
        return read(() -> Optional.ofNullable(orders.get(reference)));
    }

    public Snapshot snapshot() {
        return read(() -> new Snapshot(stock, usage, orders));
    }

    @Override
    public <T> T inTransaction(Function<StoreTransaction, T> work) {
        lock.lock();
        try {
            Transaction tx = new Transaction();
            T result = work.apply(tx);
            if (!tx.rollbackOnly) {
                stock = tx.stock;
                usage = tx.usage;
                orders = tx.orders;
                sequence = tx.sequence;
            }
            return result;
        } finally {
            lock.unlock();
        }
    }

    private <T> T read(Supplier<T> reader) {
        lock.lock();
        try {
            return reader.get();
        } finally {
            lock.unlock();
        }
    }

    private final class Transaction implements StoreTransaction {
        private final Map<String, Integer> stock = new HashMap<>(InMemoryReservationStore.this.stock);
        private final Map<String, Integer> usage = new HashMap<>(InMemoryReservationStore.this.usage);
        private final Map<String, Order> orders = new LinkedHashMap<>(InMemoryReservationStore.this.orders);
        private long sequence = InMemoryReservationStore.this.sequence;
        private boolean rollbackOnly;

        @Override
        public int availableStock(String productId) {
            return stock.getOrDefault(productId, 0);
        }

        @Override
        public void reserveStock(String productId, int quantity) {
            int available = availableStock(productId);
            if (quantity < 1 || quantity > available) {
                throw new IllegalStateException("Cannot reserve " + quantity + " of " + productId
                        + " with " + available + " available");
            }
            stock.put(productId, available - quantity);
        }

        @Override
        public Optional<DeliverySlot> slot(String slotId) {
            return Optional.ofNullable(slots.get(slotId));
        }

        @Override
        public int slotUsage(String slotId) {
            return usage.getOrDefault(slotId, 0);
        }

        @Override
        public void reserveSlot(String slotId) {
            DeliverySlot slot = slot(slotId).orElseThrow(() -> new IllegalStateException("Unknown slot " + slotId));
            int used = slotUsage(slotId);
            if (used >= slot.capacity()) {
                throw new IllegalStateException("Slot " + slotId + " is full");
            }
            usage.put(slotId, used + 1);
        }

        @Override
        public String nextReference() {
            sequence++;
            return String.format("ORD-%06d", sequence);
        }

        @Override
        public void saveOrder(Order order) {
            if (orders.putIfAbsent(order.reference(), order) != null) {
                throw new IllegalStateException("Duplicate order reference " + order.reference());
            }
        }

        @Override
        public void setRollbackOnly() {
            rollbackOnly = true;
        }
    }
}
