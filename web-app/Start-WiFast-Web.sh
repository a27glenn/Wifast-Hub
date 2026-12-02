#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"

if ! command -v node >/dev/null 2>&1; then
  echo "Error: Node.js is required to run WiFast Repair Hub Web." >&2
  exit 1
fi

export PORT="${PORT:-4173}"
export HOST="${HOST:-127.0.0.1}"

echo "Starting WiFast Repair Hub Web at http://${HOST}:${PORT}"
if command -v xdg-open >/dev/null 2>&1; then
  (sleep 1 && xdg-open "http://${HOST}:${PORT}" >/dev/null 2>&1) &
elif command -v open >/dev/null 2>&1; then
  (sleep 1 && open "http://${HOST}:${PORT}" >/dev/null 2>&1) &
fi

exec node server.mjs
