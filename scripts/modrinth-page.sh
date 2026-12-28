#!/usr/bin/env bash
# Push the canonical long description and one-line summary from
# docs/operations/platform-listings.md to the Modrinth project page.
#
# Modrinth exposes PATCH /v2/project/{id} (scope WRITE_PROJECT), so the one-liner
# and the long description can be kept in sync from the single source of truth.
# Modrinth's project model calls the one-liner `description` (`summary` is
# silently ignored). Name, slug, icon, gallery and moderation state stay manual.
set -euo pipefail
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$SCRIPT_DIR/_common.sh"

PROJECT_ID="${MODRINTH_PROJECT_ID:-pRGtDpaD}"
DOC="${PLATFORM_LISTING_DOC:-$ROOT_DIR/docs/operations/platform-listings.md}"
PARSER="$SCRIPT_DIR/platform-listing.py"
API="https://api.modrinth.com/v2"
UA="OrzMC/RealTime modrinth-page"

if [[ -z "${MODRINTH_TOKEN:-}" ]]; then
  echo "MODRINTH_TOKEN is required (create a PAT at https://modrinth.com/settings/pats with WRITE_PROJECT)." >&2
  exit 2
fi

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
payload_file="$work/payload.json"
summary_file="$work/summary.txt"
body_file="$work/body.md"
python3 "$PARSER" summary "$DOC" > "$summary_file"
python3 "$PARSER" body "$DOC" > "$body_file"

python3 - "$summary_file" "$body_file" > "$payload_file" <<'PY'
import json, pathlib, sys
summary = pathlib.Path(sys.argv[1]).read_text(encoding="utf-8").strip()
body = pathlib.Path(sys.argv[2]).read_text(encoding="utf-8").rstrip("\n")
if not summary.isascii():
    sys.exit("platform listing summary must be the English one-liner used on the platform pages")
print(json.dumps({"description": summary, "body": body}))
PY

python3 - "$payload_file" <<'PY'
import json, sys
d = json.load(open(sys.argv[1]))
print(f"   description: {len(d['description'])} chars")
print(f"   body: {len(d['body'])} chars")
PY

echo "== push =="
code="$(curl -s -o "$work/response.json" -w '%{http_code}' --max-time 30 \
  -X PATCH -A "$UA" \
  -H "Authorization: $MODRINTH_TOKEN" -H 'Content-Type: application/json' \
  --data-binary "@$payload_file" "$API/project/$PROJECT_ID")"
if [[ "$code" != "204" ]]; then
  echo "PATCH failed with HTTP $code (the token needs WRITE_PROJECT on $PROJECT_ID):" >&2
  head -c 400 "$work/response.json" >&2 || true
  exit 1
fi

sleep 2
curl -s --max-time 25 -A "$UA" -H "Authorization: $MODRINTH_TOKEN" \
  "$API/project/$PROJECT_ID" -o "$work/project.json"

python3 - "$payload_file" "$work/project.json" <<'PY'
import json, sys
payload = json.load(open(sys.argv[1]))
project = json.load(open(sys.argv[2]))
description = project.get("description") or ""
body = project.get("body") or ""
ok = True
if description != payload["description"]:
    print(
        f"ERROR: description is {len(description)} chars, expected {len(payload['description'])} "
        "- a project under review may still hold the old text",
        file=sys.stderr,
    )
    ok = False
if body.rstrip("\n") != payload["body"].rstrip("\n"):
    print(
        f"ERROR: body is {len(body)} chars, expected {len(payload['body'])}"
        + (f" (project status: {project.get('status')})" if project.get("status") else ""),
        file=sys.stderr,
    )
    ok = False
if not ok:
    raise SystemExit(1)
print(f"ok    description ({len(description)} chars) and body ({len(body)} chars) updated and verified")
PY
