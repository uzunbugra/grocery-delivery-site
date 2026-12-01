# Cart validation — GDS-06

Work item: [#6](https://github.com/uzunbugra/grocery-delivery-site/issues/6). Built on the catalogue model/API from [PR #26](https://github.com/uzunbugra/grocery-delivery-site/pull/26), which was merged before this work (PR #28) merged. Requirements: proposed SRS SR-03/SR-04/SR-05 and DT-01 in [PR #21](https://github.com/uzunbugra/grocery-delivery-site/pull/21). The limit of 10 units per product is proposed assumption A2, pending client confirmation.

## Contract

`POST /api/cart/validate`, `Content-Type: application/json` (UTF-8).

```json
{"items":[{"productId":"P01","quantity":2}]}
```

An accepted request returns HTTP 200:

```json
{"valid":true,"currency":"TRY","totalMinor":8500,"items":[{"productId":"P01","quantity":2,"lineTotalMinor":8500}]}
```

Prices and totals come from the server catalogue, not client-supplied prices. The example uses the current P01 seed price of 4250 minor units. A successful result does **not** reserve stock or a delivery slot, create an order or guarantee later checkout availability. GDS-09 must revalidate against transaction-protected current stock at placement; the validator operates on the supplied immutable catalogue snapshot.

Business rejection returns HTTP 422, with an actionable error and no partial accepted items:

```json
{"valid":false,"currency":"TRY","totalMinor":0,"items":[],"error":{"code":"INSUFFICIENT_STOCK","message":"Requested quantity exceeds available stock","productId":"P01"}}
```

`error` is omitted on success. `productId` is included when known/applicable. Exact stock counts are never returned. GDS-07 can display `error.message`/`error.productId` while retaining the editable cart; frontend wiring is outside this backend PR.

| Check (in order) | Code |
| --- | --- |
| Empty cart, more than 100 lines or invalid cart structure | INVALID_CART |
| Unknown/missing/non-string product ID | UNKNOWN_PRODUCT |
| Missing/non-numeric/non-integer quantity, quantity outside 1–10, or duplicate-line aggregate above 10 | INVALID_QUANTITY |
| Aggregate quantity exceeds available stock, including out-of-stock products | INSUFFICIENT_STOCK |
| Total would overflow a signed 64-bit minor-unit amount | INVALID_CART |

All product IDs are checked before business quantity checks, then quantities before stock, matching DT-01. Duplicate lines are combined by exact product ID. Each line must itself contain a positive integer: negative duplicate lines cannot offset positive quantities. JSON strings and booleans are never coerced to numbers. Numeric 1.0/1e0 represent integer 1 and are accepted. All rejections leave the catalogue unchanged.

| Transport condition | HTTP / code |
| --- | --- |
| Malformed/empty JSON or wrong document/line shape | 400 / INVALID_CART |
| Unsupported/missing Content-Type | 415 / UNSUPPORTED_MEDIA_TYPE |
| Request exceeds 16,384 bytes | 413 / PAYLOAD_TOO_LARGE |
| Method other than POST | 405 / METHOD_NOT_ALLOWED; Allow: POST |
| Path suffix, such as /api/cart/validate/extra | 404 |

Responses use `application/json; charset=utf-8` and `Cache-Control: no-store`. Gson 2.15.0 supplies strict JSON parsing; a shaded executable JAR includes it so the existing `java -jar` and Docker commands continue working. [Gson official guide](https://github.com/google/gson/blob/main/UserGuide.md). No authentication, persistence or checkout logic is introduced.

## Reproduce

With Java 21, Maven 3.9 and Node.js available:

```bash
mvn --batch-mode clean verify
node --test frontend/tests/*.test.mjs
PORT=18087 java -jar target/grocery-delivery.jar
```

In another terminal:

```bash
bash scripts/smoke-test.sh http://127.0.0.1:18087
curl -i http://127.0.0.1:18087/api/cart/validate \
  -H 'Content-Type: application/json' \
  --data '{"items":[{"productId":"P01","quantity":2}]}'
```

## Actual TDD evidence — 1 December 2026

| Stage | Retained commit | Command/result |
| --- | --- | --- |
| Domain Red | 6c4229a | `mvn -B -Dtest=CartValidatorTest test`: 16 cases, 12 assertion failures, 0 errors; stub rejects every cart. |
| Domain Green | e2c7ddb | Same focused command: 16 cases passed. |
| HTTP Red | b4f7e2c | `mvn -B -Dtest=CartApiTest test`: 23 cases, 23 failures; endpoint not registered yet. |
| HTTP Green | d955ddf | `mvn -B clean verify`: all 59 Java cases passed (4 scaffold, 11 catalogue domain, 5 catalogue API, 16 cart domain, 23 cart API). |
| Refactor | ec09e3a | Shared API/domain failure-result construction; `mvn -B clean verify` still passes all 59 cases, no skipped Java cases. |

Local environment: macOS, Java 21, Maven 3.9.9. Frontend starter check: 1 passed. JaCoCo line coverage on the refactor revision: CartValidator 36/36 (100%), CartApi 53/53 (100%). These figures cover these classes only, not a completed order-placement MVP. JUnit and JaCoCo reports are generated under `target/`; CI uploads them with the workflow's backend reports.

Packaged JAR verification on port 18087: homepage/health smoke check passed; P01 quantity 1 returned 200 and server total 4250; fractional quantity returned 422/INVALID_QUANTITY; catalogue JSON was identical before/after success and rejection. The process was stopped after verification. Docker image build was not run locally.

AI tools assisted with drafting; the test runs and JAR checks above were actually executed. Peer review remains required.
