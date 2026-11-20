#!/usr/bin/env bash
set -euo pipefail

base_url="${1:-http://127.0.0.1:8080}"

for attempt in {1..20}; do
  if health=$(curl --fail --silent --max-time 2 "$base_url/health") &&
    [[ "$health" == '{"status":"ok"}' ]]; then
    page=$(curl --fail --silent --show-error --max-time 5 "$base_url/")
    [[ "$page" == *'<h1>Grocery Delivery Site</h1>'* ]]
    printf 'Health endpoint and homepage passed at %s\n' "$base_url"
    exit 0
  fi
  sleep 1
done

printf 'Health endpoint failed at %s\n' "$base_url" >&2
exit 1
