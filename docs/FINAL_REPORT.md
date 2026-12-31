# Final report — Grocery Delivery Site (GDS-18)

**Status: ready for review, 31 December 2026.** Coordinated by Uğur Kurt for Team 42. Work item: [GDS-18 #18](https://github.com/uzunbugra/grocery-delivery-site/issues/18).

The RC1 results below retain their original revision, `e373b2a`. Selim checked his sections against `main` at `9e32e5f` and the linked GitHub records on 30 December 2026; RC2 results are separately attributed below. Text marked **PENDING** has no evidence yet. Section 12 lists every open point with its owner. Nothing marked pending may be read as done.

| Item | Value |
| --- | --- |
| Original candidate (RC1 evidence below) | [`v1.0.0-rc1`](https://github.com/uzunbugra/grocery-delivery-site/tree/v1.0.0-rc1), tagged on 29 December 2026 ([#72](https://github.com/uzunbugra/grocery-delivery-site/issues/72)) |
| Source revision of RC1 | `e373b2ac4a4d6753d83101907d2657ce95e1aaa4` |
| CI run and image of RC1 | [Run 50633904552](https://github.com/uzunbugra/grocery-delivery-site/actions/runs/50633904552), [Docker image](https://github.com/uzunbugra/grocery-delivery-site/actions/runs/50633904552/artifacts/17368349458), kept until 20 March 2027 |
| Final release | [v1.0.0](https://github.com/uzunbugra/grocery-delivery-site/releases/tag/v1.0.0), published on 30 December 2026 at 9e32e5f54d885135cc0604972af790085a3430fe. [CI 52828015354](https://github.com/uzunbugra/grocery-delivery-site/actions/runs/52828015354) passed 924 backend and 78 frontend tests, smoke checks and the data persistence check. The release includes the tested Docker image and SHA-256 file. |

**Latest assessed candidate:** [`v1.0.0-rc2`](https://github.com/uzunbugra/grocery-delivery-site/releases/tag/v1.0.0-rc2), `b27c6375f2aef855f7ecdb0afd733e58b87fc2ae`, [CI 52808751775](https://github.com/uzunbugra/grocery-delivery-site/actions/runs/52808751775). RC1 and RC2 are separate runs; neither is described here as the final release.

## 1. Product and scope

**Client.** The client is simulated: the manager of a small neighbourhood grocery store. Sıla Karaköse, who is not a member of Team 42, plays this role and also reviews the requirements ([STAKEHOLDERS.md, section 1](STAKEHOLDERS.md#1-client)).

**Problem.** Phone orders and a spreadsheet make it easy to sell items that are out of stock and to promise more deliveries than the store can make.

**Outcome.** A customer places or cancels a simulated delivery order. The system never commits more stock than is available, or more orders than a delivery window can take, even when orders compete.

| Capability | State on `e373b2a` |
| --- | --- |
| Browse a seeded catalogue of 100 synthetic products | On `main` |
| Edit a cart and check it against stock | On `main` |
| Choose a delivery window with free capacity | On `main` |
| Place an order that reserves stock and a window together | On `main` |
| Cancel an own order and release both | On `main` |
| Sign in with a seeded account and see own orders | On `main` |

**Out of scope:** real payments, courier tracking, route optimisation, registration, and an administration screen. All customer, address and product data is synthetic.

## 2. Method and plan

The team worked in three Sprints. Sprint 3 ran through 31 December. Selim Kara subsequently confirmed a 16 November 2026 project start; the corrected periods below supersede the earlier 23 November-based plan. Actual evidence dates have not been shifted to fit the calendar. The 29 December Sprint 2 Review and the 30 December release fell within Sprint 3. Roles, workflow and the Definition of Done are in [SCRUM.md](SCRUM.md).

| Sprint | Goal | Delivered | Sprint Goal decision by the Product Owner |
| --- | --- | --- | --- |
| 1, 16–29 Nov | Browse a seeded catalogue and validate a cart | GDS-01 to GDS-08 closed. [Record](SPRINT_1_REVIEW.md) | **Achieved**, decided on 29 December |
| 2, 30 Nov – 13 Dec | Place and cancel an order while preserving stock and slot limits | GDS-09 to GDS-13 closed on 7 December, then #69, #71 and #77; GDS-14 closed on 30 December after #79 merged. [Record](SPRINT_2_REVIEW.md#4-sprint-review) | **Achieved**, decided on 29 December |
| 3, 14–31 Dec | Install, verify and demonstrate the versioned MVP, including recovery | `v1.0.0-rc1` tagged on 29 December, followed by assessed RC2. GDS-17 and #38 completed; RC2 recovery evidence merged in #83. Final release published and its HTTP acceptance and performance checks passed. | **Achieved**, decided on 30 December, as reported by Alper Tekin |

**Sprint 1 demonstration.** Selim Kara stated on [#8](https://github.com/uzunbugra/grocery-delivery-site/issues/8) that it took place on 2 December 2026 with all five team members. No client feedback from it is recorded.

**Sprint 2 Review and Retrospective.** Held on 29 December 2026 with all five team members and the client role-player. Sıla Karaköse said that placing and cancelling orders works as she expected and that nothing is missing in the basic operations. In the final version she also wants to see payment and heavy use. The team accepted R-02 (section 8) and deferred #74.

**Sprint 3 Review and Retrospective.** Held on 30 December 2026 at 15:00 with all five team members, as reported by Alper Tekin. The Product Owner decided that the Sprint 3 goal was achieved, and the team found the result sufficient. The team found that R-02 goes well, and all members approved the contribution table. The meeting was before v1.0.0-rc2 was published. [Record](evidence/gds18-delivery/05-SPRINT3-REVIEW-RETROSPECTIVE-KAYDI.md)

**Planning and Daily Scrum evidence:** [Selim’s reconciliation](PROCESS_EVIDENCE.md) separates the written plan and recorded adaptations from missing event/replacement-thread evidence. [Selim’s defense and proposed demo segment](preparation/SELIM_DEFENSE.md) are prepared; they are not a completed rehearsal or Sprint 3 event.

### Deviations from the plan

| Plan | What happened | Effect |
| --- | --- | --- |
| Client interview in week 1 | Held on 1 December, in week 3 under the corrected calendar | Early requirements were assumptions. The quantity limit had to change after it was implemented (CR-01). |
| Separate requirements reviewer | The client role-player also reviewed the requirements | The review is less independent. The reason is in [STAKEHOLDERS.md](STAKEHOLDERS.md#1-client). |
| Steady integration during Sprint 2 | Sixteen PRs merged between 20:00 on 6 December and 01:27 on 7 December | Stacked PRs caused conflicts and repeated reviews ([SPRINT_2_PROGRESS.md](SPRINT_2_PROGRESS.md#2-integration-status-of-sprint-2-work)). |
| Sprint 2 Review and Retrospective by 13 December | Held on 29 December, sixteen days after the corrected Sprint 2 end | R-02 was formally adopted on 29 December. The PRs in the comparison below predate that decision. |
| Earlier plan: code freeze on 23 December | Done on 29 December, six days after that target | Candidate acceptance, performance and recovery evidence was completed in the closing days of Sprint 3. |

## 3. Requirements and changes

[SRS.md](SRS.md) v0.7 has 6 user requirements, 15 system requirements and 4 measurable non-functional requirements. It also has two operation forms, a decision table, three scenarios and the UML models: use case, class, state and two sequence diagrams. They come from document analysis and a client interview ([STAKEHOLDERS.md, section 7](STAKEHOLDERS.md#7-elicitation)).

### Approved rule changes

Both changes affected a rule that was already implemented. Details, replaced tests and impact: [CHANGE_REQUESTS.md](CHANGE_REQUESTS.md).

| Change | Source | Tests first | Result |
| --- | --- | --- | --- |
| **CR-01:** at most 5 units per product, previously 10 | Client interview, 1 December (Q4) | `092b9d4` | `f2a4e20`, [#34](https://github.com/uzunbugra/grocery-delivery-site/pull/34), [#22](https://github.com/uzunbugra/grocery-delivery-site/pull/22), [#33](https://github.com/uzunbugra/grocery-delivery-site/pull/33) |
| **CR-02:** windows starting at 17:00, 18:00 and 19:00 take 3 orders, previously 4 | Written client approval, 3 December ([9.3](STAKEHOLDERS.md#93-cr-02-approval)) | `5da5f64` | `a09d2c8`, [#62](https://github.com/uzunbugra/grocery-delivery-site/pull/62), [verification](GDS14_VERIFICATION.md) |

### Client clarifications

| ID | Decision | Date |
| --- | --- | --- |
| FB-01 | A past order stays "Placed" with "Delivery window ended". There is no "Completed" state. | 3 December |
| FB-02 | Cancelled orders stay in My orders. | 3 December |
| RF-01 | If the window fills before confirmation, no order is created. | 3 December |
| RF-02 | Cancellation is allowed up to and including one hour before the window starts. | 3 December |
| RF-03 | An operation already confirmed to the customer must survive a power cut. | 6 December |

**Client feedback on the Sprint 2 increment:** positive (FB-03, FB-04). Her exact words are in [SPRINT_2_REVIEW.md](SPRINT_2_REVIEW.md#client-feedback).

**Client acceptance of RC2.** Alper Tekin recorded the client role-player’s acceptance on 30 December. The final release used the same application code. [Acceptance record](https://github.com/uzunbugra/grocery-delivery-site/issues/15#issuecomment-8231122140).

## 4. Design and main decisions

A static page (`frontend/index.html`) calls a Java 21 service that uses the JDK HTTP server. All changing data is in one SQLite file. Docker packages the page and the service together.

| Responsibility | Main classes |
| --- | --- |
| Catalogue and cart check | `Catalogue`, `CartValidator`, `CartApi` |
| Delivery windows | `SlotSchedule` |
| Placement and cancellation rules | `OrderPlacement`, `OrderCancellation`, `CancellationPolicy` |
| Atomic storage | `ReservationStore`, `SqliteReservationStore`, `InMemoryReservationStore` |
| Sign-in and order routes | `CustomerSessions`, `SessionApi`, `OrdersApi` |

| Decision | Reason | Trade-off |
| --- | --- | --- |
| Embedded SQLite, one transaction per placement or cancellation ([ADR-0001](adr/0001-persistence.md)) | Stock, window and order change together or not at all. No second service is needed. | Only one service instance may use the file. |
| Confirm to the customer only after the commit is synced (RF-03, [#63](https://github.com/uzunbugra/grocery-delivery-site/pull/63)) | A confirmed order must not disappear | Relies on storage that honours flush requests. A physical power cut was not tested; the Product Owner accepted this ([#60](https://github.com/uzunbugra/grocery-delivery-site/issues/60)). |
| The owner of an order comes only from the server session (A9) | A request cannot claim another customer's identity | Sessions are in memory, so a restart signs customers out. |
| Unknown orders and other customers' orders give the same answer | Does not reveal that an order exists | The message is less specific. |
| Reserve stock at confirmation, not in the cart (Q5) | Stock goes to whoever completes an order first | A checked cart can still fail at placement, so the page explains what to correct (SR-13). |
| Initially defer `TCP_NODELAY` (29 December); subsequently merge [#74](https://github.com/uzunbugra/grocery-delivery-site/pull/74) into RC2 | Historical deferral was superseded; assessed RC2 load results are in [NFR01_LOAD_TEST.md](NFR01_LOAD_TEST.md) | Keep RC1 and RC2 measurements tied to their revisions. |

## 5. Test-driven development

One cycle per member is shown here. On 29 December each revision was exported with `git archive` and its tests were run again (Windows 11, Java 21, Node.js 26.14.0). The historical results matched the original records. The 31 December follow-up is recorded separately below.

| Member, item | Rule | Red | Green | Refactor |
| --- | --- | --- | --- | --- |
| Selim Kara, GDS-06 (SR-03, SR-04) | Cart validation | `6c4229a`: 36 cases, 12 failures | `e2c7ddb`: 36 of 36 | `ec09e3a`: 59 of 59 |
| Alper Tekin, GDS-09 (SR-07, SR-08) | Atomic placement | `e25e4ad`: 235 cases, 213 failures | `7102b8e`: 235 of 235 | `a6e7ee6`: 235 of 235 |
| Buğra Uzun, GDS-10 (SR-10, SR-11) | Atomic cancellation | `951f849`: 784 cases, 208 failures and errors | `adab2bd`: 785 of 785 | [5f533c8](https://github.com/uzunbugra/grocery-delivery-site/pull/85), 924 of 924 after the 31 December follow-up |
| Yusuf Eren Bozkurt, GDS-11 (SR-05, SR-13) | Checkout and stale stock | `fec1687`: 54 tests, 8 failures | `6e5f265`: 54 of 54 | [9dbe3cf](https://github.com/uzunbugra/grocery-delivery-site/commit/9dbe3cf), 54 of 54 |
| Uğur Kurt, GDS-07 (SR-05) | Cart check results on the page | `434b202`: 19 tests, 10 failures | `044f080`: 19 of 19 | `cfe78ba`: 19 of 19 |

**Selim’s independent TDD check, 30 December:** clean detached checkouts of `6c4229a`, `e2c7ddb` and `ec09e3a`, Java 21 on macOS, `mvn -q clean verify`. Surefire XML totals reproduced 36/12 failures, 36/0 and 59/0 respectively, with no errors or skips. The focused `CartValidatorTest` Red/Green cycle has 16 cases; the table counts the whole suite, including existing tests ([CART_VALIDATION.md](CART_VALIDATION.md)).

Buğra’s post-release refactor extracted the cancellation policy snapshot mapping. Java 21 verification passed 924 of 924 tests before and after the change. After the refactor, 78 frontend and 14 script tests also passed.

**Why the Red runs show missing behaviour:**

- `6c4229a`: expected `INVALID_QUANTITY` but was `INVALID_CART`. The specific rules did not exist yet.
- `e25e4ad`: in all 200 races both customers were rejected with "not implemented". Exactly one should win.
- `951f849`: `UnsupportedOperationException`. The store could not cancel yet.
- `fec1687`: the checkout fields were missing from the page.
- `434b202`: `app.validateCart is not a function`, and the button was missing.

More cycles are recorded in [ORDER_DETAILS.md](ORDER_DETAILS.md), [CHECKOUT_UI.md](CHECKOUT_UI.md), [DELIVERY_SLOTS.md](DELIVERY_SLOTS.md), [CART_VALIDATION_UI.md](CART_VALIDATION_UI.md) and the PR descriptions.

## 6. Test results

Run on 29 December 2026 on `e373b2a` (Windows 11, Java 21, Node.js 26.14.0). This commit was tagged `v1.0.0-rc1` later that day. It is the original release candidate, not the final release.

| Suite | Result |
| --- | --- |
| `mvn --batch-mode clean verify` | 923 test cases, 0 failures, 0 errors, 0 skipped |
| `node --test frontend/tests/` | 78 of 78 |
| `node --test scripts/tests/` | 14 of 14 |

Selim Kara ran the same three suites on the candidate in a separate clean checkout on 29 December and got the same results ([Selim Kara's record](https://github.com/uzunbugra/grocery-delivery-site/issues/17#issuecomment-8199704181)).

**RC2 follow-up, attributed to Alper Tekin:** on `b27c637`, 924 Java cases, 78 frontend tests and 14 script tests passed. Core coverage remained 482/502 lines and 215/242 branches; all-Java lines were 963/1,042 (92.4%). These are not Selim’s RC1 rerun results ([dated GDS-17 record](https://github.com/uzunbugra/grocery-delivery-site/issues/17#issuecomment-8232033018)).

The Java number counts every repetition. Contention tests run 100 times each, so it is not the number of different tests.

**Coverage (JaCoCo, Java only):**

| Scope | Lines | Branches |
| --- | --- | --- |
| Core rules and stores: `CartValidator`, `OrderPlacement`, `OrderCancellation`, `CancellationPolicy`, `SlotSchedule` and both reservation stores with their transactions | 482 of 502 (96.0%) | 215 of 242 (88.8%) |
| All Java classes, no exclusions | 960 of 1,038 (92.5%) | 453 of 562 (80.6%) |

The JavaScript on the page has tests, but its coverage is not measured.

**Controlled faults.** These were deliberate changes in a working copy, not real incidents.

- **Lock removed:** with the lock in `InMemoryReservationStore` removed, all 201 contention tests failed: two customers received the same last unit, and 32 orders were accepted for 5 units. The lock was restored and the tests passed ([#29](https://github.com/uzunbugra/grocery-delivery-site/pull/29), [ORDERS.md](ORDERS.md)).
- **Sign-in check inverted, on the candidate:** the test `placementBindsOwnerFromSessionAndReturnsCreatedOrder` failed with 401 instead of 201. The code was restored and the test passed ([Selim Kara's record](https://github.com/uzunbugra/grocery-delivery-site/issues/17#issuecomment-8199704181), 29 December).

### From requirement to test

| Requirement | Rule | Tests in `src/test` and `frontend/tests` |
| --- | --- | --- |
| UR-01, SR-01 | Catalogue | `CatalogueTest`, `CatalogueApiTest`, `catalogue-cart.test.mjs` |
| UR-02, SR-02 | Cart editing | `catalogue-cart.test.mjs` |
| UR-03, SR-03 to SR-05 | Cart validation | `CartValidatorTest`, `CartApiTest`, `cart-validation.test.mjs` |
| UR-04, SR-06 | Delivery windows | `SlotScheduleTest`, `SlotApiTest`, `slot-selection.test.mjs` |
| UR-04, SR-07, SR-08 | No overselling | `OrderPlacementContract`, `OrderPlacementConcurrencyContract`, `EveningCapacityTest` |
| UR-05, SR-09, SR-14 | Own orders only | `OrdersApiTest`, `SessionApiTest`, `order-details.test.mjs`, `session-orders.test.mjs` |
| UR-06, SR-10, SR-11 | Cancellation | `OrderCancellationContract`, `CancellationPolicyTest`, `cancel-slots.test.mjs` |
| SR-12 | Data survives a restart | `SqliteReservationStoreTest`, `PersistentAppTest`, `scripts/restart-check.sh` |
| SR-13, SR-15 | Correct the cart; address and phone | `OrderPlacementContract`, `checkout.test.mjs` |

The `Contract` classes run against both the in-memory and the SQLite store.

### Non-functional requirements

| NFR | Target | Result so far | Assessed result |
| --- | --- | --- | --- |
| NFR-01 | p95 at most 500 ms, no server errors | The final v1.0.0 image also passed: catalogue p95 23.77 ms and cart validation p95 11.22 ms, zero server errors and unexpected responses. Ten clients, 100 products and 1,000 measured requests per operation. [Summary](evidence/gds-v1.0.0-final-checks/summary.md) and [raw samples](evidence/gds-v1.0.0-final-checks/samples.csv). | **Passed on RC2.** Catalogue p95 32.81 ms and cart validation p95 21.66 ms, zero server errors. [RC2 evidence](NFR01_LOAD_TEST.md), merged in #84. |
| NFR-02 | 100 races each: one winner, one release | Last-stock, last-slot and repeat cancellation checks cover both stores. | **Passed on RC2.** [GDS-17 assessment](https://github.com/uzunbugra/grocery-delivery-site/issues/17#issuecomment-8232033018). The final image also passed the focused HTTP races and cancellation checks below. |
| NFR-03 | Keyboard-only run passes | Automated focus and error-message tests. | **Passed on RC2.** The keyboard-only run covered placement and cancellation. [Test record](https://github.com/uzunbugra/grocery-delivery-site/issues/15#issuecomment-8230962599). |
| NFR-04 | Setup in at most 10 minutes by another person | Yusuf Eren Bozkurt’s Windows 11 Pro computer, Docker Engine 28.5.1 (linux/amd64). Claude Code scripted the README steps at Yusuf’s request. | **Passed on v1.0.0** (9e32e5f), 31 December. Fresh clone, build with no cached layers, start, homepage and health checks in **142 seconds**. Empty builder preparation took another 32.1 seconds, bringing the total to about 174 seconds against the 600-second limit. [Test evidence](evidence/gds16-nfr04/README.md). |

**SC-01 to SC-03 passed over HTTP on the published v1.0.0 image.** The run covered cart boundaries, races for the last unit and slot, cancellation ownership, single release after repeat cancellation and persistence after restart. [Transcript](evidence/gds-v1.0.0-final-checks/acceptance.txt) and [runner](evidence/gds-v1.0.0-final-checks/acceptance.py). The browser and client acceptance results retain their RC2 revision in [#15](https://github.com/uzunbugra/grocery-delivery-site/issues/15).

## 7. Continuous integration and delivery

The pipeline is [`.github/workflows/ci-cd.yml`](../.github/workflows/ci-cd.yml). Backend and frontend tests run first, and packaging needs both to pass. On `main`, the pipeline builds an image labelled with its commit, starts it, runs the smoke test, checks that data survives a container replacement and publishes the image.

- **History up to 29 December:** 266 recorded runs, all successful, 37 of them on `main`. The first failed runs came later that day.
- **Genuine failed pipeline, 29 December:** both test jobs failed on #79 and #74 although the tests passed ([run 52558317266](https://github.com/uzunbugra/grocery-delivery-site/actions/runs/52558317266)).
  - **Cause:** the artifact storage was full, and the report upload was part of the test jobs. Every merge stored a 120 MB image for 90 days.
  - **Fix:** [#81](https://github.com/uzunbugra/grocery-delivery-site/pull/81) stops an upload problem from failing the tests, stores fewer images and shortens retention. In [run 52559917433](https://github.com/uzunbugra/grocery-delivery-site/actions/runs/52559917433) the storage was still full, and both test jobs passed.
  - #81 subsequently merged as `69922c2`; the reviewed main run passed (six successful checks, two skipped).
- **Merging:** only the repository owner can merge to `main`. It needs both test checks and one approving review.
- **Review exceptions:** #58 had an approval before later changes; #65 and #67 merged without a peer approval. Follow-up review of the final revisions was therefore still needed. Selim Kara reviewed and approved all three on 16 December ([record](SPRINT_2_REVIEW.md#6-follow-up-reviews-and-selims-retrospective-contribution--2026-12-16)).

**Post-release refactor.** Alper Tekin approved [#85](https://github.com/uzunbugra/grocery-delivery-site/pull/85), merged as 5f84118580449163d147967c6cda941ec56c62d7. [Main CI 52850219801](https://github.com/uzunbugra/grocery-delivery-site/actions/runs/52850219801) passed 924 backend and 78 frontend tests, Docker smoke checks, data persistence after container replacement and image publication. The v1.0.0 tag points to the earlier release revision.

**Recovery evidence so far:**

- Alper Tekin rolled back and forward between two CI images on 6 December, about 2 seconds per switch, and checked old and new database schemas in both directions ([#16](https://github.com/uzunbugra/grocery-delivery-site/issues/16)). The schema part used locally built images.
- Buğra Uzun and Alper Tekin each placed and cancelled orders over HTTP, killed the container and read the data back. Every confirmed operation was still there ([#60](https://github.com/uzunbugra/grocery-delivery-site/issues/60)).

**RC2 follow-up:** Buğra’s 30 December [release-image recovery rehearsal](evidence/gds16-rc2/README.md), merged in #83, passed RC2 → RC1 → RC2 rollback/forward, confirmed-write recovery after SIGKILL, reset and offline-backup restore. This does not simulate a physical power cut or a schema downgrade. Independent setup (NFR-04, section 6) and final release publication are separate checks.

## 8. Defects and process learning

### Significant defects

Final three: **#37, #54 and #65**, as recorded in [Alper’s completed GDS-17 assessment](https://github.com/uzunbugra/grocery-delivery-site/issues/17#issuecomment-8232033018). Selim checked this selection against the recorded Red/Green revisions. #64 remains an additional integration example; the deliberate sign-in fault in section 6 is a test-strength experiment, not a genuine defect.

| Defect | Type | Found by | Cause | Fix and regression test |
| --- | --- | --- | --- | --- |
| [#54](https://github.com/uzunbugra/grocery-delivery-site/issues/54): editing the cart during checkout allowed a second order request | State, concurrency | Review of #53 | Clearing the messages also cleared the "pending" state | `af3ef4a` → `d4c78cb` |
| [#37](https://github.com/uzunbugra/grocery-delivery-site/issues/37): very large quantities overflowed instead of being rejected | Boundary | Review of #29 | Lines were added together before the limit was checked | `872cb28` → `4f97472` |
| [#65](https://github.com/uzunbugra/grocery-delivery-site/pull/65): the previous customer's address and phone stayed on screen after sign-out | Integration, privacy | Browser run of #50 and #53 together | Each part was correct alone. Nothing cleared checkout when the session ended. | `3e4d782` → `142aab4` |
| [#64](https://github.com/uzunbugra/grocery-delivery-site/issues/64): `main` and #62 merged without a text conflict but did not compile | Integration | Merge check of #62 | One branch removed a method that the other still called | Regression test `productionSchedulePreservesAuthenticatedOrderRoutes` |

**Pattern.** Isolated feature checks did not expose the missing boundary, in-flight state and cross-page/session behaviour. Targeted regression tests and combined-flow review exposed the gaps. #64 also shows why a conflict-free textual merge still needs a compile and production-route check.

### Process improvements

| Improvement | Before | After | State |
| --- | --- | --- | --- |
| **R-01:** record API and browser results for five shared cart cases before a review | 1 December: 5 of 5 API, 0 of 5 browser | 7 December: 5 of 5 API, 5 of 5 browser ([record](SPRINT_2_REVIEW.md#2-outcome-of-the-sprint-1-improvement-r-01)) | Measured. The team said on 29 December that it helped. |
| **R-02:** test the whole flow before merging a PR that changes a shared page, and write the results in the PR | 2 of 7 shared-page PRs through 7 December mentioned a browser check (#50, using mocked orders, and #65). | 2 of 2 later shared-page PRs (#75, #78) recorded browser checks; no new integration defect was reported in those records. | Proposed 7 December, formally accepted 29 December. Owner: Selim Kara. [Count and scope](https://github.com/uzunbugra/grocery-delivery-site/issues/17#issuecomment-8232033018). |

**R-02 limitation:** both later PRs merged before formal adoption on 29 December. The sample is only two PRs, earlier checks used differing setups, and absence of a reported defect is not proof of no defects. This is a baseline comparison, not evidence that adoption caused an improvement.

For information only: 20 PRs merged up to 6 December had a median of 31 hours from opening to merge. The four PRs merged after 7 December (#73, #75, #76, #78) had a median of 74 hours. This is a small sample, it is slower than before, and it does not measure R-02.

## 9. Contributions

Taken from merged PRs, reviews and issues. Counts are not a measure of performance. **Each member checks and completes their own row before submission.**

| Member | Main work | Merged PRs | Reviewed PRs of others |
| --- | --- | --- | --- |
| Uğur Kurt, Product Owner | Client contact, scope, rule changes, cart check results, delivery window selection, My orders and cancellation on the page | #20, #33, #39, #41, #45, #50, #59, #66, #68, #75, #78, #79, #81, #82 | #21, #22, #29, #32, #34, #46, #53, #55, #56 |
| Selim Kara, Scrum Master | SRS and models, cart validation, CR-02 evening capacity, 100-product catalogue, review records, checks on the release candidate | #21, #28, #30, #32, #34, #62, #73, #76 | #19, #20, #25, #31, #41, #58, #65, #67, #79 |
| Buğra Uzun | CI/CD, cancellation, sign-in, order API and session-bound routes, integration, release candidate | #19, #25, #46, #52, #55, #56, #58, #65, #67 | #21, #22, #26, #28 to #34, #39, #41, #45, #49, #50, #53, #59, #62, #63, #66, #68, #75, #76, #78 |
| Alper Tekin | Catalogue API, atomic placement, SQLite storage and ADR-0001, load test, rollback rehearsal | #26, #29, #31, #49, #63, #74, #84 | #39, #46, #52, #55, #56, #58, #59, #62, #83 |
| Yusuf Eren Bozkurt | Catalogue and cart page, checkout and recovery from stale stock | #22, #53 | #33, #39, #46, #50, #73 |

**Selim’s confirmation, 30 December:** the scope of his row is confirmed against the merged PRs and his recorded reviews. His independent RC1 checks and the TDD reruns above are distinguished from Alper’s RC2 assessment. This confirmation does not assert personal attendance at an undocumented meeting.

**Yusuf’s confirmation, 31 December:** the row is correct ([record](https://github.com/uzunbugra/grocery-delivery-site/issues/18#issuecomment-8248697529)).

**Uğur’s confirmation, 31 December:** the row is correct, with #79, #81 and #82 added ([record](https://github.com/uzunbugra/grocery-delivery-site/issues/18#issuecomment-8264619708)).

## 10. Quick start

You need Git and Docker. Full instructions: [README.md](../README.md).

```bash
git clone https://github.com/uzunbugra/grocery-delivery-site.git
cd grocery-delivery-site
git checkout --detach v1.0.0
docker build -t grocery-delivery:local .
docker run -d --name grocery-local -p 127.0.0.1:8080:8080 grocery-delivery:local
bash scripts/smoke-test.sh
```

1. Open <http://127.0.0.1:8080/> and sign in with a demo account from [SESSIONS.md](SESSIONS.md).
2. Add products and select **Check cart**.
3. Choose a delivery slot, and enter a made-up address and phone number.
4. Select **Place simulated order**. The order appears in **My orders**, where it can be cancelled.

To reset the data, remove the container. If you used a named volume, remove that too.

**Dependencies**

| Component | Version | Licence | Use |
| --- | --- | --- | --- |
| Gson | 2.15.0 | Apache 2.0 | JSON |
| sqlite-jdbc | 3.54.1.0 | Apache 2.0 | Database |
| JUnit Jupiter | 5.13.4 | EPL 2.0 | Tests only |
| JaCoCo | 0.8.14 | EPL 2.0 | Coverage only |

The page uses no external library.

## 11. Known limitations

| Limitation | Practical effect |
| --- | --- |
| A placement request has no server-side duplicate protection (Q-04) | If the answer is lost, the page tells the customer to check My orders before trying again. |
| A physical power cut was not tested | Recovery is shown for a killed process only. |
| Only one service instance can run on a database file | The system cannot be scaled out as it is. |
| Sessions are kept in memory | Customers sign in again after a restart. |
| No administration screen | Products, stock and capacities come from seed data and code. |
| Phone layout was checked only in a desktop browser at phone size, and no screen reader was used | Problems on a real phone or with a screen reader may be unknown. |

## 12. Open before submission

Dates are proposals. The team confirms them.

| Open point | Course evidence | Owner | Proposed date |
| --- | --- | --- | --- |
| **DONE:** Sprint 2 record merged in #79 (`bf3f399`); [#14](https://github.com/uzunbugra/grocery-delivery-site/issues/14) closed and project status Done | Process | Buğra, Selim | 30 Dec |
| **DONE:** RC2 client acceptance covered simulated payment and behaviour under load | Requirements | Uğur, Alper | 30 Dec |
| **DONE:** #81 merged (`69922c2`); main checks passed | CI | Buğra | 30 Dec |
| **DONE:** final image HTTP acceptance and RC2 keyboard-only run | Product, tests | Yusuf, Uğur, Buğra | 30 Dec |
| **DONE:** RC2 client feedback and acceptance recorded in #15 | Product | Uğur, Alper | 30 Dec |
| **DONE:** assessed RC2 NFR-01 results merged in #84; see section 6 | Tests | Alper | 30 Dec |
| **DONE:** section 8 records the final three defects and scoped R-02 baseline from completed #17 | Tests, process | Selim | 30 Dec |
| **DONE:** from-scratch setup is recorded in section 6, rollback with release images in #83, and [#16](https://github.com/uzunbugra/grocery-delivery-site/issues/16) was closed on 31 December | Delivery | Buğra | 31 Dec |
| **UPDATED in this PR:** SRS v0.7 links implemented changes and revision-specific verification; final acceptance remains separate | Requirements | Selim | 30 Dec |
| **EXPLANATION PREPARED; event evidence still missing:** [Planning/Daily Scrum reconciliation](PROCESS_EVIDENCE.md) links the plan and recorded adaptations and explicitly discloses missing dated event/replacement-thread records. | Process | Selim | 1 Jan |
| **DONE:** all five members confirmed their row in section 9: Selim and Yusuf in that section, and Buğra, Alper and Uğur on [#18](https://github.com/uzunbugra/grocery-delivery-site/issues/18) | Contributions | Everyone | 31 Dec |
| **DONE:** v1.0.0 published and final CI linked above | Release | Buğra | 30 Dec |
| **DONE:** Sprint 3 Review and Retrospective held on 30 December ([record](evidence/gds18-delivery/05-SPRINT3-REVIEW-RETROSPECTIVE-KAYDI.md)) | Process | Team | 30 Dec |
| **DONE:** timed team demo rehearsal on 31 December with all five members on v1.0.0, as reported by Alper Tekin: 15 minutes, matching the target, no problems reported ([record](evidence/gds18-delivery/07-DEMO-EKIP-PROVASI-2026-12-31.md)). A separate automated technical dry run of the demo flow was done the same day ([record](evidence/gds18-delivery/06-DEMO-TEKNIK-PROVA-2026-12-31.md)). [Selim’s defense notes and proposed demo segment](preparation/SELIM_DEFENSE.md) | Demo | Team | 31 Dec |
| Instructor access to the repository, board and CI, and a downloadable archive of the evidence | Submission | Buğra | 2 Jan |

## 13. Evidence index

| Evidence | Where |
| --- | --- |
| Repository, issues and CI | [Repository](https://github.com/uzunbugra/grocery-delivery-site), [issues](https://github.com/uzunbugra/grocery-delivery-site/issues?q=is%3Aissue), [CI runs](https://github.com/uzunbugra/grocery-delivery-site/actions) |
| Project board | [Grocery Delivery Site — Scrum](https://github.com/users/uzunbugra/projects/2) |
| Requirements, models and traceability | [SRS.md](SRS.md) |
| Client, interview, feedback and risks | [STAKEHOLDERS.md](STAKEHOLDERS.md), [original interview notes](interviews/2026-12-01-client-interview.tr.md) |
| Rule changes | [CHANGE_REQUESTS.md](CHANGE_REQUESTS.md), [GDS14_VERIFICATION.md](GDS14_VERIFICATION.md) |
| Decisions | [ADR-0001](adr/0001-persistence.md), [ADR-0002](adr/0002-tcp-nodelay.md), [ORDERS_API.md](ORDERS_API.md) |
| Behaviour and TDD records | [CATALOGUE.md](CATALOGUE.md), [CART_VALIDATION.md](CART_VALIDATION.md), [CART_VALIDATION_UI.md](CART_VALIDATION_UI.md), [DELIVERY_SLOTS.md](DELIVERY_SLOTS.md), [ORDERS.md](ORDERS.md), [CHECKOUT_UI.md](CHECKOUT_UI.md), [ORDER_DETAILS.md](ORDER_DETAILS.md), [SESSIONS.md](SESSIONS.md) |
| Load test and final HTTP acceptance | [RC2 load test](NFR01_LOAD_TEST.md), [final-image evidence](evidence/gds-v1.0.0-final-checks/) |
| Sprint records | [Sprint 1](SPRINT_1_REVIEW.md), [week three](SPRINT_2_PROGRESS.md), [Sprint 2](SPRINT_2_REVIEW.md), [Sprint 3](evidence/gds18-delivery/05-SPRINT3-REVIEW-RETROSPECTIVE-KAYDI.md) |
| Setup, deployment and rollback | [README.md](../README.md), [#16](https://github.com/uzunbugra/grocery-delivery-site/issues/16), [#60](https://github.com/uzunbugra/grocery-delivery-site/issues/60) |

## 14. Use of AI assistance

The team used AI tools for drafting, implementation, tests and checks. PRs and documents state where. Members remain responsible for explaining their own work.

This draft was prepared with Claude Code for Uğur Kurt from the repository, GitHub records and the course guide. It ran the tests in sections 5 and 6. It did not create any meeting, client statement, approval or decision.
