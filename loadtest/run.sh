#!/usr/bin/env bash
# Reproducible load-test entry points. Start the stack first:
#   docker compose -f infra/docker-compose.yml up --build
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"

case "${1:-}" in
  ingest)
    k6 run -e BASE_URL="$BASE_URL" loadtest/ingest.js
    ;;
  browse)
    k6 run -e BASE_URL="$BASE_URL" loadtest/browse.js
    ;;
  *)
    echo "usage: $0 {ingest|browse}" >&2
    exit 1
    ;;
esac
