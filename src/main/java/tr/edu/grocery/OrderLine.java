package tr.edu.grocery;

/** An order line with the product name and price captured at placement. */
public record OrderLine(String productId, String productNameSnapshot, int quantity, long unitPriceMinorSnapshot) {
    public long lineTotalMinor() {
        return unitPriceMinorSnapshot * quantity;
    }
}
