#!/usr/bin/env bash
set -euo pipefail
if [ "$#" -ne 7 ]; then
    echo "Usage: bash helper/build-gemstone-proof-v4.sh sagetv scratch output.jar Gemstone.jar sagex-api.jar v2.jar v3.jar" >&2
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
cp="$1/buildoutput/classes/java/main:$4:$5:$6:$7"
"$java_bin/javac" --release 8 -cp "$cp" -d "$scratch/classes" "$here/src/mistv/GemstoneSidebarV4.java"
"$java_bin/javac" --release 8 -cp "$scratch/classes:$cp" -d "$scratch/tests" "$here/test/mistv/GemstoneSidebarV4Test.java"
"$java_bin/java" -Djava.awt.headless=true -cp "$scratch/tests:$scratch/classes:$cp" mistv.GemstoneSidebarV4Test
"$java_bin/jar" cf "$output" -C "$scratch/classes" mistv
echo "Built Java 8-compatible V4 helper (requires V2/V3)"
