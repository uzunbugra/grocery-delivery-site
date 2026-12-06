package tr.edu.grocery;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Placement rules that every {@link ReservationStore} implementation must satisfy. */
abstract class OrderPlacementContract {
    static final Instant NOW = Instant.parse("2026-12-10T09:00:00Z");
    static final DeliverySlot FUTURE = new DeliverySlot("S1", NOW.plusSeconds(3600), NOW.plusSeconds(7200), 2);
    static final DeliverySlot STARTED = new DeliverySlot("S0", NOW, NOW.plusSeconds(3600), 5);
    static final DeliverySlot FULL = new DeliverySlot("S2", NOW.plusSeconds(7200), NOW.plusSeconds(10800), 0);
    /** Inside the one-hour lead time (SR-06, #44): previously offered, now too close to book. */
    static final DeliverySlot SOON = new DeliverySlot("S3", NOW.plusSeconds(1800), NOW.plusSeconds(5400), 4);
    static final DeliverySlot ALMOST_AN_HOUR = new DeliverySlot("S4", NOW.plusSeconds(3599), NOW.plusSeconds(7199), 4);
    // Booking horizon (SR-06, #47). NOW is 10 December 12:00 in Istanbul (UTC+3): today and the next 2 days.
    /** Last window of the last permitted day: 12 December 19:00-20:00 Istanbul. */
    static final DeliverySlot LAST_DAY = new DeliverySlot("S-20261212-19",
            Instant.parse("2026-12-12T16:00:00Z"), Instant.parse("2026-12-12T17:00:00Z"), 4);
    /** 13 December 12:00 Istanbul: the case reproduced in #47. */
    static final DeliverySlot TOO_FAR = new DeliverySlot("S-20261213-12",
            Instant.parse("2026-12-13T09:00:00Z"), Instant.parse("2026-12-13T10:00:00Z"), 4);
    /** 13 December 00:00 Istanbul, still 12 December in UTC: the Istanbul calendar date decides. */
    static final DeliverySlot ISTANBUL_MIDNIGHT = new DeliverySlot("S-20261213-00",
            Instant.parse("2026-12-12T21:00:00Z"), Instant.parse("2026-12-12T22:00:00Z"), 4);
    /** Synthetic delivery contact from the order API proposal (#46); never real personal data (SR-15). */
    static final DeliveryContact CONTACT = new DeliveryContact("Demo Mahallesi, Örnek Sokak 10, İstanbul", "0000000000");
    static final Catalogue CATALOGUE = new Catalogue("TRY", List.of(
            new Product("P1", "Milk", 250, 2),
            new Product("P2", "Olives", 900, 0),
            new Product("P3", "Rice", 1100, 20)));

    private ReservationStore store;
    private OrderPlacement placement;

    abstract ReservationStore newStore(Catalogue catalogue, List<DeliverySlot> slots);

    @BeforeEach
    void setUp() {
        store = newStore(CATALOGUE, List.of(FUTURE, STARTED, FULL, SOON, ALMOST_AN_HOUR,
                LAST_DAY, TOO_FAR, ISTANBUL_MIDNIGHT));
        placement = new OrderPlacement(CATALOGUE, store, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void placesAnOrderWithServerPricesAndReservesStockAndOneSlotPlace() {
        Order order = placed(placement.place("customer-1", List.of(new CartLine("P1", 2), new CartLine("P3", 1)), "S1", CONTACT));

        assertEquals(Order.Status.PLACED, order.status());
        assertEquals("customer-1", order.ownerId());
        assertEquals("S1", order.slotId());
        assertEquals(FUTURE.start(), order.slotStart());
        assertEquals(List.of(new OrderLine("P1", "Milk", 2, 250), new OrderLine("P3", "Rice", 1, 1100)), order.lines());
        assertEquals(1600, order.totalMinor());
        assertEquals("TRY", order.currency());
        assertEquals(0, store.availableStock("P1"));
        assertEquals(19, store.availableStock("P3"));
        assertEquals(1, store.slotUsage("S1"));
        assertEquals(order, store.findOrder(order.reference()).orElseThrow());
    }

    // Stored with the order for the order API (#46 at acc4f25): creation time, slot end, delivery contact.

    @Test
    void storesCreationTimeSlotEndAndDeliveryContactWithTheOrder() {
        Order order = placed(placement.place("c", List.of(new CartLine("P3", 1)), "S1", CONTACT));

        assertEquals(NOW, order.createdAt());
        assertEquals(FUTURE.end(), order.slotEnd());
        assertEquals(CONTACT, order.contact());
        assertEquals(order, store.findOrder(order.reference()).orElseThrow());
    }

    @Test
    void keepsTheCreationTimeToTheMillisecondThroughTheStore() {
        // S1 starts exactly one hour after NOW, so use a slot that stays outside the lead time.
        Clock subSecond = Clock.fixed(NOW.plusNanos(123_456_789), ZoneOffset.UTC);
        Order order = placed(new OrderPlacement(CATALOGUE, store, subSecond)
                .place("c", List.of(new CartLine("P3", 1)), "S-20261212-19", CONTACT));

        assertEquals(NOW.plusMillis(123), order.createdAt());
        assertEquals(order, store.findOrder(order.reference()).orElseThrow());
    }

    @Test
    void aggregatesDuplicateProductLines() {
        Order order = placed(placement.place("c", List.of(new CartLine("P3", 3), new CartLine("P3", 2)), "S1", CONTACT));

        assertEquals(List.of(new OrderLine("P3", "Rice", 5, 1100)), order.lines());
        assertEquals(15, store.availableStock("P3"));
    }

    @Test
    void givesEveryOrderAUniqueReference() {
        Order first = placed(placement.place("c", List.of(new CartLine("P3", 1)), "S1", CONTACT));
        Order second = placed(placement.place("c", List.of(new CartLine("P3", 1)), "S1", CONTACT));

        assertNotEquals(first.reference(), second.reference());
    }

    @Test
    void rejectsAnEmptyCart() {
        assertRejectedWithoutChanges(ErrorCode.INVALID_CART, null, List.of(), "S1");
    }

    @Test
    void rejectsUnknownProductsBeforeCheckingQuantities() {
        assertRejectedWithoutChanges(ErrorCode.UNKNOWN_PRODUCT, "P9",
                List.of(new CartLine("P1", 1), new CartLine("P9", 0)), "S1");
    }

    @Test
    void usesTheSameFiveUnitCapAsCartValidation() {
        assertEquals(5, OrderPlacement.MAX_QUANTITY);
        assertEquals(CartValidator.MAX_QUANTITY, OrderPlacement.MAX_QUANTITY);
    }

    @Test
    void rejectsQuantitiesOutsideOneToFive() {
        assertRejectedWithoutChanges(ErrorCode.INVALID_QUANTITY, "P3", List.of(new CartLine("P3", 0)), "S1");
        assertRejectedWithoutChanges(ErrorCode.INVALID_QUANTITY, "P3", List.of(new CartLine("P3", -1)), "S1");
        assertRejectedWithoutChanges(ErrorCode.INVALID_QUANTITY, "P3", List.of(new CartLine("P3", 6)), "S1");
        assertRejectedWithoutChanges(ErrorCode.INVALID_QUANTITY, "P3",
                List.of(new CartLine("P3", 3), new CartLine("P3", 3)), "S1");
    }

    /** Regression for #37: an out-of-range line must be rejected before duplicate lines are summed. */
    @Test
    void rejectsOversizedLinesBeforeAggregatingDuplicates() {
        assertRejectedWithoutChanges(ErrorCode.INVALID_QUANTITY, "P3",
                List.of(new CartLine("P3", Integer.MAX_VALUE), new CartLine("P3", 1)), "S1");
        assertRejectedWithoutChanges(ErrorCode.INVALID_QUANTITY, "P3",
                List.of(new CartLine("P3", Integer.MAX_VALUE), new CartLine("P3", Integer.MAX_VALUE)), "S1");
        assertRejectedWithoutChanges(ErrorCode.INVALID_QUANTITY, "P3",
                List.of(new CartLine("P3", 1), new CartLine("P3", Integer.MIN_VALUE)), "S1");
        assertEquals(0, store.slotUsage("S1"));
    }

    @Test
    void reportsTheFiveUnitCapInTheRejectionReason() {
        PlacementResult.Rejected rejected = assertInstanceOf(PlacementResult.Rejected.class,
                placement.place("customer", List.of(new CartLine("P3", 6)), "S1", CONTACT));

        assertTrue(rejected.reason().contains("1 to 5"), rejected.reason());
    }

    @Test
    void rejectsQuantitiesAboveAvailableStock() {
        assertRejectedWithoutChanges(ErrorCode.INSUFFICIENT_STOCK, "P1",
                List.of(new CartLine("P3", 1), new CartLine("P1", 3)), "S1");
        assertRejectedWithoutChanges(ErrorCode.INSUFFICIENT_STOCK, "P2", List.of(new CartLine("P2", 1)), "S1");
    }

    @Test
    void rejectsUnknownStartedAndFullSlots() {
        assertRejectedWithoutChanges(ErrorCode.SLOT_UNAVAILABLE, "S9", List.of(new CartLine("P3", 1)), "S9");
        assertRejectedWithoutChanges(ErrorCode.SLOT_UNAVAILABLE, "S0", List.of(new CartLine("P3", 1)), "S0");
        assertRejectedWithoutChanges(ErrorCode.SLOT_UNAVAILABLE, "S2", List.of(new CartLine("P3", 1)), "S2");
    }

    /** Regression for #44: SR-06 lead time is rechecked with the server clock at placement. */
    @Test
    void rejectsSlotsStartingLessThanOneHourFromNow() {
        assertRejectedWithoutChanges(ErrorCode.SLOT_UNAVAILABLE, "S3", List.of(new CartLine("P3", 1)), "S3");
        assertRejectedWithoutChanges(ErrorCode.SLOT_UNAVAILABLE, "S4", List.of(new CartLine("P3", 1)), "S4");
        assertEquals(0, store.slotUsage("S3"));
        assertEquals(0, store.slotUsage("S4"));
    }

    @Test
    void acceptsASlotStartingExactlyOneHourFromNow() {
        assertEquals(NOW.plusSeconds(3600), FUTURE.start(), "S1 starts exactly at the lead-time boundary");

        Order order = placed(placement.place("c", List.of(new CartLine("P3", 1)), "S1", CONTACT));

        assertEquals("S1", order.slotId());
        assertEquals(1, store.slotUsage("S1"));
    }

    @Test
    void rechecksTheLeadTimeForASlotThatWasBookableEarlier() {
        Clock earlier = Clock.fixed(NOW.minusSeconds(1800), ZoneOffset.UTC);
        placed(new OrderPlacement(CATALOGUE, store, earlier).place("a", List.of(new CartLine("P3", 1)), "S3", CONTACT));

        assertRejectedWithoutChanges(ErrorCode.SLOT_UNAVAILABLE, "S3", List.of(new CartLine("P3", 1)), "S3");
        assertEquals(1, store.slotUsage("S3"));
    }

    /** Regression for #47: the Istanbul calendar horizon is rechecked at placement for stored slots. */
    @Test
    void acceptsASlotOnTheLastDayOfTheBookingHorizon() {
        Order order = placed(placement.place("c", List.of(new CartLine("P3", 1)), "S-20261212-19", CONTACT));

        assertEquals("S-20261212-19", order.slotId());
        assertEquals(1, store.slotUsage("S-20261212-19"));
    }

    @Test
    void rejectsStoredSlotsAfterTheLastDayOfTheBookingHorizon() {
        assertRejectedWithoutChanges(ErrorCode.SLOT_UNAVAILABLE, "S-20261213-12",
                List.of(new CartLine("P3", 1)), "S-20261213-12");
        assertRejectedWithoutChanges(ErrorCode.SLOT_UNAVAILABLE, "S-20261213-00",
                List.of(new CartLine("P3", 1)), "S-20261213-00");
        assertEquals(0, store.slotUsage("S-20261213-12"));
        assertEquals(0, store.slotUsage("S-20261213-00"));
    }

    @Test
    void rechecksTheHorizonWithTheServerClockAtPlacement() {
        // On 11 December the 13 December slot is inside the horizon; on 10 December it is not.
        Clock nextDay = Clock.fixed(NOW.plusSeconds(24 * 3600), ZoneOffset.UTC);
        placed(new OrderPlacement(CATALOGUE, store, nextDay).place("a", List.of(new CartLine("P3", 1)), "S-20261213-12", CONTACT));

        assertRejectedWithoutChanges(ErrorCode.SLOT_UNAVAILABLE, "S-20261213-12",
                List.of(new CartLine("P3", 1)), "S-20261213-12");
        assertEquals(1, store.slotUsage("S-20261213-12"));
    }

    @Test
    void rejectsTheOrderThatWouldExceedSlotCapacityWithoutTouchingStock() {
        placed(placement.place("a", List.of(new CartLine("P3", 1)), "S1", CONTACT));
        placed(placement.place("b", List.of(new CartLine("P3", 1)), "S1", CONTACT));

        assertRejectedWithoutChanges(ErrorCode.SLOT_UNAVAILABLE, "S1", List.of(new CartLine("P3", 5)), "S1");
        assertEquals(18, store.availableStock("P3"));
    }

    // SR-13 details list (docs/ORDERS_API.md in #46 at acc4f25): every affected product, in contract order.

    @Test
    void namesEveryUnknownProductOnceInCartOrder() {
        assertDetailsWithoutChanges(List.of("UNKNOWN_PRODUCT:P9", "UNKNOWN_PRODUCT:P8"),
                List.of(new CartLine("P9", 1), new CartLine("P3", 1), new CartLine("P8", 2), new CartLine("P9", 1)),
                "S1");
    }

    @Test
    void identifiesALineWithoutAProductIdByItsZeroBasedIndex() {
        assertDetailsWithoutChanges(List.of("UNKNOWN_PRODUCT:#1", "UNKNOWN_PRODUCT:P9"),
                List.of(new CartLine("P3", 1), new CartLine(null, 1), new CartLine("P9", 1)), "S1");
    }

    @Test
    void reportsUnknownProductsBeforeInvalidQuantities() {
        assertDetailsWithoutChanges(List.of("UNKNOWN_PRODUCT:P9", "INVALID_QUANTITY:P3", "INVALID_QUANTITY:P1"),
                List.of(new CartLine("P3", 6), new CartLine("P9", 1), new CartLine("P1", 0)), "S1");
    }

    @Test
    void reportsAProductWhoseLinesExceedTheCapOnlyOnce() {
        assertDetailsWithoutChanges(List.of("INVALID_QUANTITY:P3"),
                List.of(new CartLine("P3", 3), new CartLine("P3", 3), new CartLine("P3", 6)), "S1");
    }

    @Test
    void ordersQuantityProblemsByEachProductsFirstLine() {
        // P3's first line is valid; its total only goes over 5 on the third line, after P1's bad line.
        assertDetailsWithoutChanges(List.of("INVALID_QUANTITY:P3", "INVALID_QUANTITY:P1"),
                List.of(new CartLine("P3", 3), new CartLine("P1", 0), new CartLine("P3", 3)), "S1");
    }

    @Test
    void rejectsAMissingSlotWithAMessageAskingForOne() {
        PlacementResult.Rejected rejected = assertInstanceOf(PlacementResult.Rejected.class,
                placement.place("customer", List.of(new CartLine("P3", 1)), null, CONTACT));

        assertEquals(List.of("SLOT_UNAVAILABLE:null"), rejected.details().stream().map(OrderPlacementContract::key).toList());
        assertEquals("Choose a delivery slot.", rejected.reason());
    }

    @Test
    void namesEveryProductWithInsufficientStockInCartOrder() {
        assertDetailsWithoutChanges(List.of("INSUFFICIENT_STOCK:P1", "INSUFFICIENT_STOCK:P2"),
                List.of(new CartLine("P1", 3), new CartLine("P3", 1), new CartLine("P2", 1)), "S1");
    }

    @Test
    void checksStockOnlyForProductsThatPassTheProductAndQuantityChecks() {
        // P2 has no stock, so it fails on stock even though P1 fails earlier on its quantity.
        assertDetailsWithoutChanges(List.of("INVALID_QUANTITY:P1", "INSUFFICIENT_STOCK:P2"),
                List.of(new CartLine("P1", 9), new CartLine("P2", 1)), "S1");
    }

    // The slot is evaluated even when product lines fail, and reported after them (#46 at acc4f25).

    @Test
    void reportsAnUnavailableSlotTogetherWithAnUnknownProduct() {
        assertDetailsWithoutChanges(List.of("UNKNOWN_PRODUCT:P9", "SLOT_UNAVAILABLE:S2"),
                List.of(new CartLine("P9", 1), new CartLine("P3", 1)), "S2");
    }

    @Test
    void reportsStockProblemsAndAFullSlotInOneResponse() {
        assertDetailsWithoutChanges(List.of("INSUFFICIENT_STOCK:P1", "INSUFFICIENT_STOCK:P2", "SLOT_UNAVAILABLE:S2"),
                List.of(new CartLine("P1", 3), new CartLine("P2", 1)), "S2");
    }

    @Test
    void reportsAllFourCodesInContractOrder() {
        assertDetailsWithoutChanges(List.of("UNKNOWN_PRODUCT:P9", "INVALID_QUANTITY:P3", "INSUFFICIENT_STOCK:P1",
                        "SLOT_UNAVAILABLE:S0"),
                List.of(new CartLine("P1", 3), new CartLine("P3", 6), new CartLine("P9", 1)), "S0");
    }

    @Test
    void reportsAnUnknownSlotAfterAnInvalidQuantity() {
        assertDetailsWithoutChanges(List.of("INVALID_QUANTITY:P3", "SLOT_UNAVAILABLE:S9"),
                List.of(new CartLine("P3", 0)), "S9");
    }

    @Test
    void reportsTooCloseAndTooFarSlotsWithProductProblems() {
        assertDetailsWithoutChanges(List.of("INSUFFICIENT_STOCK:P2", "SLOT_UNAVAILABLE:S3"),
                List.of(new CartLine("P2", 1)), "S3");
        assertDetailsWithoutChanges(List.of("INSUFFICIENT_STOCK:P2", "SLOT_UNAVAILABLE:S-20261213-12"),
                List.of(new CartLine("P2", 1)), "S-20261213-12");
    }

    /** Minimal reading of an open contract point: an empty cart is rejected on its own. */
    @Test
    void rejectsAnEmptyCartWithoutEvaluatingTheSlot() {
        assertDetailsWithoutChanges(List.of("INVALID_CART:null"), List.of(), "S2");
    }

    // SR-15: a non-blank delivery address and phone. Reported after product and slot details
    // (minimal reading: the contract's order list does not place INVALID_DELIVERY_DETAILS).

    @Test
    void rejectsAMissingOrBlankDeliveryAddressAndPhone() {
        List<CartLine> cart = List.of(new CartLine("P3", 1));
        assertDetailsWithoutChanges(List.of("INVALID_DELIVERY_DETAILS:deliveryAddress"), cart, "S1",
                new DeliveryContact("  ", "0000000000"));
        assertDetailsWithoutChanges(List.of("INVALID_DELIVERY_DETAILS:deliveryPhone"), cart, "S1",
                new DeliveryContact("Demo Mahallesi 1", null));
        assertDetailsWithoutChanges(List.of("INVALID_DELIVERY_DETAILS:deliveryAddress",
                "INVALID_DELIVERY_DETAILS:deliveryPhone"), cart, "S1", null);
    }

    @Test
    void reportsDeliveryDetailsAfterProductAndSlotProblems() {
        assertDetailsWithoutChanges(List.of("INSUFFICIENT_STOCK:P2", "SLOT_UNAVAILABLE:S2",
                        "INVALID_DELIVERY_DETAILS:deliveryPhone"),
                List.of(new CartLine("P2", 1)), "S2", new DeliveryContact("Demo Mahallesi 1", ""));
    }

    @Test
    void namesTheCatalogueProductInItsDetailMessage() {
        PlacementResult.Rejected rejected = assertInstanceOf(PlacementResult.Rejected.class,
                placement.place("customer", List.of(new CartLine("P1", 3)), "S1", CONTACT));

        assertTrue(rejected.details().get(0).message().contains("Milk"), rejected.details().get(0).message());
    }

    @Test
    void requiresAVerifiedOwner() {
        assertThrows(IllegalArgumentException.class,
                () -> placement.place(" ", List.of(new CartLine("P3", 1)), "S1", CONTACT));
    }

    private void assertRejectedWithoutChanges(ErrorCode code, String subject, List<CartLine> cart, String slotId) {
        ReservationStore.Snapshot before = store.snapshot();

        PlacementResult result = placement.place("customer", cart, slotId, CONTACT);

        PlacementResult.Rejected rejected = assertInstanceOf(PlacementResult.Rejected.class, result);
        assertEquals(code, rejected.code());
        assertEquals(subject, rejected.subject());
        assertTrue(!rejected.reason().isBlank());
        assertEquals(before, store.snapshot());
    }

    /** Compares details as CODE:subject, where an item index is written as #index. */
    private void assertDetailsWithoutChanges(List<String> expected, List<CartLine> cart, String slotId) {
        assertDetailsWithoutChanges(expected, cart, slotId, CONTACT);
    }

    private void assertDetailsWithoutChanges(List<String> expected, List<CartLine> cart, String slotId,
                                             DeliveryContact contact) {
        ReservationStore.Snapshot before = store.snapshot();

        PlacementResult.Rejected rejected = assertInstanceOf(PlacementResult.Rejected.class,
                placement.place("customer", cart, slotId, contact));

        assertEquals(expected, rejected.details().stream().map(OrderPlacementContract::key).toList());
        assertEquals(rejected.details().get(0).code(), rejected.code());
        rejected.details().forEach(d -> assertTrue(!d.message().isBlank(), d::toString));
        assertEquals(before, store.snapshot());
    }

    static String key(PlacementResult.Detail detail) {
        String subject = detail.itemIndex() != null ? "#" + detail.itemIndex() : detail.subject();
        return detail.code() + ":" + subject;
    }

    static Order placed(PlacementResult result) {
        return assertInstanceOf(PlacementResult.Placed.class, result, () -> "Expected success but got " + result).order();
    }
}
