package tr.edu.grocery;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Places an order and reserves its stock and one slot place in a single transaction (SR-07, SR-08).
 * Rule order follows decision table DT-01: empty cart, unknown IDs, quantities, then stock; the slot
 * is checked inside the same transaction. Any rejection commits nothing.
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
    public PlacementResult place(String ownerId, List<CartLine> cart, String slotId) {
        if (ownerId == null || ownerId.isBlank()) {
            throw new IllegalArgumentException("A verified owner is required to place an order");
        }
        CartCheck check = checkCart(cart);
        if (check.rejection() != null) {
            return check.rejection();
        }
        return store.inTransaction(tx -> {
            PlacementResult result = reserve(tx, ownerId, check.quantities(), slotId);
            if (result instanceof PlacementResult.Rejected) {
                tx.setRollbackOnly();
            }
            return result;
        });
    }

    /** Either aggregated quantities per product in cart order, or the first rule violation. */
    private record CartCheck(Map<String, Integer> quantities, PlacementResult.Rejected rejection) {
        static CartCheck rejected(PlacementResult.Rejected rejection) {
            return new CartCheck(Map.of(), rejection);
        }
    }

    /** Read-only rules D1-D3 that need no stored state. */
    private CartCheck checkCart(List<CartLine> cart) {
        if (cart == null || cart.isEmpty()) {
            return CartCheck.rejected(reject(ErrorCode.INVALID_CART, "The cart is empty.", null));
        }
        for (CartLine line : cart) {
            String id = line == null ? null : line.productId();
            if (id == null || catalogue.find(id).isEmpty()) {
                return CartCheck.rejected(
                        reject(ErrorCode.UNKNOWN_PRODUCT, "Product " + id + " is not in the catalogue.", id));
            }
        }
        // Each line is range-checked before it is added, so the running sum never exceeds
        // 2 * MAX_QUANTITY and cannot overflow (#37).
        Map<String, Integer> quantities = new LinkedHashMap<>();
        for (CartLine line : cart) {
            int quantity = line.quantity();
            if (quantity < 1 || quantity > MAX_QUANTITY) {
                return CartCheck.rejected(invalidQuantity(line.productId()));
            }
            int combined = quantities.getOrDefault(line.productId(), 0) + quantity;
            if (combined > MAX_QUANTITY) {
                return CartCheck.rejected(invalidQuantity(line.productId()));
            }
            quantities.put(line.productId(), combined);
        }
        return new CartCheck(quantities, null);
    }

    private PlacementResult reserve(ReservationStore.StoreTransaction tx, String ownerId,
                                    Map<String, Integer> quantities, String slotId) {
        Instant now = clock.instant();
        DeliverySlot slot = tx.slot(slotId).orElse(null);
        if (slot == null) {
            return reject(ErrorCode.SLOT_UNAVAILABLE, "Delivery slot " + slotId + " does not exist.", slotId);
        }
        if (!now.isBefore(slot.start())) {
            return reject(ErrorCode.SLOT_UNAVAILABLE, "Delivery slot " + slotId + " has already started.", slotId);
        }
        if (slot.start().isBefore(now.plus(LEAD_TIME))) {
            return reject(ErrorCode.SLOT_UNAVAILABLE, "Delivery slot " + slotId
                    + " starts in less than one hour and can no longer be booked.", slotId);
        }
        LocalDate lastBookableDay = now.atZone(ZONE).toLocalDate().plusDays(BOOKING_DAYS - 1);
        if (slot.start().atZone(ZONE).toLocalDate().isAfter(lastBookableDay)) {
            return reject(ErrorCode.SLOT_UNAVAILABLE, "Delivery slot " + slotId
                    + " is after the booking period of today and the next 2 days.", slotId);
        }
        for (Map.Entry<String, Integer> entry : quantities.entrySet()) {
            int available = tx.availableStock(entry.getKey());
            if (entry.getValue() > available) {
                return reject(ErrorCode.INSUFFICIENT_STOCK, "Only " + available + " of product "
                        + entry.getKey() + " can be ordered now.", entry.getKey());
            }
        }
        if (tx.slotUsage(slotId) >= slot.capacity()) {
            return reject(ErrorCode.SLOT_UNAVAILABLE, "Delivery slot " + slotId + " is full.", slotId);
        }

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
        Order order = new Order(tx.nextReference(), ownerId, slotId, slot.start(), lines, total,
                catalogue.currency(), Order.Status.PLACED);
        tx.saveOrder(order);
        return new PlacementResult.Placed(order);
    }

    private static PlacementResult.Rejected invalidQuantity(String productId) {
        return reject(ErrorCode.INVALID_QUANTITY,
                "Quantity of product " + productId + " must be a whole number from 1 to " + MAX_QUANTITY + ".",
                productId);
    }

    private static PlacementResult.Rejected reject(ErrorCode code, String reason, String subject) {
        PlacementResult.Detail detail = switch (code) {
            case SLOT_UNAVAILABLE -> PlacementResult.Detail.slot(code, reason, subject);
            case INVALID_CART -> PlacementResult.Detail.cart(code, reason);
            default -> PlacementResult.Detail.product(code, reason, subject);
        };
        return new PlacementResult.Rejected(List.of(detail));
    }
}
