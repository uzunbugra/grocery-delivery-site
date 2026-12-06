#!/usr/bin/env bash
# Replaces a running container with a new one on the same data volume and checks that the
# SQLite database and a marker file survive (ADR-0001, SR-12). Usage:
#   scripts/restart-check.sh <container> <image> <volume> [base_url]
set -euo pipefail

container="$1"
image="$2"
volume="$3"
base_url="${4:-http://127.0.0.1:8080}"
database=/app/data/grocery.db
marker=/app/data/.restart-check

docker exec "$container" test -s "$database"
docker exec "$container" touch "$marker"

docker rm -f "$container" >/dev/null
docker run -d --name "$container" --publish 127.0.0.1:8080:8080 \
  --volume "$volume:/app/data" "$image" >/dev/null

"$(dirname "$0")/smoke-test.sh" "$base_url"
docker exec "$container" test -s "$database"
docker exec "$container" test -f "$marker"
printf 'Database and data volume survived replacing container %s\n' "$container"
