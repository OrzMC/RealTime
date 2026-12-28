#!/usr/bin/env bash
# Prepare screenshots/videos for RealTime docs and platform listings.
#
#   scripts/prepare-media.sh <output-dir> <image-or-video>...
#
# Images (png/jpg/jpeg/webp) -> WebP at full resolution, quality 82.
# Videos (mov/mp4/m4v/webm) -> H.264 MP4, <=1600px wide, 60 fps, CRF 20,
# faststart, silent audio removed automatically (non-silent audio kept as AAC).
#
# Tunables (environment):
#   MEDIA_IMAGE_QUALITY=82       WebP quality (0-100)
#   MEDIA_IMAGE_MAX_WIDTH=0      Optional WebP width cap; 0 keeps full resolution
#   MEDIA_VIDEO_WIDTH=1600       Max output width (never upscales)
#   MEDIA_VIDEO_FPS=60           Output frame rate
#   MEDIA_VIDEO_CRF=20           H.264 CRF (lower = higher quality)
#   MEDIA_VIDEO_PRESET=slow      H.264 preset
#   MEDIA_KEEP_AUDIO=auto        auto | 1 | 0 (auto drops silence <= -45 dB max)
#
# Output names normalize underscores/case: realtime_board.png -> realtime-board.webp,
# realtime-demo.mov -> realtime-demo.mp4. A SHA256SUMS file is written into the
# output directory. Nothing is committed to git; publish the directory with
# scripts/publish-media.sh <media-vN> <output-dir>.
set -euo pipefail

usage() {
  cat <<'EOF'
Usage: scripts/prepare-media.sh <output-dir> <image-or-video>...

  Images: png/jpg/jpeg/webp -> <stem>.webp (full resolution, WebP q82 by default)
  Videos: mov/mp4/m4v/webm    -> <stem>.mp4  (H.264 CRF 20, <=1600w, 60 fps, faststart)

Environment overrides: MEDIA_IMAGE_QUALITY, MEDIA_IMAGE_MAX_WIDTH, MEDIA_VIDEO_WIDTH,
MEDIA_VIDEO_FPS, MEDIA_VIDEO_CRF, MEDIA_VIDEO_PRESET, MEDIA_KEEP_AUDIO.
EOF
}

if [[ "${1:-}" == "-h" || "${1:-}" == "--help" ]]; then
  usage
  exit 0
fi
if [[ $# -lt 2 ]]; then
  usage >&2
  exit 2
fi

OUT_DIR="$1"
shift
if ! command -v ffmpeg >/dev/null 2>&1 || ! command -v ffprobe >/dev/null 2>&1; then
  echo "ERROR: ffmpeg and ffprobe are required (install ffmpeg on PATH)." >&2
  exit 127
fi

IMAGE_QUALITY="${MEDIA_IMAGE_QUALITY:-82}"
IMAGE_MAX_WIDTH="${MEDIA_IMAGE_MAX_WIDTH:-0}"
VIDEO_WIDTH="${MEDIA_VIDEO_WIDTH:-1600}"
VIDEO_FPS="${MEDIA_VIDEO_FPS:-60}"
VIDEO_CRF="${MEDIA_VIDEO_CRF:-20}"
VIDEO_PRESET="${MEDIA_VIDEO_PRESET:-slow}"
KEEP_AUDIO="${MEDIA_KEEP_AUDIO:-auto}"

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

file_size() {
  local file="$1"
  wc -c < "$file" | tr -d ' '
}

normalized_stem() {
  local name
  name="$(basename "$1")"
  name="${name%.*}"
  printf '%s' "$name" | tr '[:upper:]_' '[:lower:]-'
}

mkdir -p "$OUT_DIR"
outputs=()
failed=0

for src in "$@"; do
  if [[ ! -f "$src" ]]; then
    echo "ERROR: input not found: $src" >&2
    failed=1
    continue
  fi
  ext="$(printf '%s' "${src##*.}" | tr '[:upper:]' '[:lower:]')"
  stem="$(normalized_stem "$src")"
  case "$ext" in
    png|jpg|jpeg|webp)
      out="$OUT_DIR/$stem.webp"
      vf_args=()
      if [[ "$IMAGE_MAX_WIDTH" =~ ^[0-9]+$ ]] && (( IMAGE_MAX_WIDTH > 0 )); then
        vf_args=(-vf "scale='min(${IMAGE_MAX_WIDTH},iw)':-2:flags=lanczos")
      fi
      echo "+ $src -> $out (WebP q$IMAGE_QUALITY)"
      ffmpeg -hide_banner -loglevel error -y -i "$src" "${vf_args[@]}" \
        -c:v libwebp -quality "$IMAGE_QUALITY" -compression_level 6 "$out"
      outputs+=("$out")
      ;;
    mov|mp4|m4v|webm)
      out="$OUT_DIR/$stem.mp4"
      width="$(ffprobe -v error -select_streams v:0 -show_entries stream=width -of csv=p=0 "$src" | head -n1 | tr -d '\r')"
      filters=()
      if [[ "$width" =~ ^[0-9]+$ ]] && (( width > VIDEO_WIDTH )); then
        filters+=("scale=${VIDEO_WIDTH}:-2:flags=lanczos")
      fi
      filters+=("fps=${VIDEO_FPS}")
      vf="$(IFS=,; printf '%s' "${filters[*]}")"

      audio_args=(-an)
      if [[ "$KEEP_AUDIO" == "1" ]]; then
        audio_args=(-c:a aac -b:a 128k)
      elif [[ "$KEEP_AUDIO" == "auto" ]]; then
        if [[ -n "$(ffprobe -v error -select_streams a:0 -show_entries stream=index -of csv=p=0 "$src" | head -n1 | tr -d '\r')" ]]; then
          max_volume="$(ffmpeg -hide_banner -i "$src" -map 0:a:0 -af volumedetect -f null - 2>&1 |
            sed -n 's/.*max_volume: \(.*\) dB/\1/p' | tail -n1 || true)"
          if [[ -n "$max_volume" && "$max_volume" != "-inf" ]] &&
            awk -v v="$max_volume" 'BEGIN { exit !(v > -45) }'; then
            audio_args=(-c:a aac -b:a 128k)
            echo "  keeping audio (max ${max_volume} dB)"
          else
            echo "  audio is silent (max ${max_volume:-none} dB); dropping it"
          fi
        fi
      fi

      echo "+ $src -> $out (H.264 CRF $VIDEO_CRF, <=${VIDEO_WIDTH}w, ${VIDEO_FPS} fps)"
      ffmpeg -hide_banner -loglevel error -y -i "$src" -vf "$vf" \
        -c:v libx264 -preset "$VIDEO_PRESET" -crf "$VIDEO_CRF" -pix_fmt yuv420p \
        -movflags +faststart "${audio_args[@]}" "$out"
      outputs+=("$out")
      ;;
    *)
      echo "ERROR: unsupported input type: $src" >&2
      failed=1
      ;;
  esac
done

if [[ "$failed" != "0" || ${#outputs[@]} -eq 0 ]]; then
  echo "ERROR: media preparation failed." >&2
  exit 1
fi

manifest="$OUT_DIR/SHA256SUMS"
: > "$manifest"
for out in "${outputs[@]}"; do
  printf '%s  %s\n' "$(sha256_file "$out")" "$(basename "$out")" >> "$manifest"
done

echo
echo "Prepared ${#outputs[@]} file(s) in $OUT_DIR"
for out in "${outputs[@]}"; do
  printf '  %-28s %9s B  %s\n' "$(basename "$out")" "$(file_size "$out")" "$(sha256_file "$out")"
done
echo "  $manifest"
echo
echo "Next:"
echo "  scripts/publish-media.sh --dry-run media-vN \"$OUT_DIR\"   # preview"
echo "  scripts/publish-media.sh media-vN \"$OUT_DIR\"             # upload pre-release assets"
echo "Then replace the old media-vN URLs in README.md / docs/usage.md / docs/operations/platform-listings.md"
echo "and run scripts/platform-sync.sh + scripts/platform-audit.sh --version <current>."
