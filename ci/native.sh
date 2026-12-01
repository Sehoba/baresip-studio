#!/usr/bin/env bash
set -euo pipefail
root=$(pwd)
cd libbaresip-android
# Match native APIs at the Android base commit.
sed -i '/patch -d re/i\	git -C re checkout bc5c60257358e1a541a5e0bee237df47ee79cbee\n\tgit -C baresip checkout 161e41857ed49accf69031d1d801d11b601ccd13' Makefile
make download-sources
make libbaresip NDK_PATH="$ANDROID_HOME/ndk/28.2.13676358" OUTPUT_DIR="$root/distribution" ANDROID_TARGET_ARCH=arm64-v8a
