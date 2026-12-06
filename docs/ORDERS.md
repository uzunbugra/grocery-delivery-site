# Order placement and reservations (GDS-09)

Requirements: SR-06, SR-07, SR-08, SR-12, SR-13, SR-15 and NFR-02 in the SRS, scenario SC-02 and decision table DT-01. Issue: [GDS-09](https://github.com/uzunbugra/grocery-delivery-site/issues/9).

This document covers the placement rules, the transaction boundary and the SQLite store. The running service opens the database at `DATABASE_PATH` (default `data/grocery.db`; `/app/data/grocery.db` in Docker). `/api/products` and `/api/cart/validate` read the committed stock from it on every request. Orders cannot be placed over HTTP yet. See [Open items](#open-items).

## Placement

`OrderPlacement.place(ownerId, cart, slotId, contact)` returns either `Placed(order)` or `Rejected(details)`. The rules and the details list follow the order API contract in `docs/ORDERS_API.md` ([#46](https://github.com/uzunbugra/grocery-delivery-site/pull/46), merged).

- `ownerId` must come from a verified caller on the server, never from the request body (Q-06). A blank owner is a programming error and throws.
- `contact` is the delivery address and phone (`DeliveryContact`, SR-15). Seeds, tests and demos use synthetic values only.
- `details` names **everything** the customer has to correct (SR-13). Each `Detail` has a code, an actionable message and one of `productId`, `itemIndex` (zero-based, for a line without a product ID), `slotId` or `field`. `Rejected.code()`, `reason()` and `subject()` return the first detail.

| Step | Rule | Code |
| --- | --- | --- |
| D1 | The cart has at least one line. An empty cart is rejected on its own. | `INVALID_CART` |
| D2 | Every product ID is in the catalogue. Each unknown product is named once; a line without a product ID is named by its index. | `UNKNOWN_PRODUCT` |
| D3 | Every line is from 1 to 5 and is checked before duplicate lines are summed; each product's aggregated quantity is at most 5 (CR-01, #35; overflow fix #37). Each product is named once. | `INVALID_QUANTITY` |
| D4 | Each product that passed D2 and D3 is within current available stock. | `INSUFFICIENT_STOCK` |
| Slot | The slot exists, has not started and starts at least one hour after the current server time (SR-06 lead time, #44); a slot exactly one hour ahead is bookable. Its Europe/Istanbul start date is today or one of the next 2 days (SR-06 booking horizon, #47). It has fewer active orders than its capacity. Checked even when product lines fail, and rechecked with the server clock even for a stored slot. | `SLOT_UNAVAILABLE` |
| Contact | The delivery address and phone are present and not blank (SR-15). One detail per missing field: `deliveryAddress`, `deliveryPhone`. | `INVALID_DELIVERY_DETAILS` |

Details appear in the table's order, and in cart order within a code. Before #46 the first failure was returned and the slot was checked before stock. Now stock comes before the slot, as the contract orders them.

D1 to D3 need no stored state. Stock, the slot and the contact are checked, and the reservations and the order record are written, inside one store transaction. A successful order:

- reduces each product's stock by its quantity,
- uses one place in the slot,
- records server prices and names as snapshots, with the total in integer minor units,
- gets a unique reference such as `ORD-000001` and status `PLACED`,
- records `createdAt` (server clock, millisecond precision), the slot start and end, and the delivery contact.

Any rejection marks the transaction rollback-only, so stock, slot usage and orders stay unchanged. A previous successful validation never authorizes an order; placement always revalidates.

## Transaction boundary

`ReservationStore.inTransaction(work)` is the only way to change stock, slot usage or orders. Changes are committed only if `work` returns normally without calling `setRollbackOnly()`. An exception rolls everything back. The transaction also refuses to reserve more stock than available or a place in a full slot, as a second line of defence.

There are two implementations:

- **`SqliteReservationStore`** is the persistent store chosen in [ADR-0001](adr/0001-persistence.md).
  - **Transactions.** Each transaction opens its own connection and starts with `BEGIN IMMEDIATE`, so the database serializes writers. A waiting writer sees the committed result of the previous one. Reads use a deferred transaction, which takes a consistent snapshot without blocking writers.
  - **Settings.** WAL journal, `synchronous=FULL`, a 10-second busy timeout and foreign keys enforced. With WAL and `FULL`, a commit returns only after the WAL is synced to storage, and placement returns only after its commit. This is what the client condition RF-03 relies on ([ADR-0001](adr/0001-persistence.md#client-condition-rf-03), #60).
  - **Defences.** Reservations are conditional `UPDATE`s, so overselling cannot happen even if a check is skipped. `CHECK` constraints keep stock at or above 0 and slot usage between 0 and the slot's capacity.
  - **Opening a file.** `SqliteReservationStore.open(file, catalogue, slots)` creates any missing directories and the schema, and upgrades an older file (see below). It inserts products and slots that are new in the seed and keeps all existing stock, usage and orders. Changing a seed value for an existing product or slot does not overwrite stored data.
- **`InMemoryReservationStore`** is kept for fast tests. One lock serializes transactions, and each transaction edits a private copy that replaces the committed state only on success. Its state is lost on restart.

Schema version 1 has these tables: `schema_version`, `product_stock`, `delivery_slot` (with `used`), `counter`, `customer_order` and `order_line`. Timestamps are stored as ISO-8601 UTC text.

Schema version 2 adds `slot_end`, `created_at`, `delivery_address` and `delivery_phone` to `customer_order` for the order API (#46). Opening a version 1 file adds the missing columns and records version 2. The columns are nullable so that the change is additive, as ADR-0001 requires:
- Orders saved by version 1 keep their data and read back with these fields as `null`. So do orders that the previous release writes into a version 2 file after a rollback (seen in the GDS-16 rehearsal, [#16](https://github.com/uzunbugra/grocery-delivery-site/issues/16)).
- The previous release can still open the file and insert orders into it (GDS-16 rollback).

## Verification

The tests are written as contracts and run against both stores.

| Test | What it shows |
| --- | --- |
| `OrderPlacementContract` | Every rule above, server totals, duplicate-line aggregation, unique references and unchanged state after each rejection. Includes the case where stock is sufficient but the slot is full. Covers the details list: every unknown product once, item index, the code order, stock only for products that passed, the slot reported with product problems (all four codes in one cart), missing or blank contact fields, and `createdAt`, slot end and contact stored with the order. |
| `ReservationStoreContract` | Commit, rollback-only, rollback on exception, and refusal to oversell or to overfill a slot. |
| `OrderPlacementConcurrencyContract` | NFR-02. In 100 fresh repetitions, two customers race for the last unit: one succeeds and one gets `INSUFFICIENT_STOCK`. In another 100, two race for the last slot place: one succeeds and one gets `SLOT_UNAVAILABLE`. Stock never goes negative and slot usage never exceeds capacity. A third test has 32 customers race for 5 units, and exactly 5 succeed. |
| `InMemoryReservationStoreTest` | Runs the three contracts against the in-memory store. |
| `SqliteReservationStoreTest` | Runs the three contracts against SQLite on a new file for each store. Also covers SR-12: committed orders, stock and slot usage survive reopening the file; references stay unique; rolled-back work is absent after reopening; reopening keeps stock and adds new seed products; the schema version is recorded. A real version 1 file is upgraded to version 2 with its order and reference sequence intact, and still accepts a version 1 insert. For RF-03: every connection uses WAL with `synchronous=FULL`, and a placed order is visible to another connection as soon as placement returns. |

The SQLite suite (221 tests, including 201 contention runs) passed three repeated runs locally.

**Controlled fault.** The lock in `InMemoryReservationStore.inTransaction` was removed temporarily and the change was not committed. With the lock removed, all 201 contention tests failed. Two customers both received the last unit with the same reference `ORD-000001`, and 32 orders were placed for 5 units. The lock was then restored and all tests passed. GDS-17 can link this as the controlled fault that an existing test detects.

## Open items

- **End-to-end restart check.** CI replaces the container on the same data volume and checks that the database file survives (`scripts/restart-check.sh`). Once placement has an HTTP route, extend it to place an order before the restart and read the order back afterwards.
- **HTTP route (Q-02).** The order API contract is merged ([#46](https://github.com/uzunbugra/grocery-delivery-site/pull/46), `docs/ORDERS_API.md`). Its placement rules match this implementation: an empty cart returns `INVALID_CART` alone, delivery-contact details come after the slot, and a missing or blank `slotId` is a `SLOT_UNAVAILABLE` detail. `POST /api/orders` is not wired into `App` yet. It needs:
  - the caller from `SessionApi.verifiedCustomerId` ([#55](https://github.com/uzunbugra/grocery-delivery-site/pull/55), merged; [#42](https://github.com/uzunbugra/grocery-delivery-site/issues/42)), with no stand-in identity (Q-06),
  - real slots in the store, seeded from `SlotSchedule` ([#39](https://github.com/uzunbugra/grocery-delivery-site/pull/39)); `App` currently opens the store with no slots.
- **CR-02 (evening capacity 3).** Accepted, planned in GDS-14 (#14). Capacity comes from the stored slot, so this needs only the slot seed to change.
- **Shared validation.** `/api/cart/validate` (GDS-06 `CartValidator`) and `OrderPlacement` both read live stock now, but they still implement the D1 to D3 checks separately.
- **Delivery slots (SR-06).** The listing and its rules are in #39 (`SlotSchedule`). The store seed from it and one shared copy of the lead time and booking days are still to do. Tests supply their own slots.
- **Overlaps.**
  - GDS-06 (cart validation): the D1 to D3 checks should be shared with GDS-06 rather than duplicated.
  - GDS-10 / PR #25: `Order.Status` duplicates `CancellationPolicy.OrderStatus`. `Order` already carries the `ownerId`, `status` and `slotStart` that its `OrderSnapshot` needs.
- **Retries (Q-04).** Retry and idempotency after a lost response are not handled.
