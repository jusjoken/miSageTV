from pathlib import Path
import sys
import xml.etree.ElementTree as ET


BASE = Path(__file__).resolve().parents[1]
NS = "{urn:tv.sage/stv}"
ET.register_namespace("", NS[1:-1])
target = Path(sys.argv[1]) if len(sys.argv) > 1 else BASE / "miStageTV-v57.xml"
if target.exists():
    raise SystemExit("Refusing to overwrite an existing STV: " + str(target))
root = ET.parse(BASE / "miStageTV-v56.xml").getroot()
widgets = {node.get("Sym"): node for node in root.iter() if node.get("Sym")}
guide = ET.Element(NS + "Conditional", {"Sym": "MISTV57-1", "Name": 'MiSidebarPage == "Guide"'})
for number, variable, hidden, visible in (
        (2, "MenuContentWidth", "1.0", "0.93"),
        (3, "MenuContentStartX", "0.0", "0.07")):
    expression = ('SetVariableForUIComponent(GetUIComponentForVariable("MiSidebar", true), '
                  f'"{variable}", If(GetProperty("mistagetv/hide_collapsed_sidebar", false), '
                  f'{hidden}, {visible}))')
    ET.SubElement(guide, NS + "Action", {"Sym": f"MISTV57-{number}", "Name": expression})
widgets["MISTV12-28"].insert(0, guide)
target.write_text('<?xml version="1.0" encoding="UTF-8"?>\n' + ET.tostring(root, encoding="unicode"))
print(f"Created {target}: refresh guide context geometry before resizing, preserving navigation")
