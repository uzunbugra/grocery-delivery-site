package tr.edu.grocery;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** GDS-12: delivery windows from SRS A3 and SR-06 (Europe/Istanbul, UTC+3). */
class SlotScheduleTest {

    private static SlotSchedule at(String instant, Map<String, Integer> usage) {
        Clock clock = Clock.fixed(Instant.parse(instant), ZoneOffset.UTC);
        return new SlotSchedule(clock, id -> usage.getOrDefault(id, 0));
    }

    private static SlotSchedule at(String instant) {
        return at(instant, Map.of());
    }

    private static List<String> ids(List<DeliverySlot> slots) {
        return slots.stream().map(DeliverySlot::slotId).toList();
    }

    @Test
    void listsOneHourWindowsFromTenToEightForTodayAndTheNextTwoDays() {
        // 09:00 in Istanbul: every window of today is still at least one hour away.
        List<DeliverySlot> slots = at("2026-12-03T06:00:00Z").bookableWindows();

        assertEquals(30, slots.size());
        DeliverySlot first = slots.get(0);
        assertEquals("S-20261203-10", first.slotId());
        assertEquals(Instant.parse("2026-12-03T07:00:00Z"), first.start());
        assertEquals(Instant.parse("2026-12-03T08:00:00Z"), first.end());
        assertEquals(4, first.capacity());
        DeliverySlot last = slots.get(29);
        assertEquals("S-20261205-19", last.slotId());
        assertEquals(Instant.parse("2026-12-05T17:00:00Z"), last.end());
    }

    @Test
    void offersAWindowThatStartsExactlyOneHourFromNow() {
        // 13:00 in Istanbul: the 14:00 window is exactly at the lead-time boundary.
        List<String> ids = ids(at("2026-12-03T10:00:00Z").bookableWindows());

        assertEquals("S-20261203-14", ids.get(0));
        assertFalse(ids.contains("S-20261203-13"));
    }

    @Test
    void dropsAWindowThatStartsLessThanOneHourFromNow() {
        List<String> ids = ids(at("2026-12-03T10:00:01Z").bookableWindows());

        assertEquals("S-20261203-15", ids.get(0));
        assertFalse(ids.contains("S-20261203-14"));
    }

    @Test
    void afterTheLastWindowOfTodayOnlyTheNextTwoDaysRemain() {
        // 19:30 in Istanbul.
        List<String> ids = ids(at("2026-12-03T16:30:00Z").bookableWindows());

        assertEquals(20, ids.size());
        assertEquals("S-20261204-10", ids.get(0));
        assertEquals("S-20261205-19", ids.get(19));
    }

    @Test
    void usesTheIstanbulDateWhenItDiffersFromTheUtcDate() {
        // 22:30 UTC on 3 December is 01:30 on 4 December in Istanbul.
        List<String> ids = ids(at("2026-12-03T22:30:00Z").bookableWindows());

        assertEquals(30, ids.size());
        assertEquals("S-20261204-10", ids.get(0));
        assertEquals("S-20261206-19", ids.get(29));
    }

    @Test
    void aWindowIsAvailableBelowCapacityAndFullFromCapacity() {
        SlotSchedule schedule = at("2026-12-03T06:00:00Z", Map.of(
                "S-20261203-10", 3,
                "S-20261203-11", 4,
                "S-20261203-12", 5));

        Map<String, Boolean> available = new java.util.HashMap<>();
        for (SlotSchedule.Offer offer : schedule.offers()) {
            available.put(offer.slot().slotId(), offer.available());
        }

        assertEquals(30, available.size());
        assertTrue(available.get("S-20261203-10"), "3 of 4 places used: one is still free");
        assertFalse(available.get("S-20261203-11"), "4 of 4 places used: the window is full");
        assertFalse(available.get("S-20261203-12"), "usage above capacity is still full");
        assertTrue(available.get("S-20261203-13"), "an unused window is available");
    }
    @Test
    void eveningWindowsHaveThreePlacesAndOtherWindowsKeepFourAcrossAllDays() {
        List<DeliverySlot> slots = at("2026-12-03T06:00:00Z").bookableWindows();
        for (DeliverySlot slot : slots) {
            int hour = slot.start().atZone(SlotSchedule.ZONE).getHour();
            assertEquals(hour >= 17 ? 3 : 4, slot.capacity(), slot.slotId());
        }
        assertEquals(37, slots.subList(0, 10).stream().mapToInt(DeliverySlot::capacity).sum());
    }

    @Test
    void eveningIsFullAtThreeWhileSixteenOClockStillHasAPlace() {
        SlotSchedule schedule = at("2026-12-03T06:00:00Z", Map.of(
                "S-20261203-16", 3, "S-20261203-17", 2,
                "S-20261203-18", 3, "S-20261203-19", 4));
        Map<String, Boolean> offers = new java.util.HashMap<>();
        schedule.offers().forEach(o -> offers.put(o.slot().slotId(), o.available()));
        assertTrue(offers.get("S-20261203-16"));
        assertTrue(offers.get("S-20261203-17"));
        assertFalse(offers.get("S-20261203-18"));
        assertFalse(offers.get("S-20261203-19"));
    }

}
