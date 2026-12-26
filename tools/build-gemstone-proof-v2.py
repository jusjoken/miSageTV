"""Build a separate Gemstone main-menu sidebar proof, never a stock STVi."""
import copy
import hashlib
from pathlib import Path
import sys
import xml.etree.ElementTree as ET
import zipfile

from compare_stv import canonical_graph

NS = "{urn:tv.sage/stv}"
ET.register_namespace("", NS[1:-1])
PROJECT = Path(__file__).resolve().parent.parent


def flat_widgets(root):
    ids = {node.get("ID"): node.get("Sym") for node in root.iter()
           if node.get("Sym") and node.get("ID")}
    result = {}
    for node in root.iter():
        symbol = node.get("Sym")
        if not symbol:
            continue
        value = ET.Element(node.tag, {"Sym": symbol, "Name": node.get("Name", "")})
        children = []
        for child in node:
            target = child.get("Sym") or ids.get(child.get("Ref"))
            if target:
                children.append(target)
            else:
                value.append(copy.deepcopy(child))
        result[symbol] = (value, children)
    return result


def build(archive, output):
    if output is not None and output.exists():
        raise ValueError("Refusing to overwrite a proof STV: " + str(output))
    if hashlib.sha256(archive.read_bytes()).hexdigest() != (
            "c1b2974e0a2029b4507e60f7694781ed77391d588be43df17abf987cc11446da"):
        raise ValueError("Expected the verified official Gemstone 1.0606 package")
    with zipfile.ZipFile(archive) as bundle:
        original = ET.fromstring(bundle.read("SageTV7/Gemstone.xml"))
    stock = ET.parse(PROJECT / "miStageTV-v58.xml").getroot()
    source, host = flat_widgets(stock), flat_widgets(original)

    def name(symbol, value):
        source[symbol][0].set("Name", value)

    def prop(symbol, key, value):
        node = source[symbol][0]
        element = node.find(NS + key)
        if element is None:
            element = ET.SubElement(node, NS + key)
        element.text = value

    name("MISTV7-42", "MiSidebarItems = mistv_GemstoneSidebarV2_nodes(MiNativeMenu, MiSidebarLevel)")
    name("MISTV5-38", "mistv_GemstoneSidebarV2_text(MiNativeMenu, MiSidebarNode)")
    name("MISTV5-11", "MiSidebarLevel = mistv_GemstoneSidebarV2_parent(MiNativeMenu, MiSidebarLevel)")
    name("MISTV5-17", "mistv_GemstoneSidebarV2_heading(MiNativeMenu, MiSidebarLevel)")
    prop("MISTV5-37", "Value", "mistv_GemstoneSidebarV2_group(MiNativeMenu, MiSidebarNode)")
    prop("MISTV6-22", "Value", "mistv_GemstoneSidebarV2_icon(MiNativeMenu, MiSidebarNode)")
    name("MISTV6-23", 'If(MiSidebarIcon == null || MiSidebarIcon == "", '
         'CreateFilePath(CreateFilePath(GetPathParentDirectory(GetCurrentSTVFile()), '
         '"modern-v8-icons"), "circle-dot.png"), MiSidebarIcon)')
    name("MISTV4-12", '!SetFocusForVariable("MiSidebarNode", '
         'mistv_GemstoneSidebarV2_focus(MiNativeMenu))')
    name("MISTV4-30", '!SetFocusForVariable("MenuItem", '
         'mistv_GemstoneSidebarV2_nativeId(MiNativeMenu, mistv_GemstoneSidebarV2_focus(MiNativeMenu)))')
    prop("MISTV4-3", "Value", '"Classic Home"')
    prop("MISTV3-24", "FixedWidth", "=If(MiSidebarExpanded, 0.32 + MiSidebarEdgeWidth, 0.0)")
    prop("MISTV3-24", "ZOffset", "999")
    name("MISTV56-1", "MiSidebarExpanded")

    # Stock destinations would pull unrelated stock menus into the Gemstone host.
    name("MISTV5-48", 'mistv_GemstoneSidebarV2_nativeGroup(MiNativeMenu, MiSidebarDestination)')
    source["MISTV5-48"][1][:] = []
    for symbol, (node, _) in source.items():
        value = node.get("Name", "")
        if node.tag == NS + "Conditional" and "SetFocusForVariable" in value:
            value = value.replace(
                'mistv_DashboardV51_sidebarFocusKey(MiNativeMenu, MiSidebarPage)',
                'mistv_GemstoneSidebarV2_focus(MiNativeMenu)')
            node.set("Name", value)

    roots = ["MISTV3-24", "MISTV4-7", "MISTV4-26", "MISTV4-1", "MISTV4-2",
             "MISTV5-1", "MISTV7-34", "MISTV6-2", "MISTV6-5", "MISTV6-8",
             "MISTV6-9", "MISTV52-1", "MISTV4-3"]
    required = {}

    def visit(symbol):
        if symbol in required:
            return
        if not symbol.startswith("MISTV"):
            if symbol not in host or source[symbol][0].tag != host[symbol][0].tag:
                raise ValueError("Missing native Gemstone dependency: " + symbol)
            return
        node, children = source[symbol]
        if node.tag in (NS + "Menu", NS + "OptionsMenu"):
            raise ValueError("Unexpected stock menu dependency: " + symbol)
        required[symbol] = (copy.deepcopy(node), list(children))
        for child in children:
            visit(child)

    for symbol in roots:
        visit(symbol)
    translation = {symbol: "MIGEM1-" + str(index + 1)
                   for index, symbol in enumerate(required)}
    for old, (node, children) in required.items():
        node.set("Sym", translation[old])
        host[translation[old]] = (node, [translation.get(child, child) for child in children])

    counter = len(required)

    def add(kind, value, children=()):
        nonlocal counter
        counter += 1
        symbol = "MIGEM1-" + str(counter)
        host[symbol] = (ET.Element(NS + kind, {"Sym": symbol, "Name": value}), list(children))
        return symbol

    destination = translation["MISTV5-48"]
    native_action = add("Action", 'SageCommand("Select")')
    native_error = add("Action", 'DebugLog("miStageTV Gemstone proof: native menu item focus failed")')
    focus = add("Conditional", 'SetFocusForVariable("MenuItem", '
                'mistv_GemstoneSidebarV2_nativeId(MiNativeMenu, MiSidebarDestination))',
                [add("Branch", "true", [native_action]), add("Branch", "else", [native_error])])
    execute = add("Action", "mistv_GemstoneSidebarV2_activate(MiNativeMenu, MiSidebarDestination)")
    host[destination][1].extend([add("Branch", "true", [focus]), add("Branch", "else", [execute])])

    open_sidebar = translation["MISTV4-7"]
    discover = add("Action", "MiNativeMenu = mistv_GemstoneSidebarV2_create(GetUIComponentContext())")
    host[open_sidebar][1].insert(0, discover)
    home = "OPUS4A-174849"
    toggle = add("Conditional", "MiSidebarExpanded", [
        add("Branch", "true", [translation["MISTV4-26"]]),
        add("Branch", "else", [open_sidebar])])
    host[home][1][:] = [toggle]
    host["BASE-44343"][1].extend(translation[symbol] for symbol in roots if symbol
                                not in ("MISTV4-7", "MISTV4-26"))

    # Declaring all definitions preserves even the detached native Home action chain.
    result = ET.Element(original.tag, original.attrib)
    numbers = {symbol: str(index + 1) for index, symbol in enumerate(host)}
    for symbol, (node, children) in host.items():
        node.set("ID", numbers[symbol])
        for child in children:
            ET.SubElement(node, host[child][0].tag, {"Ref": numbers[child]})
        result.append(node)
    before, after = canonical_graph(original), canonical_graph(result)
    changed = {symbol for symbol in before if before[symbol] != after[symbol]}
    if changed != {"BASE-44343", home} or before.keys() - after.keys():
        raise ValueError("Unexpected changes to native Gemstone: count=" + str(len(changed))
                         + " first=" + repr(sorted(changed)[:10]))
    for symbol in translation.values():
        node = host[symbol][0]
        expressions = [node.get("Name", "")] + [child.text or "" for child in node if not child.get("Ref")]
        if any("mistv_DashboardV51" in value or "mistv_SidebarV15" in value
               or "mistv_ShellV9" in value
               or "mistv_MenuModel" in value for value in expressions):
            raise ValueError("Unadapted stock sidebar expression: " + symbol + " " + repr(expressions))
    if output is None:
        return result
    ET.ElementTree(result).write(output, encoding="utf-8", xml_declaration=True)
    print("Protected proof:", output)
    print("Native Gemstone changes:", sorted(changed),
          "; added widgets:", len(after) - len(before), "; removed: 0")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit("Usage: python tools/build-gemstone-proof-v2.py Gemstone1_0606.zip output.xml")
    build(Path(sys.argv[1]), Path(sys.argv[2]))
