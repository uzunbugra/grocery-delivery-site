# NFR-01 load test (GDS-17)

Requirement: NFR-01 in the [SRS](SRS.md), verification V-07. Issue: [GDS-17](https://github.com/uzunbugra/grocery-delivery-site/issues/17).

> For 20 seeded products and 10 concurrent clients, after warm-up, catalogue and cart-validation requests shall each have p95 response time ≤500 ms and zero server errors across 1,000 requests per operation on a documented local Docker environment. Business rejections are counted separately.

## Run it

Start the image you want to measure, then run the script from the repository root. It needs Node.js 22 or later and no packages.

```sh
docker run -d --name grocery-nfr01 -p 127.0.0.1:8080:8080 grocery-delivery:<SHA>
./scripts/smoke-test.sh
node scripts/nfr01-load-test.mjs --container grocery-nfr01
docker rm -f grocery-nfr01
```

Use the image of the revision being assessed, built with its `org.opencontainers.image.revision` label as CI does. `--container` makes the script record the image and its revision label. Without the container's own volume, each run starts from the seed.

| Option | Default | Meaning |
| --- | --- | --- |
| `--base-url` | `http://127.0.0.1:8080` | Service under test |
| `--requests` | `1000` | Measured requests per operation |
| `--concurrency` | `10` | Concurrent clients |
| `--warmup` | `50` | Unmeasured requests per operation before measuring |
| `--p95-limit-ms` | `500` | Pass threshold |
| `--out` | `target/nfr01` | Output directory |
| `--container` | none | Container name to record its image and revision |

**Exit codes.** 0 means both operations passed. 1 means a threshold failed, or the catalogue does not have 20 products. 2 means the service was unreachable or the options were wrong.

## Method

- **Clients.** 10 clients share one request counter. Each client sends its next request as soon as the previous response body has been read. Latency is measured on the client, from sending the request until the full response body has been read.
- **Order.** The script measures the catalogue (`GET /api/products`) first, then cart validation (`POST /api/cart/validate`). Each operation gets its own warm-up.
- **Cart mix.** Cart validation cycles through 10 fixed carts. Eight are valid. Two are documented business rejections: `P10` is out of stock (`INSUFFICIENT_STOCK`) and a quantity of 11 is above the limit (`INVALID_QUANTITY`). So 20% of validation requests are expected 422 responses. Validation never changes stock, so the workload does not change state.
- **Classification.**
  - *Server errors:* a 5xx status, a network failure or a timeout (10 s).
  - *Business rejections:* a 422 response with `valid: false` and an error code. These are counted separately, as NFR-01 requires.
  - *Unexpected:* any other response, for example a 400 or a 404. These also fail the run.
- **Percentiles.** Nearest-rank method.
- **Output.** The output directory contains:
  - `samples.csv`: one row per measured request (the raw samples),
  - `summary.json`: configuration, environment, counts and latency percentiles,
  - `summary.md`: the table printed below.

The script's own tests use a stub server: `node --test scripts/tests/*.test.mjs`.

## Results

These are preliminary runs on revision `20c426e`, which is `main` after GDS-06 and does not include the GDS-09 database. They are **not** the assessed release. Repeat the measurement on the release revision for GDS-17 and GDS-16, and attach that run's `samples.csv` and `summary.json`.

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

### Finding: about 40–50 ms added to POST responses

On the default image, cart validation took about 50 ms even at the median, while the catalogue took about 5 ms. With a single client, the median was 2.3 ms but p95 was 48 ms. A bimodal distribution like this usually comes from TCP delayed acknowledgement combined with Nagle's algorithm.

The JDK's built-in HTTP server does not set `TCP_NODELAY` unless the system property `sun.net.httpserver.nodelay=true` is set. Setting it through `JAVA_TOOL_OPTIONS`, with no code change, reduced cart-validation p95 from 51.24 ms to 7.75 ms.

NFR-01 passes either way. This is a candidate improvement or defect for GDS-17 with before-and-after evidence. If the team adopts it, set the property in `App.main` before the server is created, or in the Dockerfile.
