# Cart validation results in the UI — GDS-07

Work item: [#7](https://github.com/uzunbugra/grocery-delivery-site/issues/7). Builds on the cart editor from GDS-05 ([PR #22](https://github.com/uzunbugra/grocery-delivery-site/pull/22)) and the validation API from GDS-06 ([CART_VALIDATION.md](CART_VALIDATION.md)). Requirements: UR-03, SR-05 and DT-01 in the [SRS](SRS.md). Client input: interview of 2026-12-01, questions 7 and 16 ([STAKEHOLDERS.md](STAKEHOLDERS.md), section 7.3).

## Behaviour

The cart has a **Check cart** button. It is disabled while the cart is empty or a check is running.

| Situation | What the customer sees |
| --- | --- |
| Check running | Button disabled, cart marked `aria-busy`, "Checking your cart…" |
| HTTP 200, valid | "Your cart is valid. Total: … Items are not reserved until you place your order." The total comes from the server. |
| HTTP 422 with a `productId` in the cart | That line is marked `aria-invalid` with an inline message linked by `aria-describedby`. The alert summary names the product. Focus moves to the quantity to correct. All quantities stay as entered and editable. |
| HTTP 422 without a known line, or `INVALID_CART` | Cart-level message in the alert summary. No line is blamed. |
| Network error, other status, invalid JSON | "We could not check your cart. Please try again." The cart is unchanged and the button can be used again. |
| A line has an invalid local quantity | Nothing is sent. The summary asks to fix the highlighted quantities and focus moves to the first one. |
| The cart changes after or during a check | The old result and line verdicts are cleared at once. An answer for an older cart is ignored. |

Messages follow the client's guidance from interview Q7: say what changed and what the customer can do.

| Code | Message |
| --- | --- |
| `INSUFFICIENT_STOCK` | The requested quantity is not available. Reduce the quantity or remove the item to continue. |
| `INVALID_QUANTITY` | Enter a whole number from 1 to 5. |
| `UNKNOWN_PRODUCT` | This product is no longer in the catalogue. Remove it to continue. |
| `INVALID_CART` | Your cart could not be checked. Add at least one product and try again. |
| Any other code | The server's `message` |

Codes never appear in the customer text. As in the GDS-05 cart, the inline error and the alert summary carry the code in a `data-error-code` attribute for tests and support.

**Quantity limit (CR-01, [#35](https://github.com/uzunbugra/grocery-delivery-site/issues/35)).** The client lowered the limit from 10 to 5 sales units per product (interview Q4, A2 changed). The backend moved to 5 in [#34](https://github.com/uzunbugra/grocery-delivery-site/pull/34) and the cart editor in [#22](https://github.com/uzunbugra/grocery-delivery-site/pull/22). This PR builds the `INVALID_QUANTITY` message from the same `MAX_QUANTITY` constant, so it now reads "1 to 5". Replaced test expectation: the `INVALID_QUANTITY` message case in `cart-validation.test.mjs` expected "1 to 10" and now expects "1 to 5".

## TDD evidence — 1 December 2026

Command: `node --test frontend/tests/*.test.mjs` (Node.js 26.14.0, Windows 11).

| Stage | Commit | Result |
| --- | --- | --- |
| Red | `434b202` | 19 tests: 9 pass (GDS-05), 10 fail. Failures are the missing feature: `cart must expose #validate-cart-btn`, `app.validateCart is not a function`. |
| Green | `044f080` | 19 tests, 19 pass. |
| Refactor | `cfe78ba` | The GDS-05 suite imports the shared harness in `frontend/tests/support/dom-harness.mjs` instead of its own copy (464 duplicated lines removed). 19 tests, 19 pass. |

Backend unchanged: `mvn --batch-mode clean verify` passed all 59 Java tests on the same revision (Java 25 runtime, Maven 3.9.16).

### Regression after merging `main` — 3 December 2026

`main` brought the limit change (#34, #22) and the `data-error-code` convention from GDS-05. After merging it, the server verdicts on a line and the cart-level server error also carry `data-error-code`. The stock-error test now checks the code attribute and that the code is not in the visible text.

- `node --test frontend/tests/*.test.mjs`: 20 tests, 20 pass.
- `mvn --batch-mode clean verify`: 63 Java tests, 0 failures, build success.

## Manual check against the real API

Packaged JAR on `http://localhost:8080`, seed catalogue, 2026-12-01:

1. Cart with Whole milk 1 L × 2 and Sunflower oil 1 L × 2 (one unit in stock). Check cart returned 422 `INSUFFICIENT_STOCK` for `P15`. Only the sunflower oil line was marked, focus moved to its quantity, and the summary named it.
2. Lowering sunflower oil to 1 cleared the error and the summary at once.
3. Check cart returned 200. The result read "Your cart is valid. Total: 210.00 TRY. Items are not reserved until you place your order."

Repeated on 2026-12-03 after merging `main`:

1. Whole milk 1 L set to 6, then Check cart: the line showed "Quantity must be between 1 and 5." and no request was sent.
2. Milk back to 2, Sunflower oil 1 L × 2, Check cart: 422 `INSUFFICIENT_STOCK` on `P15`, line and summary marked with `data-error-code="INSUFFICIENT_STOCK"`, no code in the visible text, focus on `qty-P15`.
3. Sunflower oil lowered to 1: errors cleared. Check cart: "Your cart is valid. Total: 210.00 TRY. …"

AI assistance: tests, implementation and this note were drafted with AI assistance for Uğur Kurt. The test runs and the manual check above were actually executed.
