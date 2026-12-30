#!/usr/bin/env bash
# Builds libtinyasr_jni.so for arm64-v8a and x86_64 into ../src/main/jniLibs. The results are committed, so the Gradle build needs
# neither Rust nor the NDK. Run it after changing the pinned commit or tinyasr_jni.c.
#
# Needs: git, rustup, and ANDROID_NDK_HOME pointing to NDK r28c.
set -euo pipefail

# Commits before 2026-12-29 are GPL v3, not Apache 2.0: never pin an older one.
TINYASR_COMMIT=c2e03f26442ab2e4b9e14c3919a85eede2f86d84
RUST=1.100.1
API=24

HERE="$(cd "$(dirname "$0")" && pwd)"
OUT="$HERE/../src/main/jniLibs"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

BIN="$(echo "${ANDROID_NDK_HOME:?set ANDROID_NDK_HOME}"/toolchains/llvm/prebuilt/*/bin)"

git init -q "$WORK/tinyasr"
cd "$WORK/tinyasr"
# only the code: the repository also holds 1.3 GB of models
git remote add origin https://github.com/dkaraush/tinyasr
git config core.sparseCheckout true
printf '/src/\n/include/\n/Cargo.toml\n/LICENSE\n/README.md\n' > .git/info/sparse-checkout
git fetch -q --depth 1 --filter=blob:none origin "$TINYASR_COMMIT"
git checkout -q FETCH_HEAD
head -3 LICENSE | grep -q "Apache License" || { echo "TinyASR's licence at this commit is not Apache 2.0" >&2; exit 1; }

rustup toolchain install "$RUST" --profile minimal --target aarch64-linux-android --target x86_64-linux-android

# keep this computer's folders out of the binary
export RUSTFLAGS="--remap-path-prefix=$WORK=/build --remap-path-prefix=${CARGO_HOME:-$HOME/.cargo}=/cargo"

build() {
  local triple="$1" abi="$2"
  cargo "+$RUST" build --release --lib --features c-api --target "$triple"
  mkdir -p "$OUT/$abi"
  "$BIN/$triple$API-clang" -shared -O2 -fPIC -Wall -Werror -fvisibility=hidden \
    -I include "$HERE/tinyasr_jni.c" "target/$triple/release/libtinyasr.a" \
    -Wl,--exclude-libs,ALL -Wl,--gc-sections -Wl,--no-undefined -Wl,-soname,libtinyasr_jni.so \
    -Wl,-z,max-page-size=16384 -Wl,-s -llog -lm -ldl \
    -o "$OUT/$abi/libtinyasr_jni.so"
}

build aarch64-linux-android arm64-v8a
build x86_64-linux-android x86_64
ls -l "$OUT"/*/libtinyasr_jni.so
