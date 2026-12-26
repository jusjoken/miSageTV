"""Read the common authoring STV and preserve typed widget relationships."""
import copy
import re
from pathlib import Path
import xml.etree.ElementTree as ET

from compare_stv import canonical_graph

NS = "{urn:tv.sage/stv}"
ET.register_namespace("", NS[1:-1])
DEFAULT_SOURCE = Path(__file__).resolve().parents[1] / "ui" / "miSageTV.xml"
VERSION_FILE = DEFAULT_SOURCE.parent.parent / "VERSION"


def read_version():
    version = VERSION_FILE.read_text(encoding="ascii").strip()
    if not re.fullmatch(r"(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)", version):
        raise ValueError("VERSION must contain a numeric x.x.x release version")
    return version


def read_source(path):
    root = ET.parse(path).getroot()
    version = read_version()
    for node in root.iter(NS + "Attribute"):
        if node.get("Name") == "MiSageTVVersion":
            node.find(NS + "Value").text = '"' + version + '"'
    graph = canonical_graph(root)
    for symbol in ("MISTV3-1", "MISTV3-24"):
        if symbol not in graph:
            raise ValueError("Missing common authoring widget: " + symbol)
    return root


def flat_widgets(root):
    graph = canonical_graph(root)
    nodes = {node.get("Sym"): node for node in root.iter() if node.get("Sym")}
    result = {}
    for symbol, (kind, name, _, children) in graph.items():
        node = ET.Element(kind, {"Sym": symbol, "Name": name})
        for child in nodes[symbol]:
            if not child.get("Sym") and not child.get("Ref"):
                node.append(copy.deepcopy(child))
        result[symbol] = (node, list(children))
    return result


def widget_root(original, graph):
    result = ET.Element(original.tag, original.attrib)
    numbers = {key: str(index + 1) for index, key in enumerate(graph)}
    for key, (definition, children) in graph.items():
        node = copy.deepcopy(definition)
        node.set("ID", numbers[key])
        for child in children:
            if child not in graph:
                raise ValueError("Missing widget dependency: " + child)
            ET.SubElement(node, graph[child][0].tag, {"Ref": numbers[child]})
        result.append(node)
    canonical_graph(result)
    return result


def write_root(root, output):
    with output.open("xb") as stream:
        ET.ElementTree(root).write(stream, encoding="utf-8", xml_declaration=True)
