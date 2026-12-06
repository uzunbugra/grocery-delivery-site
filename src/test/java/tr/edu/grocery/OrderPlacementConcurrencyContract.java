package tr.edu.grocery;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

/**
 * NFR-02 / SC-02: competing placements for the last stock unit or the last slot place.
 * Each repetition uses a fresh store and releases all threads from one start gate.
 */
abstract class OrderPlacementConcurrencyContract {
    private static final DeliverySlot SLOT = new DeliverySlot("S1",
            OrderPlacementContract.NOW.plusSeconds(3600), OrderPlacementContract.NOW.plusSeconds(7200), 1);

    abstract ReservationStore newStore(Catalogue catalogue, List<DeliverySlot> slots);

    @RepeatedTest(100)
    void exactlyOneOfTwoCustomersGetsTheLastUnit() throws Exception {
        DeliverySlot roomySlot = new DeliverySlot("S1", SLOT.start(), SLOT.end(), 2);
        Fixture fixture = new Fixture(new Product("P1", "Milk", 250, 1), roomySlot);

        List<PlacementResult> results = fixture.race(2, 1);

        assertOneWinner(results, ErrorCode.INSUFFICIENT_STOCK);
        assertEquals(0, fixture.store.availableStock("P1"));
        assertEquals(1, fixture.store.slotUsage("S1"));
    }

    @RepeatedTest(100)
    void exactlyOneOfTwoCustomersGetsTheLastSlotPlace() throws Exception {
        Fixture fixture = new Fixture(new Product("P1", "Milk", 250, 2), SLOT);

        List<PlacementResult> results = fixture.race(2, 1);

        assertOneWinner(results, ErrorCode.SLOT_UNAVAILABLE);
        assertEquals(1, fixture.store.availableStock("P1"));
        assertEquals(1, fixture.store.slotUsage("S1"));
    }

    @Test
    void manyCustomersNeverOversellStock() throws Exception {
        DeliverySlot bigSlot = new DeliverySlot("S1", SLOT.start(), SLOT.end(), 100);
        Fixture fixture = new Fixture(new Product("P1", "Milk", 250, 5), bigSlot);

        List<PlacementResult> results = fixture.race(32, 1);

        assertEquals(5, results.stream().filter(PlacementResult.Placed.class::isInstance).count());
        assertEquals(0, fixture.store.availableStock("P1"));
        assertEquals(5, fixture.store.slotUsage("S1"));
    }

    private static void assertOneWinner(List<PlacementResult> results, ErrorCode loserCode) {
        assertEquals(1, results.stream().filter(PlacementResult.Placed.class::isInstance).count(), results::toString);
        PlacementResult.Rejected loser = (PlacementResult.Rejected) results.stream()
                .filter(PlacementResult.Rejected.class::isInstance).findFirst().orElseThrow();
        assertEquals(loserCode, loser.code());
    }

    private final class Fixture {
        final ReservationStore store;
        final OrderPlacement placement;

        Fixture(Product product, DeliverySlot slot) {
            Catalogue catalogue = new Catalogue("TRY", List.of(product));
            store = newStore(catalogue, List.of(slot));
            placement = new OrderPlacement(catalogue, store, Clock.fixed(OrderPlacementContract.NOW, ZoneOffset.UTC));
        }

        List<PlacementResult> race(int customers, int quantity) throws Exception {
            ExecutorService pool = Executors.newFixedThreadPool(customers);
            try {
                CountDownLatch ready = new CountDownLatch(customers);
                CountDownLatch go = new CountDownLatch(1);
                List<Future<PlacementResult>> futures = new ArrayList<>();
                for (int i = 0; i < customers; i++) {
                    String owner = "customer-" + i;
                    futures.add(pool.submit(() -> {
                        ready.countDown();
                        go.await();
                        return placement.place(owner, List.of(new CartLine("P1", quantity)), "S1", OrderPlacementContract.CONTACT);
                    }));
                }
                ready.await(5, TimeUnit.SECONDS);
                go.countDown();
                List<PlacementResult> results = new ArrayList<>();
                for (Future<PlacementResult> future : futures) {
                    results.add(assertInstanceOf(PlacementResult.class, future.get(30, TimeUnit.SECONDS)));
                }
                return results;
            } finally {
                pool.shutdownNow();
            }
        }
    }
}
