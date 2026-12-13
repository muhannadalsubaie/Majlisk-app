#!/usr/bin/env bash
# Downloads the pinned native dependencies into bowling/third_party:
#   Filament v1.81.2 (android-native and/or ios prebuilt), Jolt Physics v5.7.0 (source).
#   fetch_deps.sh [android] [ios]   (default: both)
set -euo pipefail
FIL=v1.81.2
JOLT=v5.7.0
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TP="$ROOT/third_party"
mkdir -p "$TP"
want="${*:-android ios}"
fetch_fil() {  # $1 = android-native | ios, $2 = target dir
  [ -f "$TP/$2/filament/include/filament/Engine.h" ] && return 0
  mkdir -p "$TP/$2"
  curl -fsSL --retry 4 "https://github.com/google/filament/releases/download/$FIL/filament-$FIL-$1.tgz" | tar -xz -C "$TP/$2"
}
for w in $want; do
  case "$w" in
    android) fetch_fil android-native filament-android ;;
    ios) fetch_fil ios filament-ios ;;
  esac
done
if [ ! -f "$TP/JoltPhysics/Build/CMakeLists.txt" ]; then
  rm -rf "$TP/JoltPhysics"
  git clone -q --depth 1 --branch "$JOLT" https://github.com/jrouwe/JoltPhysics.git "$TP/JoltPhysics"
fi
echo "bowling deps ready in $TP"
