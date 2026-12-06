package tr.edu.grocery;

/** A requested cart line. Quantities are checked by {@link OrderPlacement}, not here. */
public record CartLine(String productId, int quantity) {
}
