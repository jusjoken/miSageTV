import os
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET
from compare_stv import canonical_graph


BASE = Path(__file__).resolve().parents[1]
NS = "{urn:tv.sage/stv}"


class SidebarBehaviorTest(unittest.TestCase):
    def setUp(self):
        self.root = ET.parse(os.environ.get("MISTAGE_STV", BASE / "miStageTV-v58.xml")).getroot()
        self.widgets = {node.get("Sym"): node for node in self.root.iter() if node.get("Sym")}

    def test_home_toggles_without_menu_navigation(self):
        branch = self.widgets["MISTV4-6"]
        toggle = branch.find(NS + "Conditional")
        self.assertIsNotNone(toggle)
        self.assertEqual(toggle.get("Name"), "MiSidebarExpanded")
        self.assertEqual(toggle.find(NS + "Branch").find(NS + "Action").get("Ref"), "900064")
        self.assertEqual(toggle.findall(NS + "Branch")[1].find(NS + "Action").get("ID"), "900063")
        self.assertFalse(list(toggle.iter(NS + "Menu")))

    def test_hidden_sidebar_has_no_rendering_or_reserved_space(self):
        sidebar = self.widgets["MISTV3-24"]
        self.assertIn('GetProperty("mistagetv/hide_collapsed_sidebar", false)', sidebar.findtext(NS + "FixedWidth"))
        visible = self.widgets["MISTV56-1"]
        self.assertEqual(visible.get("Name"),
                         'MiSidebarExpanded || !GetProperty("mistagetv/hide_collapsed_sidebar", false)')
        self.assertIn(self.widgets["MISTV3-26"], list(visible))
        self.assertIn(self.widgets["MISTV3-27"], list(visible))
        for sym in ("MISTV4-20", "BASE-86630"):
            for field in ("AnchorX", "FixedWidth"):
                self.assertIn("hide_collapsed_sidebar", self.widgets[sym].findtext(NS + field))
        self.assertEqual(self.widgets["MISTV3-50"].findtext(NS + "Value"),
                         'If(GetProperty("mistagetv/hide_collapsed_sidebar", false), 1.0, 0.93)')

    def test_option_is_persistent_and_refreshes_entire_content(self):
        self.assertEqual(self.widgets["MISTV12-12"].get("Name"),
                         'CreateArray("Navigation", "Hide Collapsed Sidebar")')
        self.assertEqual(self.widgets["MISTV12-13"].findtext(NS + "NumRows"), "2")
        self.assertIn('SetProperty("mistagetv/hide_collapsed_sidebar"', self.widgets["MISTV56-5"].get("Name"))
        self.assertEqual(self.widgets["MISTV12-29"].get("Name"), "Refresh()")
        self.assertIn("MiSidebarOptionsOriginalHidden", self.widgets["MISTV12-28"].get("Name"))
        self.assertIn(self.widgets["MISTV12-26"], list(self.widgets["MISTV17-1"]))

    def test_branding_and_dashboard_destination_preserved(self):
        self.assertTrue(any(node.tag == NS + "Text" and node.get("Name") == "miStageTV"
                            for node in self.root.iter()))
        self.assertIn('"Dashboard"', self.widgets["MISTV5-38"].get("Name"))
        self.assertEqual(self.widgets["MISTV5-49"].find(NS + "Menu").get("Ref"), "0")
        self.assertEqual(self.widgets["MISTV50-5"].get("Name"),
                         'mistv_SidebarArtworkV55_image(gBGMainMenuSubmenuImage, GetUIComponentForVariable("MiSidebar", true))')

    def test_guide_context_geometry_is_updated_before_refresh(self):
        changed = self.widgets["MISTV12-28"]
        guide = changed[0]
        self.assertEqual(guide.tag, NS + "Conditional")
        self.assertEqual(guide.get("Name"), 'MiSidebarPage == "Guide"')
        actions = guide.findall(NS + "Action")
        self.assertEqual(len(actions), 2)
        for action, variable, values in zip(actions, ("MenuContentWidth", "MenuContentStartX"),
                                           ("1.0, 0.93", "0.0, 0.07")):
            self.assertIn('SetVariableForUIComponent(GetUIComponentForVariable("MiSidebar", true)', action.get("Name"))
            self.assertIn('"' + variable + '"', action.get("Name"))
            self.assertIn(values, action.get("Name"))
        self.assertEqual(changed[1].get("Name"), "Refresh()")

    def test_section_cell_uses_native_importable_panel_with_unchanged_height(self):
        cell = self.widgets["MISTV17-154"]
        wrapper = cell.find(NS + "Panel")
        self.assertIsNotNone(wrapper)
        self.assertIn(self.widgets["MISTV28-6"], list(wrapper))
        self.assertEqual(wrapper.findtext(NS + "FixedHeight"),
                         '=If(MiDashboardSection == "shortcuts", 0.16, 0.43)')
        self.assertEqual(wrapper.findtext(NS + "IgnoreThemeProps"), "true")
        self.assertEqual(self.widgets["MISTV17-155"].findtext(NS + "FixedHeight"), "1.0")

    def test_scrollbar_markers_belong_to_transparent_components_not_shapes(self):
        for panel_sym, shape_sym, marker_sym in (
                ("MISTV58-2", "MISTV28-24", "MISTV28-25"),
                ("MISTV58-3", "MISTV28-43", "MISTV28-44")):
            wrapper = self.widgets[panel_sym]
            shape = self.widgets[shape_sym]
            self.assertIn(self.widgets[marker_sym], list(wrapper))
            self.assertIn(shape, list(wrapper))
            self.assertFalse(shape.findall(NS + "Attribute"))
            self.assertEqual(wrapper.findtext(NS + "FixedWidth"), "0.016")
            self.assertEqual(wrapper.findtext(NS + "MouseTransparency"), "true")
            self.assertEqual(wrapper.findtext(NS + "IgnoreThemeProps"), "true")
            self.assertEqual(shape.findtext(NS + "FixedWidth"), "1.0")
            self.assertEqual(shape.findtext(NS + "FixedHeight"), "1.0")


class CanonicalGraphTest(unittest.TestCase):
    def test_serialization_ids_and_definition_order_do_not_change_graph(self):
        first = ET.fromstring('<Module><Panel Sym="P"><Text Sym="T" ID="1" Name="Title"/>'
                              '<Text Sym="U" ID="2" Name="Subtitle"/></Panel></Module>')
        second = ET.fromstring('<Module><Text Sym="U" ID="8" Name="Subtitle"/>'
                               '<Text Sym="T" ID="9" Name="Title"/>'
                               '<Panel Sym="P"><Text Ref="9"/><Text Ref="8"/></Panel></Module>')
        self.assertEqual(canonical_graph(first), canonical_graph(second))

    def test_child_order_and_properties_are_semantically_significant(self):
        source = '<Module><Panel Sym="P"><FixedWidth>{}</FixedWidth>{}</Panel>' \
                 '<Text Sym="T" ID="1"/><Text Sym="U" ID="2"/></Module>'
        first = canonical_graph(ET.fromstring(source.format("0.5", '<Text Ref="1"/><Text Ref="2"/>')))
        for width, children in (("0.5", '<Text Ref="2"/><Text Ref="1"/>'),
                                ("1.0", '<Text Ref="1"/><Text Ref="2"/>')):
            self.assertNotEqual(first, canonical_graph(ET.fromstring(source.format(width, children))))


if __name__ == "__main__":
    unittest.main()
