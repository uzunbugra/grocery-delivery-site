# Sprint 1 review and retrospective — GDS-08

**Calendar correction:** Selim Kara confirms a 16 November 2026 start: Sprint 1 16–29 November, Sprint 2 30 November–13 December, Sprint 3 14–31 December, with the end date confirmed by Buğra Uzun. Earlier schedule-relative wording below is retained as historical context; actual event/run dates are unchanged. See [PROCESS_EVIDENCE.md](PROCESS_EVIDENCE.md#participant-confirmed-calendar-correction).
**Status: prepared for human review; demonstration and stakeholder feedback pending.**

Prepared by Selim Kara on 2026-12-01. Work item: [GDS-08 #8](https://github.com/uzunbugra/grocery-delivery-site/issues/8). This is an evidence-backed review packet, not minutes of a meeting. No client demonstration, attendance, feedback or acceptance is claimed.

## 1. Acceptance criteria and current outcome

GDS-08 requires a catalogue/cart-validation demonstration to a client or role-player, feedback, a Sprint Goal outcome, TDD evidence and a measurable retrospective action with an owner. The Sprint Goal is maintained in [SCRUM.md](SCRUM.md); requirements are in [SRS.md](SRS.md).

| Criterion | Current evidence / remaining work | Status |
| --- | --- | --- |
| Demonstrate catalogue and cart validation | API walkthrough below was dry-run by Selim on merged main `20c426e` (section 3.1); no client/role-player attended. Run the integrated browser walkthrough once GDS-05/GDS-07 are ready; record actual attendees, revision and observations. | Pending human demonstration |
| Record feedback | Section 4 provides fields for actual statements and resulting decisions. | Pending |
| Record Sprint Goal outcome | Technical progress is evidenced below, but the integrated customer flow and client acceptance are not yet evidenced. | Partial; final outcome pending review |
| Link TDD evidence | Section 2 links Red, Green, Refactor and independent review. | Evidence available |
| Measurable retrospective action with owner | Section 5 proposes an action owned by Selim; team adoption must be recorded at the retrospective. | Proposed |

Do not close #8 merely because this document is merged. Complete the demonstration, feedback, final outcome and adopted action first.

## 2. Verified evidence and traceability

Snapshot checked on 2026-12-01 and rechecked the same day after GDS-06 and GDS-01 (#19) merged: #22 still open, #7 still Todo. Recheck links before the demonstration.

| Increment | Evidence | Interpretation |
| --- | --- | --- |
| Requirements baseline | [GDS-03 PR #21](https://github.com/uzunbugra/grocery-delivery-site/pull/21), merged after Buğra review | Proposed SRS baseline; stakeholder assumptions remain pending |
| Seeded catalogue | [GDS-04 PR #26](https://github.com/uzunbugra/grocery-delivery-site/pull/26), merged; [catalogue contract](CATALOGUE.md) | Catalogue API prerequisite available |
| Catalogue/cart browser UI | [GDS-05 PR #22](https://github.com/uzunbugra/grocery-delivery-site/pull/22), open at snapshot | Review pending; PR-reported frontend results are not an integrated demo |
| Cart validation | [GDS-06 PR #28](https://github.com/uzunbugra/grocery-delivery-site/pull/28), merged by Buğra as 20c426e; [checks](https://github.com/uzunbugra/grocery-delivery-site/pull/28/checks) | Four successful checks, two feature-branch deployment skips; no deployment claim |
| Display server validation | [GDS-07 #7](https://github.com/uzunbugra/grocery-delivery-site/issues/7), open / Todo at snapshot | Integrated valid/invalid feedback path remains unevidenced |

SRS mapping: catalogue UR-01/SR-01; cart editing UR-02/SR-02; server validation SR-03/SR-04/SR-05 and decision table DT-01. Confirm the exact baseline and any later requirement changes at review. The client interview of 2026-12-01 ([PR #20](https://github.com/uzunbugra/grocery-delivery-site/pull/20)) changed A2 to **5 units per product** (Q4) and confirmed TRY for A8 (Q8). SRS v0.4 ([PR #32](https://github.com/uzunbugra/grocery-delivery-site/pull/32)) and the backend limit change ([PR #34](https://github.com/uzunbugra/grocery-delivery-site/pull/34)) are open; until #34 merges, main still enforces 10.

### GDS-06 TDD record

| Stage | Revision | Actual result recorded during implementation |
| --- | --- | --- |
| Domain Red | [6c4229a](https://github.com/uzunbugra/grocery-delivery-site/commit/6c4229a5ddd446ebbc068534b6609cad80928aeb) | 16 tests, 12 expected failures |
| Domain Green | [e2c7ddb](https://github.com/uzunbugra/grocery-delivery-site/commit/e2c7ddbf780d685bb7309bb6e0af1c8f27bb5cfe) | 16 tests passed |
| HTTP Red | [b4f7e2c](https://github.com/uzunbugra/grocery-delivery-site/commit/b4f7e2c56a42e806c14972ccd56810474c4f42c7) | 23 expected failures |
| HTTP Green | [d955ddf](https://github.com/uzunbugra/grocery-delivery-site/commit/d955ddf675c28d6936c8a50f106066396cedead9) | Full 59 Java tests passed |
| Refactor | [ec09e3a](https://github.com/uzunbugra/grocery-delivery-site/commit/ec09e3ae3dd8f53d57e22a63b2d9c96a2b888d17) | Shared error-result construction; full 59 tests passed |

[Cart validation contract and reproducible commands](CART_VALIDATION.md) records the local Maven, Node and packaged-JAR checks. New-class JaCoCo line coverage was CartValidator 36/36 and CartApi 53/53; this is not whole-project coverage. The starter Node test passed. Docker was not run locally during that implementation.

Buğra independently recorded in [PR #28](https://github.com/uzunbugra/grocery-delivery-site/pull/28) that all 59 Java tests passed against current main, the packaged API handled valid/duplicate and rejected quantities/products/stock, the catalogue remained unchanged, and HTTP Red reproduced 23 failures. These are technical review results, not client feedback.

## 3. Demonstration script — execute and record

### 3.0 Client's Sprint 1 Review checks (interview Q16)

Sıla Karaköse (client role-player, PR #20) stated what would make the catalogue and cart "useful" at the Dec 6 review. These are her stated expectations from the interview, not review feedback.

| ID | Client expectation (Q16) | Status at snapshot (main `20c426e`) | Owner / dependency |
| --- | --- | --- | --- |
| RV-1 | Catalogue shows product name, sales unit, price and stock status | API returns name (unit embedded in the name, e.g. "Whole milk 1 L"), TRY price and in-stock flag; no separate sales-unit field; seed has 20 products, A1 now says 100 | GDS-05 #22 (UI), catalogue seed follow-up (CHG-04) |
| RV-2 | Cart total updates as soon as quantity changes | Server total is computed by `/api/cart/validate`; immediate UI update not on main | GDS-05 #22 |
| RV-3 | Asking for a sixth unit makes the limit of 5 clear | Main still accepts 6 (limit 10); PR #34 returns 422 "from 1 to 5" for 6 | PR #34 (backend), GDS-05/GDS-07 (UI) |
| RV-4 | If a cart item sells out, see which one and continue with the others | Validation names the product (INSUFFICIENT_STOCK + productId); UI recovery not on main | GDS-07 #7 |


Before starting: pull a reviewed main revision, record its full SHA, run the documented checks and start the app using [README](../README.md). Record the exact environment, command, CI run URL and result below. Check current seed data instead of assuming stock values.

| Step | Expected observation | Actual result / evidence |
| --- | --- | --- |
| Open catalogue and add/edit a product | Names, sales unit, prices and stock status visible (RV-1); quantities editable; total updates immediately (RV-2); accessible controls | Pending integrated UI |
| Submit a valid cart | Server validates; UI visibly confirms validity and preserves cart | API dry run: P01×1 → 200, `totalMinor` 4250. UI pending GDS-07 / demonstration |
| Submit zero, negative, fractional and above-limit quantities | INVALID_QUANTITY; editable value preserved and accessible error shown | API dry run on `20c426e`: 0, -1, 1.5 and 11 → 422 INVALID_QUANTITY. After PR #34: 6 → 422 "from 1 to 5" (RV-3; run on the PR branch, see PR #34). UI behaviour pending |
| Submit unknown product ID via API | UNKNOWN_PRODUCT | API dry run: `NOPE` → 422 UNKNOWN_PRODUCT |
| Select a seeded out-of-stock product via API | INSUFFICIENT_STOCK | API dry run: P10 (seeded `inStock:false`) → 422 INSUFFICIENT_STOCK; no stock count disclosed |
| Submit repeated lines for one product | Quantities aggregate before the cap/stock check; errors cannot be bypassed | API dry run: P01 2+3 → 200, one line ×5, 21250; P01 6+5 → 422 INVALID_QUANTITY |
| Compare catalogue before/after valid and rejected validation | No stock reservation/change; no order or slot created | API dry run: `/api/products` byte-identical before and after all requests (the app has no order/slot endpoints yet) |
| Correct an invalid cart and resubmit | Error clears; success is visible and keyboard/screen-reader feedback works | Pending integrated UI |

API examples (inspect current catalogue first):

```sh
curl -sS http://127.0.0.1:8080/api/products
curl -i -H "Content-Type: application/json" -d '{"items":[{"productId":"P01","quantity":1}]}' http://127.0.0.1:8080/api/cart/validate
curl -i -H "Content-Type: application/json" -d '{"items":[{"productId":"P01","quantity":1.5}]}' http://127.0.0.1:8080/api/cart/validate
```

Expected API statuses: 200 for an available valid item; 422 / INVALID_QUANTITY for the fractional quantity.

### 3.1 Technical dry run (not a stakeholder demonstration)

Executed by Selim Kara (AI-assisted) on 2026-12-01 against merged main `20c426eee61fa6a66726fc541e37d0dbb16db6d2` in a Linux container with OpenJDK 21.0.13 and Maven:

| Check | Actual result |
| --- | --- |
| `mvn -B clean verify` | Exit 0; 59 tests, 0 failures, 0 errors, 0 skipped (AppTest 4, CatalogueTest 11, CatalogueApiTest 5, CartValidatorTest 16, CartApiTest 23) |
| `node --test frontend/tests/*.test.mjs` | 1 test, 1 pass, 0 fail (starter test on main; GDS-05 UI is not merged) |
| `java -jar target/grocery-delivery.jar` + `scripts/smoke-test.sh` | Health endpoint and homepage passed |
| API walkthrough (table above) | All nine requests returned the expected status and error code; catalogue unchanged |

Raw output: [evidence/sprint1-api-dry-run.log](evidence/sprint1-api-dry-run.log). Docker, the browser UI and accessibility behaviour were **not** exercised. This rehearsal checks that the increment is demonstrable; it is not client feedback, acceptance or a Sprint Review.

Demonstration record: planned for the Sprint 1 Review on 2026-12-06 (date from interview Q16; time **pending**); client role-player **Sıla Karaköse (store manager role, agreed 2026-12-01 in PR #20)**; presenter **Selim Kara (planned)**; attendees **pending**; revision/environment/run URL **pending**; evidence location **pending**. If only the API is demonstrated, record that limitation and do not mark the integrated browser flow complete.

## 4. Client feedback and Sprint Goal decision

| Feedback ID | Speaker / role / date | Actual feedback and source | Requirement / assumption affected | Decision and owner | Follow-up issue / status |
| --- | --- | --- | --- | --- | --- |
| Pending | Not yet recorded | No stakeholder feedback collected in this packet | Pending | Pending Product Owner decision | Pending |

Check RV-1 to RV-4 with the client and ask whether the stock-rejection wording follows her Q7 examples and whether error recovery matches her Q6 expectation. Record statements with their source; proposed questions are not feedback. Link accepted changes to the SRS change log and backlog.

Final Sprint Goal decision: **achieved**. The Product Owner, Uğur Kurt, decided this in the meeting of 29 December 2026 ([SPRINT_2_REVIEW.md, section 4](SPRINT_2_REVIEW.md#4-sprint-review)). No client feedback from the Sprint 1 demonstration is recorded. The text below is the original instruction and snapshot of 1 December. At the review, record achieved / partially achieved / not achieved, supporting observations, unfinished scope and the Product Owner/client assessment. At this snapshot the backend catalogue and cart validation are merged, while the UI integration and stakeholder demonstration are still pending.

## 5. Retrospective proposal

Observed risks: (1) frontend PR #22 is awaiting review and GDS-07 is still Todo while backend validation #28 is merged; (2) the client interview was planned for week 1 but held on 2026-12-01, so the SRS and GDS-06 were built on assumptions and the limit had to change afterwards (PR #20 records this as a retrospective item, risk R2). This is evidence of remaining integration work, not a claim about why team members were delayed.

**Proposed action R-01 — owner Selim Kara:** before the next sprint review, maintain a shared contract/demo checklist covering valid cart, invalid quantity, unknown product, insufficient stock and duplicate aggregation. Attach an actual result and revision/run link for every case before presenting the integrated flow. Coordinate frontend cases with Uğur.

Measure: **5/5 cases have recorded API and integrated-UI outcomes before the next review; 0 cases are marked passed without evidence.** If a case is blocked, retain its blocked status and owner instead of counting it as passed.

Adoption/owner confirmation: **pending retrospective**. Due checkpoint: **before the next sprint review**. Completion evidence: [SPRINT_2_REVIEW.md, section 2](SPRINT_2_REVIEW.md#2-outcome-of-the-sprint-1-improvement-r-01) (5/5 API and UI outcomes, 2026-12-07). Inspection: on 29 December 2026 the team said that the action helped ([SPRINT_2_REVIEW.md, section 5](SPRINT_2_REVIEW.md#5-sprint-retrospective)). A formal adoption at the end of Sprint 1 was never recorded.

## 6. Completion checklist

- [x] Technical API dry run on main `20c426e` recorded (section 3.1).
- [ ] Recheck current main, #22 and #7 on the demo day; attach exact revision and CI run.
- [ ] Run the demonstration with an actual client or role-player.
- [ ] Record attendees, observations and sourced feedback.
- [ ] Record the final Sprint Goal outcome and unfinished scope.
- [ ] Confirm the retrospective action, owner and measurable checkpoint.
- [ ] Link all evidence on #8; request human review before closing it.

AI tools assisted with preparing this packet. No meetings, feedback, acceptance or approvals were generated as evidence.
