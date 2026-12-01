package tr.edu.grocery;

import java.io.Reader;
import java.util.List;
import java.util.Optional;

/** Red-phase stub for GDS-04. */
public record Catalogue(String currency, List<Product> products) {
    public static Catalogue seeded() {
        return new Catalogue("", List.of());
    }

    public static Catalogue parse(Reader seed, String currency) {
        return new Catalogue(currency, List.of());
    }

    public Optional<Product> find(String productId) {
        return Optional.empty();
    }
}
