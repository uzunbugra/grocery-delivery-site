# Client, scope and stakeholder needs

Work item: [GDS-02](https://github.com/uzunbugra/grocery-delivery-site/issues/2) · Lead: Uğur Kurt (Product Owner) · Sprint 1

**Status: draft.** The client profile, document analysis, stakeholders, scope, feasibility, risks and interview guide are ready for review. Sections marked _To record_ are completed after the interview and the client review. The course guide forbids presenting invented meetings or simulated statements as evidence, so do not fill them with assumed answers. Record anything still unanswered as an assumption (section 10).

## 1. Client

The client is **simulated**: the manager of a small local grocery store.

**Operating context.** The store serves one neighbourhood with a few hundred products. Staff take phone orders today and keep stock in a spreadsheet. The store has one delivery vehicle and one or two fulfilment workers per shift. The manager wants to accept online orders without promising products or delivery times the store cannot meet.

**Goals.** Accept simple online orders, keep stock figures trustworthy, never overbook a delivery slot, and let customers cancel without manual stock corrections.

| Role | Person | Team or affiliation | Confirmed on | How confirmed |
| --- | --- | --- | --- | --- |
| Client role-player (store manager) | _To record_ | _To record_ | _To record_ | _To record (message, meeting notes)_ |
| Independent requirement reviewer (instructor or another team) | _To record_ | _To record_ | _To record_ | _To record_ |

The role-player answers as the store manager and decides priorities with the Product Owner. The independent reviewer is not a member of this Scrum Team. They review the requirements and the Sprint Review increment.

## 2. Stakeholders

The course requires at least three roles, including one who operates the system and one who is affected without using it.

| Stakeholder | Relationship to the system | Goals | Decision authority | Contact arrangement |
| --- | --- | --- | --- | --- |
| Store manager (client) | **Operates** it: maintains products, stock and slot capacity | Trustworthy stock, no overselling, a manageable number of deliveries per slot | Approves scope, priorities and requirement changes with the Product Owner | Weekly feedback session through the role-player (_to confirm_) |
| Customer | Uses it: browses, orders and cancels | Accurate availability, a clear reason when an order fails, a convenient delivery time | None directly; feedback through usability checks (GDS-15) | Usability sessions in Sprint 3 |
| Fulfilment worker | **Affected without using it**: picks and delivers orders | A feasible workload per slot, no orders for items that are not on the shelf | None; represented by the store manager | Through the store manager |
| Independent reviewer | Reviews requirements and the increment | Valid, consistent, complete, realistic and verifiable requirements | Raises review issues that the team must resolve or justify | Sprint 1 requirement review (_to schedule_) |
| Course instructor | Assesses the project | Evidence of process, requirements, TDD, CI and delivery | Approves scope and may issue the change challenge | Course checkpoints, weeks 1 to 6 |
| Scrum Team | Builds it | A narrow, tested MVP within six weeks | Decides how to build the increment | Sprint events, see [SCRUM.md](SCRUM.md) |

### Conflicts

| ID | Conflict | Between | Proposed resolution |
| --- | --- | --- | --- |
| C1 | Customers want as many delivery slots and as much capacity as possible. The fulfilment worker needs a workload they can actually deliver. | Customer and fulfilment worker | The store manager sets each slot's capacity. The system never accepts an order above it. |
| C2 | Customers want an item held while they shop. The store wants stock available to whoever completes an order first. | Customer and store manager | Stock is reserved only when the order is placed, not when items are added to the cart. The cart is re-validated at checkout (assumption A5). |
| C3 | Customers want to cancel late. Late cancellations waste picking effort. | Customer and fulfilment worker | Cancellation deadline to be decided by the store manager (assumption A4). |
| C4 | The client may ask for more features. The course limits the project to six weeks and four to six capabilities. | Store manager and Scrum Team | The Product Owner keeps the MVP in section 4 and records extra requests as deferred backlog items. |

## 3. Problem, outcome and system boundary

**Problem.** Phone orders and a spreadsheet make it easy to sell items that are out of stock and to promise more deliveries than the store can make in one time window.

**Intended outcome.** A customer can place or cancel a simulated delivery order. The system never commits more stock than is available or more orders than a slot's capacity, even when orders compete.

**Inside the system boundary:** product catalogue with stock, cart validation, order placement with stock and slot reservation, order cancellation with release, delivery slot allocation, order details and status.

**Outside the boundary (simulated or excluded):**

| Interface | Treatment |
| --- | --- |
| Customer web browser | Real: the frontend in `frontend/` |
| Store manager stock and slot setup | Seeded synthetic data in the MVP; no admin screen unless the client prioritises it |
| Payment provider | Simulated payment status |
| Delivery and courier service | Simulated; the system only allocates a slot |
| Store's existing spreadsheet or POS | Not connected |

## 4. Core capabilities, MVP and deferred features

The course asks for about four to six capabilities forming one usable workflow. The Product Owner proposes this order for the client to confirm in the interview.

| Priority | Capability | Backlog |
| --- | --- | --- |
| Must | 1. Browse a seeded catalogue with price and availability | GDS-04, GDS-05 |
| Must | 2. Edit cart quantities and validate them against available stock | GDS-05, GDS-06, GDS-07 |
| Must | 3. Place an order that atomically reserves stock and a delivery slot | GDS-09, GDS-11 |
| Must | 4. Allocate a delivery slot that still has capacity | GDS-09, GDS-12 |
| Must | 5. Cancel an order and release its stock and slot | GDS-10, GDS-12 |
| Should | Show order details and status | GDS-12 |

**MVP:** capabilities 1 to 5. **Planned change:** a different capacity for each delivery slot (the course's Topic 14 change challenge, GDS-13 and GDS-14).

**Deferred:** route optimisation, live courier tracking, production payment gateways, and a store manager admin screen unless the client prioritises it.

## 5. Feasibility

| Area | Assessment |
| --- | --- |
| Technology | Java 21, Maven and JUnit for the backend, a static web frontend, Docker and GitHub Actions. The team has a working scaffold and CI in place (GDS-01). Feasible. |
| Team capability | Five developers with backend and frontend split as in [SCRUM.md](SCRUM.md). Concurrency control is the main skill risk (R1). |
| Data | Synthetic products, stock and slots only. No personal or payment data. Feasible. |
| Infrastructure | Local Docker and the GitHub Actions `test` environment. No cloud spending needed. Feasible. |
| Time | Three two-week sprints, Nov 23, 2026 to Jan 3, 2027. Feasible only with the narrow MVP in section 4. |
| External systems | None required. Payment and delivery are simulated. |

## 6. Risk register

| ID | Risk | Owner | Likelihood | Impact | Mitigation |
| --- | --- | --- | --- | --- | --- |
| R1 | Competing orders oversell the last item or a full slot | Alper Tekin | Medium | High | One transaction per order; contention tests (GDS-09) |
| R2 | Client feedback arrives late or not at all | Uğur Kurt | Medium | High | Confirm a role-player and reviewer in Sprint 1; log unanswered questions as assumptions |
| R3 | Frontend and backend disagree on API errors | Buğra Uzun | Medium | High | Agree an error format early; CI on every feature branch |
| R4 | Scope grows beyond six weeks | Uğur Kurt | Medium | Medium | Hold the MVP in section 4; defer new requests in the backlog |
| R5 | Assumptions turn out wrong after implementation | Uğur Kurt | Medium | Medium | Confirm A1 to A9 in the first interview; treat changes through the change log |

Review the highest risks at each checkpoint.

## 7. Elicitation

The course requires at least two complementary techniques, one with direct stakeholder interaction. This project uses **document analysis** (section 7.1) and a **stakeholder interview** with the role-player (sections 7.2 and 7.3).

### 7.1 Document analysis

| ID | Source | Revision |
| --- | --- | --- |
| D1 | Software Engineering Semester Project, 2026 Fall (course guide), Topic 14 Grocery Delivery Site | Fall 2026 |
| D2 | [Scrum plan](SCRUM.md) | `9592ce2` |
| D3 | [README](../README.md) product goal | `9592ce2` |
| D4 | Product Backlog issues GDS-01 to GDS-18 | Created Nov 20, 2026 |

| ID | Finding | Source |
| --- | --- | --- |
| F1 | Core scope: a small catalogue, cart validation, stock reservation, simulated orders and delivery slot allocation. | D1, D2, D3 |
| F2 | Requested quantities must not exceed available stock. | D1 |
| F3 | Cancelled orders release reserved stock. | D1, D4 (GDS-10) |
| F4 | Delivery slots cannot exceed their defined capacity. | D1 |
| F5 | Tests must cover insufficient stock, competing orders for the last item, stock release after cancellation and full slots. | D1 |
| F6 | Customers need a clear reason when checkout fails. | D2, D4 (GDS-07, GDS-11) |
| F7 | Payments and delivery are simulated. Route optimisation, live courier tracking and production payments are deferred. | D1, D2 |
| F8 | Change challenge: a different capacity for each delivery slot. | D1, D2 |
| F9 | The SRS needs at least six user requirements, twelve system requirements and four measurable NFRs, and the project at least two real requirement changes. | D1 |

**Ambiguities to resolve with the client.** The documents do not say:
- whether stock is reserved when an item enters the cart or only when the order is placed (C2, A5)
- when a customer may still cancel (C3, A4)
- what "capacity" counts: orders, items or weight (A3)

Section 7.3 records how each one is resolved.

### 7.2 Interview guide

Planned length: 30 minutes. The Product Owner leads and one team member takes notes. Ask for consent before recording.

**Store and catalogue**
1. How many products should the online catalogue start with, and which categories matter most?
2. How often does stock change, and who updates it?
3. Should customers see the exact quantity left or only "in stock" and "out of stock"?

**Cart and checkout**
4. What is the largest quantity of one product a customer may order?
5. Should an item be held for a customer while it is in the cart, or only once the order is placed?
6. When an item becomes unavailable during checkout, should the order fail or continue without that item?
7. What should a customer read when stock or a slot is no longer available?
8. Which currency should prices use? Should the first version have discounts or a delivery fee?

**Delivery slots**
9. What slot length and opening hours should the site offer?
10. What does slot capacity count: orders, items or weight? How do you and the fulfilment worker decide it? Does it differ by time of day?
11. How far ahead may a customer book a slot?

**Cancellation**
12. Until when may a customer cancel an order?
13. Should a cancelled order free its slot for other customers immediately?
14. Should customers sign in to place an order? Should only the customer who placed an order be able to cancel it?

**Priorities and acceptance**
15. Do you agree with the order in section 4? What would you change?
16. What would you need to see in the Sprint 1 Review to call the catalogue and cart usable?
17. How and how often can we contact you for feedback?

### 7.3 Interview record

_To record._ Date, duration, participants, consent to record, and a link to the notes or recording.

| Question | Client answer | Affected requirement or issue | Decision |
| --- | --- | --- | --- |
| _To record_ | | | |

## 8. Requirement candidates

Candidates from the document analysis. They are not approved requirements until the client and the independent reviewer have reviewed them. GDS-03 turns approved candidates into the SRS.

| ID | Candidate | Source | Status |
| --- | --- | --- | --- |
| RC1 | A customer shall be able to browse products with their price and availability. | F1 | Candidate |
| RC2 | The system shall reject a cart line whose quantity exceeds the available stock and state the reason. | F2, F6 | Candidate |
| RC3 | The system shall reject a cart line whose quantity is zero, negative or above the per-product limit. | F2, A2 | Candidate |
| RC4 | When two orders compete for the last available unit, the system shall accept exactly one and reject the other with a reason. | F2, F5 | Candidate |
| RC5 | The system shall not accept an order for a delivery slot that has reached its capacity. | F4 | Candidate |
| RC6 | Cancelling an order shall release its reserved stock and slot capacity in the same operation. | F3 | Candidate |

## 9. Client feedback and decisions

_To record after the client reviews this document._ Link each decision to the affected issue, as the Scrum plan requires.

| Date | Participants | Feedback | Decision | Affected IDs |
| --- | --- | --- | --- | --- |
| _To record_ | | | | |

## 10. Assumptions

Use these until the client confirms or changes them. Update the status after the interview.

| ID | Assumption | Status |
| --- | --- | --- |
| A1 | The catalogue starts with about 20 seeded products. | Open |
| A2 | A customer may order at most 10 units of one product. | Open |
| A3 | Delivery slots last one hour, capacity counts orders, and all slots have the same capacity until the change challenge. | Open |
| A4 | Customers may cancel until their slot starts. Cancelling frees the stock and slot at once. | Open |
| A5 | Stock is reserved only when the order is placed. If an item is unavailable at checkout, the whole order fails and the customer sees which item caused it. | Open |
| A6 | Customers see "in stock" or "out of stock" rather than an exact count. | Open |
| A7 | The role-player can give feedback about once a week. | Open |
| A8 | Prices use one currency and are stored in integer minor units (for example kuruş). The MVP has no discounts, delivery fees or real payment capture. Added from the SRS draft (#21). | Open |
| A9 | Each order belongs to the customer who placed it, and only that customer can cancel it. Customers use a simple server-side session bound to a synthetic customer, with no real registration or passwords. Added from the SRS (#21, #24); the Product Owner decides after the interview. | Open |

## 11. Next steps

1. Confirm the role-player and the independent reviewer and fill in section 1.
2. Hold the interview and fill in sections 7.3 and 9; update the statuses of A1 to A9.
3. Feed approved candidates into the SRS (GDS-03).
4. Close GDS-02 once the client has reviewed this document.

_AI assistance: the structure, document analysis, conflicts, risks, requirement candidates and interview questions were drafted with AI assistance, as the course guide requires to be recorded. The Product Owner reviews and adapts them before the interview. No client statements were generated._
