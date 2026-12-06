package tr.edu.grocery;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** CR-02: capacity is supplied by the real schedule and persisted without losing reservations. */
class EveningCapacityTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-10T06:00:00Z"), ZoneOffset.UTC);
    private static final Catalogue CATALOGUE = new Catalogue("TRY", List.of(new Product("P1", "Milk", 100, 20)));
    private static final DeliveryContact CONTACT = new DeliveryContact("Synthetic address", "0000000000");
    @TempDir Path dir;

    private static DeliverySlot evening() {
        return new SlotSchedule(CLOCK, id -> 0).bookableWindows().stream()
                .filter(s -> s.slotId().equals("S-20261210-17")).findFirst().orElseThrow();
    }

    private static DeliverySlot old(DeliverySlot slot) {
        return new DeliverySlot(slot.slotId(), slot.start(), slot.end(), 4);
    }

    private static PlacementResult place(ReservationStore store, DeliverySlot slot, String owner) {
        return new OrderPlacement(CATALOGUE, store, CLOCK)
                .place(owner, List.of(new CartLine("P1", 1)), slot.slotId(), CONTACT);
    }

    @Test
    void fourthEveningOrderIsRejectedWithoutAnyMutationInBothStores() {
        DeliverySlot slot = evening();
        for (ReservationStore store : List.of(
                InMemoryReservationStore.from(CATALOGUE, List.of(slot)),
                SqliteReservationStore.open(dir.resolve("fourth.db"), CATALOGUE, List.of(slot)))) {
            for (int i = 0; i < 3; i++) assertInstanceOf(PlacementResult.Placed.class, place(store, slot, "c" + i));
            ReservationStore.Snapshot before = store.snapshot();
            var rejected = assertInstanceOf(PlacementResult.Rejected.class, place(store, slot, "fourth"));
            assertEquals(ErrorCode.SLOT_UNAVAILABLE, rejected.code());
            assertEquals(before, store.snapshot());
        }
    }

    @RepeatedTest(100)
    void exactlyOneCustomerWinsTheLastEveningPlaceInBothStores() throws Exception {
        DeliverySlot slot = evening();
        for (ReservationStore store : List.of(
                InMemoryReservationStore.from(CATALOGUE, List.of(slot)),
                SqliteReservationStore.open(dir.resolve("race.db"), CATALOGUE, List.of(slot)))) {
            assertInstanceOf(PlacementResult.Placed.class, place(store, slot, "first"));
            assertInstanceOf(PlacementResult.Placed.class, place(store, slot, "second"));
            CountDownLatch go = new CountDownLatch(1);
            try (var pool = Executors.newFixedThreadPool(2)) {
                var a = pool.submit(() -> { go.await(); return place(store, slot, "a"); });
                var b = pool.submit(() -> { go.await(); return place(store, slot, "b"); });
                go.countDown();
                List<PlacementResult> results = List.of(a.get(30, TimeUnit.SECONDS), b.get(30, TimeUnit.SECONDS));
                assertEquals(1, results.stream().filter(PlacementResult.Placed.class::isInstance).count());
                var loser = results.stream().filter(PlacementResult.Rejected.class::isInstance)
                        .map(PlacementResult.Rejected.class::cast).findFirst().orElseThrow();
                assertEquals(ErrorCode.SLOT_UNAVAILABLE, loser.code());
                assertEquals(3, store.slotUsage(slot.slotId()));
                assertEquals(17, store.availableStock("P1"));
                assertEquals(3, store.snapshot().orders().size());
            }
        }
    }

    @Test
    void reopeningUpdatesExistingCapacityAndKeepsOrdersStockAndReferenceSequence() {
        Path file = dir.resolve("migration.db");
        DeliverySlot slot = evening();
        SqliteReservationStore store = SqliteReservationStore.open(file, CATALOGUE, List.of(old(slot)));
        for (int i = 0; i < 2; i++) assertInstanceOf(PlacementResult.Placed.class, place(store, slot, "c" + i));
        ReservationStore.Snapshot before = store.snapshot();
        SqliteReservationStore reopened = SqliteReservationStore.open(file, CATALOGUE, List.of(slot));
        assertEquals(before, reopened.snapshot());
        assertEquals(3, reopened.inTransaction(tx -> tx.slot(slot.slotId()).orElseThrow().capacity()).intValue());
        assertEquals(before, SqliteReservationStore.open(file, CATALOGUE, List.of(slot)).snapshot());
        var third = assertInstanceOf(PlacementResult.Placed.class, place(reopened, slot, "third"));
        assertEquals("ORD-000003", third.order().reference());
        var rejected = assertInstanceOf(PlacementResult.Rejected.class, place(reopened, slot, "fourth"));
        assertEquals(ErrorCode.SLOT_UNAVAILABLE, rejected.code());
    }

    @Test
    void overCapacityMigrationAbortsAllUpdatesAndPreservesEveryOrder() {
        Path file = dir.resolve("conflict.db");
        DeliverySlot slot = evening();
        DeliverySlot other = new SlotSchedule(CLOCK, id -> 0).bookableWindows().stream()
                .filter(s -> s.slotId().equals("S-20261210-18")).findFirst().orElseThrow();
        SqliteReservationStore store = SqliteReservationStore.open(file, CATALOGUE, List.of(old(other), old(slot)));
        for (int i = 0; i < 4; i++) assertInstanceOf(PlacementResult.Placed.class, place(store, slot, "c" + i));
        var before = store.snapshot();
        var error = assertThrows(IllegalStateException.class,
                () -> SqliteReservationStore.open(file, CATALOGUE, List.of(other, slot)));
        assertTrue(error.getMessage().contains(slot.slotId()));
        assertEquals(before, store.snapshot());
        assertEquals(4, store.inTransaction(tx -> tx.slot(other.slotId()).orElseThrow().capacity()).intValue());
        assertEquals(4, store.inTransaction(tx -> tx.slot(slot.slotId()).orElseThrow().capacity()).intValue());
    }
    @Test
    void daylightStillAcceptsFourOrdersAndRejectsTheFifth() {
        DeliverySlot slot = new SlotSchedule(CLOCK, id -> 0).bookableWindows().stream()
                .filter(s -> s.slotId().equals("S-20261210-16")).findFirst().orElseThrow();
        ReservationStore store = SqliteReservationStore.open(dir.resolve("day.db"), CATALOGUE, List.of(slot));
        for (int i = 0; i < 4; i++) assertInstanceOf(PlacementResult.Placed.class, place(store, slot, "c" + i));
        var before = store.snapshot();
        assertEquals(ErrorCode.SLOT_UNAVAILABLE,
                assertInstanceOf(PlacementResult.Rejected.class, place(store, slot, "fifth")).code());
        assertEquals(before, store.snapshot());
    }

    @Test
    void synchronizationDoesNotRewriteHistoricalSlotsAndAddsTheNextDay() {
        var now = new java.util.concurrent.atomic.AtomicReference<>(CLOCK.instant());
        Clock moving = new Clock() {
            public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
            public Clock withZone(java.time.ZoneId zone) { return this; }
            public Instant instant() { return now.get(); }
        };
        Path file = dir.resolve("rolling.db");
        DeliverySlot past = new DeliverySlot("S-20261209-17", Instant.parse("2026-12-09T14:00:00Z"),
                Instant.parse("2026-12-09T15:00:00Z"), 4);
        SqliteReservationStore store = SqliteReservationStore.open(file, CATALOGUE, List.of(past));
        SlotSchedule schedule = new SlotSchedule(moving, store::slotUsage, store::synchronizeSlots);
        schedule.offers();
        now.set(CLOCK.instant().plusSeconds(86400));
        schedule.offers();
        assertEquals(4, store.inTransaction(tx -> tx.slot(past.slotId()).orElseThrow().capacity()).intValue());
        assertEquals(3, store.inTransaction(tx -> tx.slot("S-20261213-17").orElseThrow().capacity()).intValue());
    }

}
