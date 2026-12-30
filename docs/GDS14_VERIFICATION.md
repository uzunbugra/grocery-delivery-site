# GDS-14 — CR-02 implementation and verification

Date: 2026-12-06. Owner: Selim Kara. Refs: [#14](https://github.com/uzunbugra/grocery-delivery-site/issues/14), [#40](https://github.com/uzunbugra/grocery-delivery-site/issues/40).

## Approved change

Source: [STAKEHOLDERS 9.3](STAKEHOLDERS.md#93-cr-02-approval). Windows starting at 17:00, 18:00 and 19:00 Europe/Istanbul take 3 active orders; 10:00 through 16:00 take 4. A complete day therefore has 37 places. Booking horizon, lead time, ownership and cancellation cutoff are unchanged.

The prerequisites #29 and #39 were merged before this branch (base `505acee`). Tests were committed first in `5da5f64`; production implementation is `a09d2c8`.

## Executed checks

| Check | Result |
| --- | --- |
| Revised schedule/API tests before implementation | 10 tests, 3 failures, 0 errors: old evening capacity exposed |
| New store tests before implementation | 103 cases, 103 failures, 0 errors: old capacity admitted the fourth order / both contenders |
| `mvn -q clean verify`, Java 21, 2026-12-06 | 695 test cases (including nested store contracts), 0 failures, 0 errors, 0 skipped |
| Mutation check: evening boundary deliberately moved from 17:00 to 18:00 | `SlotScheduleTest` failed as expected; production source restored |
| `node --test frontend/tests/*.test.mjs` | 34 passed, 0 failed, 0 skipped |

`SlotScheduleTest` verifies every local hour, the 37-place daily total and availability at usage 2/3/4. `SlotApiTest.productionScheduleAndSqlitePlacementShareTheEveningCapacity` uses the production server factory and a real SQLite store: three domain placements fill the evening slot and HTTP GET exposes `available:false` without capacity/usage counts. The evening fixture previously full at 4 is now full at 3; the original daytime boundary stays valid.

`EveningCapacityTest` executes 100 two-customer last-place races against **each** reservation store. Every race has exactly one winner at initial usage 2; final usage, stock and order count are checked. Fourth evening placement rejects without mutation. Daytime still accepts four and rejects the fifth. SQLite reopening preserves existing orders, stock, usage and order-ID sequence; repeating synchronization is idempotent. A conflicting four-reservation evening window aborts the entire capacity update, including earlier slots in that transaction. A rolling-clock case seeds the next booking day while leaving historical windows untouched.

The total counts XML `testcase` elements: Surefire root attributes report 197 while the two nested store reports incorrectly show root `tests="0"` despite containing 498 executed cases. All 695 testcase elements have no failure/error/skipped children.

These are automated integration/domain checks, not a claim that a stakeholder demo or deployed HTTP order/cancellation journey occurred.

## Existing database transition and recovery

1. Stop the service and back up the SQLite database and any WAL/SHM companions as a consistent set (or use SQLite's backup API). Keep the pre-change application revision with the backup.
2. Start the new application against the existing database. Before binding the HTTP server, it seeds current bookable windows and reconciles their capacities in an IMMEDIATE transaction. Every subsequent slot listing synchronizes the rolling booking horizon before reading usage.
3. Existing IDs must retain their start/end times. Orders, stock, usage and the order sequence are preserved; no database reset or silent reservation removal occurs. Historical windows outside the current booking horizon are not rewritten. The schema version does not change: these are configuration-data updates.
4. If any configured window already has usage above its new capacity, reconciliation throws and rolls back the whole transaction. Startup fails rather than accepting an inconsistent limit. The Product Owner must resolve the affected reservations or schedule the transition after those windows leave the booking horizon; operators must not delete orders or reduce usage counters to force startup.
5. For rollback, stop the application and restore the consistent pre-change database backup together with the pre-change application. Do not restore a stale backup after new orders have been accepted without reconciling those orders first.

## Remaining acceptance evidence

Updated 2026-12-07. Done since this record was written:

- Peer review and CI: #62 was approved by Buğra Uzun and Alper Tekin and merged.
- Full evening slot → authenticated cancellation → slot available again, in the browser against a Docker build of `main`: [SPRINT_2_REVIEW.md, section 1](SPRINT_2_REVIEW.md#1-integrated-increment).
- Integrated test deployment: [CI run on `24e8274`](https://github.com/uzunbugra/grocery-delivery-site/actions/runs/47710171269).
- Measured outcome of the Sprint 1 improvement R-01: [SPRINT_2_REVIEW.md, section 2](SPRINT_2_REVIEW.md#2-outcome-of-the-sprint-1-improvement-r-01).

The Sprint 2 Review and Retrospective were held on 29 December 2026: [SPRINT_2_REVIEW.md, sections 4 and 5](SPRINT_2_REVIEW.md#4-sprint-review).

## Integration correction — issue #64, 2026-12-07

Updated this branch with main `8412c1a` (#52 and #56). The merge had no textual conflicts but reproduced the compile failure at the production factory: it still called the removed three-argument private overload. The factory now passes the same reservation store, clock and live slot schedule to the five-argument server factory, preserving session-bound order routes alongside CR-02 synchronization.

Regression: `SlotApiTest.productionSchedulePreservesAuthenticatedOrderRoutes` starts the production SQLite overload and expects unauthenticated `GET /api/orders` to return 401. Temporarily omitting the store (passing null) reproduced 404 and failed this test; restoring the store passed. The original merged call failed compilation before the correction.

Executed on Java 21: `mvn -q clean verify` passed with **911 testcase elements**, no failures/errors/skips (nested contracts included); frontend **34/34** passed. The focused regression passed again after restoring the deliberate fault. No tests were disabled. The deployed cancellation-to-reopen check was recorded later (see above); the real Sprint 2 process evidence remains a separate acceptance item.
