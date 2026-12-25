from pathlib import Path
import sys
import xml.etree.ElementTree as ET


BASE = Path(__file__).resolve().parents[1]
NS = "{urn:tv.sage/stv}"
ET.register_namespace("", NS[1:-1])
target = Path(sys.argv[1]) if len(sys.argv) > 1 else BASE / "miStageTV-v58.xml"
if target.exists():
    raise SystemExit("Refusing to overwrite an existing STV: " + str(target))
root = ET.parse(BASE / "miStageTV-v57.xml").getroot()
widgets = {node.get("Sym"): node for node in root.iter() if node.get("Sym")}
parents = {child: parent for parent in root.iter() for child in parent}


def panel(number, name):
    node = ET.Element(NS + "Panel", {"Sym": f"MISTV58-{number}", "Name": name})
    ET.SubElement(node, NS + "IgnoreThemeProps").text = "true"
    return node


cell = widgets["MISTV17-154"]
condition = widgets["MISTV28-6"]
section = widgets["MISTV17-155"]
wrapper = panel(1, "Dashboard Section Cell")
for name in ("FixedWidth", "FixedHeight"):
    ET.SubElement(wrapper, NS + name).text = section.findtext(NS + name)
section.find(NS + "FixedHeight").text = "1.0"
cell.remove(condition)
wrapper.append(condition)
cell.append(wrapper)

for number, shape_sym, marker_sym in (
        (2, "MISTV28-24", "MISTV28-25"),
        (3, "MISTV28-43", "MISTV28-44")):
    shape = widgets[shape_sym]
    parent = parents[shape]
    wrapper = panel(number, shape.get("Name") + " component")
    for name, local in (("AnchorX", "0.0"), ("AnchorY", "0.0"),
                        ("AnchorPointX", "0.0"), ("AnchorPointY", "0.0"),
                        ("FixedWidth", "1.0"), ("FixedHeight", "1.0")):
        geometry = shape.find(NS + name)
        ET.SubElement(wrapper, NS + name).text = geometry.text
        geometry.text = local
    ET.SubElement(wrapper, NS + "MouseTransparency").text = "true"
    marker = widgets[marker_sym]
    shape.remove(marker)
    wrapper.append(marker)
    position = list(parent).index(shape)
    parent.remove(shape)
    wrapper.append(shape)
    parent.insert(position, wrapper)

target.write_text('<?xml version="1.0" encoding="UTF-8"?>\n' + ET.tostring(root, encoding="unicode"))
print(f"Created {target}: three native-import-compatible wrappers; section/scrollbar geometry retained")
