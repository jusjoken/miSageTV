#!/usr/bin/env bash
set -euo pipefail
if [ "$#" -ne 4 ]; then
    echo "Usage: build-gemstone-dashboard-v8.sh sagetv scratch output.jar v7.jar" >&2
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
mkdir -p "$scratch/source/mistv" "$scratch/classes" "$scratch/tests"
python - "$here/src/mistv" "$scratch/source/mistv" <<'PY'
from pathlib import Path
import sys
source, target = map(Path, sys.argv[1:])
for name in ("DashboardV51", "PhoenixV51", "DashboardLayoutV51",
             "GemstoneSidebarV8", "GemstoneRailV9", "GemstoneShortcutsV1"):
    text = (source / (name + ".java")).read_text()
    for before, after in (("DashboardLayoutV51", "DashboardLayoutV66"),
                          ("DashboardV51", "DashboardV66"), ("PhoenixV51", "PhoenixV66"),
                          ("GemstoneSidebarV8", "GemstoneSidebarV11"),
                          ("GemstoneRailV9", "GemstoneRailV12")):
        text = text.replace(before, after)
    runtime = {"GemstoneSidebarV8": "GemstoneSidebarV11", "GemstoneRailV9": "GemstoneRailV12"}
    (target / (runtime.get(name, name.replace("V51", "V66")) + ".java")).write_text(text)
for name in ("PhoenixV51Test", "DashboardLayoutV51Test", "GemstoneSidebarV8Test"):
    test = source.parent.parent / ("test/mistv/" + name + ".java")
    text = test.read_text().replace("DashboardV51", "DashboardV66").replace("PhoenixV51", "PhoenixV66")
    text = text.replace("DashboardLayoutV51", "DashboardLayoutV66")
    text = text.replace("DashboardV62", "DashboardV66").replace("GemstoneSidebarV8", "GemstoneSidebarV11")
    (target / (name.replace("V51", "V66").replace("V8", "V11") + ".java")).write_text(text)
PY
cp="$1/buildoutput/classes/java/main:$here/../modern-menu-v9.jar:$here/../modern-dashboard-v51.jar:$here/../modern-sidebar-v15.jar:$here/../modern-sidebar-v14.jar:$4"
"$java_bin/javac" --release 8 -cp "$cp" -d "$scratch/classes" \
    "$scratch/source/mistv/DashboardV66.java" "$scratch/source/mistv/PhoenixV66.java" \
    "$scratch/source/mistv/DashboardLayoutV66.java" "$scratch/source/mistv/GemstoneSidebarV11.java" \
    "$scratch/source/mistv/GemstoneRailV12.java" "$scratch/source/mistv/GemstoneShortcutsV1.java"
"$java_bin/javac" --release 8 -cp "$scratch/classes:$cp" -d "$scratch/tests" \
    "$scratch/source/mistv/GemstoneSidebarV11Test.java" "$scratch/source/mistv/PhoenixV66Test.java" \
    "$scratch/source/mistv/DashboardLayoutV66Test.java"
"$java_bin/java" -Djava.awt.headless=true -cp "$scratch/tests:$scratch/classes:$cp" mistv.DashboardLayoutV66Test
"$java_bin/java" -Djava.awt.headless=true -cp "$scratch/tests:$scratch/classes:$cp" mistv.GemstoneSidebarV11Test
"$java_bin/java" -Djava.awt.headless=true -cp "$scratch/tests:$scratch/classes:$cp" mistv.PhoenixV66Test
"$java_bin/jar" cf "$output" -C "$scratch/classes" mistv
echo "Built isolated Java 8-compatible dashboard helper"
