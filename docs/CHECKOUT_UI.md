# Checkout and stale-availability recovery — GDS-11

Work item: [#11](https://github.com/uzunbugra/grocery-delivery-site/issues/11). Built on top of cart editing (GDS-05), server cart validation (GDS-07), delivery slot selection (GDS-12 [#39](https://github.com/uzunbugra/grocery-delivery-site/pull/39)), and My orders (GDS-12 [#50](https://github.com/uzunbugra/grocery-delivery-site/pull/50)), following the order API contract in [`docs/ORDERS_API.md`](ORDERS_API.md) ([#46](https://github.com/uzunbugra/grocery-delivery-site/pull/46)). Requirements: `SR-08`, `SR-09`, `SR-13`, `SR-15`, `UI-02`, `Q-04`, and `NFR-03` in [`docs/SRS.md`](SRS.md).

## Request

`POST /api/orders` with `Content-Type: application/json`, `Accept: application/json`, `cache: no-store`, `credentials: same-origin`:

```json
{
  "items": [{"productId": "P01", "quantity": 2}],
  "slotId": "S-20261209-18",
  "deliveryAddress": "Demo Mahallesi, Ornek Sokak 10, Istanbul",
  "deliveryPhone": "0500000000"
}
```

## Customer-visible states

| Situation | Display and behaviour |
| --- | --- |
| Cart empty | **Place simulated order** button is disabled. |
| Missing slot / local cart error / blank delivery contact | Submission is blocked client-side; missing fields receive `aria-invalid="true"` + `aria-describedby` alerts, and focus moves to the first problem field. |
| Request pending (`Q-04`) | `#checkout-section` sets `aria-busy="true"` and disables **Place simulated order** so double-clicks send only one `POST /api/orders`. Cart or slot edits while pending keep checkout locked until the response settles ([#54](https://github.com/uzunbugra/grocery-delivery-site/issues/54)). |
| `201 Created` (`PLACED`) | `#checkout-confirmation` (`data-checkout-status="confirmed"`) renders the reference, `Placed` status, simulated-payment notice, Istanbul slot window, submitted delivery address/phone, item lines, and server total; focuses `#checkout-confirmation`; removes only the submitted line instances (`lineId`) from the cart (preserving items added or removed and re-added after submission) and clears the submitted slot if unchanged ([#57](https://github.com/uzunbugra/grocery-delivery-site/issues/57)); refreshes `GET /api/orders` and `GET /api/slots`. |
| `422` stale availability (`SR-13`) | Cart, quantities, and delivery contact are preserved. Product/quantity/stock `details` resolve `itemIndex` and `productId` against the submitted cart snapshot (`lineId`, [#57](https://github.com/uzunbugra/grocery-delivery-site/issues/57)) and highlight matching active cart lines (`aria-invalid` + inline message) without marking replacement or freshly re-added items; `SLOT_UNAVAILABLE` shows `#slot-error` and refreshes `GET /api/slots`; `INVALID_DELIVERY_DETAILS` marks the affected contact field. Top-level summary explains the problem with a retry path, and focus moves to the first affected control. |
| `401 AUTH_REQUIRED` | Cart, slot, and delivery contact stay intact; `#checkout-error` prompts the customer to sign in. |
| Sign-out or a different customer | The confirmation, checkout messages and delivery contact are cleared, and a placement answer from the previous session is ignored. The cart stays; the order, if placed, is in its owner's **My orders**. Contact details typed before signing in are kept. |
| Lost response / `5xx` / unusable `201` (`Q-04`) | No automatic retry. Cart, slot, and delivery contact stay intact; `#checkout-error` (`data-checkout-status="unknown"`) tells the customer the outcome could not be confirmed and refreshes `GET /api/orders` so they can check **My orders** before retrying. |

## TDD evidence — 6 December 2026

Command: `node --test --test-reporter=tap frontend/tests/*.test.mjs` (Node.js v22.20.0, Windows 11).

| Stage | Commit | Result |
| --- | --- | --- |
| Red | `fec1687` | Frontend: 54 tests, 46 pass, 8 fail (all new tests in `frontend/tests/checkout.test.mjs`; `app.placeOrder is not a function`, missing `#checkout-section` / `#place-order-btn`). Includes the stale-availability `422` multi-line + slot recovery test first. |
| Green | `6e5f265` | Frontend: 54/54 pass (`home.test.mjs`, `catalogue-cart.test.mjs`, `cart-validation.test.mjs`, `slot-selection.test.mjs`, `order-details.test.mjs`, `checkout.test.mjs`). |
| Refactor | `9dbe3cf` | Extracted `renderCheckoutConfirmation()` and reused `clearCartServerErrors()` in `invalidateValidation()`; added this specification. Frontend: 54/54 pass. |
| Red (#54) | `af3ef4a` | Frontend: 55 tests, 54 pass, 1 fail (`cart and slot changes cannot unlock placement while a POST request is pending (#54)` sent 2 POSTs). |
| Green (#54) | `d4c78cb` | `clearCheckoutErrors()` preserves `pending` state across cart and slot changes. Frontend: 55/55 pass. |
| Red (#57) | `e1a62e8` | Frontend: 57 tests, 55 pass, 2 fail (deferred `201` erased post-submit item `P02`; deferred `422` `itemIndex: 0` marked replacement `P02` invalid). |
| Green (#57) | `458cb04` | Reconcile `201` and `422` `itemIndex` details against the submitted cart snapshot. Frontend: 57/57 pass. |
| Red (#57 re-add) | `370995b` | Frontend: 58 tests, 57 pass, 1 fail (`deferred 201 and 422 preserve a line removed and re-added while placement is pending (#57)` erased fresh `P01`). |
| Green (#57 re-add) | this commit | Track monotonic per-line `lineId` across `201` and `422` reconciliation. Frontend: 58/58 pass. |

Backend routes (`POST /api/orders`, sign-in) are tracked in #29 and #42; until merged onto `main`, the checkout tests exercise the contract in `docs/ORDERS_API.md` via mocked `fetchImpl`.

AI assistance: tests, implementation, and this note were drafted with AI assistance for Yusuf Eren Bozkurt; all test runs above and CI checks were actually executed.
