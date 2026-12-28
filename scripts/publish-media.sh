#!/usr/bin/env bash
# Publish prepared media (WebP/MP4) as a GitHub pre-release without putting
# binaries in git history.
#
#   scripts/publish-media.sh [--dry-run] <media-vN> <media-dir>
#
# Safety:
#   - tag must match media-v[0-9]+ (not v* -> never triggers release.yml)
#   - release is created as --prerelease so /releases/latest stays on vX.Y.Z
#   - refuses to reuse an existing release tag (create media-v(N+1) instead)
#   - verifies /releases/latest is still a v* release and asset URLs return 200
set -euo pipefail

usage() {
  cat <<'EOF'
Usage: scripts/publish-media.sh [--dry-run] <media-vN> <media-dir>

Examples:
  scripts/publish-media.sh --dry-run media-v2 /tmp/rt-media-out
  scripts/publish-media.sh media-v2 /tmp/rt-media-out

Uploads *.webp, *.mp4, *.png, *.jpg, *.jpeg, *.gif and SHA256SUMS from <media-dir>.
EOF
}

DRY_RUN=0
while [[ $# -gt 0 ]]; do
  case "$1" in
    --dry-run) DRY_RUN=1; shift ;;
    -h|--help) usage; exit 0 ;;
    --*) echo "ERROR: unknown option: $1" >&2; usage >&2; exit 2 ;;
    *) break ;;
  esac
done

if [[ $# -ne 2 ]]; then
  usage >&2
  exit 2
fi
TAG="$1"
DIR="$2"

if [[ ! "$TAG" =~ ^media-v[0-9]+$ ]]; then
  echo "ERROR: media tag must look like media-v1 / media-v2 (not v*): got '$TAG'" >&2
  exit 2
fi
if [[ ! -d "$DIR" ]]; then
  echo "ERROR: media directory not found: $DIR" >&2
  exit 2
fi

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

files=()
while IFS= read -r -d '' file; do
  files+=("$file")
done < <(
  find "$DIR" -maxdepth 1 -type f \
    \( -name '*.webp' -o -name '*.mp4' -o -name '*.png' -o -name '*.jpg' \
       -o -name '*.jpeg' -o -name '*.gif' -o -name 'SHA256SUMS' \) \
    -print0 | sort -z
)
if [[ ${#files[@]} -eq 0 ]]; then
  echo "ERROR: no publishable media files in $DIR" >&2
  exit 2
fi
if ! printf '%s\n' "${files[@]}" | grep -Eq '\.(webp|mp4|png|jpg|jpeg|gif)$'; then
  echo "ERROR: $DIR has no image/video assets to publish" >&2
  exit 2
fi

notes="$(mktemp)"
trap 'rm -f "$notes"' EXIT
{
  echo "Media assets for RealTime documentation and platform listings."
  echo
  echo "> This is **not a plugin release**. Plugin releases are the \`vX.Y.Z\` releases; this release only hosts documentation media outside the git repository so clones stay small."
  echo
  echo "| Asset | Size | SHA-256 |"
  echo "|---|---:|---|"
  for file in "${files[@]}"; do
    name="$(basename "$file")"
    size="$(wc -c < "$file" | tr -d ' ')"
    hash="$(sha256_file "$file")"
    echo "| \`$name\` | $size B | \`$hash\` |"
  done
  echo
  echo "To update media, create the next \`media-vN\` pre-release and update the URLs in README.md, docs/usage.md and docs/operations/platform-listings.md."
} > "$notes"

REPO="${MEDIA_RELEASE_REPO:-OrzMC/RealTime}"
TARGET="${MEDIA_RELEASE_TARGET:-main}"
ROOT_URL="https://github.com/$REPO/releases/download/$TAG"

if [[ "$DRY_RUN" == "1" ]]; then
  echo "dry run: would publish $TAG to $REPO (target $TARGET, prerelease)"
  for file in "${files[@]}"; do
    echo "  $(basename "$file") ($(wc -c < "$file" | tr -d ' ') B)  $ROOT_URL/$(basename "$file")"
  done
  exit 0
fi

command -v gh >/dev/null 2>&1 || { echo "ERROR: GitHub CLI (gh) is required to publish." >&2; exit 127; }
command -v curl >/dev/null 2>&1 || { echo "ERROR: curl is required to verify asset URLs." >&2; exit 127; }

if gh release view "$TAG" --repo "$REPO" >/dev/null 2>&1; then
  echo "ERROR: release $TAG already exists; create the next media-vN instead." >&2
  exit 1
fi

latest_before="$(gh api "repos/$REPO/releases/latest" --jq .tag_name)"
gh release create "$TAG" --repo "$REPO" --target "$TARGET" --prerelease \
  --title "RealTime media assets (${TAG#media-})" \
  --notes-file "$notes" \
  "${files[@]}"

latest_after="$(gh api "repos/$REPO/releases/latest" --jq .tag_name)"
if [[ "$latest_after" != v* ]]; then
  echo "ERROR: /releases/latest moved to '$latest_after' (was '$latest_before'); media releases must stay pre-release." >&2
  exit 1
fi
echo "ok    /releases/latest remains $latest_after (was $latest_before)"

for file in "${files[@]}"; do
  name="$(basename "$file")"
  url="$ROOT_URL/$name"
  code="$(curl -sIL --max-time 30 -o /dev/null -w '%{http_code}' "$url" || true)"
  if [[ "$code" != "200" ]]; then
    echo "ERROR: asset URL $url returned HTTP ${code:-none}" >&2
    exit 1
  fi
  echo "ok    $name -> $url"
done

echo
echo "Published $TAG. Next: update media-v(N-1) URLs in README.md, docs/usage.md,"
echo "docs/operations/platform-listings.md and docs/operations/media.md, then run:"
echo "  scripts/platform-sync.sh"
echo "  scripts/platform-audit.sh --version <current>"
