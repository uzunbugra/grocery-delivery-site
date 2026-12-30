# Selim — demo and individual defense preparation

Preparation for GDS-18, 30 December 2026. Proposed script; no rehearsal, meeting attendance or Sprint 3 decision is claimed.

## My contribution, in about two minutes

“I worked on the SRS and its models/traceability, cart validation, the approved evening-capacity change and the 100-product catalogue. I also performed revision-specific checks and follow-up reviews. The evidence is the merged PRs #21/#28/#30/#32/#34/#62/#73/#76 and my contribution row in FINAL_REPORT.md.

“For cart validation I first wrote tests that rejected invalid quantities and unavailable stock. The whole-suite Red revision 6c4229a has 36 cases with 12 expected failures; Green e2c7ddb passes 36, and refactor ec09e3a passes 59. The focused CartValidatorTest cycle has 16 cases: focused and whole-suite counts are different scopes.

“CR-02 changed windows beginning at 17:00, 18:00 and 19:00 from capacity 4 to 3. Daytime remains 4. Validation alone cannot reserve anything; placement must enforce stock and capacity atomically. Cancellation releases exactly one reservation once. Boundary and contention evidence is in GDS14_VERIFICATION.md.

“My independent RC1 check was 923 Java, 78 frontend and 14 script cases. The later RC2 result of 924/78/14 is attributed to Alper. Test repetitions are included in these counts. I keep the revision and runner separate from the result.”

## Questions I should be able to answer

| Question | Answer and evidence |
| --- | --- |
| Why not reserve stock while editing a cart? | Client Q5: only confirmation reserves it. Placement revalidates availability; stale checks cannot guarantee success. SRS SR-04/SR-08/SR-13. |
| What prevents a fourth evening order? | The server's transaction checks current slot usage against capacity 3. A browser check is insufficient. GDS14_VERIFICATION.md and EveningCapacityTest. |
| What changes when an order is cancelled twice? | The first valid owner cancellation changes state and releases stock/one place; repeats return the existing outcome without a second release. SRS SR-10/SR-11. |
| How is ownership trusted? | Caller identity comes from the authenticated server session, not a customer ID supplied by the request. Unknown and foreign orders must not reveal ownership. SESSIONS.md and OrdersApiTest. |
| What are the three significant defects? | #37 quantity aggregation overflow; #54 checkout pending-state reset; #65 contact details surviving sign-out. Their Red/Green revisions are in FINAL_REPORT.md section 8. #64 is an additional integration regression. |
| Did R-02 prove the process improved? | Browser-check records went from 2/7 to 2/2, but the later sample is only two PRs and predates formal adoption. This is a scoped comparison, not causal proof. |
| Did all Scrum events occur as planned? | Only report what retained sources establish. PROCESS_EVIDENCE.md distinguishes written plans and actual adaptation records from missing event evidence. |
| What does recovery prove? | Confirmed writes survive the recorded restart/SIGKILL and restore exercises. A physical power cut was not tested; flush-honouring storage remains a condition. |

## Proposed slot in the shared 15-minute demo

Confirm timing and handoffs with the team before use. Use synthetic accounts/data in an isolated demo instance, record the actual tag/SHA and do not overwrite another person's running instance.

| Time | Proposed presenter | Activity |
| --- | --- | --- |
| 0:00–2:00 | Uğur | Product goal, client and scope; identify the release revision. |
| 2:00–5:00 | Yusuf | Catalogue/cart; reject quantity 6; demonstrate a correctable stock error. |
| 5:00–8:00 | Alper | Place an order and explain atomic stock/slot reservation. |
| 8:00–10:30 | Selim | Explain daytime 4/evening 3; show an eligible evening window full after three orders, fourth rejection, owner cancellation and availability reopening. |
| 10:30–12:30 | Buğra | Release/CI identity and recorded recovery evidence. |
| 12:30–15:00 | Team | Three defects, before/after process evidence, limitations and questions. |

For Selim's segment choose a future evening window that meets the one-hour lead/cancellation cutoff. Prepare synthetic fixtures in the isolated instance beforehand. Check the browser matches the server after cancellation; use the current UI's refresh behaviour if needed. A failure or stale display must be reported as observed. The exact concurrency/boundary proof comes from the linked automated tests, not from manually racing clicks.

## Sprint 3 Review/Retrospective facilitation

Selim can facilitate; Uğur owns the Sprint Goal/product acceptance decision. Preparation is complete; the event remains to be held and recorded.

1. Record actual date, participants and demonstrated tag/full SHA.
2. Inspect the working flow and obtain actual client feedback; quote only what was said.
3. Ask the Product Owner for the Sprint Goal decision and remaining backlog changes.
4. Inspect R-01 and R-02 evidence and their limits; select one next improvement with an owner and a measure.
5. Link the resulting notes to #18. Do not treat this agenda as completed minutes.

**Selim's proposed next improvement (not a team decision):** retain one dated goal/impediment/next-step entry for each actual progress check, including when a call is replaced by a thread. Measure the proportion of actual check-ins with a retained entry. Agree the owner and target with the team.
