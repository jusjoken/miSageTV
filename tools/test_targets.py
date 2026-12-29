import importlib.util
from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import patch
import xml.etree.ElementTree as ET
import zipfile

from compare_stv import canonical_graph
import stv_source


def load_builder(name):
    spec = importlib.util.spec_from_file_location(
        name, Path(__file__).with_name("build-" + name + ".py"))
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


STOCK = load_builder("stock")
GEMSTONE = load_builder("gemstone")
SOURCE = STOCK.DEFAULT_SOURCE
ARCHIVE, ACCEPTED = map(Path, sys.argv[1:3])
del sys.argv[1:3]
NS = "{urn:tv.sage/stv}"


class TargetBuildTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.scratch = tempfile.TemporaryDirectory()
        cls.addClassCleanup(cls.scratch.cleanup)
        cls.directory = Path(cls.scratch.name)
        cls.stock = cls.directory / "stock.xml"
        cls.gemstone = cls.directory / "gemstone.xml"
        STOCK.build(SOURCE, cls.stock)
        GEMSTONE.build(SOURCE, ARCHIVE, cls.gemstone)

    def test_common_release_version_changes_both_targets_and_rejects_invalid_input(self):
        version = self.directory / "VERSION"
        with patch.object(stv_source, "VERSION_FILE", version):
            for invalid in ("1.2", "01.2.3", "1.2.3-beta", ""):
                version.write_text(invalid, encoding="ascii")
                with self.assertRaisesRegex(ValueError, "x.x.x"):
                    stv_source.read_version()
            version.unlink()
            with self.assertRaises(FileNotFoundError):
                stv_source.read_version()
            version.write_text("2.3.4\n", encoding="ascii")
            stock = self.directory / "versioned-stock.xml"
            gemstone = self.directory / "versioned-gemstone.xml"
            STOCK.build(SOURCE, stock, dashboard_runtime=65)
            GEMSTONE.build(SOURCE, ARCHIVE, gemstone, dashboard=True)
            for target, symbol in ((stock, "MISTV64-3"), (gemstone, "MIGEMSHARED64-3")):
                graph = canonical_graph(ET.parse(target).getroot())
                self.assertEqual(dict(graph[symbol][2])[NS + "Value"], '"2.3.4"')
                self.assertNotIn("@MISAGETV_VERSION@", target.read_text())

    def test_accepted_graphs_are_preserved_without_historical_generators(self):
        self.assertEqual(self.stock.read_bytes(),
                         SOURCE.read_bytes().replace(b"@MISAGETV_VERSION@", STOCK.read_version().encode("ascii")))
        self.assertEqual(canonical_graph(ET.parse(self.gemstone).getroot()),
                         canonical_graph(ET.parse(ACCEPTED).getroot()))
        with zipfile.ZipFile(ARCHIVE) as bundle:
            original = canonical_graph(ET.fromstring(bundle.read("SageTV7/Gemstone.xml")))
        result = canonical_graph(ET.parse(self.gemstone).getroot())
        self.assertFalse(original.keys() - result.keys())
        self.assertEqual({key for key in original if original[key] != result[key]},
                         GEMSTONE.NATIVE_CHANGES)

    def test_one_shared_visual_change_reaches_both_targets(self):
        root = ET.parse(SOURCE).getroot()
        panel = next(node for node in root.iter() if node.get("Sym") == "MISTV3-24")
        panel.find(NS + "FixedHeight").text = "0.98"
        source = self.directory / "edited-source.xml"
        ET.ElementTree(root).write(source, encoding="utf-8", xml_declaration=True)
        stock, gemstone = self.directory / "edited-stock.xml", self.directory / "edited-gemstone.xml"
        STOCK.build(source, stock)
        GEMSTONE.build(source, ARCHIVE, gemstone)
        for target in (stock, gemstone):
            panels = [node for node in ET.parse(target).getroot().iter()
                      if node.get("Sym") and node.tag == NS + "Panel"
                      and node.get("Name") == "Modern Sidebar"]
            self.assertEqual(len(panels), 1)
            self.assertEqual(panels[0].findtext(NS + "FixedHeight"), "0.98")
        before, after = [canonical_graph(ET.parse(path).getroot())
                         for path in (self.gemstone, gemstone)]
        self.assertEqual({key for key in before if before[key] != after[key]}, {"MIGEM1-1"})

    def test_wrong_base_missing_bindings_and_existing_outputs_fail_explicitly(self):
        with self.assertRaisesRegex(ValueError, "overwrite"):
            STOCK.build(SOURCE, self.stock)
        with self.assertRaisesRegex(ValueError, "overwrite"):
            GEMSTONE.build(SOURCE, ARCHIVE, self.gemstone)
        wrong = self.directory / "wrong.zip"
        wrong.write_bytes(b"not the verified Gemstone release")
        output = self.directory / "rejected.xml"
        with self.assertRaisesRegex(ValueError, "SHA-256"):
            GEMSTONE.build(SOURCE, wrong, output)
        with self.assertRaisesRegex(ValueError, "SHA-256"):
            GEMSTONE.build(SOURCE, ARCHIVE, output, archive_sha256="0" * 64)
        self.assertFalse(output.exists())
        root = ET.parse(SOURCE).getroot()
        panel = next(node for node in root.iter() if node.get("Sym") == "MISTV3-24")
        panel.set("Sym", "UNEXPECTED-1")
        missing = self.directory / "missing-source.xml"
        ET.ElementTree(root).write(missing, encoding="utf-8", xml_declaration=True)
        with self.assertRaisesRegex(ValueError, "MISTV3-24"):
            GEMSTONE.build(missing, ARCHIVE, output)
        self.assertFalse(output.exists())

    def test_shared_widget_insertion_preserves_existing_target_bindings(self):
        root = ET.parse(SOURCE).getroot()
        panel = next(node for node in root.iter() if node.get("Sym") == "MISTV3-24")
        shape = ET.Element(NS + "Shape", {
            "Sym": "MISTV60-1", "ID": "9000000", "Name": "Shared decoration"})
        ET.SubElement(shape, NS + "ShapeType").text = "Rectangle"
        panel.insert(0, shape)
        source = self.directory / "inserted-source.xml"
        ET.ElementTree(root).write(source, encoding="utf-8", xml_declaration=True)
        stock, gemstone = self.directory / "inserted-stock.xml", self.directory / "inserted-gemstone.xml"
        STOCK.build(source, stock)
        GEMSTONE.build(source, ARCHIVE, gemstone)
        stock_graph = canonical_graph(ET.parse(stock).getroot())
        before, after = [canonical_graph(ET.parse(path).getroot())
                         for path in (self.gemstone, gemstone)]
        self.assertIn("MISTV60-1", stock_graph)
        self.assertEqual(after.keys() - before.keys(), {"MIGEMSHARED60-1"})
        self.assertFalse(before.keys() - after.keys())
        self.assertEqual({key for key in before if before[key] != after[key]}, {"MIGEM1-1"})
        self.assertEqual(after["MIGEM1-1"][3][0], "MIGEMSHARED60-1")

    def test_gemstone_music_and_photo_cards_use_native_browsers(self):
        output = self.directory / "media-browsers.xml"
        GEMSTONE.build(SOURCE, ARCHIVE, output, dashboard=True)
        graph = canonical_graph(ET.parse(output).getroot())
        action = graph["MIGEMDASH17-229"]
        self.assertEqual(action[3], ())
        self.assertIn('MiDashboardKind == "photo" || MiDashboardSection == "photos"', action[1])
        self.assertIn('ExecuteWidgetChainInCurrentMenuContext', action[1])
        self.assertIn('"OPUS4A-174617"', action[1])
        self.assertIn('"OPUS4A-174644"', action[1])
        self.assertIn("MIGEMDASH17-229", graph["MIGEMDASH17-230"][3])

    def test_dashboard_is_separate_and_preserves_native_menu_and_shared_cards(self):
        output = self.directory / "dashboard.xml"
        GEMSTONE.build(SOURCE, ARCHIVE, output, dashboard=True)
        graph = canonical_graph(ET.parse(output).getroot())
        before = canonical_graph(ET.parse(self.gemstone).getroot())
        changed = {key for key in before if not key.startswith("MIGEM") and before[key] != graph[key]}
        self.assertGreater(len(changed), 50)
        self.assertTrue({"BASE-44343", "BASE-44359", "BASE-57922"} <= changed)
        for key in changed:
            if key in ("BASE-88605", "OPUS4A-174696"):
                self.assertEqual(before[key][:3], graph[key][:3])
                self.assertEqual(before[key][3], graph[key][3][:-1])
                continue
            if key == "JUSJOKEN-4275893":
                self.assertEqual(before[key][:3], graph[key][:3])
                self.assertEqual(before[key][3], ("TQSCK-1497",))
                self.assertEqual(graph[key][3], ("MIGEMWIDGET-FOCUS",))
                continue
            if key in ("JUSJOKEN-6197620", "OPUS4A-180380"):
                self.assertEqual(before[key][:3], graph[key][:3])
                self.assertEqual(before[key][3], graph[key][3][1:])
                self.assertEqual(graph[key][3][0], {
                    "JUSJOKEN-6197620": "MIGEMOPTIONS-CONDITION",
                    "OPUS4A-180380": "MIGEMHEADER66-1",
                }[key])
                continue
            if graph[key][0] != NS + "Menu":
                self.assertIn(key, GEMSTONE.NATIVE_CHANGES)
                self.assertEqual((before[key][0], before[key][1].replace("miStageTV", "miSageTV"),
                                  before[key][2], before[key][3]), graph[key])
                continue
            self.assertEqual(before[key][:3], graph[key][:3])
            self.assertEqual(graph[key][0], NS + "Menu")
            self.assertIn("MIGEMCONTENT-" + key, graph[key][3])
            self.assertIn("MIGEMRAIL-ROOT", graph[key][3])
        self.assertFalse(before.keys() - graph.keys())
        self.assertEqual(graph["MIGEMDASH-1"][1], "miSageTV Dashboard")
        self.assertEqual(graph["BASE-44343"][1], "Main Menu")
        self.assertEqual(graph["MIGEMDASH17-229"][3], ())
        self.assertIn('ExecuteWidgetChainInCurrentMenuContext', graph["MIGEMDASH17-229"][1])
        self.assertIn('"OPUS4A-174617"', graph["MIGEMDASH17-229"][1])
        self.assertIn('"OPUS4A-174644"', graph["MIGEMDASH17-229"][1])
        self.assertIn("DashboardV66", graph["MIGEMDASH17-254"][1])
        self.assertIn("MIGEMDASH58-1", graph["MIGEMDASH17-154"][3])
        self.assertIn("MIGEMDASH-2", graph["MIGEMDASH-1"][3])
        self.assertIn("MIGEMRAIL-ROOT", graph["MIGEMDASH-1"][3])
        self.assertEqual(graph["MIGEMDASH17-125"][3], ("JUSJOKEN-3084836",))
        self.assertIn("JUSJOKEN-3084836", graph["MIGEMDASH17-126"][3])
        self.assertNotIn("MIGEMDASH17-5", graph["MIGEMDASH17-126"][3])
        self.assertIn('"MIGEMDASH-1"', graph["MIGEMOPTIONS-CONDITION"][1])
        self.assertEqual(graph["MIGEMOPTIONS-ITEM"][3][1], "MIGEMDASH17-5")
        self.assertIn("JUSJOKEN-3684948", graph["MIGEMDASH-1"][3])
        self.assertIn("JUSJOKEN-3689963", graph["MIGEMWIDGET-TOGGLE"][3])
        self.assertIn("MIGEMWIDGET-RIGHT", graph["MIGEMDASH17-126"][3])
        self.assertEqual(dict(graph["MIGEMWIDGET-RIGHT"][2])[NS + "ListenerEvent"], "Right")
        self.assertIn("Gemstone_Widget_GetLiveWidgets()", graph["MIGEMWIDGET-RIGHT-VISIBLE"][1])
        self.assertIn("Gemstone_Widget_ShowWidgets()", graph["MIGEMWIDGET-RIGHT-VISIBLE"][1])
        self.assertIn('SetFocusForVariable("WidgetPanel",true)', graph["MIGEMWIDGET-RIGHT-FOCUS"][1])
        self.assertEqual(graph["MIGEMWIDGET-RIGHT-ELSE"][3], ("MIGEMWIDGET-RIGHT-PASSIVE",))
        self.assertEqual(graph["MIGEMWIDGET-RIGHT-FOCUS"][3], ("MIGEMWIDGET-RIGHT-PASSIVE",))
        self.assertEqual(graph["MIGEMWIDGET-RIGHT-PASSIVE"][1], "PassiveListen()")
        self.assertIn('GetWidgetSymbol(GetCurrentMenuWidget()) == "MIGEMDASH-1"',
                      graph["MIGEMWIDGET-FOCUS"][1])
        self.assertEqual(graph["MIGEMWIDGET-FOCUS-ELSE"][3], ("TQSCK-1497",))
        self.assertIn("GetUIComponentLastFocusedChild", graph["MIGEMWIDGET-FOCUS-LAST"][1])
        self.assertIn("MiDashboardConfigure", graph["MIGEMWIDGET-FOCUS-FALLBACK"][1])
        width = dict(graph["MIGEMDASH4-20"][2])[NS + "FixedWidth"]
        self.assertIn("Gemstone_Widget_ShowWidgets()", width)
        self.assertIn("Gemstone_Widget_AllowWidgetToggle()", width)
        self.assertIn("MIGEMHEADER66-1", graph["OPUS4A-180380"][3])
        self.assertEqual(dict(graph["MIGEMHEADER66-2"][2])[NS + "FixedWidth"], "0.16")
        self.assertEqual(dict(graph["MIGEMHEADER66-2"][2])[NS + "ZOffset"], "1")
        self.assertEqual(dict(graph["MIGEMDASH17-126"][2])[NS + "FixedWidth"], "0.20")
        poster_panel = dict(graph["MIGEMDASH29-1"][2])
        self.assertIn("DashboardLayoutV66_artHeight", poster_panel[NS + "FixedHeight"])
        self.assertIn("DashboardLayoutV66_artWidth", poster_panel[NS + "FixedWidth"])
        self.assertIn("0.0,1.0", dict(graph["MIGEMDASH41-2"][2])[NS + "ForegroundAlpha"])
        poster_image = dict(graph["MIGEMDASH22-11"][2])
        self.assertIn("gPosterMask", poster_image[NS + "DiffuseFile"])
        self.assertIn("GetUIComponentHeight", poster_panel[NS + "FixedWidth"])
        self.assertIn("GetUIComponentWidth", poster_panel[NS + "FixedWidth"])
        self.assertIn("GetFullUIHeight()", poster_panel[NS + "FixedWidth"])
        self.assertIn("GetFullUIHeight()", poster_panel[NS + "FixedHeight"])
        self.assertIn("MIGEMPOSTER-LAYERS", graph["MIGEMDASH29-1"][3])
        self.assertEqual(graph["MIGEMPOSTER-LAYERS"][3],
                         ("JUSJOKEN-1504513", "JUSJOKEN-1504518"))
        self.assertIn("gPosterHighlight", graph["MIGEMDASH41-1"][1])
        # The STV expression parser rejects unquoted hex colour literals.
        self.assertIn('"0xFFFFFF"', dict(graph["MIGEMDASH29-3"][2])[NS + "ForegroundColor"])
        stock_graph = canonical_graph(ET.parse(self.stock).getroot())
        for target_graph, prefix in ((stock_graph, "MISTV"), (graph, "MIGEMDASH")):
            self.assertIn("OPUS4A-125440", target_graph[prefix + "9-2"][3])
            self.assertIn("OPUS4A-125444", target_graph[prefix + "9-2"][3])
            self.assertEqual(dict(target_graph[prefix + "65-1"][2])[NS + "Value"], '"miSageTV"')
        self.assertEqual(graph["BASE-88605"][3][-1], "MIGEMSTARTUP-ARM")
        self.assertEqual(graph["OPUS4A-174696"][3][-1], "MIGEMSTARTUP-CHECK")
        self.assertIn("MiGemDashboardStartupPending == true", graph["MIGEMSTARTUP-CHECK"][1])
        self.assertIn("!IsOptionsMenuOpen()", graph["MIGEMSTARTUP-CHECK"][1])
        self.assertIn('GetWidgetSymbol(GetCurrentMenuWidget()) == "BASE-44343"',
                      graph["MIGEMSTARTUP-CHECK"][1])
        self.assertEqual(graph["MIGEMSTARTUP-TRUE"][3],
                         ("MIGEMSTARTUP-CLEAR", "MIGEMSTARTUP-LAUNCH"))
        self.assertIn('AddGlobalContext("MiGemDashboardStartupPending",false)',
                      graph["MIGEMSTARTUP-CLEAR"][1])
        self.assertIn('LaunchMenuWidget(FindWidgetBySymbol("MIGEMDASH-1"))',
                      graph["MIGEMSTARTUP-LAUNCH"][1])
        self.assertEqual(dict(graph["MIGEMDASH17-153"][2])[NS + "NumRows"],
                         dict(stock_graph["MISTV17-153"][2])[NS + "NumRows"])
        runtime_stock = self.directory / "stock-runtime-65.xml"
        STOCK.build(SOURCE, runtime_stock, dashboard_runtime=65)
        runtime_graph = canonical_graph(ET.parse(runtime_stock).getroot())
        self.assertEqual(runtime_graph.keys(), stock_graph.keys())
        self.assertIn("DashboardV65", runtime_graph["MISTV17-254"][1])
        self.assertIn("DashboardLayoutV65", runtime_stock.read_text())
        for symbol in ("9-2", "17-148"):
            stock_geometry = dict(runtime_graph["MISTV" + symbol][2])
            gem_geometry = dict(graph["MIGEMDASH" + symbol][2])
            self.assertEqual(stock_geometry[NS + "AnchorX"], gem_geometry[NS + "AnchorX"])
            self.assertEqual(stock_geometry[NS + "FixedWidth"], gem_geometry[NS + "FixedWidth"])
        self.assertIn("MIGEMDASH12-4", graph)
        self.assertEqual(graph["MIGEMDASH12-4"][1], "Sidebar Options")
        self.assertIn("GemstoneSidebarV11_closeSettings", graph["MIGEMDASH12-26"][1])
        self.assertEqual(graph["MIGEMDASH12-26"][3], ())
        self.assertIn("MIGEMSETTINGS-FOCUS", graph["MIGEMDASH12-4"][3])
        self.assertEqual(graph["MIGEMSETTINGS-FOCUS"][1], "MenuNeedsDefaultFocus")
        self.assertIn('SetFocusForVariable("MiSidebarOption","Navigation")',
                      graph["MIGEMSETTINGS-SELECT"][1])
        rail_width = dict(graph["MIGEMRAIL-ROOT"][2])[NS + "FixedWidth"]
        self.assertEqual(rail_width, dict(graph["MIGEMDASH4-20"][2])[NS + "AnchorX"])
        self.assertIn("hide_collapsed_sidebar", rail_width)
        self.assertEqual(dict(graph["MIGEMRAIL1-1"][2])[NS + "FixedWidth"], "1.0")
        self.assertIn("GemstoneRailV12_open", graph["MIGEMRAIL1-86"][1])
        self.assertIn("MIGEMRAIL-POPUP", graph["MIGEM3-5"][3])
        self.assertEqual(dict(graph["MIGEMRAIL-POPUP"][2])[NS + "Value"], "true")
        self.assertIn("MIGEMRAIL-OPEN", graph["MIGEM3-5"][3])
        self.assertEqual(graph["MIGEMRAIL-OPEN"][1], "AfterMenuLoad")
        self.assertEqual(graph["MIGEMRAIL-OPEN"][3], ("MIGEMRAIL-REFRESH",))
        self.assertIn("MIGEMRAIL-REFRESH", graph["MIGEM3-1"][3])
        rail_condition = next(key for key in graph["MIGEMRAIL1-1"][3]
                              if graph[key][0] == NS + "Conditional")
        self.assertIn('GetUIComponentForVariable("MiGemSidebarPopup",true)==null',
                      graph[rail_condition][1])
        self.assertIn("0.05+MiSidebarEdgeWidth",
                      dict(graph["MIGEMCONTENT-BASE-44359"][2])[NS + "AnchorX"])
        self.assertIn("JUSJOKEN-2344758", graph["MIGEMCONTENT-BASE-44359"][3])
        for key, row in graph.items():
            if key.startswith("MIGEMDASH"):
                self.assertNotIn("mistv_MenuModel_discover", row[1])

        self.assertEqual(dict(graph["MIGEMSHARED64-3"][2])[NS + "Value"],
                         dict(runtime_graph["MISTV64-3"][2])[NS + "Value"])
        self.assertEqual(dict(graph["MIGEMSHARED64-3"][2])[NS + "Value"],
                         '"' + STOCK.read_version() + '"')
        self.assertEqual(graph["MIGEMSHARED64-1"][1], "MiSidebarExpanded")
        self.assertEqual(graph["MIGEMSHARED64-15"][1],
                         "mistv_GemstoneSidebarV11_openSettings(GetUIComponentContext())")
        self.assertNotIn("MISTV64-27", runtime_graph)
        self.assertNotIn("MIGEMSHARED64-27", graph)
        for field in ("AnchorY", "FixedHeight"):
            self.assertEqual(dict(graph["MIGEMSHARED64-2"][2])[NS + field],
                             dict(runtime_graph["MISTV64-2"][2])[NS + field])
        self.assertNotIn("@MISAGETV_VERSION@", runtime_stock.read_text())
        for panel in ("13-24", "17-56"):
            gem_properties = dict(graph["MIGEMDASH" + panel][2])
            stock_properties = dict(runtime_graph["MISTV" + panel][2])
            self.assertEqual(gem_properties.pop(NS + "IgnoreThemeProps"), "true")
            self.assertEqual(gem_properties, stock_properties)
            for target_graph, prefix in ((runtime_graph, "MISTV"), (graph, "MIGEMDASH")):
                children = target_graph[prefix + panel][3]
                self.assertIn("OPUS4A-126291", children)
                self.assertFalse(any(target_graph[child][0] == NS + "Shape" for child in children))
        for item in ("19-46", "19-25", "19-35"):
            self.assertEqual(dict(graph["MIGEMDASH" + item][2])[NS + "IgnoreThemeProps"], "true")
            self.assertIn("OPUS4A-176517", graph["MIGEMDASH" + item][3])


if __name__ == "__main__":
    unittest.main()
