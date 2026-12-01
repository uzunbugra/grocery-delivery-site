package tr.edu.grocery;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/** Red-phase stub for GDS-09: no isolation and no rollback. */
public final class InMemoryReservationStore implements ReservationStore {
    public record Snapshot(Map<String, Integer> stock, Map<String, Integer> slotUsage, Map<String, Order> orders) {
    }

    private final Map<String, Integer> stock = new HashMap<>();
    private final Map<String, Integer> usage = new HashMap<>();
    private final Map<String, DeliverySlot> slots = new HashMap<>();
    private final Map<String, Order> orders = new HashMap<>();

    public static InMemoryReservationStore from(Catalogue catalogue, List<DeliverySlot> slots) {
        InMemoryReservationStore store = new InMemoryReservationStore();
        catalogue.products().forEach(p -> store.stock.put(p.productId(), p.availableStock()));
        slots.forEach(s -> store.slots.put(s.slotId(), s));
        return store;
    }

    public int availableStock(String productId) {
        return stock.getOrDefault(productId, 0);
    }

    public int slotUsage(String slotId) {
        return usage.getOrDefault(slotId, 0);
    }

    public Optional<Order> findOrder(String reference) {
        return Optional.ofNullable(orders.get(reference));
    }

    public Snapshot snapshot() {
        return new Snapshot(Map.copyOf(stock), Map.copyOf(usage), Map.copyOf(orders));
    }

    @Override
    public <T> T inTransaction(Function<StoreTransaction, T> work) {
        return work.apply(new StoreTransaction() {
            public int availableStock(String productId) { return stock.getOrDefault(productId, 0); }
            public void reserveStock(String productId, int quantity) { stock.merge(productId, -quantity, Integer::sum); }
            public Optional<DeliverySlot> slot(String slotId) { return Optional.ofNullable(slots.get(slotId)); }
            public int slotUsage(String slotId) { return usage.getOrDefault(slotId, 0); }
            public void reserveSlot(String slotId) { usage.merge(slotId, 1, Integer::sum); }
            public String nextReference() { return "ORD-STUB"; }
            public void saveOrder(Order order) { orders.put(order.reference(), order); }
            public void setRollbackOnly() { }
        });
    }
}
