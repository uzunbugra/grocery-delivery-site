package tr.edu.grocery;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** An immutable, ordered product catalogue priced in a single currency (SRS A8). */
public record Catalogue(String currency, List<Product> products) {
    static final String DEFAULT_CURRENCY = "TRY";
    static final String SEED_RESOURCE = "/seed/products.csv";
    private static final String HEADER = "productId,name,unitPriceMinor,availableStock";

    public Catalogue {
        if (currency == null || !currency.matches("[A-Z]{3}")) {
            throw new IllegalArgumentException("Currency must be a three-letter ISO 4217 code");
        }
        products = List.copyOf(products);
        Set<String> ids = new HashSet<>();
        for (Product product : products) {
            if (!ids.add(product.productId())) {
                throw new IllegalArgumentException("Duplicate product ID " + product.productId());
            }
        }
    }

    /** The packaged synthetic seed. */
    public static Catalogue seeded() {
        return seeded(DEFAULT_CURRENCY);
    }

    static Catalogue seeded(String currency) {
        InputStream input = Catalogue.class.getResourceAsStream(SEED_RESOURCE);
        if (input == null) {
            throw new IllegalStateException("Packaged catalogue seed is missing");
        }
        try (Reader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            return parse(reader, currency);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Uses {@code CATALOGUE_SEED_FILE} when set, otherwise the packaged seed.
     * {@code CATALOGUE_CURRENCY} overrides the default currency.
     */
    static Catalogue fromEnvironment(Map<String, String> env) {
        String currency = env.getOrDefault("CATALOGUE_CURRENCY", DEFAULT_CURRENCY);
        String seedFile = env.get("CATALOGUE_SEED_FILE");
        if (seedFile == null || seedFile.isBlank()) {
            return seeded(currency);
        }
        try (Reader reader = Files.newBufferedReader(Path.of(seedFile), StandardCharsets.UTF_8)) {
            return parse(reader, currency);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read catalogue seed " + seedFile, e);
        }
    }

    /**
     * Reads {@code productId,name,unitPriceMinor,availableStock} rows. The header row,
     * blank lines and lines starting with {@code #} are ignored.
     */
    public static Catalogue parse(Reader seed, String currency) {
        List<Product> products = new ArrayList<>();
        try {
            BufferedReader reader = new BufferedReader(seed);
            String line;
            int lineNumber = 0;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                String row = line.strip();
                if (row.isEmpty() || row.startsWith("#") || row.equals(HEADER)) {
                    continue;
                }
                products.add(parseRow(row, lineNumber));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return new Catalogue(currency, products);
    }

    private static Product parseRow(String row, int lineNumber) {
        String[] fields = row.split(",", -1);
        if (fields.length != 4) {
            throw new IllegalArgumentException("Seed line " + lineNumber + " must have 4 fields");
        }
        try {
            return new Product(fields[0], fields[1],
                    Long.parseLong(fields[2].strip()), Integer.parseInt(fields[3].strip()));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Seed line " + lineNumber + " has a non-integer number", e);
        }
    }

    /**
     * The same products with available stock taken from {@code levels}. A product missing from
     * {@code levels} is treated as out of stock, so the catalogue never over-reports availability.
     */
    public Catalogue withStock(Map<String, Integer> levels) {
        List<Product> live = new ArrayList<>(products.size());
        for (Product product : products) {
            live.add(new Product(product.productId(), product.name(), product.unitPriceMinor(),
                    Math.max(0, levels.getOrDefault(product.productId(), 0))));
        }
        return new Catalogue(currency, live);
    }

    public Optional<Product> find(String productId) {
        return products.stream().filter(product -> product.productId().equals(productId)).findFirst();
    }

    /** Public catalogue JSON. Stock counts are hidden; only availability is shown (SRS A6). */
    public String toJson() {
        StringBuilder json = new StringBuilder("{\"currency\":");
        Json.appendString(json, currency).append(",\"products\":[");
        for (int i = 0; i < products.size(); i++) {
            if (i > 0) {
                json.append(',');
            }
            appendProduct(json, products.get(i));
        }
        return json.append("]}").toString();
    }

    private void appendProduct(StringBuilder json, Product product) {
        json.append("{\"productId\":");
        Json.appendString(json, product.productId()).append(",\"name\":");
        Json.appendString(json, product.name())
                .append(",\"unitPriceMinor\":").append(product.unitPriceMinor())
                .append(",\"currency\":");
        Json.appendString(json, currency)
                .append(",\"inStock\":").append(product.inStock()).append('}');
    }
}
