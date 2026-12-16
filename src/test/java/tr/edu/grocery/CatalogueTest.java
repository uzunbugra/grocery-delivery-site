package tr.edu.grocery;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CatalogueTest {

    @Test
    void seededCatalogueHasOneHundredProductsWithUniqueStableIdsInOrder() {
        List<Product> products = Catalogue.seeded().products();

        assertEquals(100, products.size());
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < products.size(); i++) {
            assertEquals(String.format("P%02d", i + 1), products.get(i).productId());
            assertTrue(ids.add(products.get(i).productId()));
        }
    }

    @Test
    void seededCatalogueIsDeterministic() {
        assertEquals(Catalogue.seeded(), Catalogue.seeded());
        assertEquals(new Product("P01", "Whole milk 1 L", 4250, 25), Catalogue.seeded().products().get(0));
        assertEquals("TRY", Catalogue.seeded().currency());
    }

    @Test
    void seededCatalogueIncludesInStockAndOutOfStockProducts() {
        List<Product> products = Catalogue.seeded().products();

        assertTrue(products.stream().anyMatch(Product::inStock));
        assertTrue(products.stream().anyMatch(product -> !product.inStock()));
        assertTrue(products.stream().allMatch(product -> product.unitPriceMinor() >= 0));
    }

    @Test
    void findsProductsById() {
        Catalogue catalogue = Catalogue.seeded();

        assertEquals("P10", catalogue.find("P10").orElseThrow().productId());
        assertFalse(catalogue.find("P101").isPresent());
    }

    @Test
    void parsesSeedRowsAndIgnoresHeaderCommentsAndBlankLines() {
        String seed = """
                productId,name,unitPriceMinor,availableStock
                # synthetic test data

                A1,Apple,150,3
                B2,Bread,0,0
                """;

        Catalogue catalogue = Catalogue.parse(new StringReader(seed), "EUR");

        assertEquals("EUR", catalogue.currency());
        assertEquals(List.of(new Product("A1", "Apple", 150, 3), new Product("B2", "Bread", 0, 0)),
                catalogue.products());
    }

    @Test
    void parsesAnEmptySeedAsAnEmptyCatalogue() {
        Catalogue catalogue = Catalogue.parse(new StringReader("productId,name,unitPriceMinor,availableStock\n"), "TRY");

        assertTrue(catalogue.products().isEmpty());
    }

    @Test
    void rejectsMalformedSeedRows() {
        assertThrows(IllegalArgumentException.class,
                () -> Catalogue.parse(new StringReader("A1,Apple,150\n"), "TRY"));
        assertThrows(IllegalArgumentException.class,
                () -> Catalogue.parse(new StringReader("A1,Apple,cheap,3\n"), "TRY"));
    }

    @Test
    void rejectsDuplicateProductIds() {
        assertThrows(IllegalArgumentException.class, () -> new Catalogue("TRY",
                List.of(new Product("A1", "Apple", 150, 3), new Product("A1", "Apricot", 200, 1))));
    }

    @Test
    void rejectsInvalidProductData() {
        assertThrows(IllegalArgumentException.class, () -> new Product(" ", "Apple", 150, 3));
        assertThrows(IllegalArgumentException.class, () -> new Product("A1", "", 150, 3));
        assertThrows(IllegalArgumentException.class, () -> new Product("A1", "Apple", -1, 3));
        assertThrows(IllegalArgumentException.class, () -> new Product("A1", "Apple", 150, -1));
    }

    @Test
    void environmentCanReplaceTheSeedFileAndCurrency(@TempDir Path dir) throws Exception {
        Path empty = Files.writeString(dir.resolve("empty.csv"), "productId,name,unitPriceMinor,availableStock\n");
        Path custom = Files.writeString(dir.resolve("custom.csv"), "X1,Pear,99,2\n");

        assertEquals(Catalogue.seeded(), Catalogue.fromEnvironment(Map.of()));
        assertEquals(new Catalogue("TRY", List.of()),
                Catalogue.fromEnvironment(Map.of("CATALOGUE_SEED_FILE", empty.toString())));
        assertEquals(new Catalogue("EUR", List.of(new Product("X1", "Pear", 99, 2))),
                Catalogue.fromEnvironment(Map.of("CATALOGUE_SEED_FILE", custom.toString(),
                        "CATALOGUE_CURRENCY", "EUR")));
    }

    @Test
    void rejectsInvalidCurrencyCodes() {
        assertThrows(IllegalArgumentException.class, () -> new Catalogue("lira", List.of()));
    }
}
