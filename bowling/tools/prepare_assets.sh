#!/usr/bin/env bash
# Puts the bowling game files (hall GLBs per theme: hq + lite, and Karim's
# audio) into bowling/build/app-assets/bowling/, where the Android build
# (assets) and the iOS build (resources) pick them up.
# The files live on the repository branch "bowling-assets" (large binaries
# kept out of the code branches). They are made from Karim's package with
# tools/optimize_glb.py (KTX2 textures) — see bowling/README.md.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/build/app-assets"
if [ -f "$OUT/bowling/halls/dark_hq.glb" ]; then echo "bowling assets already in place"; exit 0; fi
mkdir -p "$OUT"
cd "$ROOT/.."
git fetch -q --depth 1 origin bowling-assets
git archive FETCH_HEAD bowling | tar -x -C "$OUT"
ls -la "$OUT/bowling/halls"
