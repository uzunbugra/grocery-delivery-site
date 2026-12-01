# Software Requirements Specification

Version 0.3 — 1 December 2026 — GDS-03 — Lead: Selim Kara

**Status: proposed baseline, awaiting stakeholder review.** This document specifies intended MVP behaviour; it does not claim that the scaffold implements it or that planned tests have passed. Client confirmation and independent review remain outstanding. GDS-03 must stay open until review findings are recorded and resolved.

## 1. Purpose, sources and boundary

Enable a local grocery store to accept simulated delivery orders without overselling stock or delivery slots. Customers browse, edit and validate a cart, select a slot, place an order and cancel an eligible order. The store manager supplies synthetic catalogue, stock and slot configuration; fulfilment workers are affected by capacity decisions but do not operate the MVP.

Sources inspected:
- [GDS-03 acceptance criteria](https://github.com/uzunbugra/grocery-delivery-site/issues/3).
- [Scrum plan at 9592ce2](https://github.com/uzunbugra/grocery-delivery-site/blob/9592ce2/docs/SCRUM.md) and [README](https://github.com/uzunbugra/grocery-delivery-site/blob/9592ce2/README.md).
- [GDS-02 stakeholder draft at 15c82b2](https://github.com/uzunbugra/grocery-delivery-site/blob/15c82b2/docs/STAKEHOLDERS.md), especially RC1–RC6 and A1–A7. This draft is not approved client evidence.
- [Ownership correction #24](https://github.com/uzunbugra/grocery-delivery-site/issues/24) and [proposed cancellation policy PR #25](https://github.com/uzunbugra/grocery-delivery-site/pull/25), inspected on 1 December 2026; API mapping and identity mechanism remain proposed.
- [GDS-06 acceptance criteria](https://github.com/uzunbugra/grocery-delivery-site/issues/6).

No interview or course-guide review is claimed here. Course-specific metadata must be checked against the original guide before approval.

Inside: seeded catalogue, cart validation, stock reservation, slot allocation, simulated order placement/cancellation and order status. Outside: real payments, live delivery integration, route optimisation, courier tracking, POS integration and an administration UI. No real customer, address or payment data is required for the demo. Cancellation ownership is required even in the synthetic demo (SR-10/SR-11). A9 proposes the trusted identity boundary; authentication/session implementation needs Product Owner confirmation before integration or any public/real-data deployment.

Glossary: available stock = units not reserved by active orders; slot capacity = maximum active orders in a delivery window (proposed); validation = read-only check; placement = atomic reservation and order creation; cancellation = atomic transition and release; NFR = non-functional requirement.

### 1.1 Stakeholders

See [STAKEHOLDERS.md section 2 at the reviewed GDS-02 draft](https://github.com/uzunbugra/grocery-delivery-site/blob/15c82b2/docs/STAKEHOLDERS.md#2-stakeholders) and [PR #20](https://github.com/uzunbugra/grocery-delivery-site/pull/20) for the evolving stakeholder register. Roles: customer (browse/order/cancel), store manager/client role-player (scope and rule decisions with the Product Owner), fulfilment worker (affected non-user whose workload constrains capacity), independent reviewer (requirements review), course instructor (assessment), and Scrum Team (implementation). Named role-player and independent reviewer are pending; no approval is inferred from this link.

### 1.2 External interfaces

| Interface | Inputs and outputs | Boundary / constraints |
| --- | --- | --- |
| Customer browser | Catalogue, cart quantities, slot selection and order/cancellation request; product data, validation errors and order reference/status in response. | Real static frontend; synthetic data only; keyboard/error requirements NFR-03. UI notes UI-01/UI-02. |
| Planned REST API | Product/slot reads, cart validation, order placement/retrieval and cancellation. Responses carry server-computed totals, stable references and documented errors (SR-05). | Browser-to-Java-service boundary. Routes, HTTP statuses and exact request/error schema remain Q-02; they are not claimed as implemented. Server repeats validation and enforces transaction rules. |
| Seed configuration / persistence | Synthetic products, stock, prices/currency and slot windows/capacity; committed orders/reservations. | Store-manager setup is seeded, not an admin screen. Persistence technology/restart guarantees require Q-03. No POS/spreadsheet integration. |
| Payment provider | Simulated payment indication only. | No external gateway, card fields, charge or refund; A8. |
| Delivery provider | Configured window and reservation outcome only. | No courier API, routing or tracking; actual fulfilment remains outside the system. |

## 2. Requirement metadata and unresolved decisions

All requirements below have status **Proposed**, version **0.3**, author **Selim Kara**, and date **2026-12-01**. They have no approval or verification result yet. Priority uses Must/Should; type distinguishes functional (FR), business rule (BR), data (DR), quality (QR) and process constraint (PR). Sources, rationale, accountable engineering role and planned verification are recorded below and in section 9. The Product Owner and client role-player approve business rules; a peer reviews technical feasibility.

| Assumption | Proposed rule | Decision owner / affected IDs |
| --- | --- | --- |
| A1 | About 20 synthetic seeded products; exact size to confirm. | Product Owner / SR-01 |
| A2 | Quantity is an integer from 1 to 10 per product; duplicate lines count toward the same limit. | Client + Product Owner / SR-03 |
| A3 | One-hour slots; capacity counts active orders; uniform capacity initially. Time windows use Europe/Istanbul; API timestamps must identify their offset. | Client + Product Owner / SR-06, SR-07 |
| A4 | Cancellation is allowed strictly before slot start; repeated cancellation causes no second release. | Client + Product Owner / SR-10, SR-11 |
| A5 | Cart editing/validation reserves nothing; checkout revalidates and rejects the whole order on failure. | Client + Product Owner / SR-04, SR-08 |
| A6 | Catalogue shows in-stock/out-of-stock rather than exact counts. | Client + Product Owner / SR-01 |
| A7 | Client feedback is available weekly; no meeting has been confirmed in this document. | Product Owner / review record |
| A8 | Prices use one configured currency and integer minor units; no discounts, fees or real payment capture in MVP. Currency needs confirmation. | Client + Product Owner / SR-01, SR-08 |
| A9 | Proposed identity boundary: the server obtains a verified caller ID from a server-managed, authenticated session bound to a synthetic customer. Placement persists that ID as the immutable order owner. Never trust an owner/caller ID from request body, query, path or a client-controlled header as authentication. The exact session/authentication mechanism is pending Product Owner confirmation. Until verified identity is available, reject cancellation with no mutation. Unknown-order and unauthorized outcomes use the same public ORDER_NOT_FOUND response to avoid disclosing ownership/existence, including for cancelled orders. | Product Owner + backend integration lead; [#24](https://github.com/uzunbugra/grocery-delivery-site/issues/24), PR #25 / SR-08, SR-10, SR-11 |

Different capacities per slot remain a **change candidate**, not an approved baseline rule: evaluate in [GDS-13](https://github.com/uzunbugra/grocery-delivery-site/issues/13), implement only after approval in [GDS-14](https://github.com/uzunbugra/grocery-delivery-site/issues/14). Do not silently turn assumptions into client decisions.

## 3. User requirements

| ID | Requirement | Type / priority | Source and rationale | Dependencies | Verification method |
| --- | --- | --- | --- | --- | --- |
| UR-01 | A customer shall be able to browse products with price, currency and availability. | FR / Must | RC1; make an informed selection. | None | Demonstration SC-01 and inspection V-01 |
| UR-02 | A customer shall be able to add, remove and change quantities in a cart. | FR / Must | Scrum Sprint 1; prepare an order. | UR-01 | Test V-02 and demonstration SC-01 |
| UR-03 | A customer shall receive an actionable reason when cart validation or checkout fails. | FR / Must | RC2, RC3; correct invalid choices. | UR-01, UR-02 | Test V-03 against DT-01 and demonstration SC-01 |
| UR-04 | A customer shall be able to select an available delivery window and place a simulated order. | FR / Must | RC4, RC5; obtain feasible delivery. | UR-01, UR-02, UR-03 | Integration test V-04 and demonstration SC-02 |
| UR-05 | A customer shall be able to view an order reference, items, total, slot and status. | FR / Should | Stakeholder draft section 4, unnumbered Should row (order details); understand the outcome. | UR-04 | Test V-05 and demonstration SC-02/SC-03 |
| UR-06 | A customer shall be able to cancel their own eligible order and see the resulting status. | FR / Must | RC6; release unneeded reservations. | UR-04, UR-05 | Integration test V-06 and demonstration SC-03 |

## 4. System requirements

| ID | The system shall… | Type / priority | Source / rationale | Engineering lead | Dependencies | Verification method |
| --- | --- | --- | --- | --- | --- | --- |
| SR-01 | expose unique product IDs, names, non-negative prices, currency and availability for seeded products, including out-of-stock products. | DR / Must | UR-01, RC1, A1, A6, A8; trustworthy catalogue. | Backend catalogue | A1, A6, A8 | Inspection of seeded product fields and test V-01 |
| SR-02 | let the customer add a known product, change its quantity and remove a line, maintaining the resulting cart in the current browser session. Reload persistence is outside this baseline. | FR / Must | UR-02; edit before checkout. | Frontend | SR-01 | Frontend test V-02 for add/update/remove |
| SR-03 | reject empty carts, unknown product IDs and quantities that are missing, non-integer, below 1 or above 10; aggregate duplicate IDs before checking limits and stock. Removing a line is distinct from submitting quantity zero. | BR / Must | UR-03, RC3, GDS-06, A2; prevent bypasses. | Backend validation | SR-01, SR-02, A2 | Unit test V-03 for D1–D3 and duplicate IDs |
| SR-04 | reject quantities above current available stock and leave inventory, orders and slot usage unchanged after every validation-only request or rejection. | BR / Must | UR-03, RC2, A5; validation has no reservation side effects. | Backend validation | SR-03, A5 | Unit/integration test V-03 for D4–D5 and unchanged state |
| SR-05 | return a documented machine-readable error code and human-readable reason identifying the affected product or slot where applicable, and display it while preserving editable cart contents. Proposed codes: INVALID_CART, UNKNOWN_PRODUCT, INVALID_QUANTITY, INSUFFICIENT_STOCK, SLOT_UNAVAILABLE, ORDER_NOT_FOUND, CANCELLATION_NOT_ALLOWED. Exact HTTP/API schema is agreed before integration. | FR / Must | UR-03, Scrum integration risk; consistent recovery. | Backend + frontend | SR-03, SR-04 | API/UI test V-03 for error codes, reason and retained cart |
| SR-06 | list configured delivery windows with stable IDs, start/end times and current availability; reject unknown or already-started windows at placement. | FR / Must | UR-04, A3; avoid unusable slots. | Backend + frontend | A3 | Test V-04 for known, unknown, future and started slots |
| SR-07 | prevent active reservations exceeding either available product units or configured slot capacity, including concurrent requests for the final unit or place. | BR / Must | UR-04, RC4, RC5; no overselling. | Backend reservation | SR-03, SR-04, SR-06, A3 | Contention test V-04/V-08 for final stock unit and slot place |
| SR-08 | revalidate the submitted cart and slot at placement, compute totals from server prices in integer minor units, and create one order with its stock and slot reservations and immutable owner ID from verified server identity atomically (A9); on failure commit none of these changes. | BR / Must | UR-04, A5, A8; stale availability cannot authorise an order. | Backend orders | SR-01, SR-03–SR-07, A5, A8 | Integration test V-04 for server totals, atomic commit/rollback |
| SR-09 | return a unique reference for a successful order and retrieve its items, quantities, price snapshot, total, currency, slot and status; unknown references return ORDER_NOT_FOUND. | FR / Should | UR-05; inspect the committed result. | Backend + frontend | SR-08 | Test V-05 for unique reference, snapshot and missing order |
| SR-10 | obtain verified caller identity only from the trusted server context (A9), check it against the persisted order owner before any state/cutoff/repeat outcome, and accept first cancellation only for that owner's PLACED order before slot start; atomically set CANCELLED and restore exactly the order's stock and one slot place. Missing/unverified identity cannot authorise cancellation. | BR / Must | UR-06, RC6, A4, A9, GDS-10/#24; owner-only release. | Backend orders | SR-07, SR-08, SR-09, A4, A9 | Integration test V-06 for owner success, spoofed/missing identity and unchanged state for non-owners | 
| SR-11 | return the existing CANCELLED outcome without another release only after ownership is verified. Unknown references and unauthorized callers (including missing/unverified identity or a non-owner repeating cancellation of a CANCELLED order) receive the same proposed public ORDER_NOT_FOUND outcome; neither may reveal cancelled status or change order, stock or slot usage. Reject an owner’s first cancellation at/after slot start with CANCELLATION_NOT_ALLOWED and no mutation. | BR / Must | UR-06, A4, A9, #24; prevent double release and unauthorized disclosure. | Backend orders | SR-09, SR-10, A4, A9 | Test V-06/V-08 for owner repeats, unauthorized repeats after success, missing/spoofed identity and cutoff boundaries |
| SR-12 | preserve committed orders, stock and slot reservations across an ordinary service restart, and expose no partially committed placement/cancellation after restart. Crash recovery guarantees require validation of the chosen persistence mechanism. | DR / Must | Scrum persistence focus; avoid losing committed reservations. | Backend persistence | SR-08, SR-10, SR-11 | Restart integration test V-05/V-06 for persisted state and atomicity |

## 5. Measurable non-functional requirements

These are proposed acceptance targets, not measured results. Record machine, revision, dataset, commands and raw output with each run. All four require client/peer review before baselining.

| ID | Requirement and measurement | Type / priority / rationale | Verification owner | Dependencies | Verification method |
| --- | --- | --- | --- | --- | --- |
| NFR-01 | For 20 seeded products and 10 concurrent clients, after warm-up, catalogue and cart-validation requests shall each have p95 response time ≤500 ms and zero server errors across 1,000 requests per operation on a documented local Docker environment. Business rejections are counted separately. | QR performance / Should; responsive shopping. Source: UR-01, UR-03; threshold proposed here. | Backend + GDS-17 | SR-01, SR-03–SR-05, A1 | Performance test V-07 with specified workload and raw p95 samples |
| NFR-02 | In 100 fresh repetitions each of two concurrent placements for one remaining stock unit and for one remaining slot place, exactly one shall succeed, one shall fail, and no negative stock or excess slot usage shall occur. For 100 duplicate-cancellation pairs, release shall occur exactly once. | QR integrity / Must; trustworthy reservations. Source: RC4–RC6. | Backend reservation + GDS-17 | SR-07–SR-11 | Repeated concurrency test V-08 with invariant assertions |
| NFR-03 | In a keyboard-only acceptance run, catalogue, cart and checkout/cancellation controls shall be reachable with visible focus and no keyboard trap; all inputs shall have accessible names and validation errors shall be programmatically associated or announced. All listed checks must pass in a recorded supported-browser run. | QR accessibility / Must; usable core workflow. Source: UR-01–UR-06; target proposed here. | Frontend + GDS-15 | SR-02, SR-05, SR-06, SR-09–SR-11 | Inspection and keyboard demonstration V-09 |
| NFR-04 | A reviewer starting with Docker installed shall build, start and pass the documented homepage/health smoke checks within 10 minutes from a clean checkout, without undocumented steps; record elapsed time, environment and revision. | QR installability / Must; independently reproducible release. Source: Scrum Sprint 3 and README; threshold proposed here. | CI/CD + GDS-16 | README setup, SR-12 | Independent setup demonstration V-10 with timing and smoke output |

Process constraints: relevant unit/integration checks and peer review must pass before merge; preserve identifiable Red–Green–Refactor revisions for GDS-06. Core business-logic coverage target is ≥80% line coverage from the Scrum plan; report its actual scope and result, not scaffold coverage as MVP evidence.

## 6. Acceptance scenarios

All scenarios below are **planned, not executed**.

### SC-01 — Browse and validate a cart
Precondition: synthetic P1 is priced at 250 minor units and has 2 available units; P2 has 0. Steps: open catalogue; see both products and availability; add P1 quantity 2; validate. Expected: valid result, total 500, no change to stock/slot usage. Change P1 to 3: INSUFFICIENT_STOCK with editable cart preserved. Also exercise quantity 0, -1, 1.5, missing, 11, unknown ID, empty cart and duplicate P1 lines totalling 3. Expected: appropriate rejection and no mutation. Maps: UR-01–UR-03; SR-01–SR-05; UC-01–UC-03.

### SC-02 — Competing checkout
Precondition: P1 has 1 unit; future slot S1 has 2 free places. Two independent customers submit quantity 1 simultaneously. Expected: one committed order, one stock rejection; P1 availability becomes 0; S1 usage increases by exactly 1. Repeat with P1 stock 2 and S1 one free place: exactly one success and one slot rejection. A previously successful validation does not override these checks. Maps: UR-04–UR-05; SR-06–SR-09; UC-04–UC-06; IM-01.

### SC-03 — Cancel and recover
Precondition: a PLACED order owned by synthetic customer A reserves 2 units and one future slot place. Use server-verified sessions for A and non-owner B (A9). A cancels before slot start. Expected: CANCELLED, stock increases by 2 and slot usage decreases by 1 atomically. Repeat cancellation concurrently: no further release. Restart service and retrieve the order: CANCELLED persists. Separate fixtures at slot start and after it reject cancellation without mutation. Unknown reference returns ORDER_NOT_FOUND. Before and after A’s successful cancellation, B attempts cancellation: same public ORDER_NOT_FOUND, no order/status disclosure and no change to any order, stock or slot usage. Repeat with absent/unverified identity and with a request-body/query/header owner ID forged as A: neither overrides the trusted server identity. Snapshot all three resources before/after every rejection; also verify concurrent owner/non-owner attempts preserve the same invariants. Maps: UR-05–UR-06; SR-09–SR-12; UC-06–UC-07; SM-01.

## 7. Form-based operation specifications

### F-01 — Place order

| Field | Specification |
| --- | --- |
| Function | Place order. |
| Description | Create a simulated order by reserving the complete cart and one delivery-slot place as one atomic operation. |
| Inputs | Cart lines (product ID, quantity) and selected delivery-slot ID. Client totals are not authoritative. |
| Source | Verified caller ID comes from trusted server session context (A9); the server stores it as owner. Customer submits the current browser cart and slot through the web UI/API. Prices, current stock, slot times and capacity come from server configuration/persistence (A1, A3, A8). |
| Outputs | Success: unique order reference, PLACED status, item/price snapshot, total/currency and slot. Failure: documented error code and actionable reason; no confirmed order. |
| Destination | Response to the customer UI; committed order and reservations to the transactional store. |
| Action | Aggregate duplicate IDs; reject empty/unknown/invalid cart data (A2); protect/read current stock and slot; reject started/full/unknown slots (A3); recalculate prices (A8); revalidate stock (A5); reserve all units and one place; create PLACED order with the verified caller as owner (A9); commit together. Any failure rolls back the whole operation. |
| Requirements | UR-03–UR-05; SR-03–SR-09, SR-12; NFR-02. Model IM-01; SC-02; checks V-03–V-05/V-08. |
| Pre-condition | The service/store is available, verified server-side caller identity exists (A9), and synthetic configuration exists. Successful placement requires a non-empty known-product cart with aggregated integer quantities 1–10, sufficient current stock and a future slot with free capacity. Invalid input must be rejected, rather than assumed away. |
| Post-condition | Success: exactly one new order is PLACED and bound to its verified owner; each product's available stock is reduced by its ordered quantity; slot usage increases by one; totals match server prices. Failure: orders, stock and slot usage are unchanged. |
| Side effects | On committed success only, persistent order creation and stock/slot reservation; no real payment or delivery call. Validation alone has no side effects. Lost-response retry policy remains Q-04. |

### F-02 — Cancel order

| Field | Specification |
| --- | --- |
| Function | Cancel order. |
| Description | Cancel an eligible simulated order and release its reservations exactly once. |
| Inputs | Order reference and server-verified caller context (not a caller-supplied owner ID); server current time is used for the cancellation cutoff. |
| Source | Trusted server-managed session supplies verified caller ID (proposed A9); request fields cannot establish identity. Customer supplies the order reference through the screen/API; persisted order, reserved quantities and slot start time from the server (A3, A4). |
| Outputs | Success/repeat: reference and CANCELLED outcome. Failure: ORDER_NOT_FOUND (same public outcome for unknown order and unauthorized identity) or CANCELLATION_NOT_ALLOWED, with reason; no false cancellation confirmation. |
| Destination | Response to customer UI; atomic status and reservation update to the transactional store. |
| Action | Read/protect the order and reservations in one transaction. Reject absent/unverified identity, unknown reference or owner mismatch before checking state or returning a repeat result; use the same public ORDER_NOT_FOUND response and no mutation (A9). If caller owns the order and it is already CANCELLED, return that outcome without another release. Otherwise, compare server time with slot start (A4); at/after start reject without mutation. Before start, change PLACED to CANCELLED, restore that order's product units and release one slot place; commit together. |
| Requirements | UR-05–UR-06; SR-09–SR-12, A9, #24; NFR-02. Models SM-01/IM-02; SC-03; checks V-05/V-06/V-08. |
| Pre-condition | The service/store is available. A state-changing success requires an existing PLACED order belonging to the verified caller and current time strictly before its slot start. Unknown or ineligible orders follow explicit rejection paths. An already CANCELLED order follows the idempotent repeat path only for its verified owner; a non-owner still receives the unauthorized/unknown outcome. |
| Post-condition | First success: order is CANCELLED, its stock restored and slot usage decreased by one atomically. Owner repeat: same cancelled outcome and no resource change. Unauthorized/unknown/late rejection or failed transaction: previous persisted state remains unchanged. |
| Side effects | On the first committed cancellation only, persistent status update and release of reserved stock/slot. No second release on retries; no real refund or courier call. |

### UI notes (supporting detail)

### UI-01 — Cart editor
Actor: customer. Inputs: product ID selected from catalogue; quantity integer 1–10; remove-line action. Required data: at least one known product before validation. Duplicate product selections become one aggregated line. Display: name, unit price/currency, quantity, line total and cart total. Actions: add, update, remove, validate, continue to checkout. Errors: inline INVALID_QUANTITY/UNKNOWN_PRODUCT/INSUFFICIENT_STOCK plus summary; preserve entered values for correction. Validation is repeated server-side; no stock is reserved. Outputs: updated cart or validation result. Links: SR-01–SR-05, SC-01.

### UI-02 — Checkout and order actions
Actor: customer. Inputs: current cart and required delivery-slot selection from current availability; no real payment/address fields. Display: server-confirmed price/currency, items, total, slot start/end and simulated-payment notice. Actions: place order; view returned reference/status; cancel eligible order with confirmation. Disable repeated submit while pending; on timeout show an unknown outcome and require checking the order before retrying (UI disabling alone does not guarantee network retry deduplication; see Q-04). Errors: changed stock, invalid cart or unavailable slot retain the cart and request correction; failed placement is never shown as successful. Cancellation failure retains the existing status. Outputs: committed reference/details or error. Links: SR-05–SR-11, SC-02–SC-03.

### DT-01 — Cart validation decision table
Evaluate top to bottom; the first matching rule determines the error. No row mutates inventory, orders or slots.

| Rule | Non-empty cart? | All IDs known? | Aggregated quantities integer 1–10? | All quantities within stock? | Result |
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
  PLACED --> CANCELLED: cancel before slot start / atomic release
  PLACED --> PLACED: cancel at or after slot start / reject without mutation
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

Trace: SR-01–SR-04 (Product/Cart/CartLine), SR-07–SR-09 (Order/OrderLine/DeliverySlot), SR-10–SR-12 (retained cancellation state and reservation invariants). A2 limits aggregated quantity; A3 defines capacity units; A8 defines money representation. Initial uniform capacity is configured identically for every slot; different values require GDS-13 approval.

### IM-02 — Cancellation interaction, including ownership rejection

The server derives verified caller identity from the trusted session context (proposed A9), not from caller-supplied identity fields. The transaction protects ownership/state checks and resource release together. Ownership is checked before returning the CANCELLED repeat outcome. Unknown orders and unauthorized callers have the same proposed public ORDER_NOT_FOUND response; this remains a Product Owner decision tracked in #24.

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
    else Verified owner, PLACED and server time at or after slot start
      API->>Store: Roll back
      API-->>UI: CANCELLATION_NOT_ALLOWED, no mutation
      UI-->>C: Explain cutoff, retain current status
    else Verified owner, PLACED and before slot start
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

Every test ID here names a planned check, not an existing automated test. Implementation PRs must replace planned entries with exact test paths, retained revisions and run links. A missing result means unverified. All rows are currently unverified.

| User requirement | System requirements | Model / form / scenario | Backlog | Planned checks |
| --- | --- | --- | --- | --- |
| UR-01 | SR-01 | UC-01; UI-01; SC-01 | [GDS-04](https://github.com/uzunbugra/grocery-delivery-site/issues/4), [GDS-05](https://github.com/uzunbugra/grocery-delivery-site/issues/5) | V-01: unique IDs, non-negative prices/currency, out-of-stock display |
| UR-02 | SR-02 | UC-02; UI-01; SC-01 | [GDS-05](https://github.com/uzunbugra/grocery-delivery-site/issues/5) | V-02: add/update/remove and session cart |
| UR-03 | SR-03, SR-04, SR-05 | UC-03; DT-01; UI-01; SC-01 | [GDS-06](https://github.com/uzunbugra/grocery-delivery-site/issues/6), [GDS-07](https://github.com/uzunbugra/grocery-delivery-site/issues/7) | V-03: every D1–D5 row, duplicate IDs, invalid quantities, unknown IDs, unchanged state, UI error association |
| UR-04 | SR-06, SR-07, SR-08 | UC-04–UC-05; IM-01; F-01; UI-02; SC-02 | [GDS-09](https://github.com/uzunbugra/grocery-delivery-site/issues/9), [GDS-11](https://github.com/uzunbugra/grocery-delivery-site/issues/11), [GDS-12](https://github.com/uzunbugra/grocery-delivery-site/issues/12) | V-04: unknown/past/full slots, competing last item/slot, server totals, rollback |
| UR-05 | SR-09, SR-12 | UC-06; SM-01; F-01/F-02; UI-02; SC-02–SC-03 | [GDS-09](https://github.com/uzunbugra/grocery-delivery-site/issues/9), [GDS-12](https://github.com/uzunbugra/grocery-delivery-site/issues/12) | V-05: unique reference, snapshot, unknown reference, restart persistence |
| UR-06 | SR-10, SR-11, SR-12 | UC-07; SM-01; IM-02; F-02; UI-02; SC-03 | [GDS-10](https://github.com/uzunbugra/grocery-delivery-site/issues/10), [GDS-12](https://github.com/uzunbugra/grocery-delivery-site/issues/12) | V-06: owner before/at/after start, owner repeats, non-owner attempts before and after success, missing/spoofed identity, concurrent owner/non-owner, unchanged order/stock/slot on rejection, exact release, restart |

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
| Client role-player review | Not yet arranged; Product Owner to confirm under GDS-02 | Pending; no client approval claimed |
| Independent requirements review | Not yet arranged; instructor or another team member outside this Scrum Team | Pending |
| Engineering peer review | Requested through the GDS-03 PR | Pending |

| Open question | Owner | Resolution needed before |
| --- | --- | --- |
| Q-01: Confirm A1–A9, especially per-product limit, cancellation cutoff, stock visibility, currency, meaning of capacity, trusted identity source and public unauthorized outcome. | Product Owner + client | Baseline approval / affected implementation |
| Q-02: Confirm precise error schema and API routes; keep the documented codes consistent across frontend/backend. | Backend + frontend leads | Integration |
| Q-03: Confirm persistence choice and ordinary-restart versus crash-recovery guarantees. | Backend persistence lead | SR-12 acceptance |
| Q-04: Agree placement retry/idempotency policy and how customers recover a reference after a lost response. Until then a timeout is an unknown outcome, not a safe retry. | Backend order lead + Product Owner | Checkout implementation |
| Q-06: Confirm A9 with the Product Owner and backend integration lead: server-managed verified identity, owner binding at placement and identical public error for unknown/unauthorized cancellation. No authentication mechanism is claimed as implemented; fail closed until a verified caller is available. | Product Owner + backend integration lead; #24/#25 | Order/cancellation integration |
| Q-05: Obtain the original course-guide DOCX from the Product Owner and cross-check the entire SRS. The review supplied the missing structure and metadata; a full direct guide check is still pending. | Selim Kara + Product Owner | Baseline approval |

Record actual review findings in this format: date; reviewer and role; exact revision reviewed; affected IDs; finding; decision and rationale; owner; resolution PR; confirmation. Do not replace pending fields with invented meeting or approval evidence.

Change procedure: keep requirement IDs stable; propose a change with source, reason and affected UR/SR/NFR, model, test and issue IDs; obtain client/Product Owner decision; update the version and traceability; execute revised regression checks; retain before/after revisions and results. GDS-13/GDS-14 track the slot-capacity candidate. Versions 0.2 and 0.3 record review-driven documentation corrections; no client-approved business-rule change or completed stakeholder approval is claimed.

| Version | Date | Change | Approval |
| --- | --- | --- | --- |
| 0.1 | 2026-11-30 | Initial proposed SRS, models, scenarios, forms and verification map for GDS-03 | Pending stakeholder and independent review |
| 0.2 | 2026-11-30 | Address Uğur’s PR #21 review: CD-01, IM-02, operation forms, per-requirement metadata, stakeholders/interfaces and structured change log; correct UR-05 source. | Pending stakeholder and independent review |
| 0.3 | 2026-12-01 | Address #24: trusted identity proposal A9, placement owner binding, owner-only cancellation/repeat and unchanged resources on unauthorized requests; align SR-08/SR-10/SR-11, F-01/F-02, CD-01/IM-01/IM-02 and SC-03/V-06. | Identity mechanism and public error mapping proposed; Product Owner/peer review pending |

### Requirement change log

These entries distinguish document corrections from proposed business-rule changes. A document revision is not a client-approved rule change, and these entries do not satisfy the course requirement for two actual approved requirement changes.

| Request ID | Requester | Reason | Affected requirements | Impact | Decision | Implementation status |
| --- | --- | --- | --- | --- | --- | --- |
| DOC-REV-01 | Uğur Kurt, [PR #21 review](https://github.com/uzunbugra/grocery-delivery-site/pull/21#pullrequestreview-6117059212) | Align SRS with reported guide sections 3–4: complete UML, operation forms, metadata, interfaces and traceability. | UR-01–UR-06, SR-01–SR-12, NFR-01–NFR-04 (documentation/verification detail); UR-05 source correction. | Documentation only; no application behaviour or approved business rule changed. | Adopted into proposed version 0.2 in response to review; client/independent baseline approval remains pending. | Documented in this PR; peer re-review pending. |
| DOC-REV-02 | Buğra Uzun, [#24](https://github.com/uzunbugra/grocery-delivery-site/issues/24) | GDS-10 already requires unauthorized cancellation to leave resources unchanged, but the SRS omitted ownership, especially on repeats. | UR-06, SR-08/SR-10/SR-11, A9, F-01/F-02, CD-01/IM-01/IM-02, SC-03/V-06 | Clarifies existing ownership acceptance criterion; requires trusted caller integration and owner persistence under GDS-09/GDS-10. No runtime behaviour changed by this documentation PR. | Existing unauthorized no-mutation criterion incorporated; A9 identity mechanism/public error mapping proposed pending Product Owner confirmation. | SRS updated in version 0.3; review and actual implementation/integration tests pending. |
| CHG-CAND-01 | Scrum plan / GDS-02 document analysis; no client request recorded yet | Evaluate different capacities per delivery slot. | A3, UR-04, SR-06–SR-08, NFR-02; CD-01, IM-01, F-01, SC-02, V-04/V-08. | Requires slot-specific configuration, full-slot/concurrency regression and updated requirements evidence; estimate in GDS-13. | Pending client/Product Owner decision under GDS-13; not approved or implemented as a change. | Candidate only; GDS-14 implementation waits for approval. |

AI assistance: this draft and its consistency check were prepared with Codex assistance at Selim Kara’s request. No stakeholder statements, test results, meetings or approvals were generated as evidence. Human review and actual verification remain required.
