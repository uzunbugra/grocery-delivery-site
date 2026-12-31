# ADR-0002: Turn on TCP_NODELAY in the JDK HTTP server

**Status:** Accepted on 2026-12-30. The change was merged in [#74](https://github.com/uzunbugra/grocery-delivery-site/pull/74) after Buğra Uzun's approval. Proposed on 2026-12-13; the Sprint 2 Review on 29 December deferred it.
**Date:** 2026-12-13
**Proposed by:** Alper Tekin (GDS-21 lead)
**Deciders:** The Scrum Team. Selim Kara co-owns NFR-01 ([GDS-17](https://github.com/uzunbugra/grocery-delivery-site/issues/17)).
**Related:** NFR-01, [GDS-21 (#70)](https://github.com/uzunbugra/grocery-delivery-site/issues/70), [#38](https://github.com/uzunbugra/grocery-delivery-site/issues/38), [NFR01_LOAD_TEST.md](../NFR01_LOAD_TEST.md)

## Context

The NFR-01 load test found about 40–50 ms of extra delay on cart-validation responses. The JDK's built-in HTTP server leaves `TCP_NODELAY` off unless the system property `sun.net.httpserver.nodelay=true` is set. With Nagle's algorithm on, a small response can wait for the client's delayed ACK. NFR-01 (p95 ≤ 500 ms) passes either way, so this is a decision, not a blocker.

## Decision

Adopt the setting. `App.main` sets `sun.net.httpserver.nodelay=true` before it creates the server, unless the property was already passed with `-D`.

- **Why `App.main` and not the Dockerfile:** the service also runs outside Docker (`java -jar`, README) and in CI. Setting it in code covers the packaged image and every other start the same way. The JDK reads the property only once, when the first server is created, so it is set as the first step of `main`.
- **Switching it off:** start with `-Dsun.net.httpserver.nodelay=false`, for example `JAVA_TOOL_OPTIONS=-Dsun.net.httpserver.nodelay=false` on `docker run`. No rebuild is needed.
- Tests that call `createServer` directly are unchanged. `AppTest.enablesTcpNoDelayUnlessSetExplicitly` checks the default and the override.

## Reason

- Cart-validation p50 fell from about 50 ms to 8–12 ms and p95 from about 52 ms to 14–22 ms on the same machine (below).
- The change is one property, has no new dependency, and can be switched off without a rebuild.
- The cost is a few more small TCP packets. At demo traffic (one store, 10 clients) this is not measurable.

## Before-and-after run

Same machine and session, 2026-12-13, images run alternately (before, after, before, after) with no `JAVA_TOOL_OPTIONS`.

- **Before:** image built from `main` at `58c3935`.
- **After:** image built from `58c3935` plus this change (branch `feat/gds-21-tcp-nodelay`).
- **Setup:** Windows 11 Pro 10.0.26300, Intel i5-11400H (12 threads), 15.8 GB RAM, Docker Engine 29.2.1 (Docker Desktop, WSL 2), Node v22.19.0. Command and fixture as in [NFR01_LOAD_TEST.md](../NFR01_LOAD_TEST.md): 100-product seed (checked: 100 products), 10 clients, 50 warm-up and 1,000 measured requests per operation.
- **Summaries:** [docs/evidence/gds21-nodelay](../evidence/gds21-nodelay/). Raw samples were not committed.

| Run | Operation | OK | Business rejections | Server errors | p50 ms | p95 ms | p99 ms | Max ms |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Before, round 1 | catalogue | 1000 | 0 | 0 | 11.35 | 27.43 | 34.56 | 46.80 |
| Before, round 1 | cart validation | 800 | 200 | 0 | 49.96 | 51.71 | 59.25 | 65.91 |
| After, round 1 | catalogue | 1000 | 0 | 0 | 11.96 | 23.59 | 29.73 | 37.25 |
| After, round 1 | cart validation | 800 | 200 | 0 | 11.50 | 21.57 | 28.93 | 41.64 |
| Before, round 2 | catalogue | 1000 | 0 | 0 | 10.09 | 19.43 | 25.71 | 30.47 |
| Before, round 2 | cart validation | 800 | 200 | 0 | 49.96 | 51.75 | 60.38 | 71.85 |
| After, round 2 | catalogue | 1000 | 0 | 0 | 9.44 | 17.06 | 19.86 | 26.02 |
| After, round 2 | cart validation | 800 | 200 | 0 | 7.84 | 14.14 | 17.22 | 23.39 |

All eight runs pass NFR-01. Catalogue latency changes little and varies between rounds on both images. Cart validation loses the fixed ~40 ms wait. These are not the assessed release run ([#38](https://github.com/uzunbugra/grocery-delivery-site/issues/38)).

## Options considered

- **Keep the default (off).** NFR-01 still passes, but every small response keeps a fixed ~40 ms delay.
- **Set it in the Dockerfile `ENTRYPOINT`.** Covers only the image. `java -jar` and CI would behave differently from the image.
- **Set it in `App.main` (chosen).** Covers every start, and an operator can still override it.

## Follow-up

- [NFR01_LOAD_TEST.md](../NFR01_LOAD_TEST.md) now points its finding to this ADR and the run above, agreed with Selim on [#74](https://github.com/uzunbugra/grocery-delivery-site/pull/74). Its earlier runs stay as dated evidence.
