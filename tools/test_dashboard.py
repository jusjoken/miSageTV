import os
import re
import importlib.util
from decimal import Decimal
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET
from compare_stv import canonical_graph


BASE = Path(__file__).resolve().parents[1]
NS = "{urn:tv.sage/stv}"


class SidebarBehaviorTest(unittest.TestCase):
    def setUp(self):
        self.root = ET.parse(os.environ.get("MISTAGE_STV", BASE / "ui/miSageTV.xml")).getroot()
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
        self.assertEqual(self.widgets["MISTV65-1"].get("Name"), "MenuTitle")
        self.assertEqual(self.widgets["MISTV65-1"].findtext(NS + "Value"), '"miSageTV"')
        self.assertIn('"Dashboard"', self.widgets["MISTV5-38"].get("Name"))
        self.assertEqual(self.widgets["MISTV5-49"].find(NS + "Menu").get("Ref"), "0")
        self.assertEqual(self.widgets["MISTV50-5"].get("Name"),
                         'mistv_SidebarArtworkV55_image(gBGMainMenuSubmenuImage, GetUIComponentForVariable("MiSidebar", true))')

    def test_dashboard_references_native_header_for_ui_mods(self):
        graph = canonical_graph(self.root)
        self.assertIn("OPUS4A-125440", graph["MISTV9-2"][3])
        self.assertIn("OPUS4A-125444", graph["MISTV9-2"][3])
        self.assertEqual(self.widgets["MISTV9-2"].findtext(NS + "FixedHeight"), "1.0")
        self.assertNotEqual(self.widgets["MISTV9-2"].findtext(NS + "MouseTransparency"), "true")
        self.assertNotIn("MISTV16-155", graph)

    def test_hidden_sidebar_header_menu_uses_home(self):
        graph = canonical_graph(self.root)
        self.assertIn("MISTV66-1", graph["OPUS4A-180380"][3])
        self.assertIn("hide_collapsed_sidebar", graph["MISTV66-1"][1])
        self.assertIn("MiContent == true", graph["MISTV66-1"][1])
        self.assertEqual(self.widgets["MISTV66-2"].findtext(NS + "FixedWidth"), "0.16")
        self.assertEqual(self.widgets["MISTV66-2"].findtext(NS + "ZOffset"), "1")
        self.assertEqual(graph["MISTV66-6"][1], 'SageCommand("Home")')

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

    def test_section_cell_uses_native_importable_panel_and_compact_spacing(self):
        cell = self.widgets["MISTV17-154"]
        wrapper = cell.find(NS + "Panel")
        self.assertIsNotNone(wrapper)
        self.assertIn(self.widgets["MISTV17-155"], list(wrapper))
        cell_height = wrapper.findtext(NS + "FixedHeight")
        self.assertIn('0.815 / 0.875', cell_height)
        self.assertIn('0.46, 0.42', cell_height)
        self.assertIn('0.35, 0.32', cell_height)
        self.assertNotIn("MISTV28-5", self.widgets)
        self.assertEqual(wrapper.findtext(NS + "IgnoreThemeProps"), "true")
        self.assertEqual(self.widgets["MISTV17-155"].findtext(NS + "FixedHeight"), "1.0")
        table = self.widgets["MISTV17-190"]
        self.assertEqual(table.findtext(NS + "AnchorY"), "=0.13")
        self.assertIn("twoLineRow", table.findtext(NS + "FixedHeight"))
        for old, compact in (("0.46", "0.42"), ("0.35", "0.32")):
            self.assertLessEqual(abs(Decimal(old) * Decimal("0.87") - Decimal(compact) * Decimal("0.952")),
                                 Decimal("0.001"))
        rows = self.widgets["MISTV17-148"]
        self.assertEqual(rows.findtext(NS + "AnchorY"), "0.055")
        self.assertEqual(rows.findtext(NS + "FixedHeight"), "0.875")

    def test_caption_lines_have_room_and_do_not_overlap(self):
        primary = self.widgets["MISTV17-224"]
        start = Decimal(primary.findtext(NS + "AnchorY"))
        end = start + Decimal(primary.findtext(NS + "FixedHeight"))
        for symbol in ("MISTV46-6", "MISTV17-227"):
            subtitle = self.widgets[symbol]
            subtitle_start = Decimal(subtitle.findtext(NS + "AnchorY"))
            self.assertGreaterEqual(subtitle_start, end)
            self.assertLessEqual(subtitle_start + Decimal(subtitle.findtext(NS + "FixedHeight")), 1)
            self.assertGreaterEqual(Decimal(subtitle.findtext(NS + "FixedHeight")), Decimal("0.10"))

    def test_media_paging_keeps_padding_unfocusable_and_pages_by_width(self):
        source = self.widgets["MISTV17-189"]
        self.assertIn("DashboardLayoutV51_pageCards", source.get("Name"))
        item = self.widgets["MISTV17-192"]
        self.assertIn('!= "pagepad"', item.findtext(NS + "FocusableCondition"))
        self.assertIn('== "pagepad"', item.findtext(NS + "MouseTransparency"))
        for symbol in ("MISTV68-2", "MISTV68-8"):
            action = self.widgets[symbol]
            self.assertIn("DashboardLayoutV51_pageTarget", action.get("Name"))
            children = action.find(NS + "Conditional").findall(NS + "Action")
            self.assertEqual(len(children), 2)
            self.assertIn("EnsureVisibilityForVariable", children[0].get("Name"))
            self.assertIn("SetFocusForVariable", children[1].get("Name"))

    def test_dashboard_settings_list_keeps_its_wrapped_text_properties(self):
        label = self.widgets["MISTV17-73"]
        self.assertEqual(label.findtext(NS + "IgnoreThemeProps"), "true")
        self.assertEqual(label.findtext(NS + "WrapText"), "true")
        self.assertEqual(label.findtext(NS + "TextAlignment"), "0.0")

    def test_fully_visible_shelf_count_fits_the_scroll_viewport(self):
        rows = int(self.widgets["MISTV17-153"].findtext(NS + "NumRows"))
        shelf_height = Decimal("0.815") / Decimal("0.875") * Decimal("0.46")
        self.assertLessEqual(rows * shelf_height, Decimal(1))
        self.assertGreater((rows + 1) * shelf_height, Decimal(1))

    def test_dashboard_reclaims_gutter_without_covering_the_rail(self):
        content = self.widgets["MISTV4-20"]
        self.assertIn("0.05 + MiSidebarEdgeWidth", content.findtext(NS + "AnchorX"))
        self.assertIn("0.95 - MiSidebarEdgeWidth", content.findtext(NS + "FixedWidth"))
        for symbol in ("MISTV9-2", "MISTV17-148"):
            panel = self.widgets[symbol]
            gap = Decimal(panel.findtext(NS + "AnchorX"))
            width = Decimal(panel.findtext(NS + "FixedWidth"))
            self.assertGreater(gap, 0)
            self.assertLessEqual(gap, Decimal("0.015"))
            self.assertGreaterEqual(width, Decimal("0.95"))
            self.assertEqual(gap + width, 1)
        configure = self.widgets["MISTV17-126"]
        self.assertEqual(configure.findtext(NS + "AnchorX"), "1.0")
        cell_width = Decimal(self.widgets["MISTV17-154"].findtext(NS + "FixedWidth"))
        track_width = Decimal(self.widgets["MISTV28-19"].findtext(NS + "FixedWidth"))
        self.assertEqual(cell_width + track_width, 1)

    def test_expanded_footer_reserves_space_and_only_options_is_focusable(self):
        footer = self.widgets["MISTV64-2"]
        condition = self.widgets["MISTV64-1"]
        self.assertEqual(condition.get("Name"), "MiSidebarExpanded")
        self.assertIn(footer, list(condition))
        self.assertEqual(len(list(footer.iter(NS + "Item"))), 1)
        self.assertEqual(self.widgets["MISTV64-8"].get("Name"), "MiSidebarFooter")
        self.assertIn('"miSageTV v:"', self.widgets["MISTV64-5"].get("Name"))
        self.assertIn("MiSageTVVersion", self.widgets["MISTV64-5"].get("Name"))
        self.assertNotIn("MISTV64-27", self.widgets)
        close = self.widgets["MISTV12-26"]
        symbols = [child.get("Sym") for child in close]
        self.assertEqual(symbols, ["MISTV12-27", "MISTV12-28", "MISTV64-28", "MISTV64-29"])
        self.assertIn('SetFocusForVariable("MiSidebarFooter",true)',
                      self.widgets["MISTV64-29"].get("Name"))
        self.assertIn('FindWidgetBySymbol("MISTV12-4")', self.widgets["MISTV64-15"].get("Name"))
        table = self.widgets["MISTV5-34"]
        self.assertEqual(table.findtext(NS + "FixedHeight"), "=If(MiSidebarExpanded, 0.68, 0.76)")
        self.assertLessEqual(Decimal(table.findtext(NS + "AnchorY")) + Decimal("0.68"),
                             Decimal(footer.findtext(NS + "AnchorY")))
        self.assertLessEqual(Decimal(footer.findtext(NS + "AnchorY"))
                             + Decimal(footer.findtext(NS + "FixedHeight")), 1)
        self.assertIn('SetFocusForVariable("MiSidebarFooter",true)', self.widgets["MISTV64-24"].get("Name"))
        self.assertIn("MiSidebarItems", self.widgets["MISTV64-17"].get("Name"))
        for symbol in ("MISTV64-17", "MISTV64-20"):
            expression = self.widgets[symbol].get("Name")
            self.assertLess(expression.index("EnsureVisibilityForVariable"),
                            expression.index('SetFocusForVariable("MiSidebarNode"'))
            self.assertIn('SetFocusForVariable("MiSidebar",true)', expression)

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

    def test_settings_use_native_translucent_panels_and_button_themes(self):
        for panel in ("MISTV13-24", "MISTV17-56"):
            self.assertFalse(self.widgets[panel].findall(NS + "Shape"))
            self.assertTrue(any(theme.get("Ref") == "10107"
                                for theme in self.widgets[panel].findall(NS + "Theme")))
        for image, alpha in (("MISTV13-12", "0.6"), ("MISTV17-44", "0.9")):
            self.assertEqual(self.widgets[image].findtext(NS + "ForegroundAlpha"), alpha)
        for item, text in (("MISTV19-46", "MISTV19-52"),
                           ("MISTV19-25", "MISTV19-31"),
                           ("MISTV19-35", "MISTV19-41")):
            self.assertEqual(self.widgets[item].findtext(NS + "IgnoreThemeProps"), "true")
            self.assertEqual(self.widgets[item].find(NS + "Conditional").get("Ref"), "32395")
            self.assertEqual(self.widgets[item].findtext(NS + "FixedHeight"), "0.06")
            self.assertEqual(self.widgets[item].findtext(NS + "AnchorY"),
                             "0.84" if item == "MISTV19-35" else "0.92")
            self.assertFalse(list(self.widgets[item].iter(NS + "Shape")))
            self.assertEqual(self.widgets[text].find(NS + "Theme").get("Ref"), "4874")
        for title in ("MISTV12-7", "MISTV17-60"):
            self.assertEqual(self.widgets[title].find(NS + "Theme").get("Ref"), "10113")
            self.assertEqual(self.widgets[title].findtext(NS + "IgnoreThemeProps"), "false")
            self.assertIsNone(self.widgets[title].find(NS + "FontStyle"))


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


class GemstoneOptionsTest(unittest.TestCase):
    def test_selected_list_text_uses_readable_foreground(self):
        spec = importlib.util.spec_from_file_location("build_gemstone", BASE / "tools/build-gemstone.py")
        gemstone = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(gemstone)
        host_theme = ET.Element(NS + "Theme")
        for field in ("ForegroundColor", "ForegroundSelectedColor", "ForegroundShadowColor",
                      "ForegroundShadowAlpha", "ForegroundShadowSelectedColor", "ForegroundShadowSelectedAlpha"):
            ET.SubElement(host_theme, NS + field).text = "=white" if field == "ForegroundColor" else "=black"
        host = {"JUSJOKEN-3084918": (host_theme, [])}
        for key in ("3084916", "3085643", "3084897", "2614237", "11697008", "11697009", "11697010", "11697011"):
            host["JUSJOKEN-" + key] = (ET.Element(NS + "Panel"), [])
        source = {}
        for menu, theme, popup, background, width, body, header in (
                ("MISTV12-4", "MISTV13-1", "MISTV13-2", "MISTV13-12", "MISTV13-23", "MISTV13-25", "MISTV12-7"),
                ("MISTV17-11", "MISTV17-33", "MISTV17-34", "MISTV17-44", "MISTV17-54", "MISTV17-58", "MISTV17-60")):
            for key, kind, children in ((menu, "OptionsMenu", [theme, popup, body]),
                                        (theme, "Theme", []), (popup, "Panel", [background]),
                                        (background, "Image", []), (width, "Attribute", []),
                                        (body, "Panel", [header]), (header, "Text", [])):
                source[key] = (ET.Element(NS + kind), children)
        gemstone.restyle_options(source, host)
        for theme in ("MISTV13-1", "MISTV17-33"):
            self.assertEqual(source[theme][0].findtext(NS + "ForegroundSelectedColor"), "=white")


if __name__ == "__main__":
    unittest.main()
