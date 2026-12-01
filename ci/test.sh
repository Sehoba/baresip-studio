#!/usr/bin/env bash
set -eu
binary=$(mktemp)
trap 'rm -f "$binary"' EXIT
cc -std=c11 -Wall -Wextra -Werror -I app/src/main/cpp ci/test_pcm.c -o "$binary"
"$binary"
classes=$(mktemp -d)
trap 'rm -f "$binary"; rm -rf "$classes"' EXIT
java -m jdk.compiler/com.sun.tools.javac.Main -d "$classes" app/src/main/java/com/tutpro/baresip/StudioRules.java ci/StudioRulesTest.java
java -ea -cp "$classes" com.tutpro.baresip.StudioRulesTest
