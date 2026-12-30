# Native binaries

Built by scripts, never committed. Android executes them from `nativeLibraryDir`, hence the `lib*.so` names.

## Stockfish

Submodule `native/stockfish` (tag `sf_19`). `scripts/build-native-stockfish.sh <arm64-v8a|x86_64|host>` writes
`engine/src/main/jniLibs/<abi>/libstockfish.so`, or `native/out/host/stockfish` (Linux, for JVM tests).
The NNUE net is downloaded once (into `native/out/nnue`) and embedded in the binary.

Needs Linux, make, g++, curl and, for Android ABIs, NDK r27c+ (`ANDROID_NDK_HOME`).
On Windows or macOS use a container:

```bash
git submodule update --init native/stockfish
docker build -t chess-assets-ci docker
docker run --rm -v "$PWD":/work -w /work chess-assets-ci \
  bash -c 'for t in host arm64-v8a x86_64; do scripts/build-native-stockfish.sh $t; done'
```
