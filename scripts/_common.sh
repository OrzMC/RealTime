#!/usr/bin/env bash
set -euo pipefail
ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"
if [[ -x "$ROOT_DIR/gradlew" ]]; then
  GRADLE=("$ROOT_DIR/gradlew")
elif command -v gradle >/dev/null 2>&1; then
  GRADLE=("$(command -v gradle)")
else
  echo "ERROR: Gradle Wrapper is missing and 'gradle' is not installed." >&2
  exit 127
fi

# --- Portability helpers -----------------------------------------------------
# The scripts run on Linux (CI), macOS and Windows Git Bash. These keep the
# platform differences in one place instead of relying on GNU coreutils.

# SHA-256 of a file: sha256sum (GNU), shasum (macOS/BSD), openssl (fallback).
sha256_file() {
  local file="$1"
  if command -v sha256sum >/dev/null 2>&1; then
    sha256sum "$file" | cut -d' ' -f1
  elif command -v shasum >/dev/null 2>&1; then
    shasum -a 256 "$file" | cut -d' ' -f1
  elif command -v openssl >/dev/null 2>&1; then
    openssl dgst -sha256 "$file" | awk '{print $NF}'
  else
    echo "ERROR: sha256sum, shasum and openssl are all missing." >&2
    return 127
  fi
}

# Fails unless <file> hashes to <expected>.
sha256_verify() {
  local expected="$1" file="$2" actual
  actual="$(sha256_file "$file")" || return 1
  if [[ "$actual" != "$expected" ]]; then
    echo "ERROR: SHA-256 mismatch for $file" >&2
    echo "       expected $expected" >&2
    echo "       actual   $actual" >&2
    return 1
  fi
}

# Flattens JSON so a single object stays on one line: removes line breaks and
# starts a new line at each `{"` record boundary. No jq required.
json_flatten_records() {
  printf '%s' "$1" | tr -d '\r\n' | sed 's/{"id":/\n{"id":/g'
}

# Prints "<url> <sha256>" for the newest STABLE build in a PaperMC v3 builds JSON.
# Returns 1 when no stable build with checksums is offered.
paper_stable_build() {
  local json="$1" record url sha
  record="$(json_flatten_records "$json" | grep -m1 '"channel":"STABLE"' || true)"
  [[ -n "$record" ]] || return 1
  url="$(printf '%s' "$record" | grep -o '"url":"[^"]*"' | head -1 | cut -d'"' -f4)"
  sha="$(printf '%s' "$record" | grep -o '"sha256":"[^"]*"' | head -1 | cut -d'"' -f4)"
  [[ -n "$url" && -n "$sha" ]] || return 1
  printf '%s %s\n' "$url" "$sha"
}

# True when a (possibly pretty-printed) JSON document contains the exact
# "<key>":"<value>" pair.
json_has() {
  local json="$1" key="$2" value="$3"
  printf '%s' "$json" | tr -d ' \t\r\n' | grep -Fq "\"$key\":\"$value\""
}

# Escapes a string for embedding in JSON, without jq.
json_escape() {
  local value="$1"
  value="${value//\/\\}"
  value="${value//\"/\\\"}"
  value="${value//$'\t'/\t}"
  value="${value//$'\r'/\r}"
  value="${value//$'\n'/\n}"
  printf '%s' "$value"
}
