package tr.edu.grocery;

import java.math.BigDecimal;
import java.util.List;

/** Read-only cart validation against a catalogue snapshot. */
public final class CartValidator {
    private CartValidator() { }
    public record Line(String productId, BigDecimal quantity) { }
    public record Item(String productId, int quantity, long lineTotalMinor) { }
    public record Error(String code, String message, String productId) { }
    public record Result(boolean valid, String currency, long totalMinor, List<Item> items, Error error) { }

    public static Result validate(Catalogue catalogue, List<Line> lines) {
        return new Result(false, catalogue.currency(), 0, List.of(),
                new Error("INVALID_CART", "Cart is invalid", null));
    }
}
