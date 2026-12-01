package tr.edu.grocery;

import java.util.Optional;
import java.util.function.Function;

/**
 * Stock, slot usage and orders behind one transaction boundary (SR-07, SR-08).
 * The in-memory store is the first implementation; a persistent one must pass the same tests (Q-03).
 */
public interface ReservationStore {
    /**
     * Runs {@code work} in isolation from other transactions. Changes are committed only if
     * {@code work} returns normally without calling {@link StoreTransaction#setRollbackOnly()}.
     */
    <T> T inTransaction(Function<StoreTransaction, T> work);

    interface StoreTransaction {
        int availableStock(String productId);

        void reserveStock(String productId, int quantity);

        Optional<DeliverySlot> slot(String slotId);

        int slotUsage(String slotId);

        void reserveSlot(String slotId);

        String nextReference();

        void saveOrder(Order order);

        void setRollbackOnly();
    }
}
