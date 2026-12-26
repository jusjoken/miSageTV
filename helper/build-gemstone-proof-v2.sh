#!/usr/bin/env bash
set -euo pipefail
if [ "$#" -ne 5 ]; then
    echo "Usage: bash helper/build-gemstone-proof-v2.sh sagetv scratch output.jar Gemstone.jar sagex-api.jar" >&2
    exit 2
fi
here=$(cd "$(dirname "$0")" && pwd)
scratch=$(realpath -m "$2")
output=$(realpath -m "$3")
java_bin="${JAVA_HOME:?Set JAVA_HOME to JDK 11}/bin"
if [ -e "$output" ]; then
    echo "Refusing to overwrite a proof helper" >&2
    exit 2
fi
mkdir -p "$scratch/classes" "$scratch/tests"
cp="$1/buildoutput/classes/java/main:$4:$5"
"$java_bin/javac" --release 8 -cp "$cp" -d "$scratch/classes" "$here/src/mistv/GemstoneSidebarV2.java"
"$java_bin/javac" --release 8 -cp "$scratch/classes:$cp" -d "$scratch/tests" "$here/test/mistv/GemstoneSidebarV2Test.java"
"$java_bin/java" -Djava.awt.headless=true -cp "$scratch/tests:$scratch/classes:$cp" mistv.GemstoneSidebarV2Test
"$java_bin/jar" cf "$output" -C "$scratch/classes" mistv
echo "Built Java 8-compatible Gemstone sidebar proof"
