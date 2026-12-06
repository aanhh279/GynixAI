#!/usr/bin/env bash
# Biên dịch lõi Rust cho Android → app/src/main/jniLibs. Cần: rustup, cargo-ndk, Android NDK (ANDROID_NDK_HOME).
set -euo pipefail
cd "$(dirname "$0")/core-rs"
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
cargo install cargo-ndk --locked
cargo test
cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -o ../app/src/main/jniLibs build --release
