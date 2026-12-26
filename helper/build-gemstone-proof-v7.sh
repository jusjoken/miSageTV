#!/usr/bin/env bash
set -euo pipefail
if [ "$#" -ne 9 ]; then
    echo "Usage: bash helper/build-gemstone-proof-v7.sh sagetv scratch output.jar Gemstone.jar sagex-api.jar v2.jar v3.jar v4.jar v5.jar" >&2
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
mkdir -p "$scratch/classes" "$scratch/tests" "$scratch/source/mistv"
# A private copy keeps package-private model types within the new helper's loader.
python - "$here/src/mistv/GemstoneSidebarV2.java" "$scratch/source/mistv/GemstoneSidebarV7Core.java" <<'PY'
from pathlib import Path
import sys
source, target = map(Path, sys.argv[1:])
target.write_text(source.read_text().replace("GemstoneSidebarV2", "GemstoneSidebarV7Core"))
PY
cp="$1/buildoutput/classes/java/main:$4:$5:$6:$7:$8:$9:$here/../modern-menu-v9.jar"
"$java_bin/javac" --release 8 -cp "$cp" -d "$scratch/classes" \
    "$scratch/source/mistv/GemstoneSidebarV7Core.java" "$here/src/mistv/GemstoneSidebarV7.java"
"$java_bin/javac" --release 8 -cp "$scratch/classes:$cp" -d "$scratch/tests" \
    "$here/test/mistv/GemstoneSidebarV7Test.java" "$here/test/mistv/GemstoneSidebarV7LoaderTest.java"
"$java_bin/java" -Djava.awt.headless=true -cp "$scratch/tests:$scratch/classes:$cp" mistv.GemstoneSidebarV7Test
"$java_bin/jar" cf "$output" -C "$scratch/classes" mistv
"$java_bin/java" -Djava.awt.headless=true -cp "$scratch/tests:$cp" mistv.GemstoneSidebarV7LoaderTest "$output"
echo "Built Java 8-compatible V7 helper with isolated model (requires V5 catalogue)"
