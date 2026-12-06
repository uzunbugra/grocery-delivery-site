package tr.edu.grocery;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * Stock, slot usage and orders behind one transaction boundary (SR-07, SR-08).
 * The in-memory store is the first implementation; a persistent one must pass the same tests (Q-03).
 */
public interface ReservationStore {
    /** Immutable view of committed state, used to prove that rejections change nothing. */
    record Snapshot(Map<String, Integer> stock, Map<String, Integer> slotUsage, Map<String, Order> orders) {
        public Snapshot {
            stock = Map.copyOf(stock);
            slotUsage = Map.copyOf(slotUsage);
            orders = Map.copyOf(orders);
        }
    }

    int availableStock(String productId);

    int slotUsage(String slotId);

    Optional<Order> findOrder(String reference);

    List<Order> ordersForOwner(String ownerId);

    Snapshot snapshot();

    /** Committed available stock per product, read in one consistent query. */
    Map<String, Integer> stockLevels();

    /**
     * Runs {@code work} in isolation from other transactions. Changes are committed only if
     * {@code work} returns normally without calling {@link StoreTransaction#setRollbackOnly()}.
     */
    <T> T inTransaction(Function<StoreTransaction, T> work);

    interface StoreTransaction {
        int availableStock(String productId);

        void reserveStock(String productId, int quantity);

        void restoreStock(String productId, int quantity);

        Optional<DeliverySlot> slot(String slotId);

        int slotUsage(String slotId);

        void reserveSlot(String slotId);

        void releaseSlot(String slotId);

        Optional<Order> findOrder(String reference);

        /** Changes a placed order's status, preserving its saved data. */
        void markCancelled(String reference);

        String nextReference();

        void saveOrder(Order order);

        void setRollbackOnly();
    }
}
