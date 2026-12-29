#!/usr/bin/env bash
set -euo pipefail
if [ "$#" -lt 4 ] || [ "$#" -gt 5 ]; then
    echo "Usage: bash tools/export-stvi.sh /path/to/sagetv updated.xml output.stvi.xml /path/to/new-scratch [base.xml]" >&2
    exit 2
fi
core=$(realpath "$1")
updated=$(realpath "$2")
output=$(realpath -m "$3")
scratch=$(realpath -m "$4")
base=$(realpath "${5:-$core/stvs/SageTV7/SageTV7.xml}")
here=$(cd "$(dirname "$0")" && pwd)
java_bin="${JAVA_HOME:?Set JAVA_HOME to JDK 11}/bin"
if [ -e "$output" ] || [ -e "$scratch" ]; then
    echo "Refusing to overwrite output or scratch directory" >&2
    exit 2
fi
cp="$core/buildoutput/classes/java/main:$core/buildoutput/classes/java/test"
cp="$cp:$core/third_party/Lucene/lucene-core-3.6.0.jar"
cp="$cp:$core/third_party/JCIFS/jcifs-1.1.6.jar"
cp="$cp:$core/third_party/UPnPLib/sbbi-upnplib-1.0.3.jar:$core/third_party/Oracle/vecmath.jar"
python "$here/build-stvi-tool.py" "$core" "$scratch/source/sage/MiStageTVSTViTool.java"
mkdir -p "$scratch/classes" "$scratch/runtime"
"$java_bin/javac" --release 8 -cp "$cp" -d "$scratch/classes" "$scratch/source/sage/MiStageTVSTViTool.java"
(
    cd "$scratch/runtime"
    "$java_bin/java" -Xmx1024m -cp "$scratch/classes:$cp" sage.MiStageTVSTViTool \
        "$base" "$updated" "$output"
)
test -s "$output"
