package tr.edu.grocery;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Places an order and reserves its stock and one slot place in a single transaction (SR-07, SR-08).
 * Rule order follows decision table DT-01: empty cart, unknown IDs, quantities, then stock; the slot
 * is checked inside the same transaction. A rejection names every affected product (SR-13) and
 * commits nothing.
 */
public final class OrderPlacement {
    /** One source for the per-product cap so placement and cart validation cannot drift (CR-01, #35). */
    static final int MAX_QUANTITY = CartValidator.MAX_QUANTITY;
    /**
     * A slot can be booked only if it starts at least this long after the server time at placement
     * (SR-06, A3, #44). The same rule decides which windows are offered (GDS-12, #39).
     */
    static final Duration LEAD_TIME = Duration.ofHours(1);
    /** Slot dates are Europe/Istanbul calendar days (SRS A3). */
    static final ZoneId ZONE = ZoneId.of("Europe/Istanbul");
    /** Bookable days: today and the next 2 days in {@link #ZONE} (SR-06, #47). */
    static final int BOOKING_DAYS = 3;

    private final Catalogue catalogue;
    private final ReservationStore store;
    private final Clock clock;

    public OrderPlacement(Catalogue catalogue, ReservationStore store, Clock clock) {
        this.catalogue = Objects.requireNonNull(catalogue);
        this.store = Objects.requireNonNull(store);
        this.clock = Objects.requireNonNull(clock);
    }

    /**
     * @param ownerId verified caller identity supplied by the server, never by the request body (Q-06)
     */
    public PlacementResult place(String ownerId, List<CartLine> cart, String slotId, DeliveryContact contact) {
        if (ownerId == null || ownerId.isBlank()) {
            throw new IllegalArgumentException("A verified owner is required to place an order");
        }
        if (cart == null || cart.isEmpty()) {
            return new PlacementResult.Rejected(List.of(
                    PlacementResult.Detail.cart(ErrorCode.INVALID_CART, "The cart is empty.")));
        }
        CartCheck check = checkCart(cart);
        // Checking and reserving share one transaction, so no other placement can change stock or
        // slot usage between them (SR-07).
        return store.inTransaction(tx -> {
            List<PlacementResult.Detail> problems = new ArrayList<>(check.problems());
            problems.addAll(stockProblems(tx, check.quantities()));
            SlotCheck slot = checkSlot(tx, slotId);
            if (slot.problem() != null) {
                problems.add(slot.problem());
            }
            problems.addAll(contactProblems(contact));
            if (!problems.isEmpty()) {
                tx.setRollbackOnly();
                return new PlacementResult.Rejected(problems);
            }
            return reserve(tx, ownerId, check.quantities(), slot.slot(), contact);
        });
    }

    /**
     * Products that passed the product and quantity checks, aggregated in cart order, and the
     * problems found so far (unknown products, then invalid quantities).
     */
    private record CartCheck(Map<String, Integer> quantities, List<PlacementResult.Detail> problems) {
    }

    /** Read-only rules D2-D3 that need no stored state. Each product is reported at most once. */
    private CartCheck checkCart(List<CartLine> cart) {
        List<PlacementResult.Detail> unknown = new ArrayList<>();
        Set<String> unknownIds = new HashSet<>();
        for (int i = 0; i < cart.size(); i++) {
            CartLine line = cart.get(i);
            String id = line == null ? null : line.productId();
            if (id == null) {
                unknown.add(PlacementResult.Detail.item(ErrorCode.UNKNOWN_PRODUCT,
                        "Line " + (i + 1) + " has no product. Remove it from the cart.", i));
            } else if (catalogue.find(id).isEmpty() && unknownIds.add(id)) {
                unknown.add(PlacementResult.Detail.product(ErrorCode.UNKNOWN_PRODUCT,
                        "Product " + id + " is no longer sold. Remove it from the cart.", id));
            }
        }
        // Each line is range-checked before it is added, so the running sum never exceeds
        // 2 * MAX_QUANTITY and cannot overflow (#37).
        Map<String, Integer> quantities = new LinkedHashMap<>();
        Set<String> firstSeen = new LinkedHashSet<>();
        Set<String> invalidIds = new HashSet<>();
        for (CartLine line : cart) {
            if (line == null || line.productId() == null || unknownIds.contains(line.productId())) {
                continue;
            }
            String id = line.productId();
            firstSeen.add(id);
            int quantity = line.quantity();
            int combined = quantities.getOrDefault(id, 0) + quantity;
            if (quantity < 1 || quantity > MAX_QUANTITY || combined > MAX_QUANTITY) {
                invalidIds.add(id);
            }
            if (!invalidIds.contains(id)) {
                quantities.put(id, combined);
            }
        }
        List<PlacementResult.Detail> problems = new ArrayList<>(unknown);
        // Like the other codes, quantity problems follow each product's first line in the cart.
        for (String id : firstSeen) {
            if (invalidIds.contains(id)) {
                quantities.remove(id);
                problems.add(invalidQuantity(id));
            }
        }
        return new CartCheck(quantities, problems);
    }

    private List<PlacementResult.Detail> stockProblems(ReservationStore.StoreTransaction tx,
                                                       Map<String, Integer> quantities) {
        List<PlacementResult.Detail> problems = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : quantities.entrySet()) {
            int available = tx.availableStock(entry.getKey());
            if (entry.getValue() > available) {
                problems.add(PlacementResult.Detail.product(ErrorCode.INSUFFICIENT_STOCK,
                        "Only " + available + " of " + name(entry.getKey())
                                + " can be ordered now. Reduce or remove it.", entry.getKey()));
            }
        }
        return problems;
    }

    private String name(String productId) {
        return catalogue.find(productId).map(Product::name).orElse("product " + productId);
    }

    /** SR-15: both delivery fields are required and must not be blank. */
    private static List<PlacementResult.Detail> contactProblems(DeliveryContact contact) {
        List<PlacementResult.Detail> problems = new ArrayList<>();
        if (contact == null || contact.address() == null || contact.address().isBlank()) {
            problems.add(PlacementResult.Detail.field(ErrorCode.INVALID_DELIVERY_DETAILS,
                    "Enter the delivery address.", "deliveryAddress"));
        }
        if (contact == null || contact.phone() == null || contact.phone().isBlank()) {
            problems.add(PlacementResult.Detail.field(ErrorCode.INVALID_DELIVERY_DETAILS,
                    "Enter a phone number for the delivery.", "deliveryPhone"));
        }
        return problems;
    }

    /** Either the bookable slot or the reason it cannot be booked now. */
    private record SlotCheck(DeliverySlot slot, PlacementResult.Detail problem) {
    }

    /** SR-06 and SR-07 slot rules, rechecked with the server clock inside the transaction. */
    private SlotCheck checkSlot(ReservationStore.StoreTransaction tx, String slotId) {
        Instant now = clock.instant();
        if (slotId == null || slotId.isBlank()) {
            return slotProblem(slotId, "Choose a delivery slot.");
        }
        DeliverySlot slot = tx.slot(slotId).orElse(null);
        if (slot == null) {
            return slotProblem(slotId, "Delivery slot " + slotId + " does not exist. Choose another slot.");
        }
        if (!now.isBefore(slot.start())) {
            return slotProblem(slotId, "Delivery slot " + slotId + " has already started. Choose another slot.");
        }
        if (slot.start().isBefore(now.plus(LEAD_TIME))) {
            return slotProblem(slotId, "Delivery slot " + slotId
                    + " starts in less than one hour and can no longer be booked. Choose another slot.");
        }
        LocalDate lastBookableDay = now.atZone(ZONE).toLocalDate().plusDays(BOOKING_DAYS - 1);
        if (slot.start().atZone(ZONE).toLocalDate().isAfter(lastBookableDay)) {
            return slotProblem(slotId, "Delivery slot " + slotId
                    + " is after the booking period of today and the next 2 days. Choose another slot.");
        }
        if (tx.slotUsage(slotId) >= slot.capacity()) {
            return slotProblem(slotId, "Delivery slot " + slotId + " is full. Choose another slot.");
        }
        return new SlotCheck(slot, null);
    }

    private static SlotCheck slotProblem(String slotId, String message) {
        return new SlotCheck(null, PlacementResult.Detail.slot(ErrorCode.SLOT_UNAVAILABLE, message, slotId));
    }

    /** Reserves stock and one slot place and saves the order. All checks have passed. */
    private PlacementResult reserve(ReservationStore.StoreTransaction tx, String ownerId,
                                    Map<String, Integer> quantities, DeliverySlot slot,
                                    DeliveryContact contact) {
        String slotId = slot.slotId();
        List<OrderLine> lines = new ArrayList<>();
        long total = 0;
        for (Map.Entry<String, Integer> entry : quantities.entrySet()) {
            Product product = catalogue.find(entry.getKey()).orElseThrow();
            OrderLine line = new OrderLine(product.productId(), product.name(), entry.getValue(),
                    product.unitPriceMinor());
            tx.reserveStock(product.productId(), entry.getValue());
            lines.add(line);
            total = Math.addExact(total, line.lineTotalMinor());
        }
        tx.reserveSlot(slotId);
        // Millisecond precision: what the API shows and what every store keeps exactly.
        Instant createdAt = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        Order order = new Order(tx.nextReference(), ownerId, slotId, slot.start(), slot.end(), createdAt, contact,
                lines, total,
                catalogue.currency(), Order.Status.PLACED);
        tx.saveOrder(order);
        return new PlacementResult.Placed(order);
    }

    private PlacementResult.Detail invalidQuantity(String productId) {
        return PlacementResult.Detail.product(ErrorCode.INVALID_QUANTITY, "The quantity of " + name(productId)
                + " must be a whole number from 1 to " + MAX_QUANTITY + ".", productId);
    }

}
