"""V4 validates submenu rows before changing navigation state."""
import importlib.util
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

spec = importlib.util.spec_from_file_location(
    "gemstone_v3", Path(__file__).with_name("build-gemstone-proof-v3.py"))
v3 = importlib.util.module_from_spec(spec)
spec.loader.exec_module(v3)
NS = v3.NS


def build(archive, output):
    if output is not None and output.exists():
        raise ValueError("Refusing to overwrite a proof STV: " + str(output))
    baseline = v3.build(archive, None)
    host = v3.v2.flat_widgets(baseline)
    for key, (node, _) in host.items():
        if not key.startswith("MIGEM"):
            continue
        node.set("Name", node.get("Name", "").replace("GemstoneSidebarV3", "GemstoneSidebarV4"))
        for prop in node:
            if prop.text:
                prop.text = prop.text.replace("GemstoneSidebarV3", "GemstoneSidebarV4")

    levels = [key for key, (node, _) in host.items()
              if key.startswith("MIGEM") and node.get("Name") == "MiSidebarLevel = MiSidebarNode"]
    if len(levels) != 1:
        raise ValueError("Expected one inline submenu transition")
    level = levels[0]
    prepared = "MIGEM4-1"
    for _, children in host.values():
        children[:] = [prepared if child == level else child for child in children]
    host[prepared] = (ET.Element(NS + "Action", {"Sym": prepared,
        "Name": "mistv_GemstoneSidebarV4_nodes(MiNativeMenu, MiSidebarNode)"}), [level])

    result = ET.Element(baseline.tag, baseline.attrib)
    numbers = {key: str(index + 1) for index, key in enumerate(host)}
    for key, (node, children) in host.items():
        node.set("ID", numbers[key])
        for child in children:
            ET.SubElement(node, host[child][0].tag, {"Ref": numbers[child]})
        result.append(node)
    before, after = v3.canonical_graph(baseline), v3.canonical_graph(result)
    if any(before[key] != after[key] for key in before if not key.startswith("MIGEM")):
        raise ValueError("V4 changed a native widget outside V3's checked routing changes")
    if output is None:
        return result
    ET.ElementTree(result).write(output, encoding="utf-8", xml_declaration=True)
    print("Protected V4 proof:", output, "; additional widgets: 1; additional native changes: 0")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit("Usage: python tools/build-gemstone-proof-v4.py Gemstone1_0606.zip output.xml")
    build(Path(sys.argv[1]), Path(sys.argv[2]))
