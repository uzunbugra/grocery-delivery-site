package tr.edu.grocery;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.ToIntFunction;
import java.util.function.Consumer;

/**
 * Bookable delivery windows (SRS A3, SR-06): one-hour windows from 10:00 to 20:00 in
 * Europe/Istanbul for today and the next 2 days, starting at least one hour after now.
 * CR-02: capacity is 3 for 17:00–20:00, otherwise 4 active orders per window.
 */
final class SlotSchedule {
    static final ZoneId ZONE = ZoneId.of("Europe/Istanbul");
    static final int FIRST_HOUR = 10;
    static final int LAST_HOUR = 20;
    static final int BOOKING_DAYS = 3;
    static final Duration LEAD_TIME = Duration.ofHours(1);
    static final int DAY_CAPACITY = 4;
    static final int EVENING_CAPACITY = 3;

    private static final DateTimeFormatter ID_DATE = DateTimeFormatter.BASIC_ISO_DATE;
    private static final DateTimeFormatter API_TIME = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    /** A bookable window and whether it still has a free place. */
    record Offer(DeliverySlot slot, boolean available) {
    }

    private final Clock clock;
    private final ToIntFunction<String> usage;
    private final Consumer<List<DeliverySlot>> synchronize;

    /**
     * @param usage active orders per slot ID; until placement (GDS-09) is integrated this is the
     *              reservation store's slot usage, or 0 for every slot.
     */
    SlotSchedule(Clock clock, ToIntFunction<String> usage) {
        this(clock, usage, slots -> { });
    }

    /** Persist the offered windows before reading their current usage. */
    SlotSchedule(Clock clock, ToIntFunction<String> usage, Consumer<List<DeliverySlot>> synchronize) {
        this.synchronize = Objects.requireNonNull(synchronize, "synchronize");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.usage = Objects.requireNonNull(usage, "usage");
    }

    /** Stable ID of the window starting at {@code hour}:00 on {@code date}, e.g. S-20261203-14. */
    static String slotId(LocalDate date, int hour) {
        return String.format("S-%s-%02d", date.format(ID_DATE), hour);
    }

    /** Windows a customer may book now, in start order. Recomputed from the clock on every call. */
    List<DeliverySlot> bookableWindows() {
        Instant now = clock.instant();
        Instant earliestStart = now.plus(LEAD_TIME);
        LocalDate today = now.atZone(ZONE).toLocalDate();
        List<DeliverySlot> slots = new ArrayList<>();
        for (int day = 0; day < BOOKING_DAYS; day++) {
            LocalDate date = today.plusDays(day);
            for (int hour = FIRST_HOUR; hour < LAST_HOUR; hour++) {
                Instant start = date.atTime(hour, 0).atZone(ZONE).toInstant();
                if (!start.isBefore(earliestStart)) {
                    slots.add(new DeliverySlot(slotId(date, hour), start, start.plus(Duration.ofHours(1)),
                            hour >= 17 ? EVENING_CAPACITY : DAY_CAPACITY));
                }
            }
        }
        return slots;
    }

    /** Bookable windows with availability; a window is full once its usage reaches capacity. */
    List<Offer> offers() {
        List<Offer> offers = new ArrayList<>();
        List<DeliverySlot> windows = bookableWindows();
        synchronize.accept(windows);
        for (DeliverySlot slot : windows) {
            offers.add(new Offer(slot, usage.applyAsInt(slot.slotId()) < slot.capacity()));
        }
        return offers;
    }

    /** Body of GET /api/slots. Capacity and usage counts are not exposed. */
    String toJson() {
        StringBuilder json = new StringBuilder("{\"timeZone\":");
        Json.appendString(json, ZONE.getId()).append(",\"slots\":[");
        List<Offer> offers = offers();
        for (int i = 0; i < offers.size(); i++) {
            DeliverySlot slot = offers.get(i).slot();
            if (i > 0) {
                json.append(',');
            }
            json.append("{\"slotId\":");
            Json.appendString(json, slot.slotId()).append(",\"start\":");
            Json.appendString(json, local(slot.start())).append(",\"end\":");
            Json.appendString(json, local(slot.end())).append(",\"available\":")
                    .append(offers.get(i).available()).append('}');
        }
        return json.append("]}").toString();
    }

    private static String local(Instant instant) {
        return ZonedDateTime.ofInstant(instant, ZONE).toOffsetDateTime().format(API_TIME);
    }
}
