#!/usr/bin/env bash
# Build replacements for the vendored OpenSSL headers and four libcrypto archives.
set -euo pipefail

: "${ANDROID_NDK_ROOT:?Set ANDROID_NDK_ROOT to the Android NDK directory}"
output="${1:?Pass an output directory}"
mkdir -p "$output"
output="$(cd "$output" && pwd)"

version=4.1.1
sha256=cb6a1080edd2f71fd0cf785d57df479fe67998aa166151f407cb50e50db8fc62
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
archive="openssl-$version.tar.gz"
curl -fsSL "https://github.com/openssl/openssl/releases/download/openssl-$version/$archive" \
    -o "$work/$archive"
printf '%s  %s\n' "$sha256" "$work/$archive" | shasum -a 256 -c -
tar -xzf "$work/$archive" -C "$work"

for toolchain in "$ANDROID_NDK_ROOT"/toolchains/llvm/prebuilt/*; do
    if [[ -x "$toolchain/bin/clang" ]]; then
        export PATH="$toolchain/bin:$PATH"
        break
    fi
done

# Use the release date for OpenSSL's embedded build timestamp.
export SOURCE_DATE_EPOCH=1796083200
for pair in android-arm:armeabi-v7a android-arm64:arm64-v8a android-x86:x86 android-x86_64:x86_64; do
    target="${pair%:*}"
    abi="${pair#*:}"
    mkdir -p "$work/$abi" "$output/$abi/include/openssl"
    (
        cd "$work/$abi"
        "$work/openssl-$version/Configure" "$target" no-shared no-tests no-apps no-legacy no-dso \
            -D__ANDROID_API__=21
        make -j"${JOBS:-4}" build_libs
        cp libcrypto.a "$output/$abi/"
        cp include/openssl/configuration.h "$output/$abi/include/openssl/"
    )
done

# An out-of-tree build generates some headers and uses the others from the source.
mkdir -p "$output/include/openssl"
cp "$work/openssl-$version"/include/openssl/*.{h,H} "$output/include/openssl/"
cp "$work/x86_64"/include/openssl/*.h "$output/include/openssl/"
# OpenSSL's bignum word size and RC4 type are defined by the ABI header.
rm "$output/include/openssl/configuration.h"
