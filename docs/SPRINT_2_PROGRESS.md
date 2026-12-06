# Sprint 2 progress report (week three) — GDS-13

**Status: first snapshot 2026-12-03, before Sprint 2 started (7 December); sections 1–4 updated 2026-12-07.** The week-three report is due in Sprint 2, week 1 (7–13 December). This snapshot records the state the sprint starts from. Update section 5 at the end of week three with the results actually measured then. No measurement, review or client feedback below is claimed beyond the linked evidence.

Prepared by Uğur Kurt (Product Owner). Work item: [GDS-13 #13](https://github.com/uzunbugra/grocery-delivery-site/issues/13). Sprint Goal ([SCRUM.md](SCRUM.md)): place and cancel an order while preserving stock and slot limits when requests compete.

## 1. Requirement changes

| Change | Status | Record |
| --- | --- | --- |
| CR-01: limit 10 → 5 (changes the backend rule shipped in #28) | Implemented: backend #34, cart #22, validation message #33, all merged | [CHANGE_REQUESTS.md](CHANGE_REQUESTS.md#cr-01-per-product-limit-10--5) |
| CR-02: evening windows 17:00–20:00 take 3 orders ([#40](https://github.com/uzunbugra/grocery-delivery-site/issues/40), closed) | Accepted on 2026-12-03 with the client's written approval and reason (STAKEHOLDERS 9.3). Implemented in [#62](https://github.com/uzunbugra/grocery-delivery-site/pull/62), merged on 2026-12-07, with SRS v0.5. GDS-14 ([#14](https://github.com/uzunbugra/grocery-delivery-site/issues/14)) stays open for the deployed cancel-to-reopen check and the review records. | [CHANGE_REQUESTS.md](CHANGE_REQUESTS.md#cr-02-evening-delivery-windows-take-3-orders) |

Client clarifications that do not change an existing rule (weekly questions, 2026-12-03, [STAKEHOLDERS.md section 9.1](STAKEHOLDERS.md#91-weekly-questions)):

- **FB-01:** after its delivery window, an order stays "Placed" with the note "Delivery window ended". There is no "Completed" state, because the courier may be late. This matches SM-01, which has no fulfilment states.
- **FB-02:** cancelled orders stay in "My orders" as "Cancelled", so the customer can check the cancellation.

Both refine the GDS-12 acceptance criterion "the order page reflects completion or cancellation".

Client review of SRS v0.4 (revision `a353194`, 2026-12-03, [STAKEHOLDERS.md section 9.2](STAKEHOLDERS.md#92-client-review-of-srs-v04)): approved with two clarifications.

- **RF-01** confirms SR-13: if the chosen window fills before confirmation, no order is created and the customer chooses another window.
- **RF-02** confirms [#36](https://github.com/uzunbugra/grocery-delivery-site/issues/36), which was found from interview Q12 during the review of #32: cancellation is also allowed exactly 1 hour before slot start. On 2026-12-03, SRS v0.4 rejected at that boundary and the policy in #25 still used slot start as the cutoff. **Now implemented:** #25 (merged 2026-12-06) enforces the inclusive cutoff, slot start − 1 h, and #36 is closed. The SRS says "at or before the cutoff" (SR-10, V-06). The cancellation routes (#52, #56) and My orders (#50) use the same rule.

Client condition on the persistence guarantee (2026-12-06, [STAKEHOLDERS.md section 9.4](STAKEHOLDERS.md#94-persistence-guarantee-adr-0001), [#59](https://github.com/uzunbugra/grocery-delivery-site/pull/59)):

- **RF-03:** a placement or cancellation already confirmed to the customer must still be reflected in order status, stock and slot usage after a power cut. ADR-0001 and SR-12 were revised in [#63](https://github.com/uzunbugra/grocery-delivery-site/pull/63). The recorded evidence and the Product Owner's decision on the power-cut gap are still open in [#60](https://github.com/uzunbugra/grocery-delivery-site/issues/60) (section 4).

## 2. Integration status of Sprint 2 work

Updated 2026-12-07 from the merged PRs and closed issues. Times are Istanbul time. Sixteen PRs merged between 20:00 on 6 December and 01:27 on 7 December. All of them are on `main` at `24e8274`.

| Item | Owner | Evidence on 2026-12-07 | Still open |
| --- | --- | --- | --- |
| GDS-09 placement with atomic stock and slot reservation ([#9](https://github.com/uzunbugra/grocery-delivery-site/issues/9), closed) | Alper Tekin | Merged: [#29](https://github.com/uzunbugra/grocery-delivery-site/pull/29) (`OrderPlacement`, SQLite store, ADR-0001), [#49](https://github.com/uzunbugra/grocery-delivery-site/pull/49) (named placement problems, delivery contact, order time) and [#58](https://github.com/uzunbugra/grocery-delivery-site/pull/58) (`POST /api/orders` bound to the session, Buğra). | RF-03 evidence in [#60](https://github.com/uzunbugra/grocery-delivery-site/issues/60) (section 4) |
| GDS-10 cancellation and release ([#10](https://github.com/uzunbugra/grocery-delivery-site/issues/10), closed) | Buğra Uzun | Merged: [#25](https://github.com/uzunbugra/grocery-delivery-site/pull/25) (inclusive cutoff, RF-02 and [#36](https://github.com/uzunbugra/grocery-delivery-site/issues/36)), [#52](https://github.com/uzunbugra/grocery-delivery-site/pull/52) (cancel and release in one transaction) and [#56](https://github.com/uzunbugra/grocery-delivery-site/pull/56) (order list, detail and cancel routes bound to the session). | — |
| GDS-11 checkout and stale availability ([#11](https://github.com/uzunbugra/grocery-delivery-site/issues/11), closed) | Yusuf Eren Bozkurt | Merged: [#53](https://github.com/uzunbugra/grocery-delivery-site/pull/53), with review fixes [#54](https://github.com/uzunbugra/grocery-delivery-site/issues/54) (one request while pending) and [#57](https://github.com/uzunbugra/grocery-delivery-site/issues/57) (responses applied to the submitted cart). [#65](https://github.com/uzunbugra/grocery-delivery-site/pull/65) (Buğra) clears checkout details when the session ends. | — |
| GDS-12 slot selection, order details, cancellation UI ([#12](https://github.com/uzunbugra/grocery-delivery-site/issues/12), closed) | Uğur Kurt | Merged: [#39](https://github.com/uzunbugra/grocery-delivery-site/pull/39) (slot list and choice) and [#50](https://github.com/uzunbugra/grocery-delivery-site/pull/50) (My orders, FB-01, FB-02, RF-02), with review fixes [#48](https://github.com/uzunbugra/grocery-delivery-site/issues/48), [#51](https://github.com/uzunbugra/grocery-delivery-site/issues/51) and [#61](https://github.com/uzunbugra/grocery-delivery-site/issues/61). | — |
| GDS-13 rule changes and this report ([#13](https://github.com/uzunbugra/grocery-delivery-site/issues/13)) | Uğur Kurt | Merged: [#41](https://github.com/uzunbugra/grocery-delivery-site/pull/41), [#45](https://github.com/uzunbugra/grocery-delivery-site/pull/45) (CR-02 approval) and [#59](https://github.com/uzunbugra/grocery-delivery-site/pull/59) (RF-03 client condition). | Section 5 by 13 December |
| GDS-14 approved slot rule change ([#14](https://github.com/uzunbugra/grocery-delivery-site/issues/14)) | Selim Kara | Merged: [#62](https://github.com/uzunbugra/grocery-delivery-site/pull/62). Evening windows take 3 orders. The production schedule seeds rolling windows in SQLite and reconciles existing capacities without deleting reservations. SRS v0.5. Checks are recorded in [GDS14_VERIFICATION.md](GDS14_VERIFICATION.md). | Deployed cancel-to-reopen check; review records (#62) |
| GDS-19 sign-in with seeded accounts ([#42](https://github.com/uzunbugra/grocery-delivery-site/issues/42), closed) | Buğra Uzun | Merged: [#55](https://github.com/uzunbugra/grocery-delivery-site/pull/55). The order routes in #56 and #58 use the same verified session. | — |
| Q-02 order API routes and error format ([#43](https://github.com/uzunbugra/grocery-delivery-site/issues/43), closed) | Buğra Uzun | Merged: [#46](https://github.com/uzunbugra/grocery-delivery-site/pull/46) ([ORDERS_API.md](ORDERS_API.md)). | — |
| GDS-17 NFR verification ([#17](https://github.com/uzunbugra/grocery-delivery-site/issues/17)) | Alper Tekin, Selim Kara | Merged: [#31](https://github.com/uzunbugra/grocery-delivery-site/pull/31), the NFR-01 load-test script and a preliminary run (section 3). | Assessed run, [#38](https://github.com/uzunbugra/grocery-delivery-site/issues/38) |

**Checks on the integrated `main`:**

- **CI.** On `24a381c` (#63 merged), the CI/CD run passed backend, frontend and the "Package and deploy to test" job. That job builds the image, runs `scripts/smoke-test.sh` and checks that data survives replacing the container (`scripts/restart-check.sh`).
- **Local run, 2026-12-07.** On `24e8274` (#31 merged), Uğur Kurt ran `mvn --batch-mode clean verify` (921 test cases, no failures) and `node --test frontend/tests/` (69/69, Node.js 26.14.0) on Windows 11.
- **Not yet recorded.** No end-to-end browser run of sign-in, slot choice, placement, My orders and cancellation on the deployed build has been recorded. This is GDS-15 ([#15](https://github.com/uzunbugra/grocery-delivery-site/issues/15)).

Sprint 1 items: GDS-07 ([#33](https://github.com/uzunbugra/grocery-delivery-site/pull/33)) and GDS-03 SRS v0.4 ([#32](https://github.com/uzunbugra/grocery-delivery-site/pull/32)) were merged on 2026-12-03. The SRS is now v0.5 (#62). Its CR-02 revision still awaits peer review, as the SRS status line says.

## 3. Early NFR results

| NFR | Target (SRS) | Result so far | Source |
| --- | --- | --- | --- |
| NFR-01 performance | p95 ≤ 500 ms, no server errors, 10 clients, 1,000 requests per operation, 100 seeded products | **Preliminary only. Not the assessed release.**<br>• Run on revision `20c426e` with the 20-product seed and the old limit of 10.<br>• Catalogue p95 8.48 ms, cart validation p95 51.24 ms, 0 server errors.<br>• Finding: about 40–50 ms extra delay on cart validation. With `-Dsun.net.httpserver.nodelay=true`, p95 was 7.75 ms. The fix is not applied on `main` and not decided.<br>• The script now uses the 100-product fixture and the limit of 5, but it has not been rerun on the integrated revision. | [#31](https://github.com/uzunbugra/grocery-delivery-site/pull/31) (merged), [NFR01_LOAD_TEST.md](NFR01_LOAD_TEST.md), [#38](https://github.com/uzunbugra/grocery-delivery-site/issues/38) |
| NFR-02 integrity | 100 races for the last unit and the last slot place: exactly one success. 100 duplicate-cancellation pairs: one release. | The merged PRs report the following, for both stores:<br>• **Placement:** one success in each of 100 races for the last unit and for the last slot place (#29).<br>• **Cancellation:** 100 simultaneous owner-retry pairs released once (#52).<br>• **CR-02 capacities:** 100 last-place races per store (#62).<br>This report did not rerun them as a separate NFR-02 run. Only the full test suite was run (section 2). | [#29](https://github.com/uzunbugra/grocery-delivery-site/pull/29), [#52](https://github.com/uzunbugra/grocery-delivery-site/pull/52), [#62](https://github.com/uzunbugra/grocery-delivery-site/pull/62) |
| NFR-03 accessibility | Keyboard-only run, accessible names, errors associated or announced | **Partial. Not the recorded acceptance run.** Checkout (#53) and cancellation (#50) now exist and have automated focus and error-association tests:<br>• Cart quantity errors use `aria-describedby` (#33).<br>• The slot choice works with the arrow keys (#39).<br>• The cancel confirmation takes focus, and focus returns to the order afterwards (#50).<br>• Checkout marks invalid fields and moves focus to the first one (#53).<br>The keyboard-only run in a supported browser is GDS-15. | #33, #39, #50, #53, [#15](https://github.com/uzunbugra/grocery-delivery-site/issues/15) |
| NFR-04 installability | Clean setup in ≤ 10 minutes | Not measured yet (GDS-16, Sprint 3). CI builds the image and starts it from scratch on every `main` run, but that is not a timed clean setup by a person. | [#16](https://github.com/uzunbugra/grocery-delivery-site/issues/16) |

## 4. Risks and decisions needed

Settled since 2026-12-03:
- Q-02 is agreed (#46).
- ADR-0001 was reviewed and merged (#29).
- The inclusive cancellation cutoff is in code and in the SRS (#25, #36).
- Sign-in has an owner and is merged (#42, #55).
- CR-02 capacities are reconciled in the store (#62).

| Risk or decision | Owner | Next step |
| --- | --- | --- |
| **RF-03 durability is not demonstrated yet.**<br>• #63 changed ADR-0001: a confirmed placement or cancellation follows a synced commit, which survives a power cut only if the storage honours flushes.<br>• A physical power-cut test is not possible. A `docker kill` run is not evidence of fsync. | Alper Tekin; the Product Owner decides | Record the HTTP place/cancel → kill → readback run on `main`. The Product Owner decides, with the client if needed, whether the stated power-cut gap is acceptable ([#60](https://github.com/uzunbugra/grocery-delivery-site/issues/60)). |
| **NFR-01 has no assessed result.** The preliminary run predates the database, the 100-product seed and the limit of 5. The `TCP_NODELAY` fix is undecided. | Alper Tekin, Selim Kara | Run the script on the integrated image with the 100-product fixture. Decide the `nodelay` setting before that run ([#38](https://github.com/uzunbugra/grocery-delivery-site/issues/38), [#17](https://github.com/uzunbugra/grocery-delivery-site/issues/17)). |
| **No recorded end-to-end run of the Sprint Goal on the deployed build.** #65 came from a browser run of the combined #50 and #53 build. | Yusuf Eren Bozkurt, Uğur Kurt (GDS-15) | Record a keyboard-only run of sign-in → slot → place → My orders → cancel on the CI-tested image. Include a competing placement for the last slot place ([#15](https://github.com/uzunbugra/grocery-delivery-site/issues/15)). |
| **GDS-14 is not closed.** The deployed cancel-to-reopen check for an evening window is still to do. | Selim Kara | Run it on the integrated build and record it in [GDS14_VERIFICATION.md](GDS14_VERIFICATION.md) ([#14](https://github.com/uzunbugra/grocery-delivery-site/issues/14)). |
| **Late integration.** Most Sprint 2 work merged in one evening.<br>• The PRs were stacked, so each merge below caused conflicts above it.<br>• The conflict fixes dismissed earlier approvals.<br>• Review fixes #48, #51, #54, #57 and #61 were found late. | Team (Sprint 2 Retrospective) | Discuss smaller PRs against `main`, earlier merges of shared base work, and agreeing contracts before UI work. |

## 5. Week-three results (to fill in by 13 December)

| Item | Result |
| --- | --- |
| Integrated placement on `main` (route, test deployment) | |
| Integration tests run (names, results) | |
| NFR-01 / NFR-02 rerun on the integrated revision | |
| Client feedback this week (date, question, answer) | |
| Changes to the Sprint Backlog | |

AI assistance: this report was drafted with AI assistance for Uğur Kurt from the linked PRs and issues. Results are quoted from those PRs, except the 2026-12-07 local test run on `24e8274` in section 2, which was actually executed.
