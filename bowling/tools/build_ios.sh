#!/usr/bin/env bash
# Builds the bowling runtime (engine + Karim's core + Jolt) for iOS as one
# static xcframework: bowling/build/ios/BowlingEngine.xcframework
#   build_ios.sh [device] [simulator]   (default: both)
# Needs: macOS with Xcode, CMake, and bowling/tools/fetch_deps.sh ios already run.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TP="$ROOT/third_party"
OUT="$ROOT/build/ios"
want="${*:-device simulator}"
mkdir -p "$OUT"
JOBS=$(sysctl -n hw.ncpu 2>/dev/null || echo 4)

build_slice() {  # $1 = name, $2 = sysroot, $3 = archs
  local B="$OUT/cmake-$1"
  cmake -S "$ROOT/engine" -B "$B" -G "Unix Makefiles" \
    -DCMAKE_SYSTEM_NAME=iOS -DCMAKE_OSX_SYSROOT="$2" -DCMAKE_OSX_ARCHITECTURES="$3" \
    -DCMAKE_OSX_DEPLOYMENT_TARGET=16.0 -DCMAKE_BUILD_TYPE=Release \
    -DCMAKE_XCODE_ATTRIBUTE_ONLY_ACTIVE_ARCH=NO \
    -DFILAMENT_DIR="$TP/filament-ios/filament" -DJOLT_DIR="$TP/JoltPhysics" >/dev/null
  cmake --build "$B" --target bowling_engine -j "$JOBS"
  local libs
  libs=$(find "$B" -name 'libbowling_engine.a' -o -name 'libmajlisak_bowling_core.a' -o -name 'libJolt.a')
  mkdir -p "$OUT/$1"
  # shellcheck disable=SC2086
  libtool -static -o "$OUT/$1/libbowling.a" $libs
}

args=()
for w in $want; do
  case "$w" in
    device) build_slice device iphoneos arm64; args+=(-library "$OUT/device/libbowling.a") ;;
    simulator) build_slice simulator iphonesimulator "arm64;x86_64"; args+=(-library "$OUT/simulator/libbowling.a") ;;
  esac
done
rm -rf "$OUT/BowlingEngine.xcframework"
xcodebuild -create-xcframework "${args[@]}" -output "$OUT/BowlingEngine.xcframework"
echo "built $OUT/BowlingEngine.xcframework"
