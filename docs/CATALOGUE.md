# Catalogue API and seed data (GDS-04)

Requirements: SR-01, UR-01 and assumptions A1, A6 and A8 in [SRS.md](SRS.md). Issue: [GDS-04](https://github.com/uzunbugra/grocery-delivery-site/issues/4).

## `GET /api/products`

Returns the whole catalogue in seed order. The response has no side effects. `inStock` reflects the stock currently stored in the database, so it changes when stock is reserved.

```http
GET /api/products HTTP/1.1

HTTP/1.1 200 OK
Content-Type: application/json; charset=utf-8

{"currency":"TRY","products":[
  {"productId":"P01","name":"Whole milk 1 L","unitPriceMinor":4250,"currency":"TRY","inStock":true},
  {"productId":"P10","name":"Black olives 500 g","unitPriceMinor":13500,"currency":"TRY","inStock":false}
]}
```

Two products are shown here. Line breaks were added for readability; the service returns compact JSON.

| Field | Type | Meaning |
| --- | --- | --- |
| `currency` | string | ISO 4217 code used by every price (A8). |
| `products[].productId` | string | Stable unique ID. Carts and orders refer to it. |
| `products[].name` | string | Display name. |
| `products[].unitPriceMinor` | integer ≥ 0 | Price in minor units. For TRY, 4250 means ₺42.50. |
| `products[].currency` | string | Repeats the catalogue currency for each product. |
| `products[].inStock` | boolean | `true` when at least one unit is available in the database (not reserved). Exact counts are not exposed (A6). |

An empty catalogue returns `{"currency":"TRY","products":[]}` with status 200. Other methods return 405 with `Allow: GET`.

## Reaching the cart on a narrow screen (GDS-24)

Up to 820 px wide, the page has one column and the cart follows all 100 products. A **Go to cart** link therefore stays at the bottom of the screen while the catalogue is in view. It shows the number of units in the cart, without lines that have an invalid quantity, and moves the view and the keyboard focus to the cart. It sits inside the catalogue section, so it does not cover the cart, checkout or My orders. Wider screens show the cart beside the catalogue and have no link. Issue: [#77](https://github.com/uzunbugra/grocery-delivery-site/issues/77).

## Seed data

The packaged seed is [`src/main/resources/seed/products.csv`](../src/main/resources/seed/products.csv). It contains 100 synthetic products, `P01` to `P100`, covering bakery, dairy and eggs, fruit and vegetables, staples, drinks and cleaning. The original P01–P20 rows are unchanged; P21–P100 extend the seed (#69). Categories group the CSV comments; the public product schema is unchanged. `P10`, `P18`, `P40`, `P60`, `P80` and `P100` are seeded out of stock. `P15` has one unit, which is useful for the GDS-09 last-unit contention test. The rows have this format:

```text
productId,name,unitPriceMinor,availableStock
```

The header, blank lines and lines starting with `#` are ignored. Names must not contain commas. The service refuses to start if a row is malformed, an ID is duplicated, or a price or stock value is negative.

Keep existing IDs stable when editing the seed, because tests and scenarios refer to them. Add new products with new IDs.

### Use another seed

| Variable | Default | Effect |
| --- | --- | --- |
| `CATALOGUE_SEED_FILE` | packaged seed | Path to a CSV file in the format above. |
| `CATALOGUE_CURRENCY` | `TRY` | Three-letter currency code for all prices. |

```sh
CATALOGUE_SEED_FILE=/path/to/products.csv java -jar target/grocery-delivery.jar
```

With Docker, mount the file and pass the variable:

```sh
docker run --rm -p 127.0.0.1:8080:8080 \
  -v "$PWD/my-seed.csv:/seed/products.csv:ro" \
  -e CATALOGUE_SEED_FILE=/seed/products.csv grocery-delivery:local
```

A seed file that contains only the header gives an empty catalogue.

### Reset

The seed is loaded into the SQLite database the first time the service starts (GDS-09, [ORDERS.md](ORDERS.md)). After that, `inStock` and cart validation read the stock stored in the database, so a restart does **not** reset stock. To reset to the seed, delete the database: remove the Docker volume, or delete `data/grocery.db` (or the file named by `DATABASE_PATH`). See [Keep data between containers](../README.md#keep-data-between-containers).

On later starts, products that are new in the seed are added with their seeded stock. Changing the price or name of an existing product takes effect on the next start, because prices and names are always read from the seed. Changing the stock of an existing product in the seed has no effect until the database is reset.

## Seed scope

- The currency is TRY (client interview Q8, SRS A8).
- The packaged seed has exactly 100 products in the six client-requested groups (interview Q1, SRS A1).
- Prices and stock values are synthetic; they are demo data, not current retail prices.

## #69 verification — 2026-12-13

The default seed now has exactly 100 unique, deterministic IDs in numeric order.
The existing P01–P20 rows (names, prices and stock) are preserved, including the
P10/P18 out-of-stock cases and the P15 last-unit fixture. New synthetic products
P21–P100 cover the six groups in SRS A1; no category field, parser change or new
dependency is needed. Prices are illustrative TRY minor units.

Executed with Java 21: `mvn -q clean verify` — 923 testcase elements, no failures,
errors or skips, including nested store contracts. Frontend:
`node --test frontend/tests/*.test.mjs` — 69 passed, none failed or skipped.
The revised size test first failed against the old seed (expected 100, got 20).
The API regression checks all 100 products and the unchanged public field set,
including absence of exact stock counts. The SQLite regression starts with the
original 20 products, reserves existing stock, reopens with all 100, checks that
old stock/orders/slot usage remain intact and new stocks are seeded, then checks
that a second reopen is idempotent. No database reset is required.

Browser check (Safari, packaged JAR, isolated SQLite, 2026-12-13): the page
announced “Catalogue loaded with 100 products”; P100 was shown as out of stock
with its Add control disabled. Added P01 and, using browser Find to reach the end
of the list, P99. Both appeared in the cart; Check cart returned “Your cart is
valid. Total: 90.50 TRY.” The existing page layout and controls support the larger
list without a frontend change. No claim of a full accessibility audit is made.

The NFR-01 benchmark fixture is deliberately retained: its fixed valid-cart mix
requires P100 in stock whereas the packaged seed includes it as an out-of-stock
example. This keeps previous measurements reproducible. Updated script fixture
compatibility checks passed: `node --test scripts/tests/*.test.mjs` — 14/14.
