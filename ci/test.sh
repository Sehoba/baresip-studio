#!/usr/bin/env bash
set -eu
binary=$(mktemp)
trap 'rm -f "$binary"' EXIT
cc -std=c11 -Wall -Wextra -Werror -I app/src/main/cpp ci/test_pcm.c -o "$binary"
"$binary"
