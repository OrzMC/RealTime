#!/usr/bin/env bash
# Push the single-source platform copy to Hangar and Modrinth (with retries).
#
# Both platforms read docs/operations/platform-listings.md through
# scripts/platform-listing.py. A configured platform with a missing token is an
# error instead of a silent skip; a sync step exiting non-zero makes the release
# job fail so stale listings cannot hide behind continue-on-error.
set -euo pipefail
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$SCRIPT_DIR/_common.sh"

failures=0
attempt() {
  local label="$1"; shift
  local n
  for n in 1 2 3; do
    if "$@"; then
      return 0
    fi
    if [[ "$n" == 3 ]]; then
      echo "ERROR: $label failed after 3 attempts" >&2
      return 1
    fi
    echo "warn  $label failed (attempt $n), retrying in 5s..." >&2
    sleep 5
  done
}

if [[ -n "${HANGAR_PROJECT_ID:-}" ]]; then
  if [[ -z "${HANGAR_API_TOKEN:-}" ]]; then
    echo "ERROR: HANGAR_PROJECT_ID is set but HANGAR_API_TOKEN is missing" >&2
    failures=$((failures + 1))
  else
    echo "== Hangar page =="
    attempt "Hangar page sync" bash "$SCRIPT_DIR/hangar-page.sh" || failures=$((failures + 1))
  fi
else
  echo "info  HANGAR_PROJECT_ID unset; skipping Hangar page sync"
fi

if [[ -n "${MODRINTH_PROJECT_ID:-}" ]]; then
  if [[ -z "${MODRINTH_TOKEN:-}" ]]; then
    echo "ERROR: MODRINTH_PROJECT_ID is set but MODRINTH_TOKEN is missing" >&2
    failures=$((failures + 1))
  else
    echo "== Modrinth page =="
    attempt "Modrinth page sync" bash "$SCRIPT_DIR/modrinth-page.sh" || failures=$((failures + 1))
  fi
else
  echo "info  MODRINTH_PROJECT_ID unset; skipping Modrinth page sync"
fi

if [[ "$failures" -gt 0 ]]; then
  echo "platform sync failed: $failures platform(s) out of sync" >&2
  exit 1
fi
echo "platform listings synced"
