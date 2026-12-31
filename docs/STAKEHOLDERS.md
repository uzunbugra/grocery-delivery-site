# Client, scope and stakeholder needs

Work item: [GDS-02](https://github.com/uzunbugra/grocery-delivery-site/issues/2) · Lead: Uğur Kurt (Product Owner) · Sprint 1

**Status: interview held and confirmed by the client on 2026-12-01.** The requirement candidates feed the SRS (GDS-03). The course guide forbids presenting invented meetings or simulated statements as evidence; record later client input only as it is received.

## 1. Client

The client is **simulated**: the manager of a small local grocery store.

**Operating context.** The store serves one neighbourhood with a few hundred products. Staff take phone orders today and keep stock in a spreadsheet. The store has one delivery vehicle and one or two fulfilment workers per shift. The manager wants to accept online orders without promising products or delivery times the store cannot meet.

**Goals.** Accept simple online orders, keep stock figures trustworthy, never overbook a delivery slot, and let customers cancel without manual stock corrections.

| Role | Person | Team or affiliation | Confirmed on | How confirmed |
| --- | --- | --- | --- | --- |
| Client role-player (store manager) | Sıla Karaköse | Department of International Trade and Finance; not a member of Team 42 | 2026-12-01 | Agreed in person before the interview on the same day |
| Independent requirement reviewer | Sıla Karaköse | Same as above | 2026-12-01 | Agreed in person |

The role-player answers as the store manager and decides priorities with the Product Owner. The independent reviewer is not a member of this Scrum Team. They review the requirements and the Sprint Review increment.

**Deviation from the Scrum plan.** [SCRUM.md](SCRUM.md) planned a separate reviewer from another team or the instructor. The team uses the agreed role-player for both roles, which the course guide allows ("an agreed role-player"). Trade-off: the person reviewing the requirements also supplied many of them, so the review is less independent. The Sprint 1 Review can add a second reviewer if one becomes available.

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
| C1 | Customers want as many delivery slots and as much capacity as possible. The fulfilment worker needs a workload they can actually deliver. | Customer and fulfilment worker | Resolved in interview Q10: the store manager set 4 orders per one-hour slot, based on about 15 minutes per delivery. The system never accepts an order above it. |
| C2 | Customers want an item held while they shop. The store wants stock available to whoever completes an order first. | Customer and store manager | Resolved in interview Q5: stock is reserved only when the order is confirmed, and the cart is re-checked just before. |
| C3 | Customers want to cancel late. Late cancellations waste picking effort. | Customer and fulfilment worker | Resolved in interview Q12: online cancellation until 1 hour before the slot; after that by phone at the manager's discretion. |
| C4 | The client may ask for more features. The course limits the project to six weeks and four to six capabilities. | Store manager and Scrum Team | The Product Owner keeps the MVP in section 4 and records extra requests as deferred backlog items. Sign-in and "My orders" were accepted into the MVP after interview Q14–Q15. |
| C5 | The client wants a delivery address and phone number for each order (interview Q15). The course forbids committing production personal data. | Store manager and course rules | Collect both fields, but use only synthetic values in seed data, tests and demos. |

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
| Must | Sign in and see own orders on a "My orders" screen, where cancellation is offered (raised from Should after interview Q14–Q15) | GDS-12, #24 |

The client confirmed all five capabilities (interview Q15) and the flow: browse, check cart, choose slot, confirm order, then cancel from "My orders".

**MVP:** capabilities 1 to 5 with sign-in and "My orders". **Planned change:** a different capacity for each delivery slot (the course's Topic 14 change challenge, GDS-13 and GDS-14).

**Deferred:** route optimisation, live courier tracking, production payment gateways, and a store manager admin screen unless the client prioritises it.

## 5. Feasibility

| Area | Assessment |
| --- | --- |
| Technology | Java 21, Maven and JUnit for the backend, a static web frontend, Docker and GitHub Actions. The team has a working scaffold and CI in place (GDS-01). Feasible. |
| Team capability | Five developers with backend and frontend split as in [SCRUM.md](SCRUM.md). Concurrency control is the main skill risk (R1). |
| Data | Synthetic products, stock, slots and customer accounts. Address and phone fields are collected but filled only with synthetic values (C5). No payment data. Feasible. |
| Infrastructure | Local Docker and the GitHub Actions `test` environment. No cloud spending needed. Feasible. |
| Time | Corrected calendar per Selim Kara’s subsequent confirmation: three sprints starting 16 November 2026, with Sprint 3 ending 31 December as confirmed by Buğra Uzun. Earlier Nov 23–Jan 3 plan is superseded; actual feedback, Review and delivery dates remain unchanged. See [PROCESS_EVIDENCE.md](PROCESS_EVIDENCE.md#participant-confirmed-calendar-correction). Feasible only with the narrow MVP in section 4. |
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

| Item | Value |
| --- | --- |
| Date | 2026-12-01 (Sprint 1, week 2) |
| Medium | In person |
| Participants | Uğur Kurt (Product Owner, interviewer); Selim Kara (Scrum Master, note-taker); Sıla Karaköse (client role-player) |
| Recording | No audio recording; written notes by Selim Kara |
| Raw notes | [Original Turkish notes](interviews/2026-12-01-client-interview.tr.md), typed up on 2026-12-01. No photo of the handwritten notes was kept. |

The interview was planned for week 1 but was held on 2026-12-01, so the SRS draft (#21) used assumptions A1 to A9 until then. Late client contact is a Sprint 1 Retrospective item (risk R2).

The interview was held in Turkish. Answers are summarised in English below; the original notes are the evidence.

| Q | Client answer (summary) | Affects | Decision |
| --- | --- | --- | --- |
| 1 | Start with 100 products. First categories: bread and bakery, dairy and eggs, fruit and vegetables, staple foods, drinks, cleaning products. Prioritise everyday items. | A1, RC1, seed data | A1 changed to 100 products in six categories. |
| 2 | Stock changes during the day. The manager or the shift lead updates it when goods arrive or a shelf runs low, and checks fast sellers (bread, milk, eggs) at opening. | Context | Stock updates stay outside the MVP; seeded stock is used. |
| 3 | Show only "In stock" or "Out of stock". In-store customers buy from the same shelf, so an exact count can be wrong by the time the customer checks out. Say clearly in the cart when the requested quantity is not available. | A6, RC2 | A6 confirmed. |
| 4 | At most 5 sales units of the same product per order, for example 5 packs of 10 eggs. Same limit for all products in the first version, so more neighbours can buy. | A2, RC3 | A2 changed from 10 to 5 sales units. Catalogue shows the sales unit. |
| 5 | Reserve products when the order is confirmed, not in the cart. Re-check quantity and slot just before confirming; if both are available, take the order and reserve products and the slot. | A5, C2 | A5 confirmed for the reservation point. Ambiguity C2 resolved. |
| 6 | Show the unavailable product and let the customer continue with the rest: reduce the quantity (for example from 4 to the 2 left) or remove the item, see the updated total and confirm again. No order if the cart becomes empty. | A5, RC2, RC7 | A5 changed: the order is not created, the customer corrects the cart and confirms again. |
| 7 | Messages say what changed and what the customer can do, for example "Whole milk is out of stock. You can remove it from your cart and continue." and "Today 18:00–19:00 is full. Choose another delivery time to continue." | RC2, RC5, GDS-07 | Message style adopted for cart and checkout errors. |
| 8 | Prices in Turkish lira (₺). No discounts or delivery fee in the first version. The cart shows unit price, quantity and total. | A8 | A8 confirmed with TRY. |
| 9 | One-hour slots from 10:00 to 20:00 (first 10:00–11:00, last 19:00–20:00). For today, the earliest selectable slot starts at least one hour from now, to prepare the order. | A3, RC8 | A3 confirmed and detailed. New one-hour lead-time rule. |
| 10 | At most 4 orders per slot. Capacity counts orders because each address takes travel and hand-over time (about 15 minutes per nearby delivery). Same limit for every slot at first; may want different limits for busy hours later. | A3, RC5, F8 | A3 confirmed: capacity 4 orders. The client's wish matches the change challenge (GDS-13). Ambiguity on capacity resolved. |
| 11 | Customers can choose today and the next 2 days. | RC8 | New three-day booking window. |
| 12 | Customers can cancel on the site until 1 hour before the slot starts (for example 17:00 for 18:00–19:00). After that they call the store, which may already be preparing the order. | A4, RC6, C3 | A4 changed from "until the slot starts" to "until 1 hour before". Ambiguity C3 resolved. |
| 13 | After cancellation the slot place and reserved products are freed at once and can be taken by other customers. | A4, RC6 | A4 confirmed for immediate release. |
| 14 | Placing an order needs an account and sign-in; anyone can browse the catalogue. Customers see their own orders and can cancel only their own, within the deadline. The manager handles later requests by phone. | A9, RC9 | A9 confirmed. The sign-in mechanism is a Product Owner decision (section 10). |
| 15 | Customer flow covering all five capabilities: browse, check cart, choose slot, confirm order. Show cancellation after confirmation on a "My orders" screen. Collect delivery address and phone number to complete an order. | Section 4, RC10, C5 | MVP confirmed. "My orders" becomes Must. Address and phone added with synthetic data only (C5). |
| 16 | For the Dec 6 demo: try a full shopping flow up to the cart. Catalogue shows name, sales unit, price and stock status. Total updates as soon as quantity changes. Asking for 6 makes the limit of 5 clear. If an item in the cart sells out, see which one and continue with the others. | GDS-05, GDS-06, GDS-07 | Used as Sprint 1 Review acceptance checks. |
| 17 | A weekly message is fine, with one or two short questions. For a rule change, send the current rule and the proposal; the manager approves or rejects with a reason. | A7 | A7 confirmed. Change requests follow this format. |

**How the ambiguities in section 7.1 were resolved**
- Reservation point: stock is reserved only when the order is confirmed (Q5).
- Cancellation deadline: until 1 hour before the slot starts (Q12).
- Capacity: counts orders, 4 per one-hour slot (Q10).

## 8. Requirement candidates

Candidates from the document analysis and the interview. They are not approved requirements until the client has reviewed this write-up and the independent reviewer has reviewed the SRS. GDS-03 turns approved candidates into the SRS.

| ID | Candidate | Source | Status |
| --- | --- | --- | --- |
| RC1 | A customer shall be able to browse products with their name, sales unit, price in TRY and stock status, without signing in. | F1, Q1, Q3, Q14, Q16 | Supported by interview |
| RC2 | The system shall reject a cart line whose quantity exceeds the available stock and name the affected product. | F2, F6, Q3, Q7 | Supported by interview |
| RC3 | The system shall reject a cart line whose quantity is below 1 or above 5 sales units. | F2, A2, Q4 | Changed by interview (limit 10 → 5) |
| RC4 | When two orders compete for the last available unit, the system shall accept exactly one and reject the other with a reason. | F2, F5 | Candidate |
| RC5 | The system shall not accept an order for a delivery slot that already has 4 active orders. | F4, Q10 | Supported by interview |
| RC6 | Cancelling an order shall release its reserved stock and slot place in the same operation, and only until 1 hour before the slot starts. | F3, Q12, Q13 | Changed by interview (deadline) |
| RC7 | When checkout finds an unavailable item, the system shall create no order and let the customer reduce or remove the item, see the new total and confirm again. | Q6 | New from interview |
| RC8 | The system shall offer one-hour slots from 10:00 to 20:00 for today and the next 2 days, and only slots starting at least 1 hour from now. | Q9, Q11 | New from interview |
| RC9 | Placing an order shall require a signed-in customer. Customers shall see and cancel only their own orders on a "My orders" screen. | Q14, Q15 | New from interview |
| RC10 | Checkout shall require a delivery address and a phone number. | Q15 | New from interview; synthetic data only (C5) |

## 9. Client feedback and decisions

Link each decision to the affected issue, as the Scrum plan requires. Add a row for each later feedback round.

| Date | Participants | Feedback | Decision | Affected IDs |
| --- | --- | --- | --- | --- |
| 2026-12-01 | Sıla Karaköse (client role-player), Uğur Kurt (Product Owner) | The client confirmed the interview answers as recorded in section 7.3. | Interview record accepted; A1 to A9 updated as in section 10. | #2, #3 |
| 2026-12-01 | Uğur Kurt (Product Owner) | Client asked for accounts and sign-in, with customers seeing and cancelling only their own orders (Q14). | **A9 decided:** sign-in with seeded synthetic customer accounts; no registration page and no real personal data. | A9, RC9, #24, #3 |
| 2026-12-03 | Sıla Karaköse (client role-player), Uğur Kurt (Product Owner) | Approved CR-02: evening windows 17:00–20:00 take 3 orders, others 4, because evening traffic can delay deliveries (section 9.3). | Accepted; planned in GDS-14 (#14). Written approval recorded in section 9.3. | A3, [#40](https://github.com/uzunbugra/grocery-delivery-site/issues/40), #13, #14 |
| 2026-12-03 | Sıla Karaköse (client role-player), Uğur Kurt (Product Owner) | Weekly question W1-Q1 (section 9.1): after the delivery window, the order stays "Placed" with the note "Delivery window ended". Not "Completed", because the courier may be late. | **FB-01:** no completed or delivered state. "My orders" shows "Delivery window ended" next to a PLACED order whose window end has passed. | UR-05, SR-09, SM-01, #12 |
| 2026-12-03 | Sıla Karaköse (client role-player), Uğur Kurt (Product Owner) | Weekly question W1-Q2 (section 9.1): cancelled orders stay in "My orders" as "Cancelled", so the customer can check that the cancellation went through. | **FB-02:** cancelled orders stay listed with the status "Cancelled". | UR-05, UR-06, SR-09, SR-14, SM-01, #12 |
| 2026-12-03 | Sıla Karaköse (client role-player and independent reviewer), Uğur Kurt (Product Owner) | Review of SRS v0.4 at revision `a353194` (PR #32), through a Turkish summary of the business rules (section 9.2). Approved with two clarifications; the other items are correct. | **RF-01:** confirms SR-13. If the chosen window fills before confirmation, no order is created and the customer chooses another window. **RF-02:** cancellation is also allowed **exactly** 1 hour before slot start (the cutoff is inclusive), and the freed place goes to another customer while the window is still open. This confirms #36, which the team had found from Q12. The SRS must change "strictly before the cutoff" to "at or before". | RF-01: SR-06, SR-13, UR-03. RF-02: #36, A4, SR-10, SR-11, F-02, SM-01, IM-02, SC-03, V-06, #10, #12, PR #25, #32 |
| 2026-12-06 | Sıla Karaköse (client role-player), Uğur Kurt (Product Owner) | Review of the persistence guarantee proposed in ADR-0001 (PR [#29](https://github.com/uzunbugra/grocery-delivery-site/pull/29), issue [#9](https://github.com/uzunbugra/grocery-delivery-site/issues/9)): committed data survives a restart and a killed process, with no power-loss guarantee (section 9.4). Approved on one condition. | **RF-03:** losing an operation in a power cut is acceptable only while it has not been confirmed to the customer. Once the customer has seen "Your order is confirmed" or "Your order is cancelled", the order status, stock and slot usage must still reflect that operation after a power cut. **Outstanding follow-up:** ADR-0001, merged with #29 on 2026-12-06 before this answer was recorded, says power-loss durability is not claimed, and the SR-12 check covers only a restart and a killed process. Revising the ADR, SR-12 and its evidence is tracked in [#60](https://github.com/uzunbugra/grocery-delivery-site/issues/60). Until then the condition is recorded, not demonstrated. | ADR-0001, Q-03, SR-12, #9, PR #29, #60 |
| 2026-12-07 | Uğur Kurt (Product Owner) | RF-03 follow-up ([#60](https://github.com/uzunbugra/grocery-delivery-site/issues/60)). Recorded HTTP place/cancel → `docker kill` → readback runs on `main` kept every confirmed operation. A physical power cut cannot be tested. | **Decision:** the Product Owner accepts the power-cut verification gap as stated in ADR-0001. The guarantee holds on storage that honours flush requests. The client was not asked again. | RF-03, ADR-0001, SR-12, Q-03, #60 |
| 2026-12-29 | Sıla Karaköse (client role-player) and the five team members | Sprint 2 Review: placing and cancelling works as expected, and nothing is missing in the basic operations. She wants to see payment and heavy use in the final version. Exact words: [SPRINT_2_REVIEW.md, section 4](SPRINT_2_REVIEW.md#client-feedback). | **FB-03, FB-04:** no rule change. Payment stays simulated (A8). The answer to the client is still to be confirmed. | UR-04, UR-06, A8, NFR-01, #14, #15 |

### 9.1 Weekly questions

The client answers 1–2 short questions a week in the same chat (Q17). Original Turkish answers are kept verbatim; the English is a translation.

**Week 1, 2026-12-03.** Questions asked by Uğur Kurt; answers by Sıla Karaköse.

| ID | Question | Answer (original) | Answer (English) |
| --- | --- | --- | --- |
| W1-Q1 | The site has no store admin screen, so nobody can mark an order as delivered. After the delivery window, should the order (a) show "Completed" automatically, (b) stay "Placed" with no delivery status, or (c) something else? | C. Teslimat saati geçince sipariş “Verildi” olarak kalsın ve yanında “Teslimat aralığı sona erdi” yazsın. Kurye gecikmiş olabilir, o yüzden “Tamamlandı” demeyelim. | C. After the delivery time, the order stays "Placed" with "Delivery window ended" next to it. The courier may be late, so do not say "Completed". |
| W1-Q2 | Should cancelled orders (a) stay in "My orders" as "Cancelled", (b) be removed, or (c) stay for a while and then be removed? | A. İptal edilen siparişler listede “İptal edildi” olarak kalsın. Müşteri sonradan iptalin gerçekleştiğini kontrol edebilsin. | A. Cancelled orders stay in the list as "Cancelled", so the customer can later check that the cancellation went through. |

### 9.2 Client review of SRS v0.4

On 2026-12-03 Uğur Kurt sent Sıla Karaköse a Turkish summary of the SRS v0.4 business rules, at revision `a353194` of PR #32 (A1–A9 and UR-01–UR-06), in ten items: catalogue, quantity limit, cart and confirmation, delivery windows, cancellation, price and payment, accounts, My orders, address and phone, error messages. It also said that CR-02, FB-01 and FB-02 would be added in the next version. The question was: "Are these rules correct? If not, give the item number and the correct rule."

Answer (original):

> Merhaba! 🙂 SRS 0.4 özetini iki küçük netleştirmeyle onaylıyorum.
>
> 4. Teslimat saatleri: Müşterinin seçtiği aralık siparişi onaylayana kadar dolarsa sipariş oluşturulmasın. Müşteriden başka bir aralık seçmesi istensin.
>
> 5. İptal: Tam bir saat kala da iptal edilebilsin. Örneğin 18.00–19.00 siparişi 17.00’de iptal edilebilir. Boşalan yer, aralık hâlâ yeni siparişe açıksa başka bir müşteriye sunulsun.
>
> Diğer maddeler uygun. Notta saydığınız üç değişikliğin bir sonraki sürüme eklenmesi de uygun.

Answer (English): I approve the SRS 0.4 summary with two small clarifications. (4) If the window the customer chose fills before they confirm, no order is created and the customer is asked to choose another window. (5) Cancellation is also allowed exactly one hour before; for example, an 18:00–19:00 order can be cancelled at 17:00. The freed place is offered to another customer if the window is still open for new orders. The other items are fine. Adding the three changes listed in the note in the next version is also fine.

Findings: RF-01 and RF-02 in the table above. RF-02 confirms [#36](https://github.com/uzunbugra/grocery-delivery-site/issues/36) and changes the cutoff boundary in A4, SR-10, SR-11, F-02, SM-01, IM-02 and SC-03 from exclusive to inclusive. With the one-hour lead time (A3), a window is still bookable exactly 1 hour before it starts, so a place freed at 17:00 can be booked for the 18:00 window at once.

### 9.3 CR-02 approval

The Product Owner proposed that the evening windows 17:00–18:00, 18:00–19:00 and 19:00–20:00 take at most 3 orders instead of 4, and asked the client for her reason. Sıla Karaköse's written approval, received on 2026-12-03:

Original:

> **Onay**
> Onaylıyorum.
>
> **Gerekçe**
> 17.00–20.00 arasında trafiğin teslimatları uzatabileceğini düşünerek, gecikmelere pay bırakmak için saat başına en fazla 3 sipariş alalım dedim.

English: **Approval.** I approve. **Reason.** Traffic between 17:00 and 20:00 can make deliveries take longer, so I said we should take at most 3 orders per hour to leave room for delays.

Record: [CHANGE_REQUESTS.md, CR-02](CHANGE_REQUESTS.md#cr-02-evening-delivery-windows-take-3-orders), issue [#40](https://github.com/uzunbugra/grocery-delivery-site/issues/40).

### 9.4 Persistence guarantee (ADR-0001)

The Product Owner asked the client whether this level is acceptable: confirmed orders, stock and slot usage survive a server restart or an unexpected shutdown, but the latest operations are not guaranteed after a sudden power cut. Sıla Karaköse's written answer, received on 2026-12-06:

Original:

> Merhaba! Son işlem henüz müşteriye onaylanmadıysa bu düzey uygun. Müşteri “Siparişiniz onaylandı” veya “Siparişiniz iptal edildi” mesajını gördüyse, elektrik kesintisinden sonra sipariş durumu, stok ve teslimat doluluğu bu işlemi yansıtmalı. Bu koşulla onaylıyorum.

English: Hello! If the last operation has not been confirmed to the customer yet, this level is fine. If the customer has seen the message "Your order is confirmed" or "Your order is cancelled", then after a power cut the order status, stock and delivery slot usage must reflect that operation. I approve on this condition.

Record: RF-03 in the table above. Follow-up: [#60](https://github.com/uzunbugra/grocery-delivery-site/issues/60), owned by the backend persistence lead, revises ADR-0001 (merged with [#29](https://github.com/uzunbugra/grocery-delivery-site/pull/29)), SR-12 and the durability evidence. Until #60 is done, RF-03 is a client condition, not a demonstrated guarantee.

## 10. Assumptions

Status after the interview (section 7.3). The SRS must be updated for every row marked Changed.

| ID | Assumption before the interview | Status | Current rule |
| --- | --- | --- | --- |
| A1 | The catalogue starts with about 20 seeded products. | **Changed** (Q1) | 100 seeded products in six categories. |
| A2 | A customer may order at most 10 units of one product. | **Changed** (Q4) | At most 5 sales units per product per order. |
| A3 | Delivery slots last one hour, capacity counts orders, and all slots have the same capacity until the change challenge. | Confirmed (Q9, Q10) | One-hour slots 10:00–20:00, 4 orders each, same for all slots. |
| A4 | Customers may cancel until their slot starts. Cancelling frees the stock and slot at once. | **Changed** (Q12, Q13) | Cancel until 1 hour before the slot starts; release is immediate. |
| A5 | Stock is reserved only when the order is placed. If an item is unavailable at checkout, the whole order fails and the customer sees which item caused it. | **Changed** (Q5, Q6) | Reserved only at confirmation. On an unavailable item no order is created; the customer adjusts the cart and confirms again. |
| A6 | Customers see "in stock" or "out of stock" rather than an exact count. | Confirmed (Q3) | Unchanged. |
| A7 | The role-player can give feedback about once a week. | Confirmed (Q17) | Weekly message with one or two questions. |
| A8 | Prices use one currency and are stored in integer minor units (for example kuruş). The MVP has no discounts, delivery fees or real payment capture. | Confirmed (Q8) | Turkish lira, no discounts or delivery fee. |
| A9 | Each order belongs to the customer who placed it, and only that customer can cancel it. | Confirmed (Q14) | Sign-in required to order; own orders only. Product Owner decision (2026-12-01): sign-in with seeded synthetic customer accounts, no registration page. |

## 11. Next steps

1. Keep the original Word file of the interview notes with the final evidence.
2. Update the SRS (GDS-03) for A1, A2, A4, A5, the A9 decision and RC7 to RC10, recorded as a requirement change.
3. Sıla Karaköse reviews the updated SRS as independent reviewer; record findings in the SRS review table.

_AI assistance: the structure, document analysis, conflicts, risks, requirement candidates and interview questions were drafted with AI assistance, as the course guide requires to be recorded. The Product Owner reviews and adapts them before the interview. The interview answers in section 7.3 come from the interview notes; AI assistance only translated and summarised them into English and mapped them to assumptions and candidates. No client statements were generated._
