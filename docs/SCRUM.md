# Scrum plan

**Product Goal.** Enable a local grocer to accept simulated delivery orders while maintaining trustworthy inventory and slot availability.

**Schedule correction — source: Selim Kara’s confirmation.** The project started Monday, 16 November 2026 (Europe/Istanbul). The corrected Sprint periods below replace the earlier 23 November-based schedule. Buğra Uzun confirmed 31 December as the Sprint 3 end date. This is a participant-confirmed calendar correction, not independent evidence of exact Planning/Daily Scrum dates or attendance. Recorded implementation, release and Review dates remain unchanged; work after 31 December is reported as later completion.

## Scrum Team

| Developer | Engineering focus | Scrum accountability |
| --- | --- | --- |
| Buğra Uzun | Backend, order lifecycle, integration and CI/CD | Developer |
| Alper Tekin | Backend, persistence, stock reservation and concurrency | Developer |
| Selim Kara | Backend, catalogue, cart validation and regression checks | Scrum Master and Developer |
| Yusuf Eren Bozkurt | Frontend, catalogue, cart and checkout | Developer |
| Uğur Kurt | Frontend, delivery slots, order status and cancellation | Product Owner and Developer |

Each team member contributes requirements analysis, implementation, automated tests and peer review. Uğur orders the Product Backlog and seeks feedback from the client. Selim facilitates Scrum events, records impediments and follows up on improvement actions. Everyone shares responsibility for the Increment.

## Client and scope

Start with a simulated local grocery store manager as the client. Confirm an agreed role-player and an independent reviewer from another team or the instructor in Sprint 1. Initially review requirements through document analysis and a direct stakeholder interview. Seek feedback weekly and link findings and decisions to the affected issues. Record open questions as assumptions when feedback is unavailable.

Customers need an accurate catalogue and a clear reason when checkout fails. The store manager needs reliable inventory and owns priority decisions with the Product Owner. A fulfilment worker needs a feasible delivery workload even if they do not use the site. Confirm how the manager and fulfilment worker decide slot capacities.

The MVP covers browsing the catalogue, validating a cart, reserving stock, placing and cancelling simulated orders, and allocating delivery slots. Payment and delivery services are simulated. Route optimisation, live courier tracking and production payments are deferred.

**Initial risks.** Alper owns stock and slot races (high impact, medium likelihood; use one transaction and contention tests). Uğur owns late feedback (high impact, medium likelihood; secure a role-player and independent review in Sprint 1). Buğra owns integration drift (high impact, medium likelihood; agree on API errors and run CI on each feature branch).

## Sprint schedule

| Sprint | Dates | Goal and usable increment | Checkpoint evidence |
| --- | --- | --- | --- |
| [Sprint 1](https://github.com/uzunbugra/grocery-delivery-site/milestone/1) | Nov 16–29, 2026 | Browse a seeded catalogue and validate a cart, including invalid quantities and unavailable stock. | Week 1 launch, client elicitation and CI. Week 2 initial SRS, UML, traceability, first TDD evidence, Review and Retrospective. |
| [Sprint 2](https://github.com/uzunbugra/grocery-delivery-site/milestone/2) | Nov 30–Dec 13, 2026 | Place and cancel an order while preserving stock and slot limits when requests compete. | Week 3 integrated progress report and an approved change candidate. Week 4 revised tests, first integrated test deployment, process improvement, Review and Retrospective. |
| [Sprint 3](https://github.com/uzunbugra/grocery-delivery-site/milestone/3) | Dec 14–31, 2026 | Independently install, verify and demonstrate the versioned MVP, including recovery. | Week 5 release rehearsal and measurable checks. Week 6 release, final evidence and report, demo and defense, Review and Retrospective. |

The milestone issues are the initial Sprint Backlog selections. Reconfirm selection and forecast at Sprint Planning. Developers update the Sprint Backlog as work changes. Return unfinished items to the Product Backlog for reordering.

## Workflow and events

Track work as **Todo → In Progress → In Review → Done**. Start when acceptance criteria and an owner are clear. Move to In Review when the PR links its issue and checks are ready. Keep blocked items visible, mark them with the `blocked` label and record an owner and next step. Close the issue when the Definition of Done is satisfied.

- **Sprint Planning** is held on the first working day. Confirm the Sprint Goal, available capacity, selected work and plan.
- **Daily Scrum** is a 15-minute developer check-in on days the team works together. When schedules prevent a call, inspect progress against the goal in a same-day thread and record the next adaptation.
- **Sprint Review** inspects the working Increment with the client or role-player and updates the backlog from their feedback.
- **Sprint Retrospective** records one concrete improvement with an owner and a follow-up measure. Compare before and after evidence in the following Sprint.

## Definition of Done

The acceptance criteria are met, relevant unit and integration checks pass, a peer has reviewed the linked pull request, CI is green, affected requirements and setup instructions are current, and no critical defect prevents intended use. Release readiness additionally requires a revisioned artifact and a passing test deployment.

## Evidence index

| Evidence | Where to record it |
| --- | --- |
| Requirements, SRS, scenarios, UML and traceability | Link versioned files from the Sprint 1 SRS issue. Track six user requirements, twelve system requirements and four measurable NFRs with the classifications and metadata required by the course. |
| Client feedback and change history | Link meeting notes, sources, decisions and the affected IDs to backlog issues. Record at least two meaningful changes, one to an implemented rule. Evaluate different capacities per slot as a candidate change with the client. |
| TDD, regression and coverage | Link Red, Green and Refactor revisions and actual outputs in the work item. Keep at least five identifiable cycles, with one contribution from each member. Retain revisions used as evidence. Record three integration tests, three acceptance scenarios and coverage of core logic, aiming for 80% line coverage. |
| Checks and delivery | [CI/CD history](https://github.com/uzunbugra/grocery-delivery-site/actions). Link a genuine failure and fix or a labelled controlled exercise. Record the assessed tag and SHA, independent setup and recovery evidence when performed. |
| Defects and process improvements | Link three significant defects or labelled diagnostic exercises to the evidence. Record at least two improvements with before-and-after measures. |
| Contribution and final assessment | Link issue, PR, review and test evidence by person. Add the final report, release and demonstration notes in Sprint 3. |

The initial scaffold and plan were prepared with AI assistance. Link any subsequent adopted outputs and verification in the affected issue or PR. Collect review, feedback and TDD records as the team performs the work.
