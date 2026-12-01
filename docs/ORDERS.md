# Order placement and reservations (GDS-09)

Requirements: SR-07 and SR-08 and NFR-02 in the proposed SRS (PR #21), scenario SC-02 and decision table DT-01. Issue: [GDS-09](https://github.com/uzunbugra/grocery-delivery-site/issues/9).

This is the first increment of GDS-09. It adds the placement rules and the transaction boundary. It does not add an HTTP route or persistence yet. See [Open items](#open-items).

## Placement

`OrderPlacement.place(ownerId, cart, slotId)` returns either `Placed(order)` or `Rejected(code, reason, subject)`.

- `ownerId` must come from a verified caller on the server, never from the request body (Q-06). A blank owner is a programming error and throws.
- `subject` names the affected product or slot, or is `null` for the whole cart.

Rules are checked in this order. The first failure is returned.

| Step | Rule | Code |
| --- | --- | --- |
| D1 | The cart has at least one line. | `INVALID_CART` |
| D2 | Every product ID is in the catalogue. | `UNKNOWN_PRODUCT` |
| D3 | Every line is at least 1, and each product's aggregated quantity is at most 10. | `INVALID_QUANTITY` |
| Slot | The slot exists and starts strictly after the current server time. | `SLOT_UNAVAILABLE` |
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

`InMemoryReservationStore` is the first implementation. One lock serializes transactions, and each transaction edits a private copy that replaces the committed state only on success. Its state is lost on restart.

## Verification

| Test | What it shows |
| --- | --- |
| `OrderPlacementTest` | Every rule above, server totals, duplicate-line aggregation, unique references and unchanged state after each rejection. Includes the case where stock is sufficient but the slot is full. |
| `InMemoryReservationStoreTest` | Commit, rollback-only, rollback on exception, and refusal to oversell. |
| `OrderPlacementConcurrencyTest` | NFR-02. In 100 fresh repetitions, two customers race for the last unit: one succeeds and one gets `INSUFFICIENT_STOCK`. In another 100, two race for the last slot place: one succeeds and one gets `SLOT_UNAVAILABLE`. Stock never goes negative and slot usage never exceeds capacity. A third test has 32 customers race for 5 units, and exactly 5 succeed. |

**Controlled fault.** The lock in `inTransaction` was removed temporarily and the change was not committed. With the lock removed, all 201 contention tests failed. Two customers both received the last unit with the same reference `ORD-000001`, and 32 orders were placed for 5 units. The lock was then restored and all tests passed. GDS-17 can link this as the controlled fault that an existing test detects.

## Open items

- **Persistence (Q-03, SR-12).** Committed orders must survive a restart. Proposed choice: embedded SQLite, see [ADR-0001](adr/0001-persistence.md). Choose the persistence technology, implement `ReservationStore` with it, and run the same tests against it, plus a restart test. The jar has no bundled dependencies, so adding a JDBC driver also changes the packaging and the Dockerfile.
- **HTTP route and error schema (Q-02).** Agree the route, the request and response JSON and the HTTP statuses with GDS-11 before wiring `OrderPlacement` into `App`. The codes above are the ones proposed in SR-05.
- **Live availability.** When orders can be placed over HTTP, `/api/products` `inStock` must come from the reservation store, not the seed.
- **Delivery slots (SR-06).** The slot list, its seed and a listing endpoint have no owner yet. Tests supply their own slots.
- **Overlaps.**
  - GDS-06 (cart validation): the D1 to D3 checks should be shared with GDS-06 rather than duplicated.
  - GDS-10 / PR #25: `Order.Status` duplicates `CancellationPolicy.OrderStatus`. `Order` already carries the `ownerId`, `status` and `slotStart` that its `OrderSnapshot` needs.
- **Retries (Q-04).** Retry and idempotency after a lost response are not handled.
