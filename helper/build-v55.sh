#!/usr/bin/env bash
set -euo pipefail
if [ "$#" -lt 3 ] || [ "$#" -gt 4 ]; then
    echo "Usage: bash helper/build-v55.sh /path/to/sagetv /path/to/scratch /path/to/output.jar [review.png]" >&2
    exit 2
fi
scratch=$(realpath -m "$2")
output=$(realpath -m "$3")
here=$(cd "$(dirname "$0")" && pwd)
java_bin="${JAVA_HOME:?Set JAVA_HOME to JDK 11}/bin"
if [ -e "$output" ]; then
    echo "Refusing to overwrite existing V55 helper" >&2
    exit 2
fi
mkdir -p "$scratch/classes" "$scratch/tests"
cp="$1/buildoutput/classes/java/main"
"$java_bin/javac" --release 8 -cp "$cp" -d "$scratch/classes" "$here/src/mistv/SidebarArtworkV55.java"
"$java_bin/javac" --release 8 -cp "$scratch/classes:$cp" -d "$scratch/tests" "$here/test/mistv/SidebarArtworkV55Test.java"
"$java_bin/java" -Djava.awt.headless=true -cp "$scratch/tests:$scratch/classes:$cp" mistv.SidebarArtworkV55Test "${@:4}"
"$java_bin/jar" cf "$output" -C "$scratch/classes" mistv
echo "Built Java 8-compatible V55 sidebar artwork helper"
