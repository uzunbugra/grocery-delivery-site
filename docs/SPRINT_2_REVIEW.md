# Sprint 2 review and retrospective — GDS-14

**Status: technical evidence recorded; the team's Review and Retrospective are still to be held.** Sections 1 to 3 were executed. Sections 4 and 5 are for the team to fill in. No meeting, attendance, feedback or acceptance is claimed here.

Work item: [GDS-14 #14](https://github.com/uzunbugra/grocery-delivery-site/issues/14). Sprint Goal ([SCRUM.md](SCRUM.md)): place and cancel an order while preserving stock and slot limits when requests compete.

## 1. Integrated increment

Revision `24e8274ad25f1f4b39e112dd3e5a79d0705449dd` on `main`.

| Check | Result |
| --- | --- |
| [CI and test deployment](https://github.com/uzunbugra/grocery-delivery-site/actions/runs/47710171269) | Backend, frontend and "Package and deploy to test" jobs passed. 921 Java and 69 frontend tests, 0 failures. The deployed container passed the smoke test and its database survived a container replacement. |
| Approved rule change CR-02 | Merged in [#62](https://github.com/uzunbugra/grocery-delivery-site/pull/62). Requirements, tests and migration: [GDS14_VERIFICATION.md](GDS14_VERIFICATION.md). |
| Order flow | Sign-in, placement, My orders, cancellation and checkout merged in #55, #56, #58, #50, #53 and #65. |

### CR-02 through the integrated browser flow

Run on 2026-12-07 with Claude Code: local Docker 29.8.0, image built from the revision above, packaged seed, synthetic account `demo-ada`. A script in the browser operated the page's own controls.

| Step | Observed |
| --- | --- |
| Place orders 1 and 2 in the Wednesday 9 December 17:00–18:00 window | Both confirmed; the window stays available |
| Place order 3 | Confirmed; the window shows "17:00–18:00 (full)" and cannot be selected |
| Cancel ORD-000003 from My orders | "Order ORD-000003 was cancelled."; the card shows Cancelled |
| Refresh slots | The window is available again |

Observation: the freed place appears only after **Refresh slots**; cancelling does not reload the slot list by itself. The server state is correct, so this is a usability item for the team to prioritise.

## 2. Outcome of the Sprint 1 improvement (R-01)

Proposed in [SPRINT_1_REVIEW.md](SPRINT_1_REVIEW.md#5-retrospective-proposal), owner Selim Kara. Measure: 5/5 cases have recorded API and integrated-UI outcomes before the next review, and no case is marked passed without evidence.

Before (2026-12-01, `20c426e`): 5/5 API outcomes, 0/5 integrated-UI outcomes. After (2026-12-07, revision and environment above): **5/5 API and 5/5 UI outcomes.**

| Case | API: `POST /api/cart/validate` | Browser |
| --- | --- | --- |
| Valid cart | P01 × 1 → `200`, total 4250 | "Your cart is valid. Total: 42.50 TRY." |
| Invalid quantity | 0, -1, 1.5 and 6 → `422 INVALID_QUANTITY` | All four values stay in the field, marked invalid, with "Quantity must be between 1 and 5." or "Enter a whole number from 1 to 5." |
| Unknown product | `NOPE` → `422 UNKNOWN_PRODUCT` | "This product is no longer in the catalogue. Remove it to continue." The server was restarted without P20 while P20 was in the open page's cart. |
| Insufficient stock | P10 × 1 → `422 INSUFFICIENT_STOCK` | P15 × 2 with one in stock: "The requested quantity is not available. Reduce the quantity or remove the item to continue." After reducing to 1, the cart is valid. |
| Duplicate aggregation | P01 2+3 → `200`, one line × 5; 3+3 → `422 INVALID_QUANTITY` | Adding P01 twice gives one line, total 85.00 TRY. The UI never sends duplicate lines. |

The team's adoption of R-01 was never recorded (Sprint 1 packet, section 5). The measure was met by this run, at the start of Sprint 2; whether the action helped is for the Retrospective to decide.

## 3. Facts for the Retrospective

From the GitHub history up to 2026-12-06, before the remaining Sprint 2 PRs were merged:

- 20 merged PRs: median 31 hours from opening to merge; 9 took more than 40 hours. The longest feature PR, #29, changed 29 files and took 124 hours.
- All 20 were merged by one person. 19 reviews were dismissed; some by syncs with `main`, some by real code changes.
- `App.java` was changed in 8 PRs. #62 merged with `main` without a text conflict but did not compile (#64).
- The checkout confirmation kept the previous customer's address and phone after sign-out. It was found only when #50 and #53 were run together, and fixed in #65.

Change already made on 2026-12-07 by the repository owner: `main` no longer requires an approving review. CI is still required and only the owner can merge. The Definition of Done still asks for a peer review.

**Proposed action R-02 (not yet agreed; owner to be chosen):** keep at most one open PR per person and run the combined flow in a browser before merging PRs that share a page or route. Measure in Sprint 3: median time from opening to merge below 31 hours, and no integration defect found after merge.

## 4. Sprint Review — to be filled in by the team

| Field | Record |
| --- | --- |
| Date and participants | |
| Revision demonstrated | |
| Client or role-player feedback (who, exact words, source) | |
| Sprint Goal outcome, decided by the Product Owner | |
| Unfinished scope and backlog changes | |

## 5. Sprint Retrospective — to be filled in by the team

| Field | Record |
| --- | --- |
| Date and participants | |
| R-01: adopted? Did it help? | |
| What went well, what did not | |
| Agreed action, owner and measure (R-02 or another) | |

AI assistance: Claude Code ran the checks in sections 1 and 2 and drafted this document for Buğra Uzun. It did not generate any meeting record, feedback or decision.
