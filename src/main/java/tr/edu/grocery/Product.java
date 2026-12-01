package tr.edu.grocery;

/**
 * A seeded catalogue product. Prices use integer minor units of the catalogue currency.
 * {@code availableStock} stays on the server; the public catalogue only exposes {@link #inStock()}.
 */
public record Product(String productId, String name, long unitPriceMinor, int availableStock) {
    public Product {
        if (productId == null || productId.isBlank()) {
            throw new IllegalArgumentException("Product ID is required");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Product name is required for " + productId);
        }
        if (unitPriceMinor < 0) {
            throw new IllegalArgumentException("Price must not be negative for " + productId);
        }
        if (availableStock < 0) {
            throw new IllegalArgumentException("Stock must not be negative for " + productId);
        }
        productId = productId.strip();
        name = name.strip();
    }

    public boolean inStock() {
        return availableStock > 0;
    }
}
