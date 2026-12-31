#!/usr/bin/env bash
# Builds the Rust code for Android as <out>/<abi>/libtweaker.so and libmeasure.so. The first
# is the engine: a program, but Android only unpacks files from an APK that are named like a
# library. The second is a real library, from ../measure, which the app loads.
# Usage: engine/build.sh <out> [abi...]
set -euo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")"
out=${1:?usage: build.sh <out> [abi...]}
shift
[[ $# -gt 0 ]] || set -- arm64-v8a armeabi-v7a x86 x86_64
api=26

# Android Studio starts without the shell's PATH.
PATH=$PATH:$HOME/.cargo/bin
# rustup reads rust-toolchain.toml only through its own cargo, and another install
# usually lacks the Android targets.
cargo=(cargo)
if command -v rustup >/dev/null; then cargo=(rustup run stable cargo); fi

ndk=${ANDROID_NDK:-${ANDROID_NDK_LATEST_HOME:-${ANDROID_NDK_HOME:-}}}
if [[ -z $ndk ]]; then
    for sdk in "${ANDROID_HOME:-}" "$HOME/Library/Android/sdk" "$HOME/Android/Sdk"; do
        [[ -n $sdk && -d $sdk/ndk ]] || continue
        ndk=$(find "$sdk/ndk" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -n 1)
        [[ -z $ndk ]] || break
    done
fi
bin=$(find "$ndk/toolchains/llvm/prebuilt" -mindepth 2 -maxdepth 2 -name bin 2>/dev/null | head -n 1)
[[ -n $bin ]] || { echo "error: Android NDK not found; install it or set ANDROID_NDK" >&2; exit 1; }

for abi; do
    case $abi in
        arm64-v8a) target=aarch64-linux-android ;;
        armeabi-v7a) target=armv7-linux-androideabi ;;
        x86) target=i686-linux-android ;;
        x86_64) target=x86_64-linux-android ;;
        *) echo "error: unknown ABI $abi" >&2; exit 1 ;;
    esac
    name=$(tr 'a-z-' 'A-Z_' <<<"$target")
    export "CARGO_TARGET_${name}_LINKER=$bin/${target/armv7-/armv7a-}$api-clang"
    # For phones with 16 KB memory pages.
    flags="-C link-arg=-Wl,-z,max-page-size=16384"
    # Every ABI gets all that its phones must have, and nothing more. Only for 32-bit ARM does Rust leave
    # out NEON, which every phone made for Android 5 or newer has.
    [[ $abi != armeabi-v7a ]] || flags+=" -C target-feature=+neon"
    export "CARGO_TARGET_${name}_RUSTFLAGS=$flags"
    # Only installs what is missing.
    [[ ${cargo[0]} != rustup ]] || rustup --quiet target add --toolchain stable "$target"
    "${cargo[@]}" build --release --locked --target "$target"
    (cd ../measure && "${cargo[@]}" build --release --locked --target "$target")
    mkdir -p "$out/$abi"
    cp "target/$target/release/tweaker" "$out/$abi/libtweaker.so"
    cp "../measure/target/$target/release/libmeasure.so" "$out/$abi/"
done
