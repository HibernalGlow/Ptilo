#!/usr/bin/env bash
# Builds only the isolated arm64 FOSS QA app. No release or legacy app is overwritten.
set -euo pipefail
cd "$(dirname "$0")/../.."
repo=$PWD
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
if [[ -z $sdk && -f local.properties ]]; then
    sdk=$(sed -n 's/^sdk\.dir=//p' local.properties)
fi
: "${sdk:?Set ANDROID_HOME to an installed Android SDK}"
export ANDROID_HOME="$sdk"

ndk=${ANDROID_NDK_HOME:-$sdk/ndk/29.0.14206865}
case $(uname -s) in
    Darwin) host_tag=darwin-x86_64 ;;
    Linux) host_tag=linux-x86_64 ;;
    *) echo 'Use an Android NDK on macOS or Linux' >&2; exit 1 ;;
esac
llvm=$ndk/toolchains/llvm/prebuilt/$host_tag/bin
clang=$llvm/aarch64-linux-android26-clang
[[ -x $clang ]] || { echo "Android NDK toolchain not found: $clang" >&2; exit 1; }

if [[ -d /Volumes/BOX ]]; then
    export CARGO_TARGET_DIR=${CARGO_TARGET_DIR:-/Volumes/BOX/rossi-target}
else
    export CARGO_TARGET_DIR=${CARGO_TARGET_DIR:-$repo/rust/target}
fi
output=${PTILO_ANDROID_QA_OUTPUT:-$CARGO_TARGET_DIR/ptilo-android-qa}
mkdir -p "$output"
output=$(cd "$output" && pwd)
staging=$output/jniLibs
mkdir -p "$staging/arm64-v8a"

# This is the upstream Android companion to the verifier version in Cargo.lock.
verifier=$output/rustls-platform-verifier-0.2.0.aar
verifier_sha=aa021794230fbc2f0be355999e2cf67398dd563de066a2e17001ffbd0b69101b
if [[ ! -f $verifier ]]; then
    url=https://raw.githubusercontent.com/rustls/rustls-platform-verifier/1aa691352a5e0c215210dfc9a3c2f2078639dc91/android-release-support/maven/org/rustls/rustls-platform-verifier/0.2.0/rustls-platform-verifier-0.2.0.aar
    tmp=$(mktemp "$output/verifier.XXXXXX")
    trap 'rm -f "$tmp"' EXIT
    curl --fail --silent --show-error --location --retry 2 "$url" --output "$tmp"
    echo "$verifier_sha  $tmp" | shasum -a 256 -c -
    mv "$tmp" "$verifier"
    trap - EXIT
fi
echo "$verifier_sha  $verifier" | shasum -a 256 -c -

# Use the rustup sysroot that has the Android standard library even if Homebrew shadows rustc.
export RUSTC="$(rustup which rustc)"
export PATH="$(dirname "$RUSTC"):$PATH"
export RUSTC_WRAPPER=""
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$clang"
export CC_aarch64_linux_android="$clang" CXX_aarch64_linux_android="$clang++"
export AR_aarch64_linux_android="$llvm/llvm-ar"
cargo build --manifest-path rust/Cargo.toml --locked --release --target aarch64-linux-android -p ptilo-uniffi
cp "$CARGO_TARGET_DIR/aarch64-linux-android/release/libptilo_uniffi.so" "$staging/arm64-v8a/"

./gradlew --console=plain -PptiloRustStrictQa=true "-PptiloRustQaJniDir=$staging" \
    "-PptiloRustQaTlsVerifier=$verifier" :androidApp:assembleFossDebug "$@"
input=androidApp/build/outputs/apk/foss/debug/androidApp-foss-debug.apk
unzip -t "$input" lib/arm64-v8a/libptilo_uniffi.so
cp "$input" "$output/ptilo-foss-rust-strict.apk"
echo "Rust QA APK: $output/ptilo-foss-rust-strict.apk"
