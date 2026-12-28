#!/usr/bin/env bash
# Push the canonical long description from docs/operations/platform-listings.md to
# the Hangar project's main page.
#
# Hangar exposes PATCH /api/v1/pages/editmain/{project} for this (permission
# `edit_page` on the project), so the page can be kept in sync from the single
# source of truth instead of being pasted by hand. Project settings - category,
# licence, links, Description - have no API and stay manual (platform-audit.sh
# checks Description verbatim against the same source).
set -euo pipefail
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$SCRIPT_DIR/_common.sh"

SLUG="${HANGAR_PROJECT_ID:-RealTime}"
DOC="${PLATFORM_LISTING_DOC:-$ROOT_DIR/docs/operations/platform-listings.md}"
PARSER="$SCRIPT_DIR/platform-listing.py"
API="https://hangar.papermc.io/api/v1"
UA="OrzMC/RealTime hangar-page"

if [[ -z "${HANGAR_API_TOKEN:-}" ]]; then
  echo "HANGAR_API_TOKEN is required (create it at https://hangar.papermc.io/auth/settings/api-keys with edit_page)." >&2
  exit 2
fi

listing_summary="$(python3 "$PARSER" summary "$DOC")"
tmp="$(mktemp)"
expected_file="$(mktemp)"
trap 'rm -f "$tmp" "$expected_file"' EXIT
python3 "$PARSER" body "$DOC" > "$expected_file"
payload="$(python3 - "$expected_file" <<'PY'
import json, pathlib, sys
body = pathlib.Path(sys.argv[1]).read_text(encoding="utf-8").rstrip("\n")
print(json.dumps({"content": body}))
PY
)"

# Hangar API keys are not accepted as bearer tokens on ordinary endpoints: they
# have to be exchanged for a short-lived JWT at /authenticate first. (A rejected
# Authorization header turns even public routes into 401s.)
jwt="$(curl -fsS --max-time 25 -A "$UA" -X POST --get \
  --data-urlencode "apiKey=$HANGAR_API_TOKEN" "$API/authenticate" \
  | python3 -c 'import json,sys; print(json.load(sys.stdin)["token"])')"
if [[ -z "$jwt" ]]; then
  echo "could not exchange HANGAR_API_TOKEN for a session token" >&2
  exit 1
fi

tmp_payload="$tmp"
printf '%s' "$payload" > "$tmp_payload"
echo "== current page =="
current="$(curl -fsS --max-time 25 -A "$UA" "$API/pages/main/$SLUG" || true)"
echo "   ${#current} chars"

echo "== push =="
code="$(curl -s -o /dev/null -w '%{http_code}' --max-time 30 -X PATCH -A "$UA" \
  -H "Authorization: Bearer $jwt" -H 'Content-Type: application/json' \
  --data-binary "@$tmp_payload" "$API/pages/editmain/$SLUG")"
if [[ "$code" != "200" ]]; then
  echo "PATCH failed with HTTP $code (the token needs edit_page on project $SLUG)" >&2
  exit 1
fi

sleep 2
updated_file="$(mktemp)"
trap 'rm -f "$tmp" "$expected_file" "$updated_file"' EXIT
curl -fsS --max-time 25 -A "$UA" "$API/pages/main/$SLUG" -o "$updated_file"
updated_len="$(wc -c < "$updated_file" | tr -d ' ')"
if python3 - "$updated_file" "$expected_file" <<'PY'
import pathlib, sys
updated = pathlib.Path(sys.argv[1]).read_text(encoding="utf-8")
expected = pathlib.Path(sys.argv[2]).read_text(encoding="utf-8")
raise SystemExit(0 if updated.rstrip("\n") == expected.rstrip("\n") else 1)
PY
then
  echo "ok    main page updated (${updated_len} chars) and verified"
else
  echo "ERROR: Hangar main page content does not match $DOC after push (got ${updated_len} chars)" >&2
  exit 1
fi
