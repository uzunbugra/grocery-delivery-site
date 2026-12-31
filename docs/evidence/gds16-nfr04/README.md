# NFR-04 · Independent clean setup of v1.0.0

Yusuf Eren Bozkurt requested a scripted run on his own Windows 11 Pro computer on 31 December 2026. It used a fresh clone at `9e32e5f54d885135cc0604972af790085a3430fe`, Git Bash with Git 2.52.0 and Docker Desktop 4.49.0 (Engine 28.5.1, linux/amd64). The script used the README commands with an empty Buildx builder, `--no-cache` and port 18081. Git and Docker were already installed.

| Step | Elapsed |
| --- | ---: |
| Clone | 4 s |
| Build | 134 s |
| Start and smoke test | 4 s |
| **Measured total** | **142 s** |

No build layers were cached. Homepage and health passed. Preparing the empty builder took an additional 32.1 seconds. Including that preparation, the total was approximately 174 seconds against the 600-second limit.

[Original result and smoke output](https://github.com/uzunbugra/grocery-delivery-site/issues/16#issuecomment-8249809911).
