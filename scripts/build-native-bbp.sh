#!/usr/bin/env bash
# Builds bbpPairings (submodule native/bbpPairings, Apache-2.0).
#   scripts/build-native-bbp.sh arm64-v8a|x86_64   -> pairing-native/src/main/jniLibs/<abi>/libbbppairings.so (needs ANDROID_NDK_HOME)
#   scripts/build-native-bbp.sh host               -> native/out/host/bbpPairings (Linux, for JVM tests; uses $CXX or g++)
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
src="$root/native/bbpPairings/src"
[ -f "$src/main.cpp" ] || { echo "Submodule missing: git submodule update --init native/bbpPairings" >&2; exit 1; }

# The API level matches minSdk.
case "${1:-}" in
  arm64-v8a) triple=aarch64-linux-android26 ;;
  x86_64) triple=x86_64-linux-android26 ;;
  host) triple= ;;
  *) echo "usage: $0 arm64-v8a|x86_64|host" >&2; exit 2 ;;
esac

# The Makefile's GCC/Clang detection does not know the NDK (and adds -Werror), so compile directly.
flags=(-std=c++20 -O2 -DNDEBUG -I "$src" -DVERSION_INFO=v6.0.0)
if [ -n "$triple" ]; then
  : "${ANDROID_NDK_HOME:?ANDROID_NDK_HOME must point to an Android NDK}"
  cxx="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/$triple-clang++"
  # 16 KB pages: required from Android 15 devices.
  flags+=(-fPIE -pie -static-libstdc++ -s -Wl,-z,max-page-size=16384)
  out="$root/pairing-native/src/main/jniLibs/$1/libbbppairings.so"
else
  cxx="${CXX:-g++}"
  flags+=(-static -s)
  out="$root/native/out/host/bbpPairings"
fi

mkdir -p "$(dirname "$out")"
mapfile -t sources < <(find "$src" -name '*.cpp' | sort)
"$cxx" "${flags[@]}" "${sources[@]}" -o "$out"
echo "Built $out"
