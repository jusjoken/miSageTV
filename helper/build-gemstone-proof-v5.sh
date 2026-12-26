#!/usr/bin/env bash
set -euo pipefail
if [ "$#" -ne 10 ]; then
    echo "Usage: bash helper/build-gemstone-proof-v5.sh sagetv scratch output.jar Gemstone.jar sagex-api.jar v2.jar v3.jar v4.jar Gemstone.zip defaults.zip" >&2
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
mkdir -p "$scratch/lookup" "$scratch/classes/mistv" "$scratch/tests"
"$java_bin/javac" --release 8 -d "$scratch/lookup" \
    "$here/src/mistv/MenuIcons.java" "$here/../tools/GemstoneIconLookup.java"
python "$here/../tools/build-gemstone-icon-catalogue.py" "$9" "${10}" \
    "$scratch/lookup" "$java_bin/java" "$scratch/classes/mistv/gemstone-action-icons-v5.properties"
cp="$1/buildoutput/classes/java/main:$4:$5:$6:$7:$8"
"$java_bin/javac" --release 8 -cp "$cp" -d "$scratch/classes" "$here/src/mistv/GemstoneSidebarV5.java"
"$java_bin/javac" --release 8 -cp "$scratch/classes:$cp" -d "$scratch/tests" "$here/test/mistv/GemstoneSidebarV5Test.java"
"$java_bin/java" -Djava.awt.headless=true -cp "$scratch/tests:$scratch/classes:$scratch/lookup:$cp" mistv.GemstoneSidebarV5Test
"$java_bin/jar" cf "$output" -C "$scratch/classes" mistv
echo "Built Java 8-compatible V5 helper (requires V2/V3/V4)"
