# NFR-01 load test (GDS-17)

Requirement: NFR-01 in the [SRS](SRS.md), verification V-07. Issue: [GDS-17](https://github.com/uzunbugra/grocery-delivery-site/issues/17).

> For 100 seeded products and 10 concurrent clients, after warm-up, catalogue and cart-validation requests shall each have p95 response time ≤500 ms and zero server errors across 1,000 requests per operation on a documented local Docker environment. Business rejections are counted separately.

The catalogue size changed from 20 to 100 products and the per-product limit from 10 to 5 (SRS v0.4 in [#32](https://github.com/uzunbugra/grocery-delivery-site/pull/32), client interview [#20](https://github.com/uzunbugra/grocery-delivery-site/issues/20), CR-01 [#35](https://github.com/uzunbugra/grocery-delivery-site/issues/35)). The script follows both since [#38](https://github.com/uzunbugra/grocery-delivery-site/issues/38). The 20-product runs below are kept as preliminary evidence.

## Run it

Start the image you want to measure, then run the script from the repository root. It needs Node.js 22 or later and no packages.

```sh
docker run -d --name grocery-nfr01 -p 127.0.0.1:8080:8080   -v "$PWD/scripts/fixtures/nfr01-products-100.csv:/seed/products.csv:ro"   -e CATALOGUE_SEED_FILE=/seed/products.csv grocery-delivery:<SHA>
./scripts/smoke-test.sh
node scripts/nfr01-load-test.mjs --container grocery-nfr01
docker rm -f grocery-nfr01
```

Use the image of the revision being assessed, built with its `org.opencontainers.image.revision` label as CI does. `--container` makes the script record the image and its revision label. Without the container's own volume, each run starts from the seed.

**Seed decision (#69, 2026-12-13).** The packaged catalogue now has 100 realistic synthetic products in six groups. Keep the separate benchmark fixture to preserve the measured workload and reproduce previous runs. The assessed run still mounts [`scripts/fixtures/nfr01-products-100.csv`](../scripts/fixtures/nfr01-products-100.csv) through `CATALOGUE_SEED_FILE` (see [CATALOGUE.md](CATALOGUE.md)). Its first 20 rows match P01–P20 of the packaged seed unchanged, so `P10` is still out of stock. `P21` to `P100` are generated synthetic products, all in stock. A script test checks the retained first 20 rows and validates every cart against the benchmark fixture. The fixture and packaged seed intentionally differ for P21–P100: for example P100 is out of stock in the packaged catalogue but in stock in the benchmark. Do not run this fixed cart mix against the packaged seed and interpret its expected rejection as a performance regression. No earlier benchmark is reclassified as a measurement of the expanded packaged catalogue.

| Option | Default | Meaning |
| --- | --- | --- |
| `--base-url` | `http://127.0.0.1:8080` | Service under test |
| `--requests` | `1000` | Measured requests per operation |
| `--concurrency` | `10` | Concurrent clients |
| `--warmup` | `50` | Unmeasured requests per operation before measuring |
| `--p95-limit-ms` | `500` | Pass threshold |
| `--out` | `target/nfr01` | Output directory |
| `--container` | none | Container name to record its image and revision |
| `--expected-products` | `100` | Catalogue size the run requires. Use `20` only to repeat the preliminary runs. |

**Exit codes.** 0 means both operations passed. 1 means a threshold failed, a response was unexpected, or the catalogue does not have the expected number of products (100 by default). 2 means the service was unreachable or the options were wrong.

## Method

- **Clients.** 10 clients share one request counter. Each client sends its next request as soon as the previous response body has been read. Latency is measured on the client, from sending the request until the full response body has been read.
- **Order.** The script measures the catalogue (`GET /api/products`) first, then cart validation (`POST /api/cart/validate`). Each operation gets its own warm-up.
- **Cart mix.** Cart validation cycles through 10 fixed carts. Eight are valid: each product totals 1 to 5 units, also across duplicate lines, and three of them use products from `P21` to `P100`, so they only pass against the 100-product seed. Two are documented business rejections: `P10` is out of stock (`INSUFFICIENT_STOCK`) and a quantity of 6 is above the limit of 5 (`INVALID_QUANTITY`). So 20% of validation requests are expected 422 responses. Validation never changes stock, so the workload does not change state.
- **Classification.**
  - *Server errors:* a 5xx status, a network failure or a timeout (10 s).
  - *Business rejections:* a 422 response with `valid: false` whose error code is the one that cart expects. These are counted separately, as NFR-01 requires.
  - *Unexpected:* any other response, for example a 400, a 404, a valid cart that is rejected, or a rejection with a different code. These also fail the run, so a wrong rejection cannot be counted as an expected one.
- **Percentiles.** Nearest-rank method.
- **Output.** The output directory contains:
  - `samples.csv`: one row per measured request (the raw samples),
  - `summary.json`: configuration, environment, counts and latency percentiles,
  - `summary.md`: the table printed below.

The script's own tests use a stub server: `node --test scripts/tests/*.test.mjs`.

## Results

These are preliminary runs on revision `20c426e` with the 20-product seed and the old limit of 10 (cart mix before #38), which is `main` after GDS-06 and does not include the GDS-09 database. They are **not** the assessed release. Repeat the measurement on the release revision for GDS-17 and GDS-16, and attach that run's `samples.csv` and `summary.json`.

**Environment:**
- Windows 10.0.26300 (x64), Intel Core i5-11400H (12 threads), 15.8 GB RAM
- Docker Engine 29.2.1 (Docker Desktop, WSL 2)
- Node.js 22.19.0
- Image `grocery-delivery:20c426e…`, with a revision label that matches

| Run (2026-12-01) | Operation | Requests | OK | Business rejections | Server errors | p50 ms | p95 ms | p99 ms | Max ms | Result |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Default image | catalogue | 1000 | 1000 | 0 | 0 | 4.51 | 8.48 | 10.28 | 11.98 | PASS |
| Default image | cart validation | 1000 | 800 | 200 | 0 | 49.93 | 51.24 | 59.69 | 60.82 | PASS |
| `-Dsun.net.httpserver.nodelay=true` | catalogue | 1000 | 1000 | 0 | 0 | 4.65 | 7.64 | 9.31 | 10.17 | PASS |
| `-Dsun.net.httpserver.nodelay=true` | cart validation | 1000 | 800 | 200 | 0 | 4.60 | 7.75 | 8.96 | 12.45 | PASS |

The business rejections were 100 `INSUFFICIENT_STOCK` and 100 `INVALID_QUANTITY`, as the mix intends.

### Finding (2026-12-01): about 40–50 ms added to POST responses

On the default image, cart validation took about 50 ms even at the median, while the catalogue took about 5 ms. With a single client, the median was 2.3 ms but p95 was 48 ms. A bimodal distribution like this usually comes from TCP delayed acknowledgement combined with Nagle's algorithm.

The JDK's built-in HTTP server does not set `TCP_NODELAY` unless the system property `sun.net.httpserver.nodelay=true` is set. Setting it through `JAVA_TOOL_OPTIONS`, with no code change, reduced cart-validation p95 from 51.24 ms to 7.75 ms.

NFR-01 passes either way. The paragraph above and the 2026-12-01 table are kept unchanged as dated evidence of the finding.

### Follow-up: GDS-21 and ADR-0002 (2026-12-13)

[GDS-21 (#70)](https://github.com/uzunbugra/grocery-delivery-site/issues/70) proposes turning the setting on in `App.main`, recorded in [ADR-0002](adr/0002-tcp-nodelay.md) (status **Accepted** on 30 December 2026, merged in [#74](https://github.com/uzunbugra/grocery-delivery-site/pull/74)). A value passed with `-D` is kept, so `-Dsun.net.httpserver.nodelay=false` switches it off without a rebuild.

The ADR's before-and-after comparison ran on 2026-12-13 with the 100-product benchmark fixture, the current cart mix and the same command as above, alternating an image from `main` at `58c3935` with an image of the same revision plus the change. Cart-validation p95 went from 51.71 / 51.75 ms to 21.57 / 14.14 ms over two rounds, and p50 from about 50 ms to 11.50 / 7.84 ms. Catalogue latency changed little. All runs passed NFR-01. The summaries are in [docs/evidence/gds21-nodelay](evidence/gds21-nodelay/).

This comparison only shows the effect of the setting. It is **not** the assessed release run: GDS-17 and GDS-16 still need one run on the release revision with its `samples.csv` and `summary.json` attached ([#38](https://github.com/uzunbugra/grocery-delivery-site/issues/38)). If ADR-0002 is accepted, that run measures the setting as the default; if it is rejected, the change is reverted before that run.

### Assessed run on `v1.0.0-rc2` (2026-12-30)

The published image of `v1.0.0-rc2` (`b27c637`) was measured once with the command above, the 100-product benchmark fixture and `TCP_NODELAY` on by default. Windows 10.0.26300 (x64), Intel Core i5-11400H, 15.8 GB RAM, Docker Engine 29.2.1, Node.js 22.19.0.

| Operation | Requests | OK | Business rejections | Server errors | p50 ms | p95 ms | p99 ms | Max ms | Result |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| catalogue | 1000 | 1000 | 0 | 0 | 18.45 | 32.81 | 40.41 | 47.27 | PASS |
| cart validation | 1000 | 800 | 200 | 0 | 12.06 | 21.66 | 27.86 | 35.59 | PASS |

NFR-01 passes on this revision. The raw samples and the summary are in [docs/evidence/nfr01-rc2](evidence/nfr01-rc2/). Repeat the run if the application changes before `v1.0.0`.
