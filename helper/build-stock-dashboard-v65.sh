#!/usr/bin/env bash
set -euo pipefail
if [ "$#" -ne 3 ]; then
    echo "Usage: bash helper/build-stock-dashboard-v65.sh sagetv scratch output.jar" >&2
    exit 2
fi
here=$(cd "$(dirname "$0")" && pwd)
scratch=$(realpath -m "$2")
output=$(realpath -m "$3")
java_bin="${JAVA_HOME:?Set JAVA_HOME to JDK 11}/bin"
if [ -e "$scratch" ] || [ -e "$output" ]; then
    echo "Refusing to overwrite scratch directory or output" >&2
    exit 2
fi
mkdir -p "$scratch/source/mistv" "$scratch/classes" "$scratch/tests"
python - "$here" "$scratch/source/mistv" <<'PY'
from pathlib import Path
import sys
here, target = map(Path, sys.argv[1:])
for name in ("DashboardV51", "PhoenixV51", "DashboardLayoutV51"):
    text = (here / "src/mistv" / (name + ".java")).read_text()
    text = text.replace("DashboardLayoutV51", "DashboardLayoutV65")
    text = text.replace("DashboardV51", "DashboardV65").replace("PhoenixV51", "PhoenixV65")
    (target / (name.replace("V51", "V65") + ".java")).write_text(text)
text = (here / "test/mistv/PhoenixV51Test.java").read_text()
text = text.replace("DashboardV51", "DashboardV65").replace("PhoenixV51", "PhoenixV65")
text = text.replace("DashboardV62", "DashboardV65")
(target / "PhoenixV65Test.java").write_text(text)
text = (here / "test/mistv/DashboardLayoutV51Test.java").read_text()
text = text.replace("DashboardLayoutV51", "DashboardLayoutV65").replace("DashboardV51", "DashboardV65")
(target / "DashboardLayoutV65Test.java").write_text(text)
PY
cp="$1/buildoutput/classes/java/main:$here/../modern-menu-v9.jar:$here/../modern-sidebar-v15.jar"
"$java_bin/javac" --release 8 -cp "$cp" -d "$scratch/classes" "$scratch/source/mistv/"{DashboardV65,PhoenixV65,DashboardLayoutV65}.java
"$java_bin/javac" --release 8 -cp "$scratch/classes:$cp" -d "$scratch/tests" \
    "$scratch/source/mistv/PhoenixV65Test.java" "$scratch/source/mistv/DashboardLayoutV65Test.java"
"$java_bin/java" -Djava.awt.headless=true -cp "$scratch/tests:$scratch/classes:$cp" mistv.PhoenixV65Test
"$java_bin/java" -Djava.awt.headless=true -cp "$scratch/tests:$scratch/classes:$cp" mistv.DashboardLayoutV65Test
"$java_bin/jar" cf "$output" -C "$scratch/classes" mistv
