# GDS-16 · RC2 rollback and recovery

[Issue #16](https://github.com/uzunbugra/grocery-delivery-site/issues/16) · 30 December 2026 · Buğra Uzun's rehearsal · PASS

Local Docker Desktop Engine 29.8.0, Linux AMD64 release images, synthetic data, loopback only. No rebuild. The two downloaded image archives passed SHA-256 verification before loading. Every application launch checked its OCI revision, health, homepage and 100-product catalogue. Each new process required a fresh demo sign-in. The [run transcript](run.txt) records times from container launch to smoke success, not end-to-end outage times.

| Release | CI | Image archive SHA-256 |
| --- | --- | --- |
| [RC2](https://github.com/uzunbugra/grocery-delivery-site/releases/tag/v1.0.0-rc2) | [52808751775](https://github.com/uzunbugra/grocery-delivery-site/actions/runs/52808751775) | `88d39b37fe70248583fab3220e7a0aa71fcb2c67a997fd8a81000d7e121da238` |
| [RC1](https://github.com/uzunbugra/grocery-delivery-site/releases/tag/v1.0.0-rc1) | [50633904552](https://github.com/uzunbugra/grocery-delivery-site/actions/runs/50633904552) | `87da3283c6cb9b72585e8a7afc3213cf9ea6238b61ae46a0ca221ea168b39ba5` |

## Results

The first four launches reused one SQLite volume. The reset and restore each used a separate fresh volume. The evening slot was S-20270101-18.

| Checkpoint | Orders | P01 | P15 | Slot used |
| --- | ---: | ---: | ---: | ---: |
| RC2 after ORD-000001, stopped for backup | 1 | 23 | 1 | 1/3 |
| RC1 read the RC2 order and wrote ORD-000002 | 2 | 22 | 1 | 2/3 |
| RC2 read both, wrote ORD-000003, recovered after SIGKILL | 3 | 22 | 0 | 3/3 |
| Fresh synthetic reset | 0 | 25 | 1 | 0/3 |
| Offline backup restored | 1 | 23 | 1 | 1/3 |
| New placement after restore | 2 | 23 | 0 | 2/3 |

For #9 and SR-12, the kill followed an HTTP 201 response (exit 137). After restart, HTTP order list and details matched all three original responses. P15 was unavailable and the slot was full. Exact quantities came from SQLite copies taken while stopped. Integrity and foreign-key checks passed at each snapshot. This tests committed writes, not interruption during an uncommitted transaction.

The offline tar backup restored the complete logical SQL dump from the first checkpoint. Later writes were intentionally absent. The restored database accepted the next reference ORD-000002. The live rollback preserved newer data without restoring a backup. These images exercise the same schema, not a downgrade across schema migrations.

## Repeat

Download each release's grocery-delivery-image.tar.gz and SHA256SUMS into separate directories. In each directory run `shasum -a 256 -c SHA256SUMS` and `docker load -i grocery-delivery-image.tar.gz`. From the repository root run `python3 -u docs/evidence/gds16-rc2/rehearse.py` with Docker and Bash available. The script selects a future evening slot and removes only its own temporary resources. No database or backup is included in this evidence.

Independent README setup (NFR-04) and final release publication are separate from this rehearsal.
