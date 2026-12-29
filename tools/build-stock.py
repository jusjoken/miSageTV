"""Publish the common stock authoring STV without replaying prototype revisions."""
import argparse
from pathlib import Path

from stv_source import DEFAULT_SOURCE, read_source, read_version, rename_properties


def build(source, output, dashboard_runtime=51):
    if output.exists():
        raise ValueError("Refusing to overwrite a target STV: " + str(output))
    read_source(source)
    if dashboard_runtime not in (51, 61, 62, 63, 64, 65):
        raise ValueError("Unsupported dashboard runtime: " + str(dashboard_runtime))
    data = rename_properties(source.read_bytes().decode("utf-8")).encode("utf-8").replace(
        b"@MISAGETV_VERSION@", read_version().encode("ascii"))
    if dashboard_runtime != 51:
        runtime = str(dashboard_runtime).encode("ascii")
        data = data.replace(b"DashboardLayoutV51", b"DashboardLayoutV" + runtime).replace(
            b"DashboardV51", b"DashboardV" + runtime)
    with output.open("xb") as stream:
        stream.write(data)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    parser.add_argument("--source", type=Path, default=DEFAULT_SOURCE)
    parser.add_argument("--dashboard-runtime", type=int, choices=(51, 61, 62, 63, 64, 65), default=51)
    args = parser.parse_args()
    build(args.source, args.output, args.dashboard_runtime)
