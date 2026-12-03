# Order placement and reservations (GDS-09)

Requirements: SR-07, SR-08, SR-12 and NFR-02 in the SRS, scenario SC-02 and decision table DT-01. Issue: [GDS-09](https://github.com/uzunbugra/grocery-delivery-site/issues/9).

This document covers the placement rules, the transaction boundary and the SQLite store. The running service opens the database at `DATABASE_PATH` (default `data/grocery.db`; `/app/data/grocery.db` in Docker). `/api/products` and `/api/cart/validate` read the committed stock from it on every request. Orders cannot be placed over HTTP yet. See [Open items](#open-items).

## Placement

`OrderPlacement.place(ownerId, cart, slotId)` returns either `Placed(order)` or `Rejected(code, reason, subject)`.

- `ownerId` must come from a verified caller on the server, never from the request body (Q-06). A blank owner is a programming error and throws.
- `subject` names the affected product or slot, or is `null` for the whole cart.

Rules are checked in this order. The first failure is returned.

| Step | Rule | Code |
| --- | --- | --- |
| D1 | The cart has at least one line. | `INVALID_CART` |
| D2 | Every product ID is in the catalogue. | `UNKNOWN_PRODUCT` |
| D3 | Every line is from 1 to 5 and is checked before duplicate lines are summed; each product's aggregated quantity is at most 5 (CR-01, #35; overflow fix #37). | `INVALID_QUANTITY` |
| Slot | The slot exists and starts at least one hour after the current server time at placement (SR-06 lead time, #44); a slot exactly one hour ahead is bookable. Its Europe/Istanbul start date is today or one of the next 2 days (SR-06 booking horizon, #47). Both are rechecked with the server clock even for a stored slot. | `SLOT_UNAVAILABLE` |
| D4 | Each aggregated quantity is within current available stock. | `INSUFFICIENT_STOCK` |
| Capacity | The slot has fewer active orders than its capacity. | `SLOT_UNAVAILABLE` |

D1 to D3 need no stored state. The slot, stock and capacity checks, the reservations and the order record run inside one store transaction. A successful order:

- reduces each product's stock by its quantity,
- uses one place in the slot,
- records server prices and names as snapshots, with the total in integer minor units,
- gets a unique reference such as `ORD-000001` and status `PLACED`.

Any rejection marks the transaction rollback-only, so stock, slot usage and orders stay unchanged. A previous successful validation never authorizes an order; placement always revalidates.

## Transaction boundary

`ReservationStore.inTransaction(work)` is the only way to change stock, slot usage or orders. Changes are committed only if `work` returns normally without calling `setRollbackOnly()`. An exception rolls everything back. The transaction also refuses to reserve more stock than available or a place in a full slot, as a second line of defence.

There are two implementations:

- **`SqliteReservationStore`** is the persistent store chosen in [ADR-0001](adr/0001-persistence.md).
  - **Transactions.** Each transaction opens its own connection and starts with `BEGIN IMMEDIATE`, so the database serializes writers. A waiting writer sees the committed result of the previous one. Reads use a deferred transaction, which takes a consistent snapshot without blocking writers.
  - **Settings.** WAL journal, `synchronous=FULL`, a 10-second busy timeout and foreign keys enforced.
  - **Defences.** Reservations are conditional `UPDATE`s, so overselling cannot happen even if a check is skipped. `CHECK` constraints keep stock at or above 0 and slot usage between 0 and the slot's capacity.
  - **Opening a file.** `SqliteReservationStore.open(file, catalogue, slots)` creates any missing directories and schema version 1. It inserts products and slots that are new in the seed and keeps all existing stock, usage and orders. Changing a seed value for an existing product or slot does not overwrite stored data.
- **`InMemoryReservationStore`** is kept for fast tests. One lock serializes transactions, and each transaction edits a private copy that replaces the committed state only on success. Its state is lost on restart.

Schema version 1 has these tables: `schema_version`, `product_stock`, `delivery_slot` (with `used`), `counter`, `customer_order` and `order_line`. Timestamps are stored as ISO-8601 UTC text.

## Verification

The tests are written as contracts and run against both stores.

| Test | What it shows |
| --- | --- |
| `OrderPlacementContract` | Every rule above, server totals, duplicate-line aggregation, unique references and unchanged state after each rejection. Includes the case where stock is sufficient but the slot is full. |
| `ReservationStoreContract` | Commit, rollback-only, rollback on exception, and refusal to oversell or to overfill a slot. |
| `OrderPlacementConcurrencyContract` | NFR-02. In 100 fresh repetitions, two customers race for the last unit: one succeeds and one gets `INSUFFICIENT_STOCK`. In another 100, two race for the last slot place: one succeeds and one gets `SLOT_UNAVAILABLE`. Stock never goes negative and slot usage never exceeds capacity. A third test has 32 customers race for 5 units, and exactly 5 succeed. |
| `InMemoryReservationStoreTest` | Runs the three contracts against the in-memory store. |
| `SqliteReservationStoreTest` | Runs the three contracts against SQLite on a new file for each store. Also covers SR-12: committed orders, stock and slot usage survive reopening the file; references stay unique; rolled-back work is absent after reopening; reopening keeps stock and adds new seed products; the schema version is recorded. |

The SQLite suite (221 tests, including 201 contention runs) passed three repeated runs locally.

**Controlled fault.** The lock in `InMemoryReservationStore.inTransaction` was removed temporarily and the change was not committed. With the lock removed, all 201 contention tests failed. Two customers both received the last unit with the same reference `ORD-000001`, and 32 orders were placed for 5 units. The lock was then restored and all tests passed. GDS-17 can link this as the controlled fault that an existing test detects.

## Open items

- **Team agreement on ADR-0001 (Q-03).** Still pending.
- **End-to-end restart check.** CI replaces the container on the same data volume and checks that the database file survives (`scripts/restart-check.sh`). Once placement has an HTTP route, extend it to place an order before the restart and read the order back afterwards.
- **HTTP route and error schema (Q-02).** Agree the route, the request and response JSON and the HTTP statuses with GDS-11 before wiring `OrderPlacement` into `App`. The codes above are the ones proposed in SR-05.
- **Shared validation.** `/api/cart/validate` (GDS-06 `CartValidator`) and `OrderPlacement` both read live stock now, but they still implement the D1 to D3 checks separately.
- **Delivery slots (SR-06).** The slot list, its seed and a listing endpoint have no owner yet. Tests supply their own slots.
- **Overlaps.**
  - GDS-06 (cart validation): the D1 to D3 checks should be shared with GDS-06 rather than duplicated.
  - GDS-10 / PR #25: `Order.Status` duplicates `CancellationPolicy.OrderStatus`. `Order` already carries the `ownerId`, `status` and `slotStart` that its `OrderSnapshot` needs.
- **Retries (Q-04).** Retry and idempotency after a lost response are not handled.
