"""V7 refreshes live dynamic inventories and renders explicit empty states."""
import importlib.util
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

spec = importlib.util.spec_from_file_location(
    "gemstone_v5", Path(__file__).with_name("build-gemstone-proof-v5.py"))
v5 = importlib.util.module_from_spec(spec)
spec.loader.exec_module(v5)
NS = v5.v4.v3.NS


def build(archive, output):
    if output.exists():
        raise ValueError("Refusing to overwrite a proof STV")
    baseline = v5.build(archive, None)
    host = v5.v4.v3.v2.flat_widgets(baseline)
    for key, (node, _) in host.items():
        if not key.startswith("MIGEM"):
            continue
        node.set("Name", node.get("Name", "").replace("GemstoneSidebarV5", "GemstoneSidebarV7"))
        for child in node:
            if child.text:
                child.text = child.text.replace("GemstoneSidebarV5", "GemstoneSidebarV7")
    host["MIGEM4-1"][0].set("Name", "mistv_GemstoneSidebarV7_prepare(MiNativeMenu, MiSidebarNode)")
    host["MIGEM1-83"][0].set("Name",
        '!SetFocusForVariable(If(Size(MiSidebarItems) == 0, "MiSidebarBack", "MiSidebarNode"), '
        'If(Size(MiSidebarItems) == 0, true, GetElement(MiSidebarItems, 0)))')

    def add(key, kind, name, children=(), props=None):
        node = ET.Element(NS + kind, {"Sym": key, "Name": name})
        for prop, value in (props or {}).items():
            ET.SubElement(node, NS + prop).text = value
        host[key] = (node, list(children))
        return key

    back = add("MIGEM6-1", "Attribute", "MiSidebarBack", props={"Value": "true"})
    host["MIGEM1-29"][1].insert(0, back)
    text = add("MIGEM6-2", "Text", "", props={
        "FixedWidth": "1.0", "FixedHeight": "1.0", "WrapText": "true",
        "TextAlignment": "0.0", "ForegroundColor": "=MiText", "IgnoreThemeProps": "true"})
    action = add("MIGEM6-3", "Action",
                 "mistv_GemstoneSidebarV7_emptyText(MiNativeMenu, MiSidebarLevel)", [text])
    panel = add("MIGEM6-4", "Panel", "Sidebar Empty State", [action], {
        "AnchorX": "0.0", "AnchorY": "0.20", "AnchorPointX": "0.0", "AnchorPointY": "0.0",
        "FixedWidth": host["MIGEM1-58"][0].find(NS + "FixedWidth").text,
        "FixedHeight": "0.25", "IgnoreThemeProps": "true"})
    condition = add("MIGEM6-5", "Conditional", "Size(MiSidebarItems) == 0", [panel])
    host["MIGEM1-56"][1].insert(0, condition)
    result = ET.Element(baseline.tag, baseline.attrib)
    numbers = {key: str(index + 1) for index, key in enumerate(host)}
    for key, (node, children) in host.items():
        node.set("ID", numbers[key])
        for child in children:
            ET.SubElement(node, host[child][0].tag, {"Ref": numbers[child]})
        result.append(node)
    before, after = v5.v4.v3.canonical_graph(baseline), v5.v4.v3.canonical_graph(result)
    if any(before[key] != after[key] for key in before if not key.startswith("MIGEM")):
        raise ValueError("V7 changed a native widget outside the checked V5 graph")
    ET.ElementTree(result).write(output, encoding="utf-8", xml_declaration=True)
    print("V7 proof:", output, "; additional widgets: 5; additional native changes: 0")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit("Usage: v7.py Gemstone.zip output.xml")
    build(Path(sys.argv[1]), Path(sys.argv[2]))
