import hashlib
import importlib.util
from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import patch
import xml.etree.ElementTree as ET
import zipfile


spec = importlib.util.spec_from_file_location(
    "package_dev_plugins", Path(__file__).with_name("package-dev-plugins.py"))
PACKAGER = importlib.util.module_from_spec(spec)
spec.loader.exec_module(PACKAGER)


class DevPluginPackagingTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        (self.root / "tools").mkdir()
        self.build = self.root / "build"
        self.build.mkdir()
        for name in ("LICENSE", "NOTICE"):
            (self.root / name).write_bytes(name.encode())
        for folder, names in ((self.root, PACKAGER.RUNTIME_JARS), (self.build, PACKAGER.BUILT_JARS)):
            for name in names:
                with zipfile.ZipFile(folder / name, "w") as jar:
                    jar.writestr("META-INF/MANIFEST.MF", name)
                    jar.writestr("mistv/" + name + ".class", name)
        for target in ("stock", "gemstone"):
            (self.root / "tools" / ("plugin-" + target + ".stvi")).write_text(target)
            (self.build / ("miSageTV-" + target + ".patch.xml")).write_text(
                '<Attribute Name="MiSageTVVersion" Sym="A-1">\n <Value>"0.0.1"</Value>\n</Attribute>')

        catalog = ET.Element("PluginRepository")
        for identifier in ("DiamondSTVi", "gemstone-api", "phoenix-api", "phoenix-core"):
            plugin = ET.SubElement(catalog, "SageTVPlugin")
            ET.SubElement(plugin, "Identifier").text = identifier
            ET.SubElement(plugin, "Version").text = "1.0"
            for index in range(2 if identifier == "DiamondSTVi" else 1):
                entry = ET.SubElement(plugin, "Package")
                ET.SubElement(entry, "Location").text = "https://example.invalid/package%d.zip" % index
                ET.SubElement(entry, "MD5").text = "old"
            if identifier in ("DiamondSTVi", "phoenix-core"):
                dep = ET.SubElement(plugin, "Dependency")
                ET.SubElement(dep, "Plugin").text = (
                    "gemstone-api" if identifier == "DiamondSTVi" else "phoenix-api")
                ET.SubElement(dep, "MinVersion").text = "1.0"
        ET.ElementTree(catalog).write(self.root / "catalog.xml")
        self.zip("gem-release.zip", {"SageTV7/GemstonePlugin.stvi": b"loader"})
        self.zip("gem-base.zip", {"SageTV7/Gemstone.xml": b"gemstone"})
        self.zip("defaults.zip", {"defaults": b"defaults"})
        self.zip("phoenix-api.zip", {"phoenix.jar": b"phoenix"})
        self.zip("phoenix-core.zip", {"core": b"core"})
        (self.root / "gemstone.jar").write_bytes(b"gemstone-jar")
        self.args = [
            "package-dev-plugins.py", "--output", str(self.root / "output"),
            "--catalog", str(self.root / "catalog.xml"),
            "--gemstone-release", str(self.root / "gem-release.zip"),
            "--gemstone-base", str(self.root / "gem-base.zip"),
            "--gemstone-jar", str(self.root / "gemstone.jar"),
            "--gemstone-defaults", str(self.root / "defaults.zip"),
            "--phoenix-api", str(self.root / "phoenix-api.zip"),
            "--phoenix-core", str(self.root / "phoenix-core.zip"),
            "--build", str(self.build), "--build-number", "2",
            "--server-package-dir", "/opt/sagetv/server/SageTVPluginsDev.d/packages-build2",
        ]

    def zip(self, name, entries):
        with zipfile.ZipFile(self.root / name, "w") as archive:
            for path, data in entries.items():
                archive.writestr(path, data)

    def run_packager(self):
        with patch.object(PACKAGER, "ROOT", self.root), \
             patch.object(PACKAGER, "ASSET_DIRS", ()), \
             patch.object(sys, "argv", self.args):
            PACKAGER.main()

    def test_repository_packages_and_checksums(self):
        self.run_packager()
        output = self.root / "output"
        repo = ET.parse(output / "miSageTV-dev.xml").getroot()
        plugins = {p.findtext("Identifier"): p for p in repo.findall("SageTVPlugin")}
        self.assertEqual(set(plugins), {
            "DiamondSTVi", "gemstone-api", "phoenix-api", "phoenix-core",
            "misagetv-runtime", "misagetv-stock", "misagetv-gemstone",
        })
        self.assertEqual(plugins["phoenix-api"].findtext("Version"), "3.6.0.2")
        for plugin in plugins.values():
            for entry in plugin.findall("Package"):
                location = entry.findtext("Location")
                self.assertTrue(location.startswith("file:///opt/sagetv/server/SageTVPluginsDev.d/packages-build2/"))
                data = (output / "packages-build2" / location.rsplit("/", 1)[-1]).read_bytes()
                self.assertEqual(entry.findtext("MD5"), hashlib.md5(data).hexdigest())
        for target in ("stock", "gemstone"):
            plugin = plugins["misagetv-" + target]
            self.assertEqual(plugin.findtext("STVImport"), "miSageTV-" + target + ".stvi")
            minimums = {dep.findtext("Plugin"): dep.findtext("MinVersion")
                        for dep in plugin.findall("Dependency")}
            self.assertEqual(minimums["misagetv-runtime"],
                             plugins["misagetv-runtime"].findtext("Version"))
            with zipfile.ZipFile(output / "packages-build2" /
                                 ("miSageTV-" + target + "-0.0.1-dev.zip")) as archive:
                self.assertIn(('<Value>"%s"</Value>' % plugin.findtext("Version")).encode(),
                              archive.read("miSageTV-" + target + ".patch.xml"))
        with zipfile.ZipFile(output / "packages-build2" / "miSageTV-runtime-0.0.1-dev.zip") as archive:
            self.assertEqual([n for n in archive.namelist() if n.startswith("JARs/")], ["JARs/misagetv.jar"])
            (self.root / "merged.jar").write_bytes(archive.read("JARs/misagetv.jar"))
        with zipfile.ZipFile(self.root / "merged.jar") as jar:
            self.assertEqual(len(jar.namelist()),
                             len(PACKAGER.RUNTIME_JARS + PACKAGER.BUILT_JARS) + 1)

    def test_rejects_conflicting_classes(self):
        for name, data in (("a.jar", "one"), ("b.jar", "two")):
            self.zip(name, {"mistv/A.class": data})
        with self.assertRaisesRegex(ValueError, "Conflicting"):
            PACKAGER.merge_jars([self.root / "a.jar", self.root / "b.jar"])

    def test_windows_server_path(self):
        self.args[self.args.index("--server-package-dir") + 1] = (
            r"C:\Program Files\SageTV\SageTVPluginsDev.d\packages-build2")
        self.run_packager()
        output = self.root / "output"
        self.assertTrue((output / "packages-build2").is_dir())
        repo = ET.parse(output / "miSageTV-dev.xml").getroot()
        for location in repo.iter("Location"):
            self.assertTrue(location.text.startswith(
                "file:///C:/Program%20Files/SageTV/SageTVPluginsDev.d/packages-build2/"))

    def test_rejects_stale_phoenix_archive_before_creating_repository(self):
        self.zip("phoenix-api.zip", {"phoenix.jar": b"current", "old.jar": b"stale"})
        with self.assertRaisesRegex(ValueError, "exactly phoenix.jar"):
            self.run_packager()
        self.assertFalse((self.root / "output").exists())

    def test_rejects_invalid_build_number_and_existing_output(self):
        self.args[self.args.index("--build-number") + 1] = "2147483648"
        with self.assertRaisesRegex(ValueError, "Build number"):
            self.run_packager()
        self.args[self.args.index("--build-number") + 1] = "2"
        (self.root / "output").mkdir()
        with self.assertRaisesRegex(ValueError, "overwrite"):
            self.run_packager()


if __name__ == "__main__":
    unittest.main()
