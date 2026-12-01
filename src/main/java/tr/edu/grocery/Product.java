package tr.edu.grocery;

/**
 * A seeded catalogue product. Prices use integer minor units of the catalogue currency.
 * {@code availableStock} stays on the server; the public catalogue only exposes {@link #inStock()}.
 */
public record Product(String productId, String name, long unitPriceMinor, int availableStock) {
    public boolean inStock() {
        return availableStock > 0;
    }
}
