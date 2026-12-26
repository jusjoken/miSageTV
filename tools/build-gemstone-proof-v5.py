"""V5 changes only versioned sidebar helper references."""
import importlib.util
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

spec = importlib.util.spec_from_file_location(
    "gemstone_v4", Path(__file__).with_name("build-gemstone-proof-v4.py"))
v4 = importlib.util.module_from_spec(spec)
spec.loader.exec_module(v4)


def build(archive, output):
    if output is not None and output.exists():
        raise ValueError("Refusing to overwrite a proof STV")
    root = v4.build(archive, None)
    before = v4.v3.canonical_graph(root)
    for node in root:
        if not node.get("Sym", "").startswith("MIGEM"):
            continue
        node.set("Name", node.get("Name", "").replace("GemstoneSidebarV4", "GemstoneSidebarV5"))
        for child in node:
            if child.text:
                child.text = child.text.replace("GemstoneSidebarV4", "GemstoneSidebarV5")
    after = v4.v3.canonical_graph(root)
    if before.keys() != after.keys() or any(
            before[key] != after[key] for key in before if not key.startswith("MIGEM")):
        raise ValueError("V5 changed the protected native graph")
    if output is None:
        return root
    ET.ElementTree(root).write(output, encoding="utf-8", xml_declaration=True)
    print("V5 proof:", output, "; additional native changes/widgets: 0")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit("Usage: v5.py Gemstone.zip output.xml")
    build(Path(sys.argv[1]), Path(sys.argv[2]))
