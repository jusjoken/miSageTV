import sys
import xml.etree.ElementTree as ET


def canonical_graph(root):
    widgets = {}
    ids = {}
    for node in root.iter():
        symbol = node.get("Sym")
        if symbol:
            if symbol in widgets:
                raise ValueError("Duplicate widget symbol: " + symbol)
            widgets[symbol] = node
            identifier = node.get("ID")
            if identifier:
                if identifier in ids:
                    raise ValueError("Duplicate widget ID: " + identifier)
                ids[identifier] = symbol
    graph = {}
    for symbol, node in widgets.items():
        properties = {}
        children = []
        for child in node:
            if child.get("Sym"):
                children.append(child.get("Sym"))
            elif child.get("Ref"):
                reference = child.get("Ref")
                if reference not in ids:
                    raise ValueError("Unresolved widget reference: " + reference)
                target = widgets[ids[reference]]
                if target.tag != child.tag:
                    raise ValueError("Incorrect widget reference type: " + reference)
                children.append(ids[reference])
            elif child.text:
                properties[child.tag] = child.text
        graph[symbol] = (node.tag, node.get("Name", ""),
                         tuple(sorted(properties.items())), tuple(children))
    return graph


def main():
    first, second = [canonical_graph(ET.parse(path).getroot()) for path in sys.argv[1:]]
    missing = sorted(first.keys() - second.keys())
    extra = sorted(second.keys() - first.keys())
    changed = sorted(symbol for symbol in first.keys() & second.keys()
                     if first[symbol] != second[symbol])
    print(f"Widgets: {len(first)} / {len(second)}; missing={len(missing)}, "
          f"extra={len(extra)}, changed={len(changed)}")
    for label, symbols in (("Missing", missing), ("Extra", extra), ("Changed", changed)):
        if symbols:
            print(label + ": " + ", ".join(symbols[:10]))
    return bool(missing or extra or changed)


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit("Usage: python tools/compare_stv.py expected.xml actual.xml")
    raise SystemExit(main())
