# ADR-0001: Persist orders and reservations in embedded SQLite

**Status:** Accepted on 2026-12-06. It answers SRS Q-03. See [Team decision](#team-decision). Amended for the client condition RF-03 ([#60](https://github.com/uzunbugra/grocery-delivery-site/issues/60)); see [Client condition RF-03](#client-condition-rf-03).
**Date:** 2026-12-01 (proposed), 2026-12-06 (accepted and amended)
**Proposed by:** Alper Tekin (backend persistence lead)
**Deciders:** The Scrum Team. Buğra Uzun reviews integration, CI and Docker. Uğur Kurt confirms the restart guarantee with the client.
**Related:** SR-07, SR-08, SR-12, NFR-02, NFR-04, Q-03, [GDS-09](https://github.com/uzunbugra/grocery-delivery-site/issues/9), [GDS-16](https://github.com/uzunbugra/grocery-delivery-site/issues/16), [ORDERS.md](../ORDERS.md)

## Context

The first GDS-09 increment places orders through `ReservationStore`. Its only implementation is in memory, so committed orders, reserved stock and slot usage are lost when the service restarts. SR-12 requires that committed orders, stock and slot reservations survive an ordinary restart, and that no partially committed placement or cancellation is visible afterwards. Q-03 asks for the persistence technology and for which restart guarantee we claim.

Constraints:

- **Correctness.** Placement and cancellation must each be one atomic change (SR-07, SR-08, SR-10). NFR-02 runs 100 contention repetitions each for the last stock unit and the last slot place.
- **Setup.** A reviewer with only Docker must build, start and pass the smoke checks within 10 minutes (NFR-04). Every extra service makes that harder.
- **Runtime.** The service is plain Java 21 with the JDK HTTP server. It has no framework and no bundled dependencies, and it runs as a single container started with `java -jar`.
- **CI.** GitHub Actions runs `mvn verify` on `ubuntu-latest` and then deploys the image to a test environment inside the runner.
- **Recovery.** GDS-16 must roll back to the previous verified image and check that the persisted data is still compatible.
- **Scale.** One store, about 20 products, a few slots and demo traffic. One service instance owns the data.
- **Time.** Sprint 2 ends on 20 December 2026.

## Decision

Store all mutable state in **one embedded SQLite database file**, accessed through the `org.xerial:sqlite-jdbc` driver.

- Implement a `SqliteReservationStore` behind the existing `ReservationStore` interface. Each `inTransaction` call runs as one `BEGIN IMMEDIATE … COMMIT` on its own connection. Any rejection or exception triggers a `ROLLBACK`. Set a busy timeout of a few seconds so a competing writer waits for its turn instead of failing.
- As a second line of defence, reserve with conditional updates whose affected-row count is checked:
  - `UPDATE stock SET available = available - ? WHERE product_id = ? AND available >= ?`
  - `UPDATE delivery_slot SET used = used + 1 WHERE slot_id = ? AND used < capacity`
- Keep the database at `/app/data/grocery.db` in a Docker named volume. Override the path with `DATABASE_PATH`.
- On the first start with an empty database, create the schema and load the product seed (`products.csv`) and the slot seed. Reset by stopping the service and deleting the file or volume.
- Track the schema in a `schema_version` table with numbered SQL scripts. During the course, allow only additive changes so that the previous release can still open the file (GDS-16).
- **Guarantee for SR-12, amended for RF-03:** a placement or cancellation is confirmed to the customer only after its transaction has committed. Every store connection uses WAL with `synchronous=FULL`, so a commit returns only after SQLite has synced the WAL to storage. A confirmed operation therefore survives an ordinary restart and a killed process (`docker kill`), and it survives a power cut **if the storage honours flush requests**. An operation that had not committed when the power failed may be lost, but the customer was never told that it succeeded. The limits and the evidence are in [Client condition RF-03](#client-condition-rf-03).

## Options considered

### Option A: Embedded SQLite (recommended)

| Dimension | Assessment |
| --- | --- |
| Complexity | Low. One JDBC driver, one file and no extra service. |
| Setup (NFR-04) | No change for reviewers. The data is a file in a volume. |
| Concurrency (SR-07) | Only one writer at a time. `BEGIN IMMEDIATE` serializes placements, which suits our load and makes races easy to reason about. |
| Durability (SR-12) | Transactions are atomic and durable when committed, with a rollback journal or WAL. |
| Recovery (GDS-16) | Back up by copying one file while the service is stopped. Restore by copying it back. |
| Cost | The driver bundles native libraries, so the jar grows by roughly 10 MB or more. |
| Team familiarity | Plain SQL and JDBC, which the course already covers. |

**Pros:** It is the smallest change that meets SR-12. Concurrency is simple, and CI and Docker are unaffected. The tests run on a temporary file with no services.
**Cons:**
- The jar must now include its dependencies, which requires the Maven Shade plugin.
- Native libraries tie the driver to known platforms. Linux AMD64 and ARM, Windows and macOS are covered.
- Only one writer is allowed, so a second service instance must never share the file.

### Option B: Embedded H2 (file mode)

| Dimension | Assessment |
| --- | --- |
| Complexity | Low. A pure-Java jar of about 2–3 MB. |
| Setup (NFR-04) | No change. |
| Concurrency (SR-07) | Row-level locking with MVCC, using `SELECT … FOR UPDATE` or the same conditional updates. |
| Durability (SR-12) | Commits are written asynchronously by default (write delay), so the "killed process" claim needs extra configuration and testing. |
| Recovery (GDS-16) | File copy, as with SQLite. Files can be incompatible between H2 major versions. |
| Team familiarity | Similar to SQLite. Its SQL dialect is closer to PostgreSQL. |

**Pros:** No native code, a smaller jar, and a PostgreSQL compatibility mode.
**Cons:** Default durability is weaker than SQLite's and needs tuning plus tests. File format compatibility between versions is a known upgrade concern, which matters for GDS-16 rollback.

### Option C: PostgreSQL in a second container

| Dimension | Assessment |
| --- | --- |
| Complexity | Medium to high. Needs Docker Compose, a connection pool, credentials and a startup order (wait for the database). |
| Setup (NFR-04) | Two containers and a Compose file, which put the 10-minute target at risk. |
| Concurrency (SR-07) | Strongest. Full row locking and serializable isolation. |
| Durability (SR-12) | Strong. |
| Recovery (GDS-16) | Needs `pg_dump`/restore. Migrations are tied to the image version. |
| CI | Needs a service container in the workflow and changes to the test deployment step. |

**Pros:** The most production-like option. It allows many instances and is the most impressive at the defence.
**Cons:** The most setup, CI and credential work, and none of the requirements need it. It also adds failure modes, such as the database not being ready, that the smoke test and rollback rehearsal would have to cover.

### Option D: Hand-written file storage (JSON snapshot or append-only log)

**Pros:** No dependencies, and the jar stays as it is.
**Cons:** We would have to implement atomic write (temporary file, fsync, atomic rename), corruption detection and recovery ourselves. Those are exactly the guarantees SR-12 asks about, and they are hard to prove. This is not recommended.

## Trade-off analysis

All three database options can meet SR-07 and SR-08, because the conditional-update pattern makes overselling impossible inside one transaction. The deciding factors are therefore setup and recovery risk:

- **SQLite vs PostgreSQL.** PostgreSQL's extra power goes unused at our scale, but it adds a second service to NFR-04, to CI and to the GDS-16 rollback rehearsal.
- **SQLite vs H2.** H2's default durability and its version-to-version file compatibility both work against SR-12 and GDS-16. SQLite's single-file format is stable and simple to back up and restore.

The real costs of choosing SQLite are a larger jar, the shading step, and the rule that only one instance may run. All three are acceptable for this MVP.

The store stays behind `ReservationStore`, and the same contention tests run against every implementation. Switching to PostgreSQL later therefore means adding one class and one Compose file, without rewriting the placement logic.

## Consequences

**Easier:**
- SR-12 becomes testable: place an order, stop the service, start it and read the order back.
- The GDS-16 rollback check becomes a file copy.
- The NFR-02 tests rerun unchanged against the real store.

**Harder:**
- The build produces a shaded jar.
- The Dockerfile needs a writable data directory for user 10001.
- Tests must create and clean up temporary database files.

**Revisit if:**
- more than one service instance is needed,
- the deployment storage cannot honour flush requests, or the Product Owner and client do not accept the RF-03 evidence (see [Client condition RF-03](#client-condition-rf-03)),
- the course requires a client/server database.

**Docs to update:**
- README: volume, reset and backup steps
- CATALOGUE.md: reset
- ORDERS.md: store
- SRS: close Q-03 and update the SR-12 verification

## Team decision

The decision was requested on [#9](https://github.com/uzunbugra/grocery-delivery-site/issues/9#issuecomment-7461319625) on 6 December 2026. The team agreed to the decision above without amendments:

| Member | Role in this decision | Record |
| --- | --- | --- |
| Buğra Uzun | Integration, CI and Docker | ["Agree" on #9](https://github.com/uzunbugra/grocery-delivery-site/issues/9#issuecomment-7461373749) |
| Selim Kara | Architecture | ["Agree" on #9](https://github.com/uzunbugra/grocery-delivery-site/issues/9#issuecomment-7462632512) |
| Uğur Kurt | Product Owner, client contact for the restart guarantee | [Approved #29 as Product Owner, including this ADR](https://github.com/uzunbugra/grocery-delivery-site/pull/29#pullrequestreview-6212913702). He then recorded the client's answer as RF-03 in [#59](https://github.com/uzunbugra/grocery-delivery-site/pull/59), which amends the guarantee. |
| Yusuf Eren | Team member | Agreed (reported to Alper on 6 December). To be added on #9. |
| Alper Tekin | Proposer | Proposed this ADR. |

Buğra and Selim both set one condition, which this ADR adopts: the killed-process guarantee is the **agreed target** for SR-12. The CI volume check (database file and marker survive replacement) and the domain-level `docker kill` run in the [GDS-16 rehearsal](https://github.com/uzunbugra/grocery-delivery-site/issues/16) are preliminary evidence. The guarantee counts as verified once a recorded run places an order over HTTP, kills or replaces the container, and reads back the order, stock and slot usage (action item 6).

## Client condition RF-03

The Product Owner asked the client whether the original guarantee was acceptable: confirmed orders, stock and slot usage survive a restart or an unexpected shutdown, but not necessarily a power cut. The client approved it on one condition, recorded as RF-03 in `docs/STAKEHOLDERS.md` ([#59](https://github.com/uzunbugra/grocery-delivery-site/pull/59)): losing an operation in a power cut is acceptable only while it has not been confirmed to the customer. Once the customer has seen "Your order is confirmed" or "Your order is cancelled", the order status, stock and slot usage must still reflect that operation after a power cut. The original text listed this request as a reason to revisit the decision. The decision itself still stands, and only the guarantee changes, as shown in [Decision](#decision).

**Why SQLite already meets it.**
1. In WAL mode with `synchronous=FULL`, SQLite syncs the WAL on every commit before the commit returns.
2. `SqliteReservationStore.inTransaction` returns only after `commit()` has returned.
3. The HTTP handlers send the confirmation only after placement or cancellation returns: `201` for `POST /api/orders` on [#58](https://github.com/uzunbugra/grocery-delivery-site/pull/58) and `200` for cancellation on [#56](https://github.com/uzunbugra/grocery-delivery-site/pull/56).

So no code change is needed. The confirmation boundary in RF-03 is the commit boundary.

**Limits.**
- The guarantee holds only if the storage really writes data when SQLite asks it to flush. A disk with a volatile write cache, or a virtual disk whose host ignores flushes, can lose a synced commit. Docker Desktop on Windows and macOS stores volumes in a Linux virtual machine, so a power cut on the host depends on the host passing flushes through to the physical disk.
- We do not run a physical power-cut test. Neither the CI volume check nor the `docker kill` runs show that a commit reached the disk; they show that it reached the operating system.

**Evidence.**

| Level | What it shows | Where |
| --- | --- | --- |
| Configuration | Every store connection, for writes and reads, runs with `journal_mode=wal` and `synchronous=2` (FULL). With `synchronous=NORMAL` the test fails. | `SqliteReservationStoreTest.everyConnectionSyncsCommitsToStorage` |
| Commit before return | Straight after placement returns, another connection sees the order, the stock and the slot usage. | `SqliteReservationStoreTest.aPlacedOrderIsCommittedBeforePlacementReturns` |
| Restart and killed process | Committed data survives reopening the file, container replacement and `docker kill`. | Restart tests, CI volume check, GDS-16 rehearsal 1 on [#16](https://github.com/uzunbugra/grocery-delivery-site/issues/16) |
| Confirmation boundary over HTTP | The response is sent after the commit. Two recorded runs on `main` `24a381c` (7 December 2026) placed and cancelled orders over HTTP, ran `docker kill` and read back order status, stock and slot usage. Every confirmed operation was there and matched. | [Buğra's run](https://github.com/uzunbugra/grocery-delivery-site/issues/60#issuecomment-7466091488), [Alper's run](https://github.com/uzunbugra/grocery-delivery-site/issues/60#issuecomment-7466100034) on #60 |
| Power cut | Not tested physically. The claim rests on the configuration, the ordering and storage that honours flushes. The Product Owner accepted this gap on 7 December 2026, without asking the client again. | [Product Owner decision](https://github.com/uzunbugra/grocery-delivery-site/issues/60#issuecomment-7466216803) on #60 |

## Action items

1. [x] The team agrees on or amends this ADR, and the decision is recorded on #9 and in SRS Q-03. Owner: Alper. *Done:* see [Team decision](#team-decision).
2. [x] Add `sqlite-jdbc` and the Maven Shade plugin, and keep `java -jar target/grocery-delivery.jar` working. Owner: Alper.
3. [x] Add `SqliteReservationStore` with the schema (`schema_version`, `product_stock`, `delivery_slot` with a `used` column, `counter`, `customer_order`, `order_line`) and seeding on the first start. Owner: Alper.
4. [x] Turn the store and contention tests into a shared contract test and run it against both stores. Add a restart test (reopen the same file) and a rollback-on-failure test. Owner: Alper.
5. [x] Dockerfile: create `/app/data` owned by 10001 and declare a volume. In CI, add a restart check to the test deployment: place data, restart the container and verify the data. Owner: Alper with Buğra's review. *Done:* the main deployment and a new branch/PR job replace the container on the same volume and check the database file. Placing an order first waits for the HTTP route.
6. [ ] Wire the store into `App` and make `/api/products` `inStock` read live stock. Do this after the API schema is agreed with GDS-11 (Q-02). Owners: Alper and Yusuf. *Partly done:* the service opens the store, and `/api/products` and `/api/cart/validate` read live stock. The placement route still waits for Q-02.
7. [ ] GDS-16: document backup, restore and rollback with the database file, and verify that the previous image opens the newer file. Owners: Buğra and Alper.
8. [x] RF-03 ([#60](https://github.com/uzunbugra/grocery-delivery-site/issues/60)): once the HTTP placement and cancellation routes are on `main`, record a run that places and cancels an order, kills the container and reads back the order status, stock and slot usage. Ask the Product Owner to accept the verification gap for a physical power cut before the guarantee is shown to the client as met. Owner: Alper. *Done:* runs recorded on #60 ([Buğra](https://github.com/uzunbugra/grocery-delivery-site/issues/60#issuecomment-7466091488), [Alper](https://github.com/uzunbugra/grocery-delivery-site/issues/60#issuecomment-7466100034)). The Product Owner [accepted the gap](https://github.com/uzunbugra/grocery-delivery-site/issues/60#issuecomment-7466216803) on 7 December 2026.
