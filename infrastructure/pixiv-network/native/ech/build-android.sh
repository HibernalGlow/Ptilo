#!/usr/bin/env bash
set -euo pipefail

# Usage: build-android.sh <NDK directory> <JNI output directory> [arm64-v8a|x86_64 ...]
ndk=$(cd "${1:?specify the Android NDK directory}" && pwd)
output=${2:?specify the JNI output directory}
shift 2
if (($# == 0)); then set -- arm64-v8a x86_64; fi
case "$(uname -s)" in
  Darwin) host=darwin-x86_64 ;;
  Linux) host=linux-x86_64 ;;
  *) echo "Build Android ECH on macOS or Linux" >&2; exit 1 ;;
esac
bin="$ndk/toolchains/llvm/prebuilt/$host/bin"
project=$(cd "$(dirname "$0")" && pwd)
rustc=$(rustup which rustc)
cargo=$(rustup which cargo)
for abi in "$@"; do
  case "$abi" in
    arm64-v8a) target=aarch64-linux-android; key=AARCH64_LINUX_ANDROID ;;
    x86_64) target=x86_64-linux-android; key=X86_64_LINUX_ANDROID ;;
    *) echo "Unsupported Android ABI: $abi" >&2; exit 1 ;;
  esac
  compiler="$bin/$target"26-clang
  env PATH="$bin:$PATH" RUSTC="$rustc" CARGO_TARGET_DIR="$project/target" \
    "CARGO_TARGET_${key}_LINKER=$compiler" "CC_${target//-/_}=$compiler" "AR_${target//-/_}=$bin/llvm-ar" \
    "$cargo" build --manifest-path "$project/Cargo.toml" --target "$target" --release
  mkdir -p "$output/$abi"
  cp "$project/target/$target/release/libptilo_ech.so" "$output/$abi/"
done
