"""Bind the common sidebar to the protected Gemstone base and current V7 API."""
import argparse
import copy
import hashlib
import re
from pathlib import Path
import xml.etree.ElementTree as ET
import zipfile

from compare_stv import canonical_graph
from stv_source import DEFAULT_SOURCE, NS, flat_widgets, read_source, widget_root, write_root

ARCHIVE_SHA256 = "c1b2974e0a2029b4507e60f7694781ed77391d588be43df17abf987cc11446da"
NATIVE_CHANGES = {
    "OPUS4A-174849", "OPUS4-90593", "JUSJOKEN-1009288", "JUSJOKEN-1288524",
    "JUSJOKEN-9973168", "JUSJOKEN-6566708", "JUSJOKEN-6561700",
}
ADAPTER = "mistv_GemstoneSidebarV7"
# Existing V7 identities stay fixed; new shared widgets use source-derived symbols.
LEGACY_SHARED_SYMBOLS = (
    'MISTV3-24', 'MISTV3-25', 'MISTV5-71', 'MISTV4-23', 'MISTV4-24', 'MISTV4-25',
    'MISTV4-26', 'MISTV4-27', 'MISTV5-6', 'MISTV4-28', 'MISTV4-29', 'MISTV4-30',
    'MISTV4-31', 'MISTV4-32', 'MISTV5-7', 'MISTV5-8', 'MISTV5-9', 'MISTV5-10',
    'MISTV5-11', 'MISTV5-12', 'MISTV5-13', 'MISTV5-14', 'MISTV5-15', 'MISTV12-1',
    'MISTV56-1', 'MISTV3-26', 'MISTV50-5', 'MISTV50-6', 'MISTV3-27', 'MISTV3-28',
    'MISTV50-7', 'MISTV50-8', 'MISTV6-17', 'MISTV6-18', 'MISTV6-19', 'MISTV3-29',
    'MISTV3-30', 'MISTV7-8', 'MISTV7-9', 'MISTV3-31', 'MISTV3-32', 'MISTV4-33',
    'MISTV4-7', 'MISTV4-8', 'MISTV4-9', 'MISTV4-10', 'MISTV5-2', 'MISTV4-11',
    'MISTV4-12', 'MISTV4-13', 'MISTV5-16', 'MISTV5-17', 'MISTV5-18', 'MISTV5-19',
    'MISTV7-10', 'MISTV7-42', 'MISTV5-33', 'MISTV5-34', 'MISTV5-35', 'MISTV5-36',
    'MISTV3-35', 'MISTV50-9', 'MISTV50-10', 'MISTV5-37', 'MISTV6-22', 'MISTV6-23',
    'MISTV6-24', 'MISTV6-25', 'MISTV5-38', 'MISTV3-37', 'MISTV7-11', 'MISTV7-12',
    'MISTV6-46', 'MISTV6-47', 'MISTV6-48', 'MISTV6-26', 'MISTV6-27', 'MISTV6-28',
    'MISTV6-30', 'MISTV5-41', 'MISTV5-42', 'MISTV5-43', 'MISTV5-44', 'MISTV5-45',
    'MISTV6-29', 'MISTV5-39', 'MISTV5-40', 'MISTV5-46', 'MISTV5-47', 'MISTV5-48',
    'MISTV11-1', 'MISTV11-2', 'MISTV11-3', 'MISTV11-4', 'MISTV11-5', 'MISTV11-6',
    'MISTV11-7', 'MISTV11-8', 'MISTV11-9', 'MISTV11-10', 'MISTV11-11', 'MISTV11-12',
    'MISTV8-1', 'MISTV8-2', 'MISTV8-3', 'MISTV8-4', 'MISTV8-5', 'MISTV8-6',
    'MISTV4-1', 'MISTV4-2', 'MISTV5-1', 'MISTV7-34', 'MISTV6-2', 'MISTV6-5',
    'MISTV6-8', 'MISTV6-9', 'MISTV52-1', 'MISTV4-3',
)


def restyle_options(source, host):
    """Draw the sidebar and dashboard settings popups like Gemstone's options menus."""
    def native(key):
        source[key] = host[key]
        return key

    def contains(key, target):
        return key == target or any(contains(child, target) for child in source.get(key, (None, []))[1])

    def put(node, field, value):
        element = node.find(NS + field)
        if element is None:
            element = ET.SubElement(node, NS + field)
        element.text = value

    colors = {field: host["JUSJOKEN-3084918"][0].findtext(NS + field) for field in (
        "ForegroundColor", "ForegroundSelectedColor", "ForegroundShadowColor",
        "ForegroundShadowAlpha", "ForegroundShadowSelectedColor",
        "ForegroundShadowSelectedAlpha")}
    colors["ForegroundSelectedColor"] = colors["ForegroundColor"]

    def style(key, seen):
        if key in seen or key not in source:
            return
        seen.add(key)
        node, children = source[key]
        if node.tag == NS + "Theme" and key.startswith("MISTV"):
            for field, value in colors.items():
                put(node, field, value)
        elif node.tag == NS + "Text":
            # Without this the inherited theme's text widget overrides these settings.
            put(node, "IgnoreThemeProps", "true")
            put(node, "TextAlignment", "0.0")
            put(node, "TextShadow", "false")
            put(node, "Insets", "0,0.01,0,0")
            if node.find(NS + "ForegroundColor") is not None:
                put(node, "ForegroundColor", colors["ForegroundColor"])
        for child in children:
            style(child, seen)

    # Theme popup, its panel background, width attribute and the in-panel header.
    for menu, theme, popup, background, width, body, header in (
            ("MISTV12-4", "MISTV13-1", "MISTV13-2", "MISTV13-12", "MISTV13-23",
             "MISTV13-25", "MISTV12-7"),
            ("MISTV17-11", "MISTV17-33", "MISTV17-34", "MISTV17-44", "MISTV17-54",
             "MISTV17-58", "MISTV17-60")):
        style(menu, {"MISTV28-85"})  # the number keypad stays centred
        layers = source[popup][1]
        drawing = [child for child in layers if contains(child, background)]
        headers = [child for child in source[body][1] if contains(child, header)]
        if len(drawing) != 1 or len(headers) != 1:
            raise ValueError("Unexpected options popup layout: " + menu)
        layers[layers.index(drawing[0])] = native("JUSJOKEN-3084916")
        # Gemstone draws the title sideways along the panel edge.
        source[body][1].remove(headers[0])
        layers.extend(native("JUSJOKEN-" + key) for key in (
            "3085643", "3084897", "2614237", "11697008", "11697009", "11697010", "11697011"))
        put(source[width][0], "Value", "0.33")


def bind_dashboard(host, source_path):
    source = flat_widgets(read_source(source_path))
    source["MISTV17-134"][0].set("Name", "mistv_GemstoneSidebarV11_openSidebar(GetUIComponentContext())")
    source["MISTV17-134"][1][:] = []
    for symbol in ("OPUS4A-174617", "OPUS4A-174644"):
        if symbol not in host:
            raise ValueError("Missing native Gemstone media browser action: " + symbol)
    source["MISTV17-229"][0].set("Name",
        'ExecuteWidgetChainInCurrentMenuContext(FindWidgetBySymbol(If('
        'MiDashboardKind == "photo" || MiDashboardSection == "photos",'
        '"OPUS4A-174617","OPUS4A-174644")))')
    source["MISTV17-229"][1][:] = []
    source["MISTV12-26"][0].set("Name", "mistv_GemstoneSidebarV11_closeSettings(GetUIComponentContext())")
    source["MISTV12-26"][1][:] = []
    for node, _ in source.values():
        for element in [node] + list(node):
            field = "Name" if element is node else None
            text = element.get(field, "") if field else element.text or ""
            text = text.replace("DashboardLayoutV51", "DashboardLayoutV66").replace("DashboardV51", "DashboardV66")
            if re.search(r"mistv_DashboardV66_(shortcuts|shortcutText|settings|settingText|change)\(", text):
                text = text.replace("MiNativeMenu", "MiShortcuts")
            if "mistv_DashboardV66_" in text:
                text = text.replace("MiNativeMenu", "null")
            if field:
                element.set(field, text)
            elif element.text:
                element.text = text
    # Stock shortcuts open native stock menus; Gemstone ones come from its own dynamic menus.
    source["MISTV17-183"][0].set("Name",
        "mistv_GemstoneShortcutsV1_activate(MiShortcuts, MiDashboardShortcut)")
    source["MISTV17-183"][1][:] = []
    source["MISTV19-15"][0].set("Name",
        '"modern-v8-icons/" + mistv_GemstoneShortcutsV1_image(MiShortcuts, MiDashboardShortcut) + ".png"')
    for field, text in (("AnchorX", "0.0"), ("FixedWidth", "1.0")):
        source["MISTV4-20"][0].find(NS + field).text = text
    portrait = "mistv_DashboardLayoutV66_portrait(MiDashboardCard, MiDashboardPosterRow)"
    poster = "mistv_DashboardV66_poster(MiDashboardCard)"
    surface = source["MISTV41-2"][0]
    ET.SubElement(surface, NS + "ForegroundAlpha").text = "=If(" + portrait + ",0.0,1.0)"
    image = source["MISTV22-11"][0]
    image.find(NS + "DiffuseFile").text = (
        '=If(mistv_DashboardV66_poster(MiDashboardCard),gPosterMask,'
        'If(' + portrait + ',"modern-v29-assets/poster-mask.png","modern-v29-assets/landscape-mask.png"))')
    # Gemstone's native panel template shifts settings left of their background.
    for key in ("MISTV13-24", "MISTV17-56"):
        node = source[key][0]
        ignore_theme = node.find(NS + "IgnoreThemeProps")
        if ignore_theme is None:
            ignore_theme = ET.SubElement(node, NS + "IgnoreThemeProps")
        ignore_theme.text = "true"
    restyle_options(source, host)
    source["MISTV7-34"][0].find(NS + "Value").text = "null"
    source["MISTV4-1"][0].find(NS + "Value").text = "false"
    source["MISTV4-3"][0].find(NS + "Value").text = '"Dashboard"'
    roots = ["MISTV3-2", "MISTV6-10", "MISTV4-20", "MISTV17-254", "MISTV17-256",
             "MISTV17-261", "MISTV17-263", "MISTV17-267", "MISTV17-271", "MISTV17-275",
             "MISTV12-4"]
    roots.extend(key for key in source["MISTV3-1"][1] if source[key][0].tag == NS + "Attribute")
    required = {}

    def visit(key):
        if key in required or key == "MISTV3-1":
            return
        if key not in source:
            raise ValueError("Missing shared dashboard widget: " + key)
        node, children = source[key]
        if not key.startswith("MISTV"):
            if key not in host or host[key][0].tag != node.tag:
                raise ValueError("Missing native dashboard dependency: " + key)
            return
        required[key] = (copy.deepcopy(node), list(children))
        for child in children:
            visit(child)

    for key in roots:
        visit(key)
    translation = {key: "MIGEMDASH" + key[len("MISTV"):] for key in required}
    translation["MISTV3-1"] = "MIGEMDASH-1"
    for key, (node, children) in required.items():
        node.set("Sym", translation[key])
        host[translation[key]] = (node, [translation.get(child, child) for child in children])

    def add(key, kind, name, children=(), properties=None):
        node = ET.Element(NS + kind, {"Sym": key, "Name": name})
        for field, text in (properties or {}).items():
            ET.SubElement(node, NS + field).text = text
        host[key] = (node, list(children))
        return key

    poster_layers = add("MIGEMPOSTER-LAYERS", "Conditional", poster,
                        ["JUSJOKEN-1504513", "JUSJOKEN-1504518"])
    artwork_children = host["MIGEMDASH29-1"][1]
    artwork_children.insert(artwork_children.index("MIGEMDASH29-2"), poster_layers)
    focus_action = host["MIGEMDASH41-1"][0]
    focus_action.set("Name", 'If(' + poster + ',gPosterHighlight,' + focus_action.get("Name") + ')')
    focus_image = host["MIGEMDASH29-3"][0]
    focus_image.find(NS + "ForegroundColor").text = "=If(" + poster + ',"0xFFFFFF",MiAccent)'
    focus_image.find(NS + "DiffuseFile").text = '=If(' + poster + ',null,"modern-v40-assets/white.png")'
    ET.SubElement(focus_image, NS + "ScalingInsets").text = "=If(" + poster + ",gPosterScalingInsets,null)"

    standalone = add("MIGEMDASH-2", "Attribute", "MiDashboardStandalone", properties={"Value": "true"})
    after = add("MIGEMDASH-3", "Hook", "AfterMenuLoad", [translation["MISTV17-254"]])
    focus = add("MIGEMDASH-4", "Hook", "MenuNeedsDefaultFocus", [translation["MISTV17-256"]])
    home = add("MIGEMDASH-5", "Listener", "Home - Gemstone Sidebar", [
        add("MIGEMDASH-6", "Action", "mistv_GemstoneSidebarV11_openSidebar(GetUIComponentContext())")],
        {"ListenerEvent": "Home"})
    shortcuts = add("MIGEMDASH-7", "Attribute", "MiShortcuts",
                    properties={"Value": "mistv_GemstoneShortcutsV1_create(GetUIComponentContext())"})
    # Gemstone's options menus size themselves from these page attributes.
    page_heights = [add("MIGEMDASH-8", "Attribute", "HeaderPanelHeight", properties={"Value": "0.0"}),
                    add("MIGEMDASH-9", "Attribute", "FooterPanelHeight", properties={"Value": "0.0"})]
    add("MIGEMDASH-1", "Menu", "miSageTV Dashboard", [
        standalone, *page_heights, shortcuts, translation["MISTV3-2"],
        *[translation[key] for key in roots if source[key][0].tag == NS + "Attribute"],
        translation["MISTV6-10"], translation["MISTV4-20"], after, focus, home,
        *[translation[key] for key in roots if source[key][0].tag == NS + "Hook"]])
    host["MIGEMDASH17-125"][1][:] = ["JUSJOKEN-3084836"]
    button_children = host["MIGEMDASH17-126"][1]
    button_children[button_children.index("MIGEMDASH17-5")] = "JUSJOKEN-3084836"
    label = add("MIGEMOPTIONS-LABEL", "Action", '"Dashboard Settings"', ["JUSJOKEN-3286779"])
    option = add("MIGEMOPTIONS-ITEM", "Item", "Options", [
        label, add("MIGEMOPTIONS-CLOSE", "Action", "CloseOptionsMenu()", [
            add("MIGEMOPTIONS-TITLE", "Action",
                'Gemstone_util_OptionsTitleSet(1,"Dashboard Settings")', ["MIGEMDASH17-5"])]),
        add("MIGEMOPTIONS-IDENTITY", "Attribute", "OptionsThisItem",
            properties={"Value": '"miDashboardSettings"'})])
    panel = add("MIGEMOPTIONS-PANEL", "Panel", "Dashboard Settings", [option],
                {"Layout": "HorizontalGrid"})
    host["JUSJOKEN-6197620"][1].insert(0, add(
        "MIGEMOPTIONS-CONDITION", "Conditional",
        'GetWidgetSymbol(GetCurrentMenuWidget()) == "MIGEMDASH-1"', [panel]))
    for key in ("MISTV66-1", "MISTV66-2", "MISTV66-3",
                "MISTV66-4", "MISTV66-5", "MISTV66-6"):
        node, children = source[key]
        node = copy.deepcopy(node)
        node.set("Sym", key.replace("MISTV", "MIGEMHEADER"))
        host[node.get("Sym")] = (
            node, [child.replace("MISTV", "MIGEMHEADER") for child in children])
    host["OPUS4A-180380"][1].insert(0, "MIGEMHEADER66-1")
    widget_visible = (
        'Gemstone_Widget_GetUseWidgets() && Gemstone_Widget_ShowWidgets() && '
        '(!Gemstone_Widget_AllowWidgetToggle() || WidgetToggleOn) && '
        '!(!IsMusicFile(GetCurrentMediaFile()) && GetProperty("video_menu_style","XWindow") == "XWindow"'
        ' && ((HasMediaFile() && GetProperty("display_video_on_menus","XIf Active") == "XIf Active")'
        ' || GetProperty("display_video_on_menus","XIf Active") == "XAlways")) && '
        '(Gemstone_util_GetTrueFalseOption("Widgets","WidgetsOverVideo",true) || '
        '!(!IsMusicFile(GetCurrentMediaFile()) && HasMediaFile() && '
        'GetProperty("video_menu_style","XWindow") == "XBackground" && '
        'GetProperty("display_video_on_menus","XIf Active") != "XNever"))')
    toggle = add("MIGEMWIDGET-TOGGLE", "Listener", "Watched - toggle Widgets", [
        "JUSJOKEN-3689963", add("MIGEMWIDGET-REFRESH", "Action", "Refresh()")],
        {"ListenerEvent": "Watched"})
    passive = add("MIGEMWIDGET-RIGHT-PASSIVE", "Action", "PassiveListen()")
    host["MIGEMDASH17-126"][1].append(add(
        "MIGEMWIDGET-RIGHT", "Listener", "Right - live widgets", [
            add("MIGEMWIDGET-RIGHT-VISIBLE", "Conditional",
                "(" + widget_visible + ") && Gemstone_Widget_GetLiveWidgets()", [
                    add("MIGEMWIDGET-RIGHT-TRUE", "Branch", "true", [
                        add("MIGEMWIDGET-RIGHT-FOCUS", "Conditional",
                            '!SetFocusForVariable("WidgetPanel",true)', [passive])]),
                    add("MIGEMWIDGET-RIGHT-ELSE", "Branch", "else", [passive])
                ])], {"ListenerEvent": "Right"}))
    host["MIGEMDASH-1"][1].extend([
        "JUSJOKEN-3689962", "JUSJOKEN-4446676", "JUSJOKEN-4446682",
        "JUSJOKEN-4591599", "JUSJOKEN-7054189", "OPUS4A-174890",
        "KMWIY-699015", "JUSJOKEN-3684948", toggle])
    if host["JUSJOKEN-4275893"][1] != ["TQSCK-1497"]:
        raise ValueError("Unexpected Gemstone widget focus return")
    widget_focus_error = add("MIGEMWIDGET-FOCUS-ERROR", "Action",
                             'DebugLog("miSageTV: unable to return focus from widgets")')
    widget_focus_fallback = add(
        "MIGEMWIDGET-FOCUS-FALLBACK", "Conditional",
        '!SetFocusForVariable("MiDashboardConfigure",true)', [widget_focus_error])
    widget_focus = add(
        "MIGEMWIDGET-FOCUS-LAST", "Conditional",
        '!SetFocusToUIComponent(GetUIComponentLastFocusedChild(GetUIComponentForVariable("MiDashboard",true)))',
        [widget_focus_fallback])
    host["JUSJOKEN-4275893"][1][:] = [add(
        "MIGEMWIDGET-FOCUS", "Conditional",
        'GetWidgetSymbol(GetCurrentMenuWidget()) == "MIGEMDASH-1"', [
            add("MIGEMWIDGET-FOCUS-TRUE", "Branch", "true", [widget_focus]),
            add("MIGEMWIDGET-FOCUS-ELSE", "Branch", "else", ["TQSCK-1497"])])]
    for key, (node, _) in host.items():
        if key.startswith("MIGEM") and not key.startswith("MIGEMDASH"):
            node.set("Name", node.get("Name", "").replace("GemstoneSidebarV7", "GemstoneSidebarV11"))
            for child in node:
                if child.text:
                    child.text = child.text.replace("GemstoneSidebarV7", "GemstoneSidebarV11")

    host["MIGEMDASH12-4"][1].append(add("MIGEMSETTINGS-FOCUS", "Hook", "MenuNeedsDefaultFocus", [
        add("MIGEMSETTINGS-SELECT", "Conditional", '!SetFocusForVariable("MiSidebarOption","Navigation")', [
            add("MIGEMSETTINGS-ERROR", "Action", 'DebugLog("miSageTV: unable to focus Sidebar Options")')
        ])
    ]))

    changed = bind_rails(host, source)
    host["MIGEMDASH17-126"][0].find(NS + "FixedWidth").text = "0.20"
    host["MIGEMDASH4-20"][0].find(NS + "FixedWidth").text = (
        '=If(GetProperty("misagetv/hide_collapsed_sidebar",false),'
        '1.0,0.95-MiSidebarEdgeWidth)-If(' + widget_visible
        + ',Gemstone_util_GetOptionName("Widgets","WidgetWidth","7")*.038,0.0)')
    host["BASE-88605"][1].append(add(
        "MIGEMSTARTUP-ARM", "Action",
        'AddGlobalContext("MiGemDashboardStartupPending",true)'))
    host["OPUS4A-174696"][1].append(add(
        "MIGEMSTARTUP-CHECK", "Conditional",
        'MiGemDashboardStartupPending == true && !IsOptionsMenuOpen() && '
        'GetWidgetSymbol(GetCurrentMenuWidget()) == "BASE-44343"', [
            add("MIGEMSTARTUP-READY", "Conditional",
                'FindWidgetBySymbol("MIGEMDASH-1") != null', [
                    add("MIGEMSTARTUP-TRUE", "Branch", "true", [
                        add("MIGEMSTARTUP-CLEAR", "Action",
                            'AddGlobalContext("MiGemDashboardStartupPending",false)'),
                        add("MIGEMSTARTUP-LAUNCH", "Action",
                            'LaunchMenuWidget(FindWidgetBySymbol("MIGEMDASH-1"))')
                    ]),
                    add("MIGEMSTARTUP-FALSE", "Branch", "else", [
                        add("MIGEMSTARTUP-ERROR", "Action",
                            'DebugLog("miSageTV: startup dashboard widget is missing")')
                    ])
                ])
        ]))
    changed.update({"BASE-88605", "OPUS4A-174696", "JUSJOKEN-6197620", "OPUS4A-180380",
                    "JUSJOKEN-4275893"})
    return changed


def bind_rails(host, source):
    def add(key, kind, name, children=(), properties=None):
        node = ET.Element(NS + kind, {"Sym": key, "Name": name})
        for field, value in (properties or {}).items():
            ET.SubElement(node, NS + field).text = value
        host[key] = (node, list(children))
        return key

    def prop(key, field, value):
        node = host[key][0]
        element = node.find(NS + field)
        if element is None:
            element = ET.SubElement(node, NS + field)
        element.text = value

    collapsed = {}

    def copy_rail(key):
        if key == "MIGEMRAIL-CONTENT" or not key.startswith("MIGEM"):
            return key
        target = "MIGEMRAIL" + key[len("MIGEM"):]
        if target in collapsed:
            return target
        node, children = host[key]
        collapsed[target] = (copy.deepcopy(node), [])
        if key in ("MIGEM1-86", "MIGEM1-79"):
            node = ET.Element(NS + "Action", {"Name":
                'mistv_GemstoneRailV12_open(GetUIComponentContext(),MiSidebarNode)'})
            children = []
        elif key == "MIGEM1-40":
            node = ET.Element(NS + "Action", {"Name":
                'mistv_GemstoneRailV12_open(GetUIComponentContext(),null)'})
            children = []
        elif key == "MIGEM1-7":
            node = ET.Element(NS + "Action", {"Name":
                'mistv_GemstoneRailV12_content(GetUIComponentContext())'})
            children = []
        elif key in ("MIGEM1-6", "MIGEM1-14", "MIGEM1-23", "MIGEM1-24"):
            children = ["MIGEMRAIL-CONTENT"]
        copied = copy.deepcopy(node)
        copied.set("Sym", target)
        collapsed[target] = (copied, [copy_rail(child) for child in children])
        return target

    add("MIGEMRAIL-CONTENT", "Action", "mistv_GemstoneRailV12_content(GetUIComponentContext())")
    root_condition = next(key for key in host["MIGEM1-1"][1]
                          if host[key][0].tag == NS + "Conditional")
    rail = copy_rail("MIGEM1-1")
    host.update(collapsed)
    host[rail][0].set("Name", "Modern Sidebar Rail")
    prop(rail, "FixedWidth", "1.0")
    condition = "MIGEMRAIL" + root_condition[len("MIGEM"):]
    host[condition][0].set("Name",
        'GetUIComponentForVariable("MiGemSidebarPopup",true)==null && '
        '!GetProperty("misagetv/hide_collapsed_sidebar",false)')
    attrs = [
        add("MIGEMRAIL-MODEL", "Attribute", "MiNativeMenu", properties={
            "Value": "mistv_GemstoneSidebarV11_create(GetUIComponentContext())"}),
        add("MIGEMRAIL-EXPANDED", "Attribute", "MiSidebarExpanded", properties={"Value": "false"}),
        add("MIGEMRAIL-LEVEL", "Attribute", "MiSidebarLevel", properties={"Value": '"Root"'})
    ]
    rail_root = add("MIGEMRAIL-ROOT", "Panel", "miSageTV Collapsed Sidebar", attrs + [rail], {
        "AnchorX": "0.0", "AnchorY": "0.0", "AnchorPointX": "0.0", "AnchorPointY": "0.0",
        "FixedWidth": '=If(GetProperty("misagetv/hide_collapsed_sidebar",false),0.0,0.05+MiSidebarEdgeWidth)',
        "FixedHeight": "1.0", "ZOffset": "999", "IgnoreThemeProps": "true"})
    prop("MIGEMDASH4-20", "AnchorX", '=If(GetProperty("misagetv/hide_collapsed_sidebar",false),0.0,0.05+MiSidebarEdgeWidth)')
    prop("MIGEMDASH4-20", "FixedWidth", '=If(GetProperty("misagetv/hide_collapsed_sidebar",false),1.0,0.95-MiSidebarEdgeWidth)')
    host["MIGEMDASH-1"][1].append(rail_root)
    focus_hook = next(children for node, children in host.values()
                      if node.tag == NS + "Hook" and node.get("Name") == "MenuNeedsDefaultFocus"
                      and any("GemstoneSidebarV11_focus" in host[child][0].get("Name", "") for child in children))
    focus_hook[:] = [
        add("MIGEMRAIL-FOCUS", "Action",
            'SetFocusForVariable("MiSidebarNode",If(MiGemSidebarLevel==null,'
            'mistv_GemstoneSidebarV11_focus(MiNativeMenu),'
            'GetElement(mistv_GemstoneSidebarV11_nodes(MiNativeMenu,MiSidebarLevel),0)))'),
        add("MIGEMRAIL-CLEAR", "Action", 'AddGlobalContext("MiGemSidebarLevel",null)')
    ]
    # The rail asks the popup to open inside a submenu.
    popup = host["MIGEM3-5"][1]
    attributes = {host[key][0].get("Name"): key for key in popup
                  if host[key][0].tag == NS + "Attribute"}
    level, model = attributes.get("MiSidebarLevel"), attributes.get("MiNativeMenu")
    if not level or not model:
        raise ValueError("Missing sidebar popup attributes")
    prop(level, "Value", "mistv_GemstoneSidebarV11_level(MiNativeMenu,MiGemSidebarLevel)")
    # Attributes evaluate in order and the level lookup needs the model.
    popup.remove(model)
    popup.insert(popup.index(level), model)
    host["MIGEM3-1"][1].append(add("MIGEMRAIL-REFRESH", "Action", 'RefreshArea("miSageTV Collapsed Sidebar")'))
    host["MIGEM3-5"][1].extend([
        add("MIGEMRAIL-POPUP", "Attribute", "MiGemSidebarPopup", properties={"Value": "true"}),
        add("MIGEMRAIL-OPEN", "Hook", "AfterMenuLoad", ["MIGEMRAIL-REFRESH"])
    ])

    ui_types = {NS + kind for kind in ("Panel", "Table", "Text", "Item", "Image", "Shape", "Video")}

    def visual(key, seen=None):
        seen = set() if seen is None else seen
        if key in seen:
            return False
        node, children = host[key]
        if node.tag in ui_types:
            return True
        if node.tag not in {NS + kind for kind in ("Action", "Conditional", "Branch", "Menu")}:
            return False
        return any(visual(child, seen | {key}) for child in children)

    themes, theme_drawings = {}, {}

    def theme(key):
        target = "MIGEMTHEME-" + key
        if target in themes:
            return target, theme_drawings[target]
        node, children = host[key]
        themes[target] = (copy.deepcopy(node), [])
        theme_drawings[target] = []
        keep, drawing = [], []
        for child in children:
            kind = host[child][0].tag
            if kind in (NS + "Theme", NS + "Menu"):
                copied, nested = theme(child)
                keep.append(copied)
                drawing.extend(nested)
            elif (kind == NS + "Action" and visual(child)) or (
                    node.tag == NS + "Menu" and kind in (NS + "Conditional", NS + "Branch")
                    and visual(child)) or (
                    node.tag == NS + "Menu" and kind in ui_types and kind != NS + "Item"):
                drawing.append(child)
            else:
                keep.append(child)
        copied = copy.deepcopy(node)
        copied.set("Sym", target)
        copied.set("Name", "miSageTV Native: " + node.get("Name", ""))
        themes[target] = (copied, keep)
        theme_drawings[target] = drawing
        return target, drawing

    eligible = {parent for key, (node, _) in source.items()
                if node.tag == NS + "Attribute" and node.get("Name") == "MiSharedShell"
                for parent, (_, children) in source.items() if key in children}
    eligible.update({"BASE-44359", "BASE-52048", "HRHGH-753422", "JUSJOKEN-469564",
                     "JUSJOKEN-11124759", "JUSJOKEN-3084835"})
    changed = set()
    for key in sorted(eligible & host.keys()):
        node, children = host[key]
        if node.tag != NS + "Menu":
            raise ValueError("Expected native screen menu: " + key)
        keep, drawing = [], []
        for child in children:
            if host[child][0].tag == NS + "Theme":
                copied, nested = theme(child)
                keep.append(copied)
                drawing.extend(nested)
            elif visual(child):
                drawing.append(child)
            else:
                keep.append(child)
        if not drawing:
            raise ValueError("Native screen has no content: " + key)
        wrapper = add("MIGEMCONTENT-" + key, "Panel", "miSageTV Content: " + node.get("Name", ""),
                      ["MIGEMDASH4-21"] + list(dict.fromkeys(drawing)), {
                          "AnchorX": '=If(GetProperty("misagetv/hide_collapsed_sidebar",false),0.0,0.05+MiSidebarEdgeWidth)',
                          "AnchorY": "0.0", "AnchorPointX": "0.0", "AnchorPointY": "0.0",
                          "FixedWidth": '=If(GetProperty("misagetv/hide_collapsed_sidebar",false),1.0,0.95-MiSidebarEdgeWidth)',
                          "FixedHeight": "1.0", "IgnoreThemeProps": "true",
                          "WrapHNav": "false", "WrapVNav": "false"})
        palette = ["MIGEMDASH52-1"] + ["MIGEMDASH6-" + str(index) for index in range(2, 10)]
        children[:] = [host_key for host_key in palette if host_key in host] + keep + [wrapper, rail_root]
        changed.add(key)
    host.update(themes)
    return changed


def build(source_path, archive, output, dashboard=False, archive_sha256=ARCHIVE_SHA256):
    if output.exists():
        raise ValueError("Refusing to overwrite a target STV: " + str(output))
    if hashlib.sha256(archive.read_bytes()).hexdigest() != archive_sha256:
        raise ValueError("Gemstone package SHA-256 does not match the expected value")
    with zipfile.ZipFile(archive) as bundle:
        original = ET.fromstring(bundle.read("SageTV7/Gemstone.xml"))
    source, native = flat_widgets(read_source(source_path)), flat_widgets(original)
    host = copy.deepcopy(native)
    if dashboard:
        opener = ET.Element(NS + "Action", {"Sym": "MISTV64-90", "Name":
            "mistv_GemstoneSidebarV11_openSettings(GetUIComponentContext())"})
        source["MISTV64-90"] = (opener, [])
        source["MISTV64-15"][0].set("Name", 'Gemstone_util_OptionsTitleSet(1,"Sidebar Options")')
        source["MISTV64-15"][1][:] = ["MISTV64-90"]
    else:
        source["MISTV56-1"][1].remove("MISTV64-1")
        source["MISTV11-7"][1][:] = ["MISTV11-8"]
        source["MISTV5-34"][0].find(NS + "FixedHeight").text = "0.76"

    def name(symbol, text):
        source[symbol][0].set("Name", text)

    def prop(graph, key, field, text):
        node = graph[key][0]
        child = node.find(NS + field)
        if child is None:
            child = ET.SubElement(node, NS + field)
        child.text = text

    name("MISTV7-42", f"MiSidebarItems = {ADAPTER}_nodes(MiNativeMenu, MiSidebarLevel)")
    name("MISTV5-38", f"{ADAPTER}_text(MiNativeMenu, MiSidebarNode)")
    name("MISTV5-11", f"MiSidebarLevel = {ADAPTER}_parent(MiNativeMenu, MiSidebarLevel)")
    name("MISTV5-17", f"{ADAPTER}_heading(MiNativeMenu, MiSidebarLevel)")
    prop(source, "MISTV5-37", "Value", f"{ADAPTER}_group(MiNativeMenu, MiSidebarNode)")
    prop(source, "MISTV6-22", "Value", f"{ADAPTER}_icon(MiNativeMenu, MiSidebarNode)")
    name("MISTV6-23", 'CreateFilePath(CreateFilePath(GetPathParentDirectory(GetCurrentSTVFile()), '
         '"modern-v8-icons"), MiSidebarIcon + ".png")')
    name("MISTV4-12", f'!SetFocusForVariable("MiSidebarNode", {ADAPTER}_focus(MiNativeMenu))')
    name("MISTV4-30", '!SetFocusForVariable("MenuItem", '
         f'{ADAPTER}_nativeId(MiNativeMenu, {ADAPTER}_focus(MiNativeMenu)))')
    prop(source, "MISTV4-3", "Value", '"Classic Home"')
    prop(source, "MISTV3-24", "FixedWidth", "=If(MiSidebarExpanded, 0.32 + MiSidebarEdgeWidth, 0.0)")
    prop(source, "MISTV3-24", "ZOffset", "999")
    name("MISTV56-1", "MiSidebarExpanded")
    name("MISTV5-48", f"{ADAPTER}_nativeGroup(MiNativeMenu, MiSidebarDestination)")
    source["MISTV5-48"][1][:] = []
    for node, _ in source.values():
        if node.tag == NS + "Conditional" and "SetFocusForVariable" in node.get("Name", ""):
            name_value = node.get("Name").replace(
                "mistv_DashboardV51_sidebarFocusKey(MiNativeMenu, MiSidebarPage)",
                f"{ADAPTER}_focus(MiNativeMenu)")
            node.set("Name", name_value)

    roots = ["MISTV3-24", "MISTV4-7", "MISTV4-26", "MISTV4-1", "MISTV4-2",
             "MISTV5-1", "MISTV7-34", "MISTV6-2", "MISTV6-5", "MISTV6-8",
             "MISTV6-9", "MISTV52-1", "MISTV4-3"]
    required = {}

    def visit(symbol):
        if symbol in required:
            return
        if symbol not in source:
            raise ValueError("Missing common widget: " + symbol)
        node, children = source[symbol]
        if not symbol.startswith("MISTV"):
            if symbol not in native or node.tag != native[symbol][0].tag:
                raise ValueError("Missing native Gemstone dependency: " + symbol)
            return
        if node.tag in (NS + "Menu", NS + "OptionsMenu"):
            raise ValueError("Unexpected stock menu dependency: " + symbol)
        required[symbol] = (copy.deepcopy(node), list(children))
        for child in children:
            visit(child)

    for symbol in roots:
        visit(symbol)
    legacy_symbols = {key: "MIGEM1-" + str(index + 1)
                      for index, key in enumerate(LEGACY_SHARED_SYMBOLS)}
    translation = {key: legacy_symbols.get(key, "MIGEMSHARED" + key[len("MISTV"):])
                   for key in required}
    for old, (node, children) in required.items():
        node.set("Sym", translation[old])
        host[translation[old]] = (node, [translation.get(child, child) for child in children])

    counters = {"MIGEM1": len(LEGACY_SHARED_SYMBOLS), "MIGEM3": 0}

    def add(prefix, kind, text, children=(), properties=None):
        counters[prefix] += 1
        key = prefix + "-" + str(counters[prefix])
        node = ET.Element(NS + kind, {"Sym": key, "Name": text})
        for field, value in (properties or {}).items():
            ET.SubElement(node, NS + field).text = value
        host[key] = (node, list(children))
        return key

    def legacy(kind, text, children=()):
        return add("MIGEM1", kind, text, children)

    def modal(kind, text, children=(), properties=None):
        return add("MIGEM3", kind, text, children, properties)

    # Preserve detached proof definitions and their IDs while keeping dispatch native.
    native_action = legacy("Action", 'SageCommand("Select")')
    native_error = legacy("Action", 'DebugLog("miStageTV Gemstone proof: native menu item focus failed")')
    focus = legacy("Conditional", 'SetFocusForVariable("MenuItem", '
                   f'{ADAPTER}_nativeId(MiNativeMenu, MiSidebarDestination))', [
                       legacy("Branch", "true", [native_action]),
                       legacy("Branch", "else", [native_error])])
    execute = legacy("Action", f"{ADAPTER}_activate(MiNativeMenu, MiSidebarDestination)")
    destination = translation["MISTV5-48"]
    host[destination][1].extend([
        legacy("Branch", "true", [focus]), legacy("Branch", "else", [execute])])
    open_sidebar = translation["MISTV4-7"]
    discover = legacy("Action", f"MiNativeMenu = {ADAPTER}_create(GetUIComponentContext())")
    host[open_sidebar][1].insert(0, discover)
    legacy("Conditional", "MiSidebarExpanded", [
        legacy("Branch", "true", [translation["MISTV4-26"]]),
        legacy("Branch", "else", [open_sidebar])])

    panel, close = translation["MISTV3-24"], translation["MISTV4-26"]
    host[close][1][:] = [modal("Action", "CloseOptionsMenu()")]
    host[destination][0].tag = NS + "Action"
    host[destination][0].set("Name", f"{ADAPTER}_activate(MiNativeMenu, MiSidebarDestination)")
    host[destination][1][:] = []
    attributes = [translation[key] for key in roots
                  if key not in ("MISTV4-7", "MISTV4-26")
                  and host[translation[key]][0].tag == NS + "Attribute"]
    for key in attributes:
        attribute_name = host[key][0].get("Name")
        if attribute_name == "MiNativeMenu":
            prop(host, key, "Value", f"{ADAPTER}_create(GetUIComponentContext())")
        elif attribute_name == "MiSidebarExpanded":
            prop(host, key, "Value", "true")
        elif attribute_name == "MiSidebarLevel":
            prop(host, key, "Value", '"Root"')
    home_close = modal("Listener", "Home - Close miStageTV Sidebar", [close], {"ListenerEvent": "Home"})
    default_focus = modal("Hook", "MenuNeedsDefaultFocus", [
        modal("Action", f'SetFocusForVariable("MiSidebarNode", {ADAPTER}_focus(MiNativeMenu))')])
    popup = modal("OptionsMenu", "miStageTV Gemstone Sidebar",
                  attributes + [panel, home_close, default_focus], {
                      "AnchorX": "0.0", "AnchorY": "0.0",
                      "AnchorPointX": "0.0", "AnchorPointY": "0.0",
                      "FixedWidth": "1.0", "FixedHeight": "1.0", "IgnoreThemeProps": "true"})
    host["JUSJOKEN-1009288"][1][:] = [popup]
    host["JUSJOKEN-1288524"][0].set("Name", "Gemstone_ADMutil_UseADM()")
    host["OPUS4A-174849"][1][:] = [modal("Conditional", "!IsOptionsMenuOpen()", [
        modal("Branch", "true", [popup])])]
    global_chain = list(host["OPUS4-90593"][1])
    host["OPUS4-90593"][1][:] = [modal("Conditional", "!IsOptionsMenuOpen()", [
        modal("Branch", "true", global_chain)])]
    host["JUSJOKEN-9973168"][0].set("Name", '"Replaced by miStageTV"')
    host["JUSJOKEN-6566708"][0].set("Name", "false")
    host["JUSJOKEN-6561700"][1][:] = [
        modal("Action", '"miStageTV Sidebar replaces Quick Launch Menu"', [
            modal("Text", "QLM replacement", properties={
                "WrapText": "true", "FixedWidth": "1.0", "FixedHeight": "0.09"})])]

    levels = [key for key, (node, _) in host.items()
              if key.startswith("MIGEM") and node.get("Name") == "MiSidebarLevel = MiSidebarNode"]
    if len(levels) != 1:
        raise ValueError("Expected one inline submenu transition")
    level = levels[0]
    for _, children in host.values():
        children[:] = ["MIGEM4-1" if child == level else child for child in children]
    host["MIGEM4-1"] = (ET.Element(NS + "Action", {"Sym": "MIGEM4-1",
        "Name": f"{ADAPTER}_prepare(MiNativeMenu, MiSidebarNode)"}), [level])
    host["MIGEM1-83"][0].set("Name",
        '!SetFocusForVariable(If(Size(MiSidebarItems) == 0, "MiSidebarBack", "MiSidebarNode"), '
        'If(Size(MiSidebarItems) == 0, true, GetElement(MiSidebarItems, 0)))')

    def empty(key, kind, text, children=(), properties=None):
        node = ET.Element(NS + kind, {"Sym": key, "Name": text})
        for field, value in (properties or {}).items():
            ET.SubElement(node, NS + field).text = value
        host[key] = (node, list(children))
        return key

    back = empty("MIGEM6-1", "Attribute", "MiSidebarBack", properties={"Value": "true"})
    host["MIGEM1-29"][1].insert(0, back)
    text = empty("MIGEM6-2", "Text", "", properties={
        "FixedWidth": "1.0", "FixedHeight": "1.0", "WrapText": "true",
        "TextAlignment": "0.0", "ForegroundColor": "=MiText", "IgnoreThemeProps": "true"})
    action = empty("MIGEM6-3", "Action", f"{ADAPTER}_emptyText(MiNativeMenu, MiSidebarLevel)", [text])
    empty_panel = empty("MIGEM6-4", "Panel", "Sidebar Empty State", [action], {
        "AnchorX": "0.0", "AnchorY": "0.20", "AnchorPointX": "0.0", "AnchorPointY": "0.0",
        "FixedWidth": host["MIGEM1-58"][0].find(NS + "FixedWidth").text,
        "FixedHeight": "0.25", "IgnoreThemeProps": "true"})
    condition = empty("MIGEM6-5", "Conditional", "Size(MiSidebarItems) == 0", [empty_panel])
    host["MIGEM1-56"][1].insert(0, condition)

    rail_changes = bind_dashboard(host, source_path) if dashboard else set()
    if dashboard:
        for node, _ in host.values():
            if node.get("Sym", "").startswith("MIGEM") or node.get("Sym", "") in NATIVE_CHANGES:
                node.set("Name", node.get("Name", "").replace("miStageTV", "miSageTV"))
    result = widget_root(original, host)
    before, after = canonical_graph(original), canonical_graph(result)
    changed = {key for key in before if before[key] != after[key]}
    if changed != NATIVE_CHANGES | rail_changes or before.keys() - after.keys():
        raise ValueError("Unexpected native Gemstone changes: " + repr(sorted(changed)))
    for key in translation.values():
        node = host[key][0]
        expressions = [node.get("Name", "")] + [child.text or "" for child in node]
        if any(old in value for value in expressions for old in (
                "mistv_DashboardV51", "mistv_SidebarV15", "mistv_ShellV9", "mistv_MenuModel")):
            raise ValueError("Unadapted stock sidebar expression: " + key)
    write_root(result, output)
    print("Gemstone target:", output, "; added widgets:", len(after) - len(before))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--source", type=Path, default=DEFAULT_SOURCE)
    parser.add_argument("--dashboard", action="store_true", help="Include the separate shared dashboard proof")
    parser.add_argument("--archive-sha256", default=ARCHIVE_SHA256,
                        help="Expected SHA-256 for an explicitly selected Gemstone base archive")
    args = parser.parse_args()
    build(args.source, args.archive, args.output, args.dashboard, args.archive_sha256)
