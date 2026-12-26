"""Build one global modal sidebar; preserve QLM preferences and native dialogs."""
import importlib.util
from pathlib import Path
import sys
import xml.etree.ElementTree as ET
import zipfile

from compare_stv import canonical_graph

spec = importlib.util.spec_from_file_location(
    "gemstone_v2", Path(__file__).with_name("build-gemstone-proof-v2.py"))
v2 = importlib.util.module_from_spec(spec)
spec.loader.exec_module(v2)
NS = v2.NS


def build(archive, output):
    if output is not None and output.exists():
        raise ValueError("Refusing to overwrite a proof STV: " + str(output))
    result = v2.build(archive, None)
    host = v2.flat_widgets(result)
    with zipfile.ZipFile(archive) as bundle:
        original = ET.fromstring(bundle.read("SageTV7/Gemstone.xml"))
    native = v2.flat_widgets(original)

    def find(kind, name):
        matches = [key for key, (node, _) in host.items()
                   if key.startswith("MIGEM1-") and node.tag == NS + kind
                   and node.get("Name") == name]
        if len(matches) != 1:
            raise ValueError("Expected one sidebar widget: " + kind + " " + name)
        return matches[0]

    counter = 0

    def add(kind, name, children=(), properties=None):
        nonlocal counter
        counter += 1
        key = "MIGEM3-" + str(counter)
        node = ET.Element(NS + kind, {"Sym": key, "Name": name})
        for prop, value in (properties or {}).items():
            ET.SubElement(node, NS + prop).text = value
        host[key] = (node, list(children))
        return key

    def value(key, prop, text):
        node = host[key][0]
        child = node.find(NS + prop)
        if child is None:
            child = ET.SubElement(node, NS + prop)
        child.text = text

    for key, (node, _) in host.items():
        if not key.startswith("MIGEM1-"):
            continue
        node.set("Name", node.get("Name", "").replace("GemstoneSidebarV2", "GemstoneSidebarV3"))
        for prop in node:
            if prop.text:
                prop.text = prop.text.replace("GemstoneSidebarV2", "GemstoneSidebarV3")

    panel = find("Panel", "Modern Sidebar")
    close = find("Action", '"REM Close the sidebar and restore the main pane focus."')
    host[close][1][:] = [add("Action", "CloseOptionsMenu()")]
    destination = find("Conditional",
                       "mistv_GemstoneSidebarV3_nativeGroup(MiNativeMenu, MiSidebarDestination)")
    host[destination][0].tag = NS + "Action"
    host[destination][0].set("Name",
                            "mistv_GemstoneSidebarV3_activate(MiNativeMenu, MiSidebarDestination)")
    host[destination][1][:] = []
    icon_path = find("Action", 'If(MiSidebarIcon == null || MiSidebarIcon == "", '
                     'CreateFilePath(CreateFilePath(GetPathParentDirectory(GetCurrentSTVFile()), '
                     '"modern-v8-icons"), "circle-dot.png"), MiSidebarIcon)')
    host[icon_path][0].set("Name",
                          'CreateFilePath(CreateFilePath(GetPathParentDirectory(GetCurrentSTVFile()), '
                          '"modern-v8-icons"), MiSidebarIcon + ".png")')

    additions = [key for key in host["BASE-44343"][1] if key.startswith("MIGEM1-")]
    attributes = [key for key in additions if host[key][0].tag == NS + "Attribute"]
    for key in attributes:
        name = host[key][0].get("Name")
        if name == "MiNativeMenu":
            value(key, "Value", "mistv_GemstoneSidebarV3_create(GetUIComponentContext())")
        elif name == "MiSidebarExpanded":
            value(key, "Value", "true")
        elif name == "MiSidebarLevel":
            value(key, "Value", '"Root"')
    host["BASE-44343"][1][:] = native["BASE-44343"][1]

    home_close = add("Listener", "Home - Close miStageTV Sidebar", [close], {"ListenerEvent": "Home"})
    default_focus = add("Hook", "MenuNeedsDefaultFocus", [
        add("Action", 'SetFocusForVariable("MiSidebarNode", '
            'mistv_GemstoneSidebarV3_focus(MiNativeMenu))')])
    popup = add("OptionsMenu", "miStageTV Gemstone Sidebar",
                attributes + [panel, home_close, default_focus], {
                    "AnchorX": "0.0", "AnchorY": "0.0",
                    "AnchorPointX": "0.0", "AnchorPointY": "0.0",
                    "FixedWidth": "1.0", "FixedHeight": "1.0",
                    "IgnoreThemeProps": "true"})
    # The original global chain still owns forced-configuration/custom-STV guards.
    # QLM's single opening action now leads to our popup, regardless of its saved flag.
    host["JUSJOKEN-1009288"][1][:] = [popup]
    host["JUSJOKEN-1288524"][0].set("Name", "Gemstone_ADMutil_UseADM()")
    host["OPUS4A-174849"][1][:] = [add("Conditional", "!IsOptionsMenuOpen()", [
        add("Branch", "true", [popup])])]
    global_chain = list(host["OPUS4-90593"][1])
    host["OPUS4-90593"][1][:] = [add("Conditional", "!IsOptionsMenuOpen()", [
        add("Branch", "true", global_chain)])]

    # Show the replacement as read-only; leave the stored QLM preference untouched.
    host["JUSJOKEN-9973168"][0].set("Name", '"Replaced by miStageTV"')
    host["JUSJOKEN-6566708"][0].set("Name", "false")
    host["JUSJOKEN-6561700"][1][:] = [
        add("Action", '"miStageTV Sidebar replaces Quick Launch Menu"', [
            add("Text", "QLM replacement", properties={
                "WrapText": "true", "FixedWidth": "1.0", "FixedHeight": "0.09"})])]

    result = ET.Element(original.tag, original.attrib)
    numbers = {key: str(index + 1) for index, key in enumerate(host)}
    for key, (node, children) in host.items():
        node.set("ID", numbers[key])
        for child in children:
            ET.SubElement(node, host[child][0].tag, {"Ref": numbers[child]})
        result.append(node)
    before, after = canonical_graph(original), canonical_graph(result)
    changed = {key for key in before if before[key] != after[key]}
    expected = {"OPUS4A-174849", "OPUS4-90593", "JUSJOKEN-1009288", "JUSJOKEN-1288524",
                "JUSJOKEN-9973168", "JUSJOKEN-6566708", "JUSJOKEN-6561700"}
    if changed != expected or before.keys() - after.keys():
        raise ValueError("Unexpected native changes: " + repr(sorted(changed)))
    if any("ChangeUseQLM" in host[key][0].get("Name", "")
           for key in host["JUSJOKEN-6561700"][1]):
        raise ValueError("QLM mode remains editable")
    if output is None:
        return result
    ET.ElementTree(result).write(output, encoding="utf-8", xml_declaration=True)
    print("Protected global proof:", output)
    print("Native changes:", sorted(changed), "; added:", len(after) - len(before), "; removed: 0")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit("Usage: python tools/build-gemstone-proof-v3.py Gemstone1_0606.zip output.xml")
    build(Path(sys.argv[1]), Path(sys.argv[2]))
