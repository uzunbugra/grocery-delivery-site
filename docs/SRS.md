# Software Requirements Specification

Version 0.7 — 30 December 2026 — GDS-03 — Lead: Selim Kara

**Status: baseline merged in PR #32; implementation and verification status reconciled on 30 December 2026.** Catalogue #69 was reviewed and merged through [PR #73](https://github.com/uzunbugra/grocery-delivery-site/pull/73). CR-02 was implemented in #62, integrated in #67 and GDS-14 is complete. Sources: [CATALOGUE.md](CATALOGUE.md), [GDS14_VERIFICATION.md](GDS14_VERIFICATION.md) and [SPRINT_2_REVIEW.md](SPRINT_2_REVIEW.md). This status update changes no requirement or business rule; it does not grant final product acceptance.

## 1. Purpose, sources and boundary

Enable a local grocery store to accept simulated delivery orders without overselling stock or delivery slots. Customers browse, edit and validate a cart, select a slot, place an order and cancel an eligible order. The store manager supplies synthetic catalogue, stock and slot configuration; fulfilment workers are affected by capacity decisions but do not operate the MVP.

Sources inspected:
- [GDS-03 acceptance criteria](https://github.com/uzunbugra/grocery-delivery-site/issues/3).
- [Scrum plan at 9592ce2](https://github.com/uzunbugra/grocery-delivery-site/blob/9592ce2/docs/SCRUM.md) and [README](https://github.com/uzunbugra/grocery-delivery-site/blob/9592ce2/README.md).
- [GDS-02 stakeholder draft at 15c82b2](https://github.com/uzunbugra/grocery-delivery-site/blob/15c82b2/docs/STAKEHOLDERS.md), especially RC1–RC6 and A1–A7. This draft is not approved client evidence.
- [Ownership correction #24](https://github.com/uzunbugra/grocery-delivery-site/issues/24) and [proposed cancellation policy PR #25](https://github.com/uzunbugra/grocery-delivery-site/pull/25), inspected on 1 December 2026; API mapping and identity mechanism remain proposed.
- [GDS-06 acceptance criteria](https://github.com/uzunbugra/grocery-delivery-site/issues/6).
- Client interview of 2026-12-01 with role-player Sıla Karaköse: [interview record](https://github.com/uzunbugra/grocery-delivery-site/blob/a8f2ee4/docs/STAKEHOLDERS.md#73-interview-record) and [original Turkish notes](https://github.com/uzunbugra/grocery-delivery-site/blob/a8f2ee4/docs/interviews/2026-12-01-client-interview.tr.md) in [PR #20](https://github.com/uzunbugra/grocery-delivery-site/pull/20) at `a8f2ee4` (approved by Selim Kara as note-taker; subsequently merged). Answers are cited below as Q1–Q17.

No course-guide review is claimed here; the interview is cited only through the record above. Course-specific metadata must be checked against the original guide before approval.

Inside: seeded catalogue, cart validation, stock reservation, slot allocation, simulated order placement/cancellation and order status. Outside: real payments, live delivery integration, route optimisation, courier tracking, POS integration and an administration UI. Delivery address and phone number are required fields (Q15), but seeds, tests and demos use synthetic values only; no real customer or payment data. Cancellation ownership is required even in the synthetic demo (SR-10/SR-11). A9 proposes the trusted identity boundary; authentication/session implementation needs Product Owner confirmation before integration or any public/real-data deployment.

Glossary: available stock = units not reserved by active orders; slot capacity = maximum active orders in a delivery window (3 for windows starting at 17:00, 18:00 or 19:00; 4 otherwise, CR-02/A3); validation = read-only check; placement = atomic reservation and order creation; cancellation = atomic transition and release; NFR = non-functional requirement.

### 1.1 Stakeholders

See [STAKEHOLDERS.md section 2 at the reviewed GDS-02 draft](https://github.com/uzunbugra/grocery-delivery-site/blob/15c82b2/docs/STAKEHOLDERS.md#2-stakeholders) and [PR #20](https://github.com/uzunbugra/grocery-delivery-site/pull/20) for the evolving stakeholder register. Roles: customer (browse/order/cancel), store manager/client role-player (scope and rule decisions with the Product Owner), fulfilment worker (affected non-user whose workload constrains capacity), independent reviewer (requirements review), course instructor (assessment), and Scrum Team (implementation). Sıla Karaköse is the named client role-player and requirements reviewer outside Team 42; her dual role and recorded review are documented in STAKEHOLDERS.md and section 10.

### 1.2 External interfaces

| Interface | Inputs and outputs | Boundary / constraints |
| --- | --- | --- |
| Customer browser | Catalogue, cart quantities, slot selection and order/cancellation request; product data, validation errors and order reference/status in response. | Real static frontend; synthetic data only; keyboard/error requirements NFR-03. UI notes UI-01/UI-02. |
| Planned REST API | Product/slot reads, cart validation, order placement/retrieval and cancellation. Responses carry server-computed totals, stable references and documented errors (SR-05). | Browser-to-Java-service boundary. Routes, HTTP statuses and exact request/error schema remain Q-02; they are not claimed as implemented. Server repeats validation and enforces transaction rules. |
| Seed configuration / persistence | Synthetic products, stock, prices/currency and slot windows/capacity; committed orders/reservations. | Store-manager setup is seeded, not an admin screen. Persistence: embedded SQLite, restart guarantees per Q-03 ([ADR-0001](adr/0001-persistence.md)). No POS/spreadsheet integration. |
| Payment provider | Simulated payment indication only. | No external gateway, card fields, charge or refund; A8. |
| Delivery provider | Configured window and reservation outcome only. | No courier API, routing or tracking; actual fulfilment remains outside the system. |

## 2. Requirement metadata and unresolved decisions

The requirements retain their v0.4 metadata (Selim Kara, 2026-12-01), except CR-02-affected A3/UR-04/SR-06–SR-08/NFR-02 and associated models/forms/scenarios/verification, revised in v0.5 on 2026-12-06 with client approval from STAKEHOLDERS 9.3; implementation and follow-up reviews are linked in the status above. Business rules now follow client answers where an assumption cites a question (Q1–Q17); the client role-player reviewed the v0.4 business-rule summary on 2026-12-03 (section 10). Revision-specific implementation evidence is available in section 9; final release acceptance is a separate decision. Priority uses Must/Should; type distinguishes functional (FR), business rule (BR), data (DR), quality (QR) and process constraint (PR). Sources, rationale, accountable engineering role and planned verification are recorded below and in section 9. The Product Owner and client role-player approve business rules; a peer reviews technical feasibility.

| Assumption | Rule after the 2026-12-01 interview | Interview status | Decision owner / affected IDs |
| --- | --- | --- | --- |
| A1 | 100 synthetic seeded products in six categories (bakery, dairy and eggs, fruit and vegetables, staples, drinks, cleaning). Previously about 20. | Implemented in #69 through reviewed, merged PR #73; client source Q1 | Client + Product Owner / SR-01, NFR-01 |
| A2 | Quantity is an integer from 1 to **5 sales units** per product per order; duplicate lines count toward the same limit. Previously 10. | Changed (Q4) | Client + Product Owner / SR-03, DT-01 |
| A3 | One-hour slots 10:00–20:00 (first 10:00–11:00, last 19:00–20:00); capacity counts active orders, **3 for 17:00–20:00 windows and 4 otherwise (CR-02)**. Bookable: today and the next 2 days, only slots starting at least 1 hour from now. Time windows use Europe/Istanbul; API timestamps identify their offset. | Changed by CR-02 (STAKEHOLDERS 9.3); window rules Q9–Q11 | Client + Product Owner / SR-06, SR-07 |
| A4 | The online cancellation cutoff is **one hour before slot start**, inclusive per RF-02. Later requests go to the store by phone. Release is immediate; repeated cancellation causes no second release. Previously "until slot start". | Changed (Q12, Q13) and clarified (RF-02, #36) | Client + Product Owner / SR-10, SR-11 |
| A5 | Cart editing/validation reserves nothing. Placement revalidates stock and slot; on failure no order is created, the affected product is named and the customer reduces/removes it, sees the new total and confirms again. An empty cart creates no order. | Changed (Q5, Q6) | Client + Product Owner / SR-04, SR-08, SR-13 |
| A6 | Catalogue shows in-stock/out-of-stock rather than exact counts. | Confirmed (Q3) | Client + Product Owner / SR-01 |
| A7 | Weekly message with one or two short questions; rule changes are sent as current rule + proposal and approved or rejected with a reason. | Confirmed (Q17) | Product Owner / review record |
| A8 | Prices in Turkish lira (TRY) stored as integer minor units; no discounts, delivery fees or real payment capture in MVP. | Confirmed (Q8) | Client + Product Owner / SR-01, SR-08 |
| A9 | Catalogue is public; placing, listing and cancelling orders requires a signed-in customer (Q14). Product Owner decision 2026-12-01: sign-in with seeded synthetic customer accounts, no registration page. The server obtains the caller ID only from its authenticated session, persists it as the immutable order owner and never trusts an owner/caller ID from body, query, path or client-controlled header. Missing identity rejects with no mutation. Unknown-order and unauthorized cancellation use the same public ORDER_NOT_FOUND response (proposed technical mapping, #24). | Confirmed (Q14) + Product Owner decision | Product Owner + backend integration lead / SR-08, SR-10, SR-11, SR-14; [#24](https://github.com/uzunbugra/grocery-delivery-site/issues/24), PR #25 |

CR-02 is approved: windows starting at 17:00, 18:00 and 19:00 in Europe/Istanbul take at most 3 active orders; all other offered windows take 4. Source: [written client approval](STAKEHOLDERS.md#93-cr-02-approval), [CR-02 register](CHANGE_REQUESTS.md#cr-02-evening-delivery-windows-take-3-orders). Daily capacity is 37. SR-07/SR-08 reject a fourth evening order atomically; SC-02/V-08 require exactly one winner when two customers contend at usage 2. Full-slot display (V-04) uses the same per-window capacity. Historical reservations must not be deleted to apply this change.

## 3. User requirements

| ID | Requirement | Type / priority | Source and rationale | Dependencies | Verification method |
| --- | --- | --- | --- | --- | --- |
| UR-01 | A customer shall be able to browse products with price, currency and availability. | FR / Must | RC1; make an informed selection. | None | Demonstration SC-01 and inspection V-01 |
| UR-02 | A customer shall be able to add, remove and change quantities in a cart. | FR / Must | Scrum Sprint 1; prepare an order. | UR-01 | Test V-02 and demonstration SC-01 |
| UR-03 | A customer shall receive an actionable reason naming the affected product or slot when cart validation or checkout fails, and be able to correct the cart and continue. | FR / Must | RC2, RC3, RC7, Q6–Q7; correct invalid choices. | UR-01, UR-02 | Test V-03 against DT-01 and demonstration SC-01 |
| UR-04 | A signed-in customer shall be able to select an available delivery window, give a delivery address and phone number, and place a simulated order. | FR / Must | RC4, RC5, RC8–RC10, Q9–Q11, Q14–Q15; obtain feasible delivery. | UR-01, UR-02, UR-03 | Integration test V-04 and demonstration SC-02 |
| UR-05 | A signed-in customer shall be able to see their own orders on a "My orders" screen with reference, items, total, slot and status. | FR / Must | RC9, Q14–Q15 (raised from Should); understand the outcome and reach cancellation. | UR-04 | Test V-05 and demonstration SC-02/SC-03 |
| UR-06 | A customer shall be able to cancel their own eligible order and see the resulting status. | FR / Must | RC6; release unneeded reservations. | UR-04, UR-05 | Integration test V-06 and demonstration SC-03 |

## 4. System requirements

| ID | The system shall… | Type / priority | Source / rationale | Engineering lead | Dependencies | Verification method |
| --- | --- | --- | --- | --- | --- | --- |
| SR-01 | expose unique product IDs, names, non-negative prices, currency and availability for seeded products, including out-of-stock products. | DR / Must | UR-01, RC1, A1, A6, A8; trustworthy catalogue. | Backend catalogue | A1, A6, A8 | Inspection of seeded product fields and test V-01 |
| SR-02 | let the customer add a known product, change its quantity and remove a line, maintaining the resulting cart in the current browser session. Reload persistence is outside this baseline. | FR / Must | UR-02; edit before checkout. | Frontend | SR-01 | Frontend test V-02 for add/update/remove |
| SR-03 | reject empty carts, unknown product IDs and quantities that are missing, non-integer, below 1 or above 5 sales units (A2, Q4); aggregate duplicate IDs before checking limits and stock. Removing a line is distinct from submitting quantity zero. | BR / Must | UR-03, RC3, GDS-06, A2; prevent bypasses. | Backend validation | SR-01, SR-02, A2 | Unit test V-03 for D1–D3 and duplicate IDs |
| SR-04 | reject quantities above current available stock and leave inventory, orders and slot usage unchanged after every validation-only request or rejection. | BR / Must | UR-03, RC2, A5; validation has no reservation side effects. | Backend validation | SR-03, A5 | Unit/integration test V-03 for D4–D5 and unchanged state |
| SR-05 | return a documented machine-readable error code and human-readable reason identifying the affected product or slot where applicable, and display it while preserving editable cart contents. Proposed codes: INVALID_CART, UNKNOWN_PRODUCT, INVALID_QUANTITY, INSUFFICIENT_STOCK, SLOT_UNAVAILABLE, ORDER_NOT_FOUND, CANCELLATION_NOT_ALLOWED. Exact HTTP/API schema is agreed before integration. | FR / Must | UR-03, Scrum integration risk; consistent recovery. | Backend + frontend | SR-03, SR-04 | API/UI test V-03 for error codes, reason and retained cart |
| SR-06 | list one-hour delivery windows from 10:00 to 20:00 for today and the next 2 days with stable IDs, start/end times and current availability, offering only windows starting at least 1 hour after the current server time; reject unknown windows, known windows outside today and the next 2 days in Europe/Istanbul, and windows inside that lead time at placement. Recompute the booking horizon and lead time using current server time at placement, including previously valid slot IDs. A place freed exactly one hour before the slot starts can be booked if the slot otherwise meets these rules (RF-02). | FR / Must | UR-04, A3, RC8, Q9, Q11; avoid unusable slots. | Backend + frontend | A3 | Test V-04 for known, unknown, lead-time boundary, booking-window boundary and started slots |
| SR-07 | prevent active reservations exceeding either available product units or configured slot capacity, including concurrent requests for the final unit or place. | BR / Must | UR-04, RC4, RC5; no overselling. | Backend reservation | SR-03, SR-04, SR-06, A3 | Contention test V-04/V-08 for final stock unit and slot place |
| SR-08 | revalidate the submitted cart and slot at placement, compute totals from server prices in integer minor units, and create one order with its stock and slot reservations and immutable owner ID from verified server identity atomically (A9); on failure commit none of these changes. | BR / Must | UR-04, A5, A8; stale availability cannot authorise an order. | Backend orders | SR-01, SR-03–SR-07, A5, A8 | Integration test V-04 for server totals, atomic commit/rollback |
| SR-09 | return a unique reference for a successful order and retrieve its items, quantities, price snapshot, total, currency, slot and status for its owner; unknown or other customers' references return ORDER_NOT_FOUND. | FR / Must | UR-05, A9; inspect the committed result. | Backend + frontend | SR-08 | Test V-05 for unique reference, snapshot and missing order |
| SR-10 | obtain verified caller identity only from the trusted server context (A9), check it against the persisted order owner before any state/cutoff/repeat outcome, and accept first cancellation only for that owner's PLACED order at or before the cutoff (slot start − 1 h, A4 and RF-02); atomically set CANCELLED and restore exactly the order's stock and one slot place. Missing/unverified identity cannot authorise cancellation. | BR / Must | UR-06, RC6, A4, A9, Q12–Q14, GDS-10/#24; owner-only release. | Backend orders | SR-07, SR-08, SR-09, A4, A9 | Integration test V-06 for owner success, spoofed/missing identity and unchanged state for non-owners |
| SR-11 | return the existing CANCELLED outcome without another release only after ownership is verified. Unknown references and unauthorized callers (including missing/unverified identity or a non-owner repeating cancellation of a CANCELLED order) receive the same proposed public ORDER_NOT_FOUND outcome; neither may reveal cancelled status or change order, stock or slot usage. Reject an owner’s first cancellation after the cutoff (slot start − 1 h) with CANCELLATION_NOT_ALLOWED, a reason that cancellation is now by phone, and no mutation. | BR / Must | UR-06, A4, A9, #24; prevent double release and unauthorized disclosure. | Backend orders | SR-09, SR-10, A4, A9 | Test V-06/V-08 for owner repeats, unauthorized repeats after success, missing/spoofed identity and cutoff boundaries |
| SR-12 | preserve committed orders, stock and slot reservations across an ordinary service restart, and expose no partially committed placement/cancellation after restart. Per RF-03, confirm a placement or cancellation to the customer only after it has committed, so that a confirmed operation is still reflected in order status, stock and slot usage after a power cut; an unconfirmed operation may be lost. The power-cut part assumes storage that honours flush requests ([ADR-0001](adr/0001-persistence.md#client-condition-rf-03)). | DR / Must | Scrum persistence focus; avoid losing committed reservations. RF-03 (client, #59, #60). | Backend persistence | SR-08, SR-10, SR-11 | Restart integration test V-05/V-06 for persisted state and atomicity; durability configuration and commit-before-confirmation tests; recorded HTTP place/cancel → kill → readback run (#60) |
| SR-13 | when placement finds an unavailable product, quantity or slot, create no order, name every affected product or the full slot, and return the cart so the customer can reduce or remove items or choose another slot, see the recalculated total and confirm again; a cart left empty cannot be placed. | FR / Must | UR-03, UR-04, RC7, A5, Q6–Q7; recover without starting over. | Backend orders + frontend | SR-05, SR-08 | Integration/UI test V-04 for stale-stock correction, full-slot reselection and empty-cart rejection |
| SR-14 | require a signed-in seeded synthetic customer (A9) for placement, the "My orders" list and cancellation, while catalogue and cart validation stay public; list only the caller's own orders. | BR / Must | UR-04–UR-06, RC9, A9, Q14; customers act only on their own orders. | Backend + frontend | SR-08–SR-11 | Test V-05/V-06 for anonymous catalogue access, rejected anonymous placement and owner-only listing |
| SR-15 | require a non-empty delivery address and phone number at placement and store them with the order; seeds, tests and demos use synthetic values only. | DR / Must | UR-04, RC10, Q15, STAKEHOLDERS C5; deliverable orders without real personal data. | Backend orders + frontend | SR-08 | Test V-04 for missing/blank fields and inspection of synthetic fixtures |

## 5. Measurable non-functional requirements

These are proposed acceptance targets, not measured results. Record machine, revision, dataset, commands and raw output with each run. All four require client/peer review before baselining.

| ID | Requirement and measurement | Type / priority / rationale | Verification owner | Dependencies | Verification method |
| --- | --- | --- | --- | --- | --- |
| NFR-01 | For 100 seeded products (A1) and 10 concurrent clients, after warm-up, catalogue and cart-validation requests shall each have p95 response time ≤500 ms and zero server errors across 1,000 requests per operation on a documented local Docker environment. Business rejections are counted separately. | QR performance / Should; responsive shopping. Source: UR-01, UR-03; threshold proposed here. | Backend + GDS-17 | SR-01, SR-03–SR-05, A1 | Performance test V-07 with specified workload and raw p95 samples |
| NFR-02 | In 100 fresh repetitions each of two concurrent placements for one remaining stock unit and for one remaining slot place, exactly one shall succeed, one shall fail, and no negative stock or excess slot usage shall occur. For 100 duplicate-cancellation pairs, release shall occur exactly once. | QR integrity / Must; trustworthy reservations. Source: RC4–RC6. | Backend reservation + GDS-17 | SR-07–SR-11 | Repeated concurrency test V-08 with invariant assertions |
| NFR-03 | In a keyboard-only acceptance run, catalogue, cart and checkout/cancellation controls shall be reachable with visible focus and no keyboard trap; all inputs shall have accessible names and validation errors shall be programmatically associated or announced. All listed checks must pass in a recorded supported-browser run. | QR accessibility / Must; usable core workflow. Source: UR-01–UR-06; target proposed here. | Frontend + GDS-15 | SR-02, SR-05, SR-06, SR-09–SR-11 | Inspection and keyboard demonstration V-09 |
| NFR-04 | A reviewer starting with Docker installed shall build, start and pass the documented homepage/health smoke checks within 10 minutes from a clean checkout, without undocumented steps; record elapsed time, environment and revision. | QR installability / Must; independently reproducible release. Source: Scrum Sprint 3 and README; threshold proposed here. | CI/CD + GDS-16 | README setup, SR-12 | Independent setup demonstration V-10 with timing and smoke output |

Process constraints: relevant unit/integration checks and peer review must pass before merge; preserve identifiable Red–Green–Refactor revisions for GDS-06. Core business-logic coverage target is ≥80% line coverage from the Scrum plan; report its actual scope and result, not scaffold coverage as MVP evidence.

## 6. Acceptance scenarios

The scenarios below define acceptance checks. Recorded integrated sign-in, placement, full-evening-slot, cancellation and rebooking runs are in [SPRINT_2_REVIEW.md](SPRINT_2_REVIEW.md#1-integrated-increment). Revision-specific automated results are linked in section 9. Those records do not automatically certify every scenario step on a later release; release acceptance is tracked in [GDS-15](https://github.com/uzunbugra/grocery-delivery-site/issues/15).

### SC-01 — Browse and validate a cart
Precondition: synthetic P1 is priced at 250 minor units and has 2 available units; P2 has 0. Steps: open catalogue; see both products and availability; add P1 quantity 2; validate. Expected: valid result, total 500, no change to stock/slot usage. Change P1 to 3: INSUFFICIENT_STOCK with editable cart preserved. Also exercise quantity 0, -1, 1.5, missing, 6 (the client's Q16 check: the limit of 5 must be clear), unknown ID, empty cart and duplicate P1 lines totalling 3. Expected: appropriate rejection and no mutation. Maps: UR-01–UR-03; SR-01–SR-05; UC-01–UC-03.

### SC-02 — Competing checkout
Precondition: P1 has 1 unit; future slot S1 has 2 free places. Two independent customers submit quantity 1 simultaneously. Expected: one committed order, one stock rejection; P1 availability becomes 0; S1 usage increases by exactly 1. Repeat with P1 stock 2 and S1 one free place: exactly one success and one slot rejection. A previously successful validation does not override these checks. Maps: UR-04–UR-05; SR-06–SR-09; UC-04–UC-06; IM-01.

### SC-03 — Cancel and recover
Precondition: a PLACED order owned by synthetic customer A reserves 2 units and one future slot place. Use server-verified sessions for A and non-owner B (A9). A cancels at or before the cutoff (slot start − 1 h). Expected: CANCELLED, stock increases by 2 and slot usage decreases by 1 atomically. Repeat cancellation concurrently: no further release. Restart service and retrieve the order: CANCELLED persists. For an 18:00 Istanbul slot, separate PLACED fixtures succeed at 16:59:59 and 17:00:00. At 17:00:01 cancellation returns CANCELLATION_NOT_ALLOWED and leaves order, stock and slot usage unchanged. A place freed exactly at the cutoff is available to another customer if the slot still meets SR-06. Unknown reference returns ORDER_NOT_FOUND. Before and after A’s successful cancellation, B attempts cancellation: same public ORDER_NOT_FOUND, no order/status disclosure and no change to any order, stock or slot usage. Repeat with absent/unverified identity and with a request-body/query/header owner ID forged as A: neither overrides the trusted server identity. Snapshot all three resources before/after every rejection; also verify concurrent owner/non-owner attempts preserve the same invariants. Maps: UR-05–UR-06; SR-09–SR-12; UC-06–UC-07; SM-01.

## 7. Form-based operation specifications

### F-01 — Place order

| Field | Specification |
| --- | --- |
| Function | Place order. |
| Description | Create a simulated order by reserving the complete cart and one delivery-slot place as one atomic operation. |
| Inputs | Cart lines (product ID, quantity), selected delivery-slot ID, delivery address and phone number (synthetic in seeds/tests/demos, SR-15). Client totals are not authoritative. |
| Source | Verified caller ID comes from trusted server session context (A9); the server stores it as owner. Customer submits the current browser cart and slot through the web UI/API. Prices, current stock, slot times and capacity come from server configuration/persistence (A1, A3, A8). |
| Outputs | Success: unique order reference, PLACED status, item/price snapshot, total/currency and slot. Failure: documented error code and actionable reason naming affected products/slot; the cart is returned for correction (SR-13); no confirmed order. |
| Destination | Response to the customer UI; committed order and reservations to the transactional store. |
| Action | Aggregate duplicate IDs; reject empty/unknown/invalid cart data (A2); protect/read current stock and slot; reject unknown/full slots and slots inside the 1-hour lead time (A3); recalculate prices (A8); revalidate stock (A5); reserve all units and one place; create PLACED order with the verified caller as owner (A9); commit together. Any failure rolls back the whole operation. |
| Requirements | UR-03–UR-05; SR-03–SR-09, SR-12; NFR-02. Model IM-01; SC-02; checks V-03–V-05/V-08. |
| Pre-condition | The service/store is available, verified server-side caller identity exists (A9), and synthetic configuration exists. Successful placement requires a signed-in customer (SR-14), a non-empty known-product cart with aggregated integer quantities 1–5 (A2), address and phone, sufficient current stock and a future slot with free capacity. Invalid input must be rejected, rather than assumed away. |
| Post-condition | Success: exactly one new order is PLACED and bound to its verified owner; each product's available stock is reduced by its ordered quantity; slot usage increases by one; totals match server prices. Failure: orders, stock and slot usage are unchanged. |
| Side effects | On committed success only, persistent order creation and stock/slot reservation; no real payment or delivery call. Validation alone has no side effects. Lost-response retry policy remains Q-04. |

### F-02 — Cancel order

| Field | Specification |
| --- | --- |
| Function | Cancel order. |
| Description | Cancel an eligible simulated order and release its reservations exactly once. |
| Inputs | Order reference and server-verified caller context (not a caller-supplied owner ID); server current time is used for the cancellation cutoff. |
| Source | Trusted server-managed session of a seeded synthetic customer supplies verified caller ID (A9); request fields cannot establish identity. Customer supplies the order reference through the screen/API; persisted order, reserved quantities and slot start time from the server (A3, A4). |
| Outputs | Success/repeat: reference and CANCELLED outcome. Failure: ORDER_NOT_FOUND (same public outcome for unknown order and unauthorized identity) or CANCELLATION_NOT_ALLOWED, with reason; no false cancellation confirmation. |
| Destination | Response to customer UI; atomic status and reservation update to the transactional store. |
| Action | Read/protect the order and reservations in one transaction. Reject absent/unverified identity, unknown reference or owner mismatch before checking state or returning a repeat result; use the same public ORDER_NOT_FOUND response and no mutation (A9). If caller owns the order and it is already CANCELLED, return that outcome without another release. Otherwise, compare server time with the cutoff, slot start − 1 h (A4); after the cutoff reject with CANCELLATION_NOT_ALLOWED without mutation. At or before the cutoff, change PLACED to CANCELLED, restore that order's product units and release one slot place; commit together. |
| Requirements | UR-05–UR-06; SR-09–SR-12, A9, #24; NFR-02. Models SM-01/IM-02; SC-03; checks V-05/V-06/V-08. |
| Pre-condition | The service/store is available. A state-changing success requires an existing PLACED order belonging to the verified caller and current time at or before its cutoff (slot start − 1 h). Unknown or ineligible orders follow explicit rejection paths. An already CANCELLED order follows the idempotent repeat path only for its verified owner; a non-owner still receives the unauthorized/unknown outcome. |
| Post-condition | First success: order is CANCELLED, its stock restored and slot usage decreased by one atomically. Owner repeat: same cancelled outcome and no resource change. Unauthorized/unknown/late rejection or failed transaction: previous persisted state remains unchanged. |
| Side effects | On the first committed cancellation only, persistent status update and release of reserved stock/slot. No second release on retries; no real refund or courier call. |

### UI notes (supporting detail)

### UI-01 — Cart editor
Actor: customer. Inputs: product ID selected from catalogue; quantity integer 1–5 sales units (A2), with the limit shown when a sixth unit is requested (Q16); total updates immediately on quantity change; remove-line action. Required data: at least one known product before validation. Duplicate product selections become one aggregated line. Display: name, unit price/currency, quantity, line total and cart total. Actions: add, update, remove, validate, continue to checkout. Errors: inline INVALID_QUANTITY/UNKNOWN_PRODUCT/INSUFFICIENT_STOCK plus summary; preserve entered values for correction. Validation is repeated server-side; no stock is reserved. Outputs: updated cart or validation result. Links: SR-01–SR-05, SC-01.

### UI-02 — Checkout and order actions
Actor: signed-in customer. Inputs: current cart, required delivery-slot selection from current availability, delivery address and phone (synthetic in demos); no payment fields. Display: server-confirmed price/currency, items, total, slot start/end and simulated-payment notice. Actions: place order; view returned reference/status; cancel an eligible order from "My orders" with confirmation (Q15). Disable repeated submit while pending; on timeout show an unknown outcome and require checking the order before retrying (UI disabling alone does not guarantee network retry deduplication; see Q-04). Errors: changed stock, invalid cart or unavailable slot retain the cart, name the affected product/slot in the client's wording style (Q7) and request correction (SR-13); failed placement is never shown as successful. Cancellation failure retains the existing status. Outputs: committed reference/details or error. Links: SR-05–SR-11, SC-02–SC-03.

### DT-01 — Cart validation decision table
Evaluate top to bottom; the first matching rule determines the error. No row mutates inventory, orders or slots.

| Rule | Non-empty cart? | All IDs known? | Aggregated quantities integer 1–5? | All quantities within stock? | Result |
| --- | --- | --- | --- | --- | --- |
| D1 | No | – | – | – | INVALID_CART |
| D2 | Yes | No | – | – | UNKNOWN_PRODUCT |
| D3 | Yes | Yes | No | – | INVALID_QUANTITY |
| D4 | Yes | Yes | Yes | No | INSUFFICIENT_STOCK |
| D5 | Yes | Yes | Yes | Yes | Valid; checkout must still revalidate stock and slot atomically |

## 8. UML models

### UC-M01 — Use-case model
The rectangle is the system boundary; the store manager's setup is external seeded configuration. Mermaid flowchart notation represents actors, use cases and UML include relations.


```mermaid
flowchart LR
  Customer["Customer actor"]
  subgraph System["Grocery Delivery Site"]
    U1([UC-01 Browse catalogue])
    U2([UC-02 Edit cart])
    U3([UC-03 Validate cart])
    U4([UC-04 Select slot])
    U5([UC-05 Place order])
    U6([UC-06 View order])
    U7([UC-07 Cancel order])
    R([Reserve stock and slot atomically])
    L([Release reservations atomically])
  end
  Customer --- U1
  Customer --- U2
  Customer --- U3
  Customer --- U4
  Customer --- U5
  Customer --- U6
  Customer --- U7
  U5 -.->|include| U3
  U5 -.->|include| R
  U7 -.->|include| L
```

### SM-01 — Order state model

The order is created only after a successful atomic reservation. Rejections create no order. Cancelled orders remain queryable. PLACED means a committed simulated order; physical fulfilment states are outside this baseline.

```mermaid
stateDiagram-v2
  [*] --> PLACED: placement transaction commits
  PLACED --> CANCELLED: owner cancels at or before cutoff (slot start - 1 h) / atomic release
  PLACED --> PLACED: cancel after cutoff / reject without mutation
  CANCELLED --> CANCELLED: repeated cancel / no second release
```

### IM-01 — Placement interaction model

The transaction boundary covers revalidation, both reservations and order creation. The implementation must choose concurrency control that satisfies SR-07; the model does not prescribe a database technology.

```mermaid
sequenceDiagram
  actor C as Customer
  participant UI as Web UI
  participant API as Order service
  participant Store as Transactional store
  C->>UI: Submit cart and slot
  UI->>API: Place order with server-verified session context (A9)
  API->>API: Require verified caller identity, reject if unavailable
  API->>Store: Begin transaction, read and protect stock/slot
  API->>API: Validate IDs, quantities, current prices and slot time
  alt Invalid cart or unavailable stock/slot
    API->>Store: Roll back
    API-->>UI: Documented error, no order/reservation
    UI-->>C: Explain reason, preserve cart
  else All rules hold
    API->>Store: Reserve stock and slot, create PLACED order with verified owner ID
    API->>Store: Commit all changes
    Store-->>API: Committed reference and snapshot
    API-->>UI: Order reference, details and status
    UI-->>C: Show confirmed simulated order
  end
```

### CD-01 — Core domain class model

Conceptual domain model, not a claim about existing Java classes. Multiplicities describe valid persisted orders and editable carts: a cart may be empty; a committed order has one or more lines and exactly one slot. OrderLine snapshots retain the price at placement. A CANCELLED order keeps its lines and slot association for history but consumes no reservation. Available stock and active slot usage follow SR-04/SR-07–SR-12.

```mermaid
classDiagram
  class Product {
    +String productId
    +String name
    +long unitPriceMinor
    +String currency
    +int availableStock
  }
  class Cart {
    +String sessionReference
  }
  class CartLine {
    +int quantity
  }
  class Order {
    +String orderReference
    +String ownerId
    +OrderStatus status
    +long totalMinor
    +String currency
    +DateTime placedAt
  }
  class OrderLine {
    +int quantity
    +long unitPriceMinorSnapshot
    +String productNameSnapshot
  }
  class DeliverySlot {
    +String slotId
    +DateTime startsAt
    +DateTime endsAt
    +int capacity
    +int activeOrderCount
  }
  class OrderStatus {
    <<enumeration>>
    PLACED
    CANCELLED
  }
  Cart "1" *-- "0..*" CartLine : contains
  CartLine "0..*" --> "1" Product : selects
  Order "1" *-- "1..*" OrderLine : snapshots
  OrderLine "0..*" --> "1" Product : reserves units of
  Order "0..*" --> "1" DeliverySlot : allocated to
  Order --> OrderStatus : has
```

Trace: SR-01–SR-04 (Product/Cart/CartLine), SR-07–SR-09 (Order/OrderLine/DeliverySlot), SR-10–SR-12 (retained cancellation state and reservation invariants). A2 limits aggregated quantity; A3 defines capacity units; A8 defines money representation. CR-02 supplies capacity per window: 3 for starts 17:00–19:00 Europe/Istanbul, 4 otherwise; the approval is recorded in STAKEHOLDERS 9.3.

### IM-02 — Cancellation interaction, including ownership rejection

The server derives verified caller identity from the trusted session context (A9), not from caller-supplied identity fields. The transaction protects ownership/state checks and resource release together. Ownership is checked before returning the CANCELLED repeat outcome. Unknown orders and unauthorized callers have the same proposed public ORDER_NOT_FOUND response; this remains a Product Owner decision tracked in #24.

```mermaid
sequenceDiagram
  actor C as Customer
  participant UI as Web UI
  participant API as Order service
  participant Session as Trusted server session context
  participant Store as Transactional store
  C->>UI: Cancel order reference
  UI->>API: Cancellation request
  API->>Session: Resolve verified caller identity
  Session-->>API: Verified caller ID or unavailable
  alt Missing or unverified identity
    API-->>UI: ORDER_NOT_FOUND, no mutation or order disclosure
    UI-->>C: Generic cancellation failure
  else Verified caller available
    API->>Store: Begin transaction, read and protect order/reservations
    Store-->>API: Order owner and state, or not found
    alt Unknown order or caller differs from persisted owner
      API->>Store: Roll back without updates
      API-->>UI: ORDER_NOT_FOUND, same outcome even if order is CANCELLED
      UI-->>C: Generic failure without order or status disclosure
    else Verified owner and already CANCELLED
      API->>Store: End transaction without resource updates
      API-->>UI: Existing CANCELLED outcome
      UI-->>C: Show cancelled status
    else Verified owner, PLACED and server time after cutoff (slot start - 1 h)
      API->>Store: Roll back
      API-->>UI: CANCELLATION_NOT_ALLOWED, no mutation
      UI-->>C: Explain cutoff, retain current status
    else Verified owner, PLACED and server time at or before cutoff
      API->>Store: Set CANCELLED, restore reserved stock, release one place
      API->>Store: Commit all changes atomically
      Store-->>API: Committed cancelled outcome
      API-->>UI: Reference and CANCELLED status
      UI-->>C: Show confirmed cancellation
    end
  end
```

Trace: F-02, UR-05–UR-06, SR-08–SR-12, A9, NFR-02, SC-03 and V-05/V-06/V-08; implementation issues GDS-09/GDS-10/GDS-12 and requirements correction #24. On transactional failure, roll back all changes. A non-owner cannot obtain a repeat-success result after the owner cancels, and never releases reservations.

## 9. Traceability and verification plan

V-01–V-09 identify verification obligations, not literal automated test names. Implemented test classes and requirement mappings are listed in [FINAL_REPORT.md section 6](FINAL_REPORT.md#6-test-results), including `CartValidatorTest`, `OrdersApiTest`, `SlotApiTest` and the placement/cancellation contracts for both stores. [Selim’s RC1 run](https://github.com/uzunbugra/grocery-delivery-site/issues/17#issuecomment-8199704181) records 923 Java, 78 frontend and 14 script cases passing; [Alper’s RC2 assessment](https://github.com/uzunbugra/grocery-delivery-site/issues/17#issuecomment-8232033018) records 924/78/14. CR-02 boundary and contention evidence is in [GDS14_VERIFICATION.md](GDS14_VERIFICATION.md); assessed NFR-01 data is in [NFR01_LOAD_TEST.md](NFR01_LOAD_TEST.md). A result applies only to its recorded revision and scope. Missing scenario or final-release acceptance evidence remains unverified.

| User requirement | System requirements | Model / form / scenario | Backlog | Planned checks |
| --- | --- | --- | --- | --- |
| UR-01 | SR-01 | UC-01; UI-01; SC-01 | [GDS-04](https://github.com/uzunbugra/grocery-delivery-site/issues/4), [GDS-05](https://github.com/uzunbugra/grocery-delivery-site/issues/5) | V-01: unique IDs, non-negative prices/currency, out-of-stock display |
| UR-02 | SR-02 | UC-02; UI-01; SC-01 | [GDS-05](https://github.com/uzunbugra/grocery-delivery-site/issues/5) | V-02: add/update/remove and session cart |
| UR-03 | SR-03, SR-04, SR-05, SR-13 | UC-03; DT-01; UI-01; SC-01 | [GDS-06](https://github.com/uzunbugra/grocery-delivery-site/issues/6), [GDS-07](https://github.com/uzunbugra/grocery-delivery-site/issues/7) | V-03: every D1–D5 row, duplicate IDs, invalid quantities, unknown IDs, unchanged state, UI error association |
| UR-04 | SR-06, SR-07, SR-08, SR-13, SR-14, SR-15 | UC-04–UC-05; IM-01; F-01; UI-02; SC-02 | [GDS-09](https://github.com/uzunbugra/grocery-delivery-site/issues/9), [GDS-11](https://github.com/uzunbugra/grocery-delivery-site/issues/11), [GDS-12](https://github.com/uzunbugra/grocery-delivery-site/issues/12) | V-04: unknown/full slots, lead-time and booking-window boundaries, competing last item/slot, server totals, rollback, correction after stale stock, address/phone |
| UR-05 | SR-09, SR-12, SR-14 | UC-06; SM-01; F-01/F-02; UI-02; SC-02–SC-03 | [GDS-09](https://github.com/uzunbugra/grocery-delivery-site/issues/9), [GDS-12](https://github.com/uzunbugra/grocery-delivery-site/issues/12) | V-05: unique reference, snapshot, unknown reference, owner-only "My orders" list, restart persistence |
| UR-06 | SR-10, SR-11, SR-12, SR-14 | UC-07; SM-01; IM-02; F-02; UI-02; SC-03 | [GDS-10](https://github.com/uzunbugra/grocery-delivery-site/issues/10), [GDS-12](https://github.com/uzunbugra/grocery-delivery-site/issues/12) | V-06: owner one second before and exactly at the cutoff succeeds, one second after is rejected (slot start − 1 h), owner repeats, non-owner attempts before and after success, missing/spoofed identity, concurrent owner/non-owner, unchanged order/stock/slot on rejection, exact release, restart |

| Quality requirement | Planned measurement / evidence issue | Related functional requirements |
| --- | --- | --- |
| NFR-01 | V-07: latency run, raw timing samples and environment; [GDS-17](https://github.com/uzunbugra/grocery-delivery-site/issues/17) | SR-01, SR-03–SR-05 |
| NFR-02 | V-08: 100 repetitions per contention/cancellation fixture; GDS-09, GDS-10, GDS-17 | SR-07–SR-11 |
| NFR-03 | V-09: recorded keyboard and accessible-name/error checks; [GDS-15](https://github.com/uzunbugra/grocery-delivery-site/issues/15) | SR-02, SR-05, SR-06, SR-09–SR-11 |
| NFR-04 | V-10: independent clean setup, elapsed time and smoke output; [GDS-16](https://github.com/uzunbugra/grocery-delivery-site/issues/16) | SR-12 and README setup |

Minimum integrated acceptance evidence: SC-01, SC-02 and SC-03. Integration tests should cover atomic failed placement, competing placement and cancellation release/persistence, with exact test paths attached when implemented.

## 10. Review, approval and change control

Review checklist: validate business rules with the role-player; check completeness, consistency, feasibility and testability with an independent reviewer; walk through SC-01–SC-03, F-01/F-02 and DT-01; compare requirement IDs with the models and planned checks; resolve assumptions or explicitly accept them as temporary constraints.

| Review | Person / date / evidence | Outcome |
| --- | --- | --- |
| Client role-player review | Sıla Karaköse, 2026-12-03, reviewed the Turkish business-rule summary of revision `a353194`. [Original response and translation](STAKEHOLDERS.md#92-client-review-of-srs-v04). | Approved the summary with RF-01 and RF-02. RF-01 confirms SR-13. RF-02 makes the cancellation cutoff inclusive. |
| Independent requirements review | Sıla Karaköse (outside Team 42) performed the same review on 2026-12-03 as agreed in PR #20. She also supplied requirements. | RF-01 and RF-02 recorded in the client review above. Baseline engineering review was completed through merged PR #32; later CR-02 and catalogue changes have separate PR review evidence. |
| Engineering peer review | Baseline merged in PR #32; CR-02 #62 and final integration #67; catalogue #73; follow-up reviews in [SPRINT_2_REVIEW.md section 6](SPRINT_2_REVIEW.md#6-follow-up-reviews-and-selims-retrospective-contribution--2026-12-16) | Completed for these revisions; this v0.7 status update is subject to PR #82 review. |

| Open question | Owner | Resolution needed before |
| --- | --- | --- |
| Q-01: A1–A9 answered in the 2026-12-01 interview (section 2). The role-player reviewed v0.4. The public ORDER_NOT_FOUND mapping for unauthorized cancellation remains open. | Product Owner + client | Baseline approval / affected implementation |
| Q-02: Agree precise API routes and error schema before GDS-09/GDS-11 integration. Cart validation (SR-05) may return the first error; placement (SR-13) must name every affected product in a structured error list. Agree product identifiers and frontend correction mapping; keep error codes consistent. [Order API proposal for engineering review](ORDERS_API.md). | Backend + frontend leads | Integration |
| Q-03: Confirm persistence choice and ordinary-restart versus crash-recovery guarantees. **Closed 2026-12-06:** embedded SQLite ([ADR-0001](adr/0001-persistence.md), accepted on [#9](https://github.com/uzunbugra/grocery-delivery-site/issues/9)). Target: committed data survives an ordinary restart and a killed process (`docker kill`). **Amended for RF-03 ([#60](https://github.com/uzunbugra/grocery-delivery-site/issues/60)):** an operation confirmed to the customer is committed and synced first, so it also survives a power cut on storage that honours flush requests. A physical power cut is not tested. Killed-process case verified on 2026-12-07 by recorded HTTP place/cancel → `docker kill` → readback runs on `main` `24a381c` ([#60](https://github.com/uzunbugra/grocery-delivery-site/issues/60)). The Product Owner accepted the untested physical power-cut gap on the same day. | Backend persistence lead | SR-12 acceptance |
| Q-04: Agree placement retry/idempotency policy and how customers recover a reference after a lost response. Until then a timeout is an unknown outcome, not a safe retry. | Backend order lead + Product Owner | Checkout implementation |
| Q-06: A9 mechanism decided by the Product Owner on 2026-12-01 (seeded synthetic accounts, no registration). Still to agree: session design and the identical public ORDER_NOT_FOUND for unknown/unauthorized cancellation. No authentication is claimed as implemented; fail closed until a verified caller is available. | Product Owner + backend integration lead; #24/#25 | Order/cancellation integration |
| Q-05: Obtain the original course-guide DOCX from the Product Owner and cross-check the entire SRS. The review supplied the missing structure and metadata; a full direct guide check is still pending. | Selim Kara + Product Owner | Baseline approval |

Record actual review findings in this format: date; reviewer and role; exact revision reviewed; affected IDs; finding; decision and rationale; owner; resolution PR; confirmation. Do not replace pending fields with invented meeting or approval evidence.

Change procedure: keep requirement IDs stable; propose a change with source, reason and affected UR/SR/NFR, model, test and issue IDs; obtain client/Product Owner decision; update the version and traceability; execute revised regression checks; retain before/after revisions and results. GDS-13 records approval of CR-02; GDS-14 implements and verifies it. Versions 0.2 and 0.3 record review-driven documentation corrections. Version 0.4 records client answers from the interview as changes CHG-01 to CHG-05; the 2026-12-03 review confirmed SR-13 (RF-01) and clarified the inclusive cutoff (RF-02, #36).

| Version | Date | Change | Approval |
| --- | --- | --- | --- |
| 0.1 | 2026-11-30 | Initial proposed SRS, models, scenarios, forms and verification map for GDS-03 | Pending stakeholder and independent review |
| 0.2 | 2026-11-30 | Address Uğur’s PR #21 review: CD-01, IM-02, operation forms, per-requirement metadata, stakeholders/interfaces and structured change log; correct UR-05 source. | Pending stakeholder and independent review |
| 0.3 | 2026-12-01 | Address #24: trusted identity proposal A9, placement owner binding, owner-only cancellation/repeat and unchanged resources on unauthorized requests; align SR-08/SR-10/SR-11, F-01/F-02, CD-01/IM-01/IM-02 and SC-03/V-06. | Identity mechanism and public error mapping proposed; Product Owner/peer review pending |
| 0.4 | 2026-12-01 | Incorporate the client interview (PR #20, Q1–Q17): A1–A9 statuses; limit 10 → 5; cancellation cutoff 1 h before slot; correction flow at checkout; slot window/lead time; sign-in with seeded accounts and "My orders" (UR-05 Must); address/phone. New SR-13–SR-15; changes CHG-01–CHG-05. | Client reviewed the v0.4 summary on 2026-12-03 with RF-01/RF-02. RF-02 is applied here. Engineering peer review pending |
| 0.5 | 2026-12-06 | CR-02: evening capacity 3, daytime 4; preserve existing reservations; update A3, SR-06–SR-08, CD-01/IM-01, F-01 and SC-02/V-04/V-08 interpretation and regression evidence. | Client approval recorded 2026-12-03; implementation peer review pending. |
| 0.6 | 2026-12-13 | CHG-04 catalogue portion implemented: 100 products in six groups, stable original IDs, existing-stock preservation; benchmark fixture retained for reproducibility. | Q1 is the client source; #69 reviewed and merged through PR #73. |
| 0.7 | 2026-12-30 | Reconcile merged catalogue/CR-02, implemented checkout/session changes and revision-specific verification links; no requirement change. Earlier version rows retain their historical review state. | PR #82 review pending; final product acceptance remains separate. |

### Requirement change log

These entries distinguish document corrections from business-rule changes. CHG-01 to CHG-05 come from the client's answers in the 2026-12-01 interview, which changed earlier team assumptions; they are recorded client decisions, reviewed in the v0.4 business-rule summary with RF-01/RF-02 (section 10). Whether they count toward the course's approved requirement changes is for the Product Owner to confirm.

| Request ID | Requester | Reason | Affected requirements | Impact | Decision | Implementation status |
| --- | --- | --- | --- | --- | --- | --- |
| DOC-REV-01 | Uğur Kurt, [PR #21 review](https://github.com/uzunbugra/grocery-delivery-site/pull/21#pullrequestreview-6117059212) | Align SRS with reported guide sections 3–4: complete UML, operation forms, metadata, interfaces and traceability. | UR-01–UR-06, SR-01–SR-12, NFR-01–NFR-04 (documentation/verification detail); UR-05 source correction. | Documentation only; no application behaviour or approved business rule changed. | Adopted into proposed version 0.2 in response to review; client/independent baseline approval remains pending. | Baseline subsequently merged through PR #32; this status reconciliation is reviewed in PR #82. |
| DOC-REV-02 | Buğra Uzun, [#24](https://github.com/uzunbugra/grocery-delivery-site/issues/24) | GDS-10 already requires unauthorized cancellation to leave resources unchanged, but the SRS omitted ownership, especially on repeats. | UR-06, SR-08/SR-10/SR-11, A9, F-01/F-02, CD-01/IM-01/IM-02, SC-03/V-06 | Clarifies existing ownership acceptance criterion; requires trusted caller integration and owner persistence under GDS-09/GDS-10. No runtime behaviour changed by this documentation PR. | Existing unauthorized no-mutation criterion incorporated; A9 identity mechanism/public error mapping proposed pending Product Owner confirmation. | SRS updated in version 0.3; ownership/session implementation integrated in #58, with final-route regression #64 and section 9 evidence. |
| CHG-01 | Client role-player, interview Q4 ([interview record](https://github.com/uzunbugra/grocery-delivery-site/blob/a8f2ee4/docs/STAKEHOLDERS.md#73-interview-record)) | Same per-product limit for all items so more neighbours can buy. | A2, SR-03, DT-01, UI-01, F-01, SC-01 | Validation limit and tests change from 10 to 5; frontend cap must follow. | Client decision recorded 2026-12-01. | Tracked as [CR-01 #35](https://github.com/uzunbugra/grocery-delivery-site/issues/35); backend [PR #34](https://github.com/uzunbugra/grocery-delivery-site/pull/34), frontend changes merged in #22/#33. Integrated verification is linked in section 9. |
| CHG-02 | Client role-player, interview Q12–Q13 and [RF-02](STAKEHOLDERS.md#92-client-review-of-srs-v04) | Late cancellations waste picking effort. | A4, SR-10, SR-11, F-02, SM-01, IM-02, SC-03, V-06 | Cutoff moves to slot start − 1 h, inclusive. | Client decision recorded 2026-12-01 and clarified 2026-12-03 in RF-02. | SRS aligned with #36. Policy and tests merged via #25/#46; transactional/session integration via #52/#58. Verification is linked in section 9. |
| CHG-03 | Client role-player, interview Q5–Q7 | Let customers continue when an item sells out. | A5, UR-03, SR-13, F-01, UI-02 | Placement failure returns a correctable cart instead of ending the attempt. | Client decision recorded 2026-12-01. | Implemented by GDS-09/GDS-11; integrated order routes #58 and checkout #53/#57. See [ORDERS_API.md](ORDERS_API.md), [CHECKOUT_UI.md](CHECKOUT_UI.md) and section 9 verification evidence. |
| CHG-04 | Client role-player, interview Q1, Q9–Q11 | Realistic catalogue and delivery window. | A1, A3, SR-01, SR-06, NFR-01 | Seed grows to 100 products; slot list, lead time and 3-day window. | Client decision recorded 2026-12-01. | 100-product default seed implemented in #69 (P01–P20 preserved, six groups); slot window/lead-time implemented in #39/#29. Catalogue tests and existing-database verification: [CATALOGUE.md](CATALOGUE.md#69-verification--2026-12-13). #69 reviewed and merged through PR #73. |
| CHG-05 | Client role-player, interview Q14–Q15; Product Owner decision on sign-in | Customers act only on their own orders; orders need an address. | A9, UR-04, UR-05, SR-09, SR-14, SR-15, UI-02 | Seeded-account sign-in, "My orders" (Must) and address/phone fields. | Client decision + Product Owner decision recorded 2026-12-01. | Implemented through seeded sessions #55/#56, integrated order routes #58, order details #50 and checkout #53; session/checkout privacy correction #65. See [SESSIONS.md](SESSIONS.md), [ORDER_DETAILS.md](ORDER_DETAILS.md), [CHECKOUT_UI.md](CHECKOUT_UI.md) and section 9. |
| CHG-CAND-01 | Scrum plan / GDS-02 document analysis; no client request recorded yet | Evaluate different capacities per delivery slot. | A3, UR-04, SR-06–SR-08, NFR-02; CD-01, IM-01, F-01, SC-02, V-04/V-08. | Requires slot-specific configuration, full-slot/concurrency regression and updated requirements evidence; estimate in GDS-13. | Historical proposal, subsequently superseded by CHG-06/CR-02. | Historical candidate; superseded by approved CHG-06/CR-02 below. |
| CHG-06 (supersedes CHG-CAND-01) | Sıla Karaköse / Product Owner, STAKEHOLDERS 9.3 | Evening traffic leaves less delivery time. | A3, UR-04, SR-06–SR-08, NFR-02; CD-01, IM-01, F-01, SC-02, V-04/V-08 | 17:00–20:00 capacity 4 → 3; daily 40 → 37; transactional existing-data reconciliation. | Approved 2026-12-03 (CR-02). | Implemented and integrated via #62/#67; GDS-14 completed after #79 merged. Regression and integration evidence: [verification record](GDS14_VERIFICATION.md). |

AI tools assisted with drafting and consistency checks. Recorded human reviews and revision-specific verification are linked above; this documentation update and final release acceptance require their respective reviews.
