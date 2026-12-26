"""Resolve released ADM standard actions through stock Item ancestry."""
import hashlib
from pathlib import Path
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
import zipfile
from collections import defaultdict

from compare_stv import canonical_graph

CATEGORIES = {
    "Search": "search", "Setup": "settings", "Help": "circle-question-mark",
    "Online": "globe", "Video": "clapperboard", "Music": "eighth-notes",
    "Photo": "images", "TV": "tv", "Gemstone": "clapperboard",
}
OVERRIDES = {
    "BASE-58169": "search", "BASE-65317": "search", "OPUS4-89207": "search",
    "OPUS4A-174600": "tv", "OPUS4A-174604": "calendar-days",
    "OPUS4A-174613": "eighth-notes", "OPUS4A-174615": "clapperboard",
    "OPUS4A-174662": "cloud-sun", "JUSJOKEN-10439223": "cloud-sun",
    "OPUS4A-220840": "cloud-sun", "JUSJOKEN-10445067": "cloud-sun",
    "BASE-71244": "cloud-sun",
    **{f"admMaloreRecordings{index}": "list-video" for index in range(1, 9)},
}
GROUPS = {
    "admiel2nrfcmj": "search", "adm5vgvz3ptox": "settings",
    "admmm5bp7qaq3": "puzzle", "adms62q6cn3k2": "circle-question-mark",
    "admao25jfjdjg": "calendar-clock", "admidb3emvlkr": "log-out",
}


def build(archive, defaults, classes, java, output):
    if output.exists():
        raise ValueError("Refusing to overwrite icon catalogue")
    if hashlib.sha256(archive.read_bytes()).hexdigest() != (
            "c1b2974e0a2029b4507e60f7694781ed77391d588be43df17abf987cc11446da"):
        raise ValueError("Expected official Gemstone 1.0606")
    with zipfile.ZipFile(archive) as bundle:
        root = ET.fromstring(bundle.read("SageTV7/Gemstone.xml"))
    graph = canonical_graph(root)
    parents = defaultdict(list)
    for key, value in graph.items():
        for child in value[3]:
            parents[child].append(key)
    items = [key for key, value in graph.items() if value[0] == "{urn:tv.sage/stv}Item"]
    result = subprocess.run([str(java), "-cp", str(classes), "GemstoneIconLookup"],
                            input="\n".join(items) + "\n", text=True, capture_output=True, check=True)
    icons = dict(line.split("\t") for line in result.stdout.splitlines())
    actions = defaultdict(dict)
    with zipfile.ZipFile(defaults) as bundle:
        text = bundle.read("Gemstone/defaults/ADMStandardActions.properties").decode("latin1")
        menu = bundle.read("Gemstone/defaults/ADMDefault.properties").decode("latin1")
    menu_properties = dict(line.split("=", 1) for line in menu.splitlines()
                           if line.startswith("ADM/menuitem/") and "=" in line)
    for group in GROUPS:
        if menu_properties.get(f"ADM/menuitem/{group}/ActionType") != "DoNothing":
            raise ValueError("Bundled group binding changed: " + group)
    for line in text.splitlines():
        match = re.fullmatch(r"ADM/custom_actions/([^/]+)/(WidgetSymbol|ActionCategory/\d+)=(.*)", line)
        if match:
            key, field, value = match.groups()
            if "\\" in value:
                raise ValueError("Unexpected escaped catalogue identity/category")
            actions[key][field] = value

    resolved = {}
    counts = defaultdict(int)
    for action, metadata in sorted(actions.items()):
        widget = metadata["WidgetSymbol"]
        queue, seen, matches = [widget], set(), set()
        while queue:
            key = queue.pop()
            if key in seen:
                continue
            seen.add(key)
            if icons.get(key, "circle-dot") != "circle-dot":
                matches.add(icons[key])
                continue
            if key in graph and graph[key][0] == "{urn:tv.sage/stv}Menu":
                continue
            queue.extend(parents[key])
        categories = {value for key, value in metadata.items() if key.startswith("ActionCategory/")}
        if action in OVERRIDES:
            icon = OVERRIDES[action]
            counts["explicit"] += 1
        elif len(matches) == 1:
            icon, = matches
            counts["ancestry"] += 1
        elif len(matches) > 1:
            raise ValueError(f"Ambiguous action {action}: {sorted(matches)}")
        else:
            icon = next((icon for category, icon in CATEGORIES.items() if category in categories), None)
            if icon is None:
                raise ValueError(f"No icon/category for standard action {action}")
            counts["category"] += 1
        resolved[action] = icon
    if len(resolved) != 107 or "circle-dot" in resolved.values():
        raise ValueError("Incomplete released standard-action coverage")
    assets = Path(__file__).resolve().parent.parent / "modern-v8-icons"
    for icon in set(resolved.values()) | set(GROUPS.values()) | set(CATEGORIES.values()):
        if not (assets / (icon + ".png")).is_file():
            raise ValueError("Missing modern icon asset: " + icon)
    output.parent.mkdir(parents=True, exist_ok=True)
    widgets = defaultdict(set)
    for key, icon in resolved.items():
        widgets[actions[key]["WidgetSymbol"]].add(icon)
    lines = [f"action.{key}={value}\n" for key, value in resolved.items()]
    lines += [f"widget.{key}={next(iter(values))}\n" for key, values in sorted(widgets.items())
              if len(values) == 1]
    lines += [f"category.{key}={value}\n" for key, value in CATEGORIES.items()]
    lines += [f"group.{key}={value}\n" for key, value in GROUPS.items()]
    lines += ["category-order=" + ",".join(CATEGORIES) + "\n"]
    output.write_text("".join(lines), encoding="ascii")
    print("Standard-action icons:", len(resolved), dict(counts))


if __name__ == "__main__":
    if len(sys.argv) != 6:
        raise SystemExit("Usage: catalogue.py Gemstone.zip defaults.zip lookup-classes java output.properties")
    build(Path(sys.argv[1]), Path(sys.argv[2]), Path(sys.argv[3]), Path(sys.argv[4]), Path(sys.argv[5]))
