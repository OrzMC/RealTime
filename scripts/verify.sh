#!/usr/bin/env bash
set -euo pipefail
source "$(dirname "$0")/_common.sh"

# CRLF guard: .gitattributes forces LF in the working tree, so any tracked text
# file with a CR means something wrote it with Windows line endings and the next
# diff would be whole-file noise.
#
# `git ls-files --eol` is used instead of grepping for a CR pattern: grep cannot
# see CR at all on Windows Git Bash (the runtime opens files in text mode), and
# `git grep` normalises the pattern on Git for Windows, where it then matches every
# line. git's own end-of-line report is byte-level and identical on every platform.
# `w/crlf` and `w/mixed` both mean the working tree is not LF; binaries report
# `w/-text`/`w/none` and the Windows launchers are CRLF on purpose.
crlf_files="$(git ls-files --eol |
  awk -F'\t' '$1 ~ /[[:space:]]w\/(crlf|mixed)([[:space:]]|$)/ { print $2 }' |
  grep -Ev '\.(bat|cmd|ps1)$' || true)"
if [[ -n "$crlf_files" ]]; then
  echo "ERROR: CRLF line endings found in tracked text files:" >&2
  echo "$crlf_files" >&2
  echo "Fix with: git add --renormalize . && git checkout -- ." >&2
  exit 1
fi

"${GRADLE[@]}" --no-daemon clean check spotlessCheck build
bash "$ROOT_DIR/scripts/test-release-scripts.sh"
bash "$ROOT_DIR/scripts/validate-release.sh" "v0.1.0"
bash "$ROOT_DIR/scripts/extract-release-notes.sh" "0.1.0" >/dev/null
bash "$ROOT_DIR/scripts/distribution-check.sh" >/dev/null
