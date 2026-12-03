# Sprint 2 progress report (week three) — GDS-13

**Status: first snapshot, 2026-12-03, before Sprint 2 starts (7 December).** The week-three report is due in Sprint 2, week 1 (7–13 December). This snapshot records the state the sprint starts from. Update section 5 at the end of week three with the results actually measured then. No measurement, review or client feedback below is claimed beyond the linked evidence.

Prepared by Uğur Kurt (Product Owner). Work item: [GDS-13 #13](https://github.com/uzunbugra/grocery-delivery-site/issues/13). Sprint Goal ([SCRUM.md](SCRUM.md)): place and cancel an order while preserving stock and slot limits when requests compete.

## 1. Requirement changes

| Change | Status | Record |
| --- | --- | --- |
| CR-01: limit 10 → 5 (changes the backend rule shipped in #28) | Implemented: backend #34, cart #22, validation message #33, all merged | [CHANGE_REQUESTS.md](CHANGE_REQUESTS.md#cr-01-per-product-limit-10--5) |
| CR-02: evening windows 17:00–20:00 take 3 orders ([#40](https://github.com/uzunbugra/grocery-delivery-site/issues/40)) | Accepted on 2026-12-03 with the client's written approval and reason (STAKEHOLDERS 9.3); planned in GDS-14 (#14). | [CHANGE_REQUESTS.md](CHANGE_REQUESTS.md#cr-02-evening-delivery-windows-take-3-orders) |

Client clarifications that do not change an existing rule (weekly questions, 2026-12-03, [STAKEHOLDERS.md section 9.1](STAKEHOLDERS.md#91-weekly-questions)):

- **FB-01:** after its delivery window, an order stays "Placed" with the note "Delivery window ended". There is no "Completed" state, because the courier may be late. This matches SM-01, which has no fulfilment states.
- **FB-02:** cancelled orders stay in "My orders" as "Cancelled", so the customer can check the cancellation.

Both refine the GDS-12 acceptance criterion "the order page reflects completion or cancellation".

Client review of SRS v0.4 (revision `a353194`, 2026-12-03, [STAKEHOLDERS.md section 9.2](STAKEHOLDERS.md#92-client-review-of-srs-v04)): approved with two clarifications.

- **RF-01** confirms SR-13: if the chosen window fills before confirmation, no order is created and the customer chooses another window.
- **RF-02** confirms [#36](https://github.com/uzunbugra/grocery-delivery-site/issues/36), which was found from interview Q12 during the review of #32: cancellation is also allowed exactly 1 hour before slot start. SRS v0.4 (A4, SR-10, SR-11, F-02, SM-01, IM-02, SC-03, V-06) rejects at that boundary and must allow it. The policy in #25 still uses slot start as the cutoff. It already allows cancelling exactly 1 hour before, but it also allows cancelling during the last hour before slot start, which must be rejected.

## 2. Integration status of Sprint 2 work

| Item | Owner | Evidence on 2026-12-03 | Blocked by |
| --- | --- | --- | --- |
| GDS-09 placement with atomic stock and slot reservation | Alper Tekin | Draft [#29](https://github.com/uzunbugra/grocery-delivery-site/pull/29): `OrderPlacement`, in-memory and SQLite stores; PR reports 502/502 tests. No placement route yet. | ADR-0001 agreement; Q-02 route and error format |
| GDS-10 cancellation and release | Buğra Uzun | Draft [#25](https://github.com/uzunbugra/grocery-delivery-site/pull/25): cancellation policy, which allows cancelling until slot start; PR reports 13/13 Java tests | #29; sign-in (#42); cutoff of slot start − 1 h, inclusive (#36), not yet in the policy |
| GDS-11 checkout and stale availability | Yusuf Eren Bozkurt | Not started (no PR) | Placement route from #29, Q-02 (#43) |
| GDS-12 slot selection, order details, cancellation UI | Uğur Kurt | Draft [#39](https://github.com/uzunbugra/grocery-delivery-site/pull/39), kept in draft until availability can be checked against real reservations from #29: `GET /api/slots` and slot choice in the cart, Java 71/71, frontend 29/29 locally. Order details and cancel are not started; their display rules are now settled by FB-01 and FB-02. | #29 and #25 routes, Q-02 (#43), sign-in (#42) |
| GDS-13 rule changes and this report | Uğur Kurt | This PR | — |
| GDS-14 implement an approved slot rule change | Selim Kara | CR-02 accepted with written approval; ready to plan | #29 and #39 merged |

Sprint 1 items: GDS-07 ([#33](https://github.com/uzunbugra/grocery-delivery-site/pull/33)) was merged on 2026-12-03. GDS-03 SRS v0.4 ([#32](https://github.com/uzunbugra/grocery-delivery-site/pull/32)) is still open. It was approved by the Product Owner and reviewed by the client (RF-01, RF-02), but changes were requested to apply #36 before merge.

## 3. Early NFR results

| NFR | Target (SRS) | Result so far | Source |
| --- | --- | --- | --- |
| NFR-01 performance | p95 ≤ 500 ms, no server errors, 10 clients, 1,000 requests per operation | Preliminary, not the assessed release: catalogue p95 8.48 ms, cart validation p95 51.24 ms, 0 server errors (revision `20c426e`, local Docker). Finding: about 40–50 ms extra delay on cart validation, likely because `TCP_NODELAY` is off; with it on, p95 was 7.75 ms. The team has not decided on the fix. | Draft [#31](https://github.com/uzunbugra/grocery-delivery-site/pull/31) (GDS-17) |
| NFR-02 integrity | 100 races for the last unit and the last slot place: exactly one success | PR reports, for both stores: one success in each of 100 races for the last unit and for the last slot place; 5 of 32 customers succeed for 5 units. A controlled fault (lock removed, not committed) made all 201 contention tests fail. Duplicate cancellation (100 pairs) not tested yet. | Draft [#29](https://github.com/uzunbugra/grocery-delivery-site/pull/29) (GDS-09) |
| NFR-03 accessibility | Keyboard-only run, accessible names, errors associated or announced | Partial, not the recorded acceptance run: cart quantity errors are linked with `aria-describedby` and focus moves to them (#33); slot choice works with the arrow keys and full slots are labelled in text (#39). Checkout and cancellation do not exist yet. | #33, #39 manual checks |
| NFR-04 installability | Clean setup in ≤ 10 minutes | Not measured yet (GDS-16, Sprint 3) | — |

## 4. Risks and decisions needed

| Risk or decision | Owner | Next step |
| --- | --- | --- |
| Q-02 route and error format for placement is not agreed ([#43](https://github.com/uzunbugra/grocery-delivery-site/issues/43)). GDS-11 and the rest of GDS-12 depend on it. | Proposed: Buğra (integration) with Alper and Yusuf | Confirm the owner at Sprint 2 Planning; agree by 9 December |
| #29 is large and still a draft (ADR-0001, Dockerfile and CI changes) | Alper, review by Buğra | Review ADR-0001 early in Sprint 2 |
| The cancellation policy in #25 uses slot start as the cutoff, so it still allows cancelling in the last hour. The cutoff must be slot start − 1 h, inclusive ([#36](https://github.com/uzunbugra/grocery-delivery-site/issues/36)). For an 18:00 slot, 17:00:00 is allowed and 17:00:01 is rejected. | Buğra | Add fixed-clock tests just before, at and just after the cutoff (#36) |
| #36 is not yet in the SRS | Selim (GDS-03) | Change A4, SR-10, SR-11, F-02, SM-01, IM-02, SC-03 and V-06 in #32 before merge |
| CR-02 needs the slot seed in the SQLite store to change; an existing database keeps old capacities | Selim (GDS-14) | Decide migration or reset in GDS-14 |
| Sign-in (A9) is decided but has no implementation owner. The ownership specification (#24) is closed, but no work item covered the implementation until [#42](https://github.com/uzunbugra/grocery-delivery-site/issues/42). | Product Owner | Assign #42 at Sprint 2 Planning |

## 5. Week-three results (to fill in by 13 December)

| Item | Result |
| --- | --- |
| Integrated placement on `main` (route, test deployment) | |
| Integration tests run (names, results) | |
| NFR-01 / NFR-02 rerun on the integrated revision | |
| Client feedback this week (date, question, answer) | |
| Changes to the Sprint Backlog | |

AI assistance: this report was drafted with AI assistance for Uğur Kurt from the linked PRs and issues. Results are quoted from those PRs; this report did not rerun them.
