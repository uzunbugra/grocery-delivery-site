package tr.edu.grocery;

import java.math.BigDecimal;
import java.util.List;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

/** Read-only cart validation against a catalogue snapshot. */
public final class CartValidator {
    public static final int MAX_QUANTITY = 5; // SRS A2: client interview 2026-12-01, Q4.
    public static final int MAX_LINES = 100;
    private CartValidator() { }
    public record Line(String productId, BigDecimal quantity) { }
    public record Item(String productId, int quantity, long lineTotalMinor) { }
    public record Error(String code, String message, String productId) { }
    public record Result(boolean valid, String currency, long totalMinor, List<Item> items, Error error) { }

    public static Result validate(Catalogue catalogue, List<Line> lines) {
        if (lines == null || lines.isEmpty() || lines.size() > MAX_LINES
                || lines.stream().anyMatch(line -> line == null)) {
            return reject(catalogue, "INVALID_CART", "Cart must contain 1 to 100 product lines", null);
        }
        // Check all IDs before quantities to keep the SRS decision-table precedence.
        for (Line line : lines) {
            if (catalogue.find(line.productId()).isEmpty()) {
                return reject(catalogue, "UNKNOWN_PRODUCT", "Product is not in the catalogue", line.productId());
            }
        }
        Map<String, Integer> quantities = new LinkedHashMap<>();
        for (Line line : lines) {
            int quantity;
            try {
                quantity = line.quantity().intValueExact();
            } catch (ArithmeticException | NullPointerException e) {
                return invalidQuantity(catalogue, line.productId());
            }
            if (quantity < 1 || quantity > MAX_QUANTITY) {
                return invalidQuantity(catalogue, line.productId());
            }
            int combined = quantities.getOrDefault(line.productId(), 0) + quantity;
            if (combined > MAX_QUANTITY) {
                return invalidQuantity(catalogue, line.productId());
            }
            quantities.put(line.productId(), combined);
        }
        List<Item> items = new ArrayList<>();
        long total = 0;
        for (var entry : quantities.entrySet()) {
            Product product = catalogue.find(entry.getKey()).orElseThrow();
            if (entry.getValue() > product.availableStock()) {
                return reject(catalogue, "INSUFFICIENT_STOCK", "Requested quantity exceeds available stock", entry.getKey());
            }
            try {
                long lineTotal = Math.multiplyExact(product.unitPriceMinor(), entry.getValue());
                total = Math.addExact(total, lineTotal);
                items.add(new Item(product.productId(), entry.getValue(), lineTotal));
            } catch (ArithmeticException e) {
                return reject(catalogue, "INVALID_CART", "Cart total exceeds the supported amount", null);
            }
        }
        return new Result(true, catalogue.currency(), total, List.copyOf(items), null);
    }

    private static Result invalidQuantity(Catalogue catalogue, String productId) {
        return reject(catalogue, "INVALID_QUANTITY", "Quantity must be an integer from 1 to " + MAX_QUANTITY + " per product", productId);
    }

    static Result reject(Catalogue catalogue, String code, String message, String productId) {
        return new Result(false, catalogue.currency(), 0, List.of(), new Error(code, message, productId));
    }
}
