#!/usr/bin/env bash
# Builds Stockfish from the native/stockfish submodule. Usage: build-native-stockfish.sh <arm64-v8a|x86_64|host>
# Android ABIs need the NDK (r27c+) in ANDROID_NDK_HOME; "host" builds a static Linux x86_64 binary for tests.
# Runs on Linux only (locally: inside a container, see native/README.md). The NNUE net is downloaded on first use.
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
target="${1:?usage: $0 <arm64-v8a|x86_64|host>}"
jobs="$(nproc)"
ldflags=""

case "$target" in
  arm64-v8a) arch=armv8 ;; # no dotprod: must run on every arm64 phone
  x86_64) arch=x86-64-sse41-popcnt ;; # guaranteed by the Android x86_64 ABI
  host) arch=x86-64-sse41-popcnt ;;
  *) echo "unknown target: $target" >&2; exit 2 ;;
esac

if [ "$target" = host ]; then
  comp=gcc
  ldflags="-static"
  out="$root/native/out/host/stockfish"
else
  comp=ndk
  ndk="${ANDROID_NDK_HOME:-${ANDROID_NDK_LATEST_HOME:-${ANDROID_NDK_ROOT:?set ANDROID_NDK_HOME}}}"
  export PATH="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin:$PATH"
  # 16 KB pages: required on Android 15+ devices that use them.
  ldflags="-Wl,-z,max-page-size=16384"
  out="$root/engine/src/main/jniLibs/$target/libstockfish.so"
fi

[ -f "$root/native/stockfish/src/Makefile" ] || { echo "run: git submodule update --init native/stockfish" >&2; exit 1; }

# Build out of tree so the submodule stays clean and targets don't share object files.
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
cp -r "$root/native/stockfish/src" "$root/native/stockfish/scripts" "$work/"
mkdir -p "$root/native/out/nnue"
cp "$root"/native/out/nnue/*.nnue "$work/src/" 2>/dev/null || true

make -C "$work/src" -j"$jobs" build ARCH="$arch" COMP="$comp" EXTRALDFLAGS="$ldflags"
make -C "$work/src" strip ARCH="$arch" COMP="$comp"

cp "$work"/src/*.nnue "$root/native/out/nnue/"
mkdir -p "$(dirname "$out")"
cp "$work/src/stockfish" "$out"
chmod +x "$out"
ls -l "$out"
