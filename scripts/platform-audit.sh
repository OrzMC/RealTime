#!/usr/bin/env bash
# Audit Hangar and Modrinth against the single canonical platform listing
# (docs/operations/platform-listings.md) and the expected latest release.
#
# Hangar metadata/pages are public (no credentials). Modrinth requires
# MODRINTH_TOKEN with READ_PROJECT so a rejected/withheld/draft project is
# reported as a failure instead of being hidden behind an anonymous 404.
# A project in "processing" with requested_status=approved is under normal
# review: version uploads are allowed there, so it passes with an info that the
# hidden version list check is deferred until approval.
#
# Usage: scripts/platform-audit.sh [--version X.Y.Z]
set -euo pipefail
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$SCRIPT_DIR/_common.sh"

HANGAR_SLUG="${HANGAR_PROJECT_ID:-RealTime}"
MODRINTH_ID="${MODRINTH_PROJECT_ID:-pRGtDpaD}"
EXPECTED_VERSION=""
API_VERSION="26.3"
EXPECTED_LICENSE="MIT"
EXPECTED_CATEGORY="${EXPECTED_HANGAR_CATEGORY:-gameplay}"
EXPECTED_KEYWORDS="${EXPECTED_HANGAR_KEYWORDS:-redstone,time,clock,utility,folia}"
DOC="${PLATFORM_LISTING_DOC:-$ROOT_DIR/docs/operations/platform-listings.md}"
PARSER="$SCRIPT_DIR/platform-listing.py"
UA="OrzMC/RealTime platform-audit"
API_HANGAR="https://hangar.papermc.io/api/v1"

usage() {
  echo "Usage: scripts/platform-audit.sh [--version X.Y.Z]"
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --version) EXPECTED_VERSION="${2:?--version needs a value}"; shift 2 ;;
    -h|--help) usage; exit 0 ;;
    *) echo "unknown argument: $1" >&2; usage >&2; exit 2 ;;
  esac
done

if [[ -z "$EXPECTED_VERSION" ]]; then
  EXPECTED_VERSION="$(grep -m1 -oE '^## \[[0-9]+\.[0-9]+\.[0-9]+[^]]*\]' "$ROOT_DIR/CHANGELOG.md" | sed -E 's/^## \[(.*)\]$/\1/')"
fi
if [[ -z "$EXPECTED_VERSION" ]]; then
  echo "ERROR: could not determine expected release version from CHANGELOG.md" >&2
  exit 2
fi

TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
python3 "$PARSER" summary "$DOC" > "$TMP/summary.txt"
python3 "$PARSER" body "$DOC" > "$TMP/body.md"

problems=0
fail() { echo "FAIL  $*" >&2; problems=$((problems + 1)); }
warn() { echo "warn  $*"; }
pass() { echo "ok    $*"; }
info() { echo "info  $*"; }

echo "== Canonical listing =="
pass "source: ${DOC#$ROOT_DIR/} (summary $(wc -c < "$TMP/summary.txt" | tr -d ' ') chars, body $(wc -c < "$TMP/body.md" | tr -d ' ') chars)"
info "expected release: v$EXPECTED_VERSION"

# GitHub Release metadata is the reference for the latest artifact hash/size.
GH_AUTH=()
if [[ -n "${GH_TOKEN:-}" ]]; then
  GH_AUTH=(-H "Authorization: Bearer $GH_TOKEN")
fi
github_ok=0
if curl -fsS --max-time 25 -A "$UA" "${GH_AUTH[@]}" \
  "https://api.github.com/repos/OrzMC/RealTime/releases/tags/v$EXPECTED_VERSION" \
  -o "$TMP/github-release.json"; then
  if python3 - "$TMP/github-release.json" "$EXPECTED_VERSION" > "$TMP/github-asset.env" <<'PY'
import json, sys
release = json.load(open(sys.argv[1]))
version = sys.argv[2]
name = f"RealTime-{version}.jar"
asset = next((a for a in release.get("assets") or [] if a.get("name") == name), None)
if not asset:
    raise SystemExit(1)
digest = (asset.get("digest") or "").removeprefix("sha256:")
print(f"EXPECTED_SIZE={asset.get('size')}")
print(f"EXPECTED_SHA256={digest}")
PY
  then
    github_ok=1
    # shellcheck disable=SC1090
    source "$TMP/github-asset.env"
    pass "GitHub Release v$EXPECTED_VERSION asset RealTime-$EXPECTED_VERSION.jar (${EXPECTED_SIZE} B, sha256 ${EXPECTED_SHA256:0:12}…)"
  fi
fi
if [[ "$github_ok" != "1" ]]; then
  fail "could not read GitHub Release v$EXPECTED_VERSION asset metadata (needed to verify latest version alignment)"
  EXPECTED_SIZE=""
  EXPECTED_SHA256=""
fi

echo
echo "== Hangar ($HANGAR_SLUG) =="
hangar_file="$TMP/hangar-project.json"
if ! curl -fsS --max-time 25 -A "$UA" "$API_HANGAR/projects/$HANGAR_SLUG" -o "$hangar_file"; then
  fail "could not read the Hangar project"
else
  page_file="$TMP/hangar-page.txt"
  if ! curl -fsS --max-time 25 -A "$UA" "$API_HANGAR/pages/main/$HANGAR_SLUG" -o "$page_file"; then
    fail "could not read the Hangar main page"
  fi
  if python3 - "$hangar_file" "$page_file" "$TMP/summary.txt" "$TMP/body.md" "$EXPECTED_LICENSE" "$EXPECTED_CATEGORY" "$EXPECTED_KEYWORDS" <<'PY'
import json, pathlib, sys
project = json.load(open(sys.argv[1]))
page = pathlib.Path(sys.argv[2]).read_text(encoding="utf-8").rstrip("\n")
summary_expected = pathlib.Path(sys.argv[3]).read_text(encoding="utf-8").strip()
body_expected = pathlib.Path(sys.argv[4]).read_text(encoding="utf-8").rstrip("\n")
expected_license, expected_category, expected_keywords = sys.argv[5:8]
settings = project.get("settings") or {}
links = (settings.get("links") or [{}])[0].get("links") or []
platforms = ",".join(sorted((project.get("supportedPlatforms") or {}).keys())) or "-"
name = project.get("name") or ""
category = project.get("category") or ""
license_type = (settings.get("license") or {}).get("type") or ""
summary = project.get("description") or ""
keywords = ",".join(settings.get("keywords") or [])
bad = 0

def check(ok, good, badmsg):
    global bad
    print(("ok    " if ok else "FAIL  ") + (good if ok else badmsg))
    if not ok:
        bad += 1

check(name == "RealTime", f"name: {name}", f"name is '{name}', expected RealTime")
check(category == expected_category, f"category: {category}", f"category is '{category}', expected '{expected_category}'")
check(license_type == expected_license, f"license: {license_type}", f"license is '{license_type}', expected '{expected_license}'")
check(summary == summary_expected, "short description matches the canonical source",
      f"short description differs from canonical source: {len(summary)} vs {len(summary_expected)} chars; "
      "update Hangar Description in the web UI (no API)")
check(page == body_expected, "main page matches the canonical source verbatim",
      f"main page differs from canonical source: {len(page)} vs {len(body_expected)} chars; "
      "run scripts/hangar-page.sh")
check(len(links) >= 1, f"links: {len(links)} entry set(s)", "no links configured")
check(keywords == expected_keywords, f"keywords: {keywords}",
      f"keywords are '{keywords}', expected '{expected_keywords}' (Hangar has no keyword API: fix in web UI)")
check("PAPER" in platforms.split(","), f"platforms: {platforms}", f"platforms is '{platforms}', expected PAPER")
raise SystemExit(1 if bad else 0)
PY
  then :; else problems=$((problems + 1)); fi

  versions_file="$TMP/hangar-versions.json"
  if ! curl -fsS --max-time 25 -A "$UA" "$API_HANGAR/projects/$HANGAR_SLUG/versions" -o "$versions_file"; then
    fail "could not read the Hangar version list"
  else
    if python3 - "$versions_file" "$EXPECTED_VERSION" "${EXPECTED_SHA256:-}" <<'PY'
import json, sys
data = json.load(open(sys.argv[1]))
version = sys.argv[2]
expected_sha = sys.argv[3]
rows = data if isinstance(data, list) else (data.get("result") or data.get("versions") or [])
if not rows:
    print("FAIL  no versions published on Hangar")
    raise SystemExit(1)
rows = sorted(rows, key=lambda v: v.get("createdAt") or "", reverse=True)
bad = 0

def check(ok, good, badmsg):
    global bad
    print(("ok    " if ok else "FAIL  ") + (good if ok else badmsg))
    if not ok:
        bad += 1

for v in rows:
    channel = (v.get("channel") or {}).get("name")
    deps = (v.get("platformDependencies") or {}).get("PAPER") or []
    info = ((v.get("downloads") or {}).get("PAPER") or {}).get("fileInfo") or {}
    name = v.get("name")
    line = f"{name}: channel={channel} paper={','.join(deps)} size={info.get('sizeBytes')} sha256={(info.get('sha256Hash') or '')[:12]}…"
    check(channel in ("Release", "Snapshot") and "26.3" in deps and bool(info.get("sha256Hash")),
          line, f"{line} (channel/26.3/checksum incomplete)")

latest = rows[0]
check(latest.get("name") == version,
      f"latest version: {latest.get('name')}",
      f"latest Hangar version is {latest.get('name')}, expected {version}")
expected_row = next((r for r in rows if r.get("name") == version), None)
if expected_row is not None:
    channel = (expected_row.get("channel") or {}).get("name")
    info = ((expected_row.get("downloads") or {}).get("PAPER") or {}).get("fileInfo") or {}
    expected_channel = "Snapshot" if "-" in version else "Release"
    check(channel == expected_channel, f"expected version channel: {channel}",
          f"{version} channel is {channel}, expected {expected_channel}")
    check((expected_row.get("description") or "").strip() != "",
          f"expected version description set ({len(expected_row.get('description') or '')} chars)",
          f"{version} has an empty version description")
    if expected_sha:
        check((info.get("sha256Hash") or "").lower() == expected_sha.lower(),
              f"expected version sha256 matches GitHub ({expected_sha[:12]}…)",
              f"{version} sha256 is {info.get('sha256Hash')}, expected {expected_sha}")
raise SystemExit(1 if bad else 0)
PY
    then :; else problems=$((problems + 1)); fi
  fi
fi

echo
echo "== Modrinth ($MODRINTH_ID) =="
if [[ -z "${MODRINTH_TOKEN:-}" ]]; then
  fail "MODRINTH_TOKEN unset: cannot audit Modrinth project status/description/versions (set a READ_PROJECT token)"
else
  modrinth_file="$TMP/modrinth-project.json"
  code="$(curl -s -o "$modrinth_file" -w '%{http_code}' --max-time 25 -A "$UA" \
    -H "Authorization: $MODRINTH_TOKEN" "https://api.modrinth.com/v2/project/$MODRINTH_ID" || true)"
  if [[ "$code" != "200" ]]; then
    fail "cannot read Modrinth project $MODRINTH_ID (HTTP ${code:-none}); token needs READ_PROJECT and project access"
  else
    if python3 - "$modrinth_file" "$TMP/summary.txt" "$TMP/body.md" "$EXPECTED_VERSION" "$EXPECTED_LICENSE" "$API_VERSION" "$TMP/modrinth-under-review.txt" <<'PY'
import json, pathlib, sys
project = json.load(open(sys.argv[1]))
summary_expected = pathlib.Path(sys.argv[2]).read_text(encoding="utf-8").strip()
body_expected = pathlib.Path(sys.argv[3]).read_text(encoding="utf-8").rstrip("\n")
version = sys.argv[4]
expected_license, api_version = sys.argv[5:7]
state_file = pathlib.Path(sys.argv[7])
summary = project.get("description") or ""
body = project.get("body") or ""
status = project.get("status")
requested = project.get("requested_status")
under_review = status == "processing" and requested == "approved"
bad = 0

def check(ok, good, badmsg):
    global bad
    print(("ok    " if ok else "FAIL  ") + (good if ok else badmsg))
    if not ok:
        bad += 1

check(bool(project.get("slug")) and bool(project.get("id")),
      f"id={project.get('id')} slug={project.get('slug')} request={requested}",
      "project has no id/slug")
if status == "approved":
    check(True, "project status: approved (public)", "")
elif under_review:
    check(True, "project status: processing (under review, requested approved)", "")
else:
    hint = ""
    if status == "rejected":
        hint = " — rejected projects are hidden and versions are unreadable; fix/resubmit in the Modrinth dashboard"
    elif status in ("processing", "draft", "withheld"):
        hint = " — project is not approved (processing requires requested_status=approved)"
    check(False, "", f"project status is {status} (expected approved or processing with requested_status=approved){hint}")
state_file.write_text("1" if under_review else "0", encoding="utf-8")
check(summary == summary_expected, "summary matches the canonical source",
      f"summary differs from canonical source: {len(summary)} vs {len(summary_expected)} chars")
check(body.rstrip("\n") == body_expected, "body matches the canonical source verbatim",
      f"body differs from canonical source: {len(body)} vs {len(body_expected)} chars")
check(bool(project.get("categories")), f"categories: {project.get('categories')}", "no categories")
check((project.get("license") or {}).get("id", "").lower() == expected_license.lower(),
      f"license: {(project.get('license') or {}).get('id')}",
      f"license is {(project.get('license') or {}).get('id')}, expected {expected_license}")
check(bool(project.get("source_url")), f"source: {project.get('source_url')}", "source_url missing")
check(api_version in (project.get("game_versions") or []), f"game versions: {project.get('game_versions')}",
      f"game versions {project.get('game_versions')} do not include {api_version}")
check({"paper", "folia"} <= set(project.get("loaders") or []), f"loaders: {project.get('loaders')}",
      "loaders must include paper and folia")
print(f"info  expected latest version: {version}")
raise SystemExit(1 if bad else 0)
PY
    then :; else problems=$((problems + 1)); fi

    versions_file="$TMP/modrinth-versions.json"
    under_review=0
    if [[ -f "$TMP/modrinth-under-review.txt" ]]; then
      under_review="$(cat "$TMP/modrinth-under-review.txt")"
    fi
    code="$(curl -s -o "$versions_file" -w '%{http_code}' --max-time 25 -A "$UA" \
      -H "Authorization: $MODRINTH_TOKEN" "https://api.modrinth.com/v2/project/$MODRINTH_ID/version" || true)"
    if [[ "$code" != "200" ]]; then
      if [[ "$under_review" == "1" ]]; then
        info "Modrinth versions hidden while under review (HTTP ${code:-none}); version/hash check deferred until approved"
      else
        fail "cannot read Modrinth versions (HTTP ${code:-none}); project is approved but versions are unreadable"
      fi
    else
      if python3 - "$versions_file" "$EXPECTED_VERSION" "${EXPECTED_SIZE:-}" <<'PY'
import json, sys
versions = json.load(open(sys.argv[1]))
version = sys.argv[2]
expected_size = int(sys.argv[3]) if sys.argv[3] else None
if not isinstance(versions, list):
    print("FAIL  unexpected Modrinth versions response")
    raise SystemExit(1)
if not versions:
    print("FAIL  no versions published on Modrinth")
    raise SystemExit(1)
versions = sorted(versions, key=lambda v: v.get("date_published") or "", reverse=True)
bad = 0

def check(ok, good, badmsg):
    global bad
    print(("ok    " if ok else "FAIL  ") + (good if ok else badmsg))
    if not ok:
        bad += 1

latest = versions[0]
check(latest.get("version_number") == version,
      f"latest version: {latest.get('version_number')}",
      f"latest Modrinth version is {latest.get('version_number')}, expected {version}")
row = next((v for v in versions if v.get("version_number") == version), None)
if row is not None:
    expected_type = "beta" if "-" in version else "release"
    check((row.get("version_type") or "") == expected_type,
          f"version type: {row.get('version_type')}",
          f"{version} version_type is {row.get('version_type')}, expected {expected_type}")
    check({"paper", "folia"} <= set(row.get("loaders") or []),
          f"version loaders: {row.get('loaders')}",
          f"{version} loaders are {row.get('loaders')}, expected paper+folia")
    check("26.3" in (row.get("game_versions") or []),
          f"version game versions: {row.get('game_versions')}",
          f"{version} does not declare 26.3")
    if "status" in row:
        check(row.get("status") == "listed", f"version status: {row.get('status')}",
              f"{version} version status is {row.get('status')}, expected listed")
    check((row.get("changelog") or "").strip() != "",
          f"version changelog set ({len(row.get('changelog') or '')} chars)",
          f"{version} has an empty changelog")
    files = row.get("files") or []
    primary = next((f for f in files if f.get("primary")), files[0] if files else None)
    if expected_size is not None:
        check(primary is not None and primary.get("size") == expected_size,
              f"version file matches GitHub size ({expected_size} B)",
              f"{version} file size is {primary.get('size') if primary else None}, expected {expected_size}")
raise SystemExit(1 if bad else 0)
PY
      then :; else problems=$((problems + 1)); fi
    fi
  fi
fi

echo
if [[ "$problems" -gt 0 ]]; then
  echo "platform audit found $problems problem(s)" >&2
  exit 1
fi
echo "platform audit passed"
