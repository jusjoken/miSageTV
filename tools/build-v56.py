from pathlib import Path
import sys
import xml.etree.ElementTree as ET


BASE = Path(__file__).resolve().parents[1]
NS = "{urn:tv.sage/stv}"
ET.register_namespace("", NS[1:-1])
target = Path(sys.argv[1]) if len(sys.argv) > 1 else BASE / "miStageTV-v56.xml"
if target.exists():
    raise SystemExit("Refusing to overwrite an existing STV: " + str(target))
root = ET.parse(BASE / "SageTV7-modern-prototype-v55.xml").getroot()
widgets = {node.get("Sym"): node for node in root.iter() if node.get("Sym")}
parents = {child: parent for parent in root.iter() for child in parent}
hide = 'GetProperty("mistagetv/hide_collapsed_sidebar", false)'


def new(kind, sym, name):
    return ET.Element(NS + kind, {"Sym": "MISTV56-" + str(sym), "Name": name})


def prop(widget, name, value):
    widget.find(NS + name).text = value


home = widgets["MISTV4-6"]
opening = widgets["MISTV4-7"]
home.remove(opening)
toggle = new("Conditional", 2, "MiSidebarExpanded")
closing = new("Branch", 3, "true")
ET.SubElement(closing, NS + "Action", {"Ref": "900064", "Name": "Close sidebar and restore content focus"})
toggle.append(closing)
otherwise = new("Branch", 4, "else")
otherwise.append(opening)
toggle.append(otherwise)
home.append(toggle)
widgets["MISTV4-4"].set("Name", "Home - Toggle Sidebar")

sidebar = widgets["MISTV3-24"]
prop(sidebar, "FixedWidth",
     "=If(MiSidebarExpanded, 0.32 + MiSidebarEdgeWidth, If(" + hide + ", 0.0, 0.05 + MiSidebarEdgeWidth))")
visible = new("Conditional", 1, "MiSidebarExpanded || !" + hide)
for child in list(sidebar):
    if child.tag in {NS + kind for kind in ("Panel", "Item", "Conditional", "Action")}:
        sidebar.remove(child)
        visible.append(child)
sidebar.append(visible)

panes = [node for node in root.iter(NS + "Panel")
         if any(child.tag == NS + "Attribute"
                and (child.get("ID") == "900066" or child.get("Ref") == "900066")
                for child in node)]
for pane in panes:
    for field, hidden in (("AnchorX", "0.0"), ("FixedWidth", "1.0")):
        node = pane.find(NS + field)
        if node is not None and "MiSidebarEdgeWidth" in (node.text or ""):
            node.text = "=If(" + hide + ", " + hidden + ", " + node.text[1:] + ")"
for field, hidden in (("AnchorX", "0.0"), ("FixedWidth", "1.0")):
    node = widgets["BASE-86630"].find(NS + field)
    node.text = "=If(" + hide + ", " + hidden + ", " + node.text[1:] + ")"
for sym, hidden, visible_value in (("MISTV3-50", "1.0", "0.93"), ("MISTV3-51", "0.0", "0.07")):
    prop(widgets[sym], "Value", "If(" + hide + ", " + hidden + ", " + visible_value + ")")

settings = widgets["MISTV12-4"]
parent = parents[settings]
parent.insert(list(parent).index(settings),
              new("Action", 9, "MiSidebarOptionsOriginalHidden = " + hide))
widgets["MISTV12-12"].set("Name", 'CreateArray("Navigation", "Hide Collapsed Sidebar")')
prop(widgets["MISTV12-13"], "NumRows", "2")
prop(widgets["MISTV12-13"], "FixedHeight", "0.15")
widgets["MISTV12-17"].set("Name",
    'If(MiSidebarOption == "Navigation", "Navigation: " + GetProperty("modern_stv/sidebar_navigation", "Static"), '
    '"Hide Collapsed Sidebar: " + If(' + hide + ', "Yes", "No"))')
widgets["MISTV12-10"].set("Name", '"Hide Collapsed Sidebar removes the rail; Home still opens it."')
setting_conditional = widgets["MISTV12-19"]
hidden_branch = new("Branch", 10, "else")
hidden_branch.append(new("Action", 5, 'SetProperty("mistagetv/hide_collapsed_sidebar", !' + hide + ')'))
hidden_branch.append(new("Action", 6, 'RefreshArea("Sidebar Settings")'))
focus = new("Conditional", 7, '!SetFocusForVariable("MiSidebarOption", "Hide Collapsed Sidebar")')
focus.append(new("Action", 8, 'DebugLog("miStageTV: unable to restore hidden-sidebar setting focus")'))
hidden_branch.append(focus)
setting_conditional.remove(widgets["MISTV12-25"])
setting_conditional.append(hidden_branch)
widgets["MISTV17-1"].append(widgets["MISTV12-26"])
widgets["MISTV12-28"].set("Name", widgets["MISTV12-28"].get("Name") +
                            " || " + hide + " != MiSidebarOptionsOriginalHidden")
widgets["MISTV12-29"].set("Name", "Refresh()")
widgets["MISTV12-30"].set("Name",
    '!If(' + hide + ', SetFocusToUIComponent(MiLastContentFocus) || SetFocusForVariable("MiContent", true), '
    'SetFocusForVariable("MiSidebarNode", "Home"))')
widgets["MISTV12-6"].set("Name", '"miStageTV Sidebar Options"')
widgets["MISTV17-59"].set("Name", '"miStageTV Settings"')
widgets["MISTV5-38"].set("Name",
    'If(MiSidebarNode == "Home", "Dashboard", mistv_DashboardV51_text(MiNativeMenu, MiSidebarNode))')
titles = [node for node in root.iter(NS + "Text") if node.get("Name") == "Dashboard"]
assert len(titles) == 1, "Expected one dashboard title"
titles[0].set("Name", "miStageTV")
target.write_text('<?xml version="1.0" encoding="UTF-8"?>\n' + ET.tostring(root, encoding="unicode"))
print(f"Created {target}: miStageTV branding, persistent hidden sidebar, Home toggle; {len(panes)} content panes")
