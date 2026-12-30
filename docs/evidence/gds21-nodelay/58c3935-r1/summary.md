NFR-01 load test against http://127.0.0.1:8080
10 clients, 1000 requests per operation after 50 warm-up requests
Products in catalogue: 100 (expected 100)

| Operation | Requests | OK | Business rejections | Server errors | Unexpected | p50 ms | p95 ms | p99 ms | Max ms | Result |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| catalogue | 1000 | 1000 | 0 | 0 | 0 | 11.35 | 27.43 | 34.56 | 46.8 | PASS |
| cart_validation | 1000 | 800 | 200 | 0 | 0 | 49.96 | 51.71 | 59.25 | 65.91 | PASS |

Overall: PASS (p95 limit 500 ms, zero server errors)
