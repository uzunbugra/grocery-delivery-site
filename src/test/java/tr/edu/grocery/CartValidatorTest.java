package tr.edu.grocery;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class CartValidatorTest {
    private final Catalogue catalogue = new Catalogue("TRY", List.of(
            new Product("P1", "Apple", 250, 8), new Product("P2", "Milk", 500, 0)));

    private CartValidator.Line line(String id, String quantity) {
        return new CartValidator.Line(id, quantity == null ? null : new BigDecimal(quantity));
    }

    @Test void acceptsStockBoundaryAndComputesServerTotalWithoutChangingStock() {
        var before = catalogue.products();
        var result = CartValidator.validate(catalogue, List.of(line("P1", "8")));
        assertTrue(result.valid());
        assertEquals(2000, result.totalMinor());
        assertEquals("TRY", result.currency());
        assertEquals(List.of(new CartValidator.Item("P1", 8, 2000)), result.items());
        assertNull(result.error());
        assertEquals(before, catalogue.products());
        assertEquals(8, catalogue.find("P1").orElseThrow().availableStock());
    }

    @ParameterizedTest @NullAndEmptySource
    void rejectsEmptyCart(List<CartValidator.Line> lines) { assertCode("INVALID_CART", lines); }

    @ParameterizedTest @ValueSource(strings = {"0", "-1", "1.5", "11", "1e100"})
    void rejectsInvalidQuantity(String quantity) {
        assertCode("INVALID_QUANTITY", List.of(line("P1", quantity)));
    }

    @Test void rejectsMissingQuantity() { assertCode("INVALID_QUANTITY", List.of(line("P1", null))); }
    @Test void rejectsUnknownIdBeforeQuantityErrors() {
        assertCode("UNKNOWN_PRODUCT", List.of(line("P1", "0"), line("missing", "1")));
    }
    @Test void rejectsNullLine() { assertCode("INVALID_CART", Arrays.asList((CartValidator.Line) null)); }
    @Test void rejectsNullId() { assertCode("UNKNOWN_PRODUCT", List.of(line(null, "1"))); }
    @Test void rejectsInsufficientAndZeroStock() {
        assertCode("INSUFFICIENT_STOCK", List.of(line("P1", "9")));
        assertCode("INSUFFICIENT_STOCK", List.of(line("P2", "1")));
    }
    @Test void aggregatesDuplicateProductLines() {
        var result = CartValidator.validate(catalogue, List.of(line("P1", "2"), line("P1", "3")));
        assertTrue(result.valid());
        assertEquals(List.of(new CartValidator.Item("P1", 5, 1250)), result.items());
    }
    @Test void duplicatesCannotBypassStockOrQuantityLimit() {
        assertCode("INSUFFICIENT_STOCK", List.of(line("P1", "5"), line("P1", "4")));
        assertCode("INVALID_QUANTITY", List.of(line("P1", "6"), line("P1", "5")));
        assertCode("INVALID_QUANTITY", List.of(line("P1", "2"), line("P1", "-1")));
    }
    @Test void rejectsOverflowRatherThanWrappingPrice() {
        var expensive = new Catalogue("TRY", List.of(new Product("P1", "Rare", Long.MAX_VALUE, 10)));
        assertEquals("INVALID_CART", CartValidator.validate(expensive, List.of(line("P1", "2"))).error().code());
    }
    private void assertCode(String code, List<CartValidator.Line> lines) {
        var before = catalogue.products();
        var result = CartValidator.validate(catalogue, lines);
        assertFalse(result.valid());
        assertEquals(code, result.error().code());
        assertFalse(result.error().message().isBlank());
        assertEquals(0, result.totalMinor());
        assertTrue(result.items().isEmpty());
        assertEquals(before, catalogue.products());
    }
}
