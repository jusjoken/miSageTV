import importlib.util
from pathlib import Path
import sys
import tempfile
import unittest
import xml.etree.ElementTree as ET

spec = importlib.util.spec_from_file_location(
    "gemstone_v7", Path(__file__).with_name("build-gemstone-proof-v7.py"))
v7 = importlib.util.module_from_spec(spec)
spec.loader.exec_module(v7)
ARCHIVE = Path(sys.argv.pop(1))


class DynamicStateTest(unittest.TestCase):
    def test_refresh_precedes_level_and_empty_state_keeps_back_focus(self):
        with tempfile.TemporaryDirectory() as scratch:
            output = Path(scratch) / "proof.xml"
            v7.build(ARCHIVE, output)
            graph = v7.v5.v4.v3.v2.flat_widgets(ET.parse(output).getroot())
        prepare, children = graph["MIGEM4-1"]
        self.assertEqual(prepare.get("Name"), "mistv_GemstoneSidebarV7_prepare(MiNativeMenu, MiSidebarNode)")
        level, = children
        self.assertEqual([key for key, (_, refs) in graph.items() if level in refs], ["MIGEM4-1"])
        self.assertIn('"MiSidebarBack"', graph["MIGEM1-83"][0].get("Name"))
        self.assertIn("MIGEM6-1", graph["MIGEM1-29"][1])
        self.assertEqual(graph["MIGEM1-56"][1][0], "MIGEM6-5")
        self.assertEqual(graph["MIGEM6-5"][0].get("Name"), "Size(MiSidebarItems) == 0")
        self.assertEqual(graph["MIGEM6-3"][0].get("Name"),
                         "mistv_GemstoneSidebarV7_emptyText(MiNativeMenu, MiSidebarLevel)")
        self.assertEqual(graph["MIGEM6-2"][0].get("Name"), "")


if __name__ == "__main__":
    unittest.main()
