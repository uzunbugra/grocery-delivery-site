# Requirement change requests — GDS-13

Work item: [#13](https://github.com/uzunbugra/grocery-delivery-site/issues/13). This file records the client-approved changes to business rules. For each change it gives the original rule, the stakeholder decision, the affected IDs, the impact and the revised acceptance criteria. The SRS change log (section 10 of [SRS.md](SRS.md)) lists the same changes. IDs follow the SRS (A = assumption, UR/SR/NFR = requirements, SC = scenario, V = verification, F = operation form, DT = decision table, UI = interface note).

The course asks for at least two meaningful changes, one of them to a rule that was already implemented. The Product Owner proposes these two:

| Change | Rule | Implemented before the change? | Status |
| --- | --- | --- | --- |
| [CR-01](#cr-01-per-product-limit-10--5) (SRS CHG-01, [#35](https://github.com/uzunbugra/grocery-delivery-site/issues/35)) | Per-product quantity limit 10 → 5 | **Yes**: the backend shipped with 10 in GDS-06 ([#28](https://github.com/uzunbugra/grocery-delivery-site/pull/28)). The GDS-05 frontend branch (#22) also had 10 but entered `main` with 5. | Implemented and regression-tested |
| [CR-02](#cr-02-evening-delivery-windows-take-3-orders) (SRS CHG-CAND-01 → CHG-06, [#40](https://github.com/uzunbugra/grocery-delivery-site/issues/40)) | Evening delivery windows take 3 orders instead of 4 | Yes: uniform capacity 4 entered main through GDS-12 (#39) and the GDS-09 store (#29), before the GDS-14 change | Accepted with written approval (STAKEHOLDERS 9.3); implemented, reviewed and merged in [#62](https://github.com/uzunbugra/grocery-delivery-site/pull/62). |

CHG-02 to CHG-05 in the SRS also come from the client interview. They changed team assumptions before those rules were implemented, so this file treats them as elicitation results, not as change requests. The team still has to agree on this (see the review of #32).

## Procedure

As agreed with the client (interview Q17): the Product Owner sends the current rule and the proposed change together in the weekly chat. The client role-player approves or rejects with a reason. Then:

1. Record the request here and in the SRS change log, with the source and the affected IDs.
2. Change the tests first: replace the tests of the old rule instead of leaving them passing, and list the replaced tests.
3. Change the code, then run the full regression (backend and frontend) and record the results with the commit.

## CR-01: per-product limit 10 → 5

| Field | Value |
| --- | --- |
| Requester | Sıla Karaköse, client role-player (store manager) |
| Date and source | 2026-12-01, client interview Q4 ([STAKEHOLDERS.md, section 7.3](STAKEHOLDERS.md); original notes in [interviews/](interviews/2026-12-01-client-interview.tr.md)) |
| Original rule | A customer may order 1 to 10 units of one product per order (A2, SR-03). Implemented and shipped in GDS-06 (`CartValidator`, [#28](https://github.com/uzunbugra/grocery-delivery-site/pull/28), merged 2026-12-01). The GDS-05 cart editor branch (#22) also used 10, but it was changed to 5 before it merged, so the frontend on `main` never had 10. |
| Approved rule | At most **5 sales units** of the same product per order, for all products in the first version (for example 5 packs of 10 eggs) |
| Reason | So more neighbours can buy: spread limited stock across more customers |
| Decision | Client decision in the interview. Accepted by the Product Owner, Uğur Kurt, on 2026-12-01 (A2 marked Changed in STAKEHOLDERS.md section 10). |
| Affected IDs | A2, SR-03, DT-01 (D3), UI-01, F-01 pre-condition, SC-01 boundary values (10 → 5, 11 → 6) |
| Affected code | `CartValidator.MAX_QUANTITY` (backend). Frontend: `MAX_QUANTITY`, cart limit notice, End key, `INVALID_QUANTITY` message. |
| Impact | Small code change, but to an implemented and tested rule. Every test that expected 10 to pass or 11 to fail had to be replaced. The limit now lives in one constant on each side, so the next change is one line. |

### Revised acceptance criteria

- Quantities 1 to 5 are accepted. 0, 6 and duplicate lines that add up to more than 5 are rejected with `INVALID_QUANTITY`, in the backend and the frontend.
- The cart notice, the + button and the End key use 5.
- Asking for a sixth unit shows the limit clearly (client check, interview Q16).

### Replaced tests

| Where | Old test | New test |
| --- | --- | --- |
| Backend `CartValidatorTest` | P1 × 8 accepted (stock boundary) | P3 × 3 (stock 3) |
| Backend `CartValidatorTest` | P1 × 9 insufficient stock | P3 × 4 |
| Backend `CartValidatorTest` | Duplicates 5 + 4 insufficient stock | P3 2 + 2 |
| Backend `CartValidatorTest` | Duplicates 6 + 5 invalid quantity | P1 3 + 3 |
| Backend `CartApiTest` | P1 × 8 accepted | P1 × 5 and P3 × 3 |
| Frontend `catalogue-cart.test.mjs` | Limits 1..10; + disabled at 10; 11 invalid; Add at 10 | Limits 1..5; + disabled at 5; 6 invalid; Add at 5; notice says "1 to 5" |
| Frontend `cart-validation.test.mjs` | `INVALID_QUANTITY` message "1 to 10" | "1 to 5" |

The stock-boundary tests moved to a product with stock 3, so that they still test stock and not the new limit.

### Implementation and regression

| Part | PR | Red | Green | Regression |
| --- | --- | --- | --- | --- |
| Backend (GDS-06) | [#34](https://github.com/uzunbugra/grocery-delivery-site/pull/34), merged 2026-12-01 | `092b9d4`: 63 cases, 4 failures and 1 error, all a quantity of 6 still accepted | `f2a4e20`: 63/63 | JAR: quantity 5 → 200, 6 → 422 `INVALID_QUANTITY` ([CART_VALIDATION.md](CART_VALIDATION.md)) |
| Frontend cart (GDS-05) | [#22](https://github.com/uzunbugra/grocery-delivery-site/pull/22), merged 2026-12-02 | `83a11f3`: tests changed to 5 on the branch, before merge | `c38ab8c` | Frontend suite passed in CI |
| Frontend validation result (GDS-07) | [#33](https://github.com/uzunbugra/grocery-delivery-site/pull/33), merged 2026-12-03 | Test changed to "1 to 5" in `b8a0b5f` | `b8a0b5f` | 2026-12-03: frontend 20/20, backend 63/63; browser: 6 shows "Quantity must be between 1 and 5." and sends nothing |

## CR-02: evening delivery windows take 3 orders

| Field | Value |
| --- | --- |
| Requester | Product Owner proposal to the client, based on the client's own remark in interview Q10: "if deliveries cannot keep up at busy hours, the limit of those hours can be reconsidered" |
| Date and source | Approved by Sıla Karaköse, client role-player, on 2026-12-03 in reply to the Product Owner's message (interview Q17 procedure) |
| Original rule | One-hour windows 10:00–20:00, **4 orders in every window** (A3, interview Q10). Capacity is the same for all windows. |
| Approved rule | The evening windows **17:00–18:00, 18:00–19:00 and 19:00–20:00 take at most 3 orders**. All other windows keep 4. |
| Reason | Client's own reason: traffic between 17:00 and 20:00 can make deliveries take longer, so a limit of 3 orders per hour leaves room for delays. It builds on interview Q10: capacity is set at about 15 minutes per order, and the limit of busy hours can be reconsidered if deliveries cannot keep up. |
| Decision | Approved by the client and accepted by the Product Owner on 2026-12-03. Planned in GDS-14 ([#14](https://github.com/uzunbugra/grocery-delivery-site/issues/14), Selim Kara). |
| Approval evidence | The client's written approval, received by the Product Owner on 2026-12-03 and quoted verbatim in [STAKEHOLDERS.md section 9.3](STAKEHOLDERS.md#93-cr-02-approval). |
| Affected IDs | A3, UR-04, SR-06, SR-07, SR-08, NFR-02; models CD-01 (`DeliverySlot.capacity`) and IM-01; F-01; SC-02; V-04, V-08 |
| Affected code | `SlotSchedule.DAY_CAPACITY` / `EVENING_CAPACITY` in GDS-12 ([#39](https://github.com/uzunbugra/grocery-delivery-site/pull/39)) becomes capacity per window. The slot seed of the GDS-09 store ([#29](https://github.com/uzunbugra/grocery-delivery-site/pull/29)) needs the same capacities. `DeliverySlot` already has a capacity per slot, so its shape does not change. |
| Impact | Daily capacity goes from 40 to 37 orders. Existing tests that assume 4 for every window must be replaced for the evening windows. Placement, full-slot display and the contention tests must use the capacity of the window, not a constant. Changing a seed value does not overwrite stored data in the SQLite store (#29), so GDS-14 transactionally reconciles configured bookable windows without resetting reservations. Over-capacity windows abort the whole update for operator resolution. |

### Revised acceptance criteria

- `GET /api/slots` lists a 17:00, 18:00 or 19:00 window as available with 2 active orders and as full with 3. A 16:00 window is available with 3 and full with 4.
- Placement rejects a fourth order in an evening window with `SLOT_UNAVAILABLE` and changes nothing (SR-07, SR-08).
- Contention (NFR-02, V-08): when two customers compete for the last place in an evening window with 2 active orders, exactly one order succeeds.
- Cancelling an order in a full evening window makes it available again (SR-10).
- The customer sees the evening window as "(full)" after 3 orders. The capacity number itself stays hidden.

### Tests to replace or add (GDS-14)

| Where | Old expectation | New expectation |
| --- | --- | --- |
| `SlotScheduleTest.aWindowIsAvailableBelowCapacityAndFullFromCapacity` (#39) | Daytime fixture uses capacity 4; usage 3 is available (retained) | Add evening boundary cases: 17:00–19:00 full at 3; retain daytime full at 4 |
| `SlotScheduleTest.listsOneHourWindows…` (#39) | `capacity()` is 4 for the first window | 4 for 10:00, 3 for 17:00–19:00 |
| `OrderPlacementContract` / concurrency contract (#29) | Last-place races use a test slot with its own capacity | Add a race for the last place in an evening window seeded with capacity 3 |

### Status

Implemented after #29 and #39 merged. Red commit `5da5f64`, implementation `a09d2c8`: backend 695 test cases (including nested store contracts) passed, frontend 34 tests passed (2026-12-06). `SlotApiTest` replaces evening usage 4 with 3; `EveningCapacityTest` adds rejection, 100 last-place races per store, existing-data reconciliation and rollback cases. See [full evidence and remaining integration checks](GDS14_VERIFICATION.md). Reviewed and merged in #62; the end-to-end cancellation check is in [SPRINT_2_REVIEW.md](SPRINT_2_REVIEW.md#1-integrated-increment). The team's Sprint Review and Retrospective records remain outstanding.

AI assistance: this record was drafted with AI assistance for Uğur Kurt from the interview notes, the PRs listed above and the Product Owner's report of the client's decision. The test results quoted were actually executed in the PRs they link.
