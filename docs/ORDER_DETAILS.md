# My orders, order details and cancellation — GDS-12

Work item: [#12](https://github.com/uzunbugra/grocery-delivery-site/issues/12). This is the frontend part that remained after slot selection ([#39](https://github.com/uzunbugra/grocery-delivery-site/pull/39)). It follows the order API contract proposed in [docs/ORDERS_API.md](ORDERS_API.md) ([#46](https://github.com/uzunbugra/grocery-delivery-site/pull/46)), which the Product Owner and Alper approved but which is not merged yet. The routes come from GDS-09 ([#29](https://github.com/uzunbugra/grocery-delivery-site/pull/29)), GDS-10 ([#25](https://github.com/uzunbugra/grocery-delivery-site/pull/25)) and sign-in ([#42](https://github.com/uzunbugra/grocery-delivery-site/issues/42)). None of them is on `main` yet, so the tests use a mocked `fetch`.

## Requests

| Action | Request |
| --- | --- |
| Load My orders | `GET /api/orders`, `Accept: application/json`, `cache: no-store`, `credentials: same-origin` |
| Cancel | `POST /api/orders/{reference}/cancel`, empty body, same options. Sent only after the customer confirms. |

## What the customer sees

| Situation | Display |
| --- | --- |
| Each order | "Order ORD-000001", status label, "Delivery: Wednesday 9 December, 18:00–19:00", one line per item ("Apples × 2 — 85.00 TRY") and the total. Times are shown as the server sends them (Istanbul time). |
| Placed, before the cutoff (`canCancel: true`) | "Cancel by Wednesday 9 December, 17:00" and a Cancel order button named "Cancel order ORD-000001" |
| Placed, after the cutoff (RF-02) | "Online cancellation closed at 17:00. To change this order, call the store." No button. |
| Placed, window ended (FB-01) | "Placed" and "Delivery window ended". There is no Completed state. No button. |
| Cancelled (FB-02) | Stays in the list with the label "Cancelled". No button. |
| Cancel order pressed | Confirmation in the order: "Cancel order ORD-000001? This cannot be undone. …" with "Yes, cancel order" and "Keep order". Focus moves to the confirmation button; Keep order returns focus to Cancel order. |
| Confirmed | Both buttons are disabled while the request is pending, so a double click sends one request. The cancellation is reported only when the `200` body, or else the refreshed list, shows the same reference as `CANCELLED` ([#51](https://github.com/uzunbugra/grocery-delivery-site/issues/51)). Then focus moves to the order heading and "Order … was cancelled." is announced. Otherwise the unknown-outcome message below is shown. After a confirmed cancellation the delivery slots reload, so the freed window can be chosen at once ([#71](https://github.com/uzunbugra/grocery-delivery-site/issues/71), [DELIVERY_SLOTS.md](DELIVERY_SLOTS.md)). |
| `409 CANCELLATION_NOT_ALLOWED` | The server's message in an alert; the list is refreshed. |
| `404` (or `401`) on cancel | The status is not changed. The list is reloaded to check the session: `401` → the customer may have been signed out; loaded → "We could not find order …"; the reload fails → "We could not check order … because your orders could not be loaded. Use Try again below." with the Try again button (#51). |
| Network error or `5xx` on cancel | "We could not confirm the cancellation of order …. Check the status below before trying again." and the list is refreshed. A repeat cancellation is safe because the contract returns `200` for it. |
| No orders | "You have no orders yet." |
| `401` on the list | "Sign in to see your orders." |
| Sign-out ([#61](https://github.com/uzunbugra/grocery-delivery-site/issues/61)) | The list, any open cancel confirmation and any order message are cleared at once, and "Sign in to see your orders." is shown. A list or cancellation answer that arrives later for the previous customer is ignored. |
| Sign-in (#61) | My orders is loaded again for the customer who signed in. A different customer never sees the previous customer's orders. |
| Other errors or malformed answer | "We could not load your orders. Please try again." with a Try again button |

The cancel button is shown only from the server's `canCancel`, not from the browser clock (see #48 for the same issue with slots). The cancellation endpoint still rechecks the cutoff.

## Not in this increment

- The routes themselves (#29, #25, #56). Against the current `main` server, `GET /api/orders` returns `404`, so the section shows "We could not load your orders." This PR stays in draft until those routes exist.
- Placing an order and showing it in My orders right after checkout: GDS-11 (#11).

## TDD evidence — 4 December 2026

Commands: `node --test frontend/tests/*.test.mjs` (Node.js 26.14.0) and `mvn --batch-mode clean verify`, Windows 11.

| Stage | Commit | Result |
| --- | --- | --- |
| Red | `bd5ed70` | Frontend: 43 tests, 10 failures, all in `order-details.test.mjs` (`app.loadOrders is not a function`) |
| Green | `4165c15` | Frontend 43/43, Java 71/71 |
| Red (#51) | `a86cf7b` | Frontend: 46 tests, 2 failures: a `200` with `{}` announced the cancellation while the refreshed order was still Placed; a `404` with a failed recheck said the order was not found |
| Green | `19c92f3` | Frontend 46/46, Java 71/71 |
| Red (#61), 6 December | `e5eec63` | Frontend: 52 tests, 5 failures, all in `session-orders.test.mjs`: after sign-out the old order card stayed; sign-in did not reload My orders; late answers from the old session brought the order back |
| Green (#61) | `3e78667` | Frontend 52/52, Java 587/587. `session.test.mjs` now finds the sign-out request by method, because sign-in also loads My orders. |
| Red (#71), 15 December | `8f7e273` | Frontend: 74 tests, 4 failures in `cancel-slots.test.mjs`: the slots were not requested again after a confirmed cancellation |
| Green (#71) | this commit | Frontend 75/75, Java 921/921. A browser check of the first version showed that the "Loading…" text shrank the page and moved the order on screen. An added test covers this; it failed before the list was kept in place. |

Manual check in the packaged JAR on `http://localhost:8080`, with `fetch` for `/api/orders` mocked in the browser console because the route does not exist yet: three orders (placed before the cutoff, placed after the cutoff, cancelled) showed as in the table above. Cancel order opened the confirmation with focus on "Yes, cancel order", and confirming changed the order to "Cancelled". Without the mock, the section showed the load error, as expected.

AI assistance: tests, implementation and this note were drafted with AI assistance for Uğur Kurt. The test runs and the manual check above were actually executed.
