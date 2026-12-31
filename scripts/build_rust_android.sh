#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
NDK="${ANDROID_NDK_HOME:-${ANDROID_HOME:-/opt/android-sdk}/ndk/27.3.13750724}"
TOOLCHAIN="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"
JNILIBS="$ROOT/android-app/app/src/main/jniLibs"

mkdir -p "$JNILIBS/arm64-v8a" "$JNILIBS/x86_64"

echo "Running Rust core unit tests..."
cargo test --manifest-path "$ROOT/rust-core/Cargo.toml"

# 16 KB ELF LOAD segment alignment required for Android 15/16 devices with 16 KB pages.
export RUSTFLAGS="${RUSTFLAGS:-} -C link-arg=-Wl,-z,max-page-size=16384"

echo "Building libmxvrx_core.so for arm64-v8a (16KB page aligned)..."
CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$TOOLCHAIN/aarch64-linux-android26-clang" \
CC_aarch64_linux_android="$TOOLCHAIN/aarch64-linux-android26-clang" \
AR_aarch64_linux_android=$TOOLCHAIN/llvm-ar \
cargo build --release --target aarch64-linux-android --manifest-path "$ROOT/rust-core/Cargo.toml"

echo "Building libmxvrx_core.so for x86_64 (16KB page aligned)..."
CARGO_TARGET_X86_64_LINUX_ANDROID_LINKER="$TOOLCHAIN/x86_64-linux-android26-clang" \
CC_x86_64_linux_android="$TOOLCHAIN/x86_64-linux-android26-clang" \
AR_x86_64_linux_android=$TOOLCHAIN/llvm-ar \
cargo build --release --target x86_64-linux-android --manifest-path "$ROOT/rust-core/Cargo.toml"

cp "$ROOT/rust-core/target/aarch64-linux-android/release/libmxvrx_core.so" "$JNILIBS/arm64-v8a/"
cp "$ROOT/rust-core/target/x86_64-linux-android/release/libmxvrx_core.so" "$JNILIBS/x86_64/"
echo "Done:"
ls -lh "$JNILIBS"/*/*.so
"$TOOLCHAIN/llvm-readelf" -l "$JNILIBS/arm64-v8a/libmxvrx_core.so" | grep -A 0 "LOAD"
