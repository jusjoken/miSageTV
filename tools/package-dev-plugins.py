"""Assemble an isolated SageTVPluginsDev.d repository from verified build outputs."""
import argparse
import copy
import hashlib
import io
from pathlib import Path, PurePosixPath, PureWindowsPath
import re
import shutil
from urllib.parse import quote
import xml.etree.ElementTree as ET
import zipfile

from stv_source import read_version


ROOT = Path(__file__).resolve().parents[1]
RUNTIME_JARS = (
    "modern-menu-v9.jar", "modern-sidebar-v14.jar", "modern-sidebar-v15.jar",
    "modern-dashboard-v51.jar", "modern-dashboard-layout-v51.jar", "modern-artwork-v41.jar",
    "modern-sidebar-artwork-v55.jar",
)
BUILT_JARS = (
    "misagetv-import-guard.jar", "misagetv-dashboard-v65.jar", "misagetv-dashboard-v66.jar",
    "mistagetv-gemstone-sidebar-v2.jar", "mistagetv-gemstone-sidebar-v3.jar",
    "mistagetv-gemstone-sidebar-v4.jar", "mistagetv-gemstone-sidebar-v5.jar",
    "mistagetv-gemstone-sidebar-v7.jar",
)
ASSET_DIRS = (
    "modern-v8-icons", "modern-v19-assets", "modern-v23-assets", "modern-v29-assets",
    "modern-v38-assets", "modern-v40-assets", "Themes/Modern Dark", "Themes/Modern Light",
    "Themes/Modern Dark V53", "Themes/Modern Light V53", "Themes/miStageTV Dark",
    "Themes/miStageTV Light", "Themes/miSageTV Dark", "Themes/miSageTV Light",
)


def server_path(value):
    """Path as seen by SageTV, which may run on a different OS than this script."""
    windows = PureWindowsPath(value)
    return windows if windows.drive else PurePosixPath(value)


def file_uri(path):
    # PurePath.as_uri() is deprecated; quote() keeps the drive colon and separators.
    text = path.as_posix()
    return "file://" + ("" if text.startswith("/") else "/") + quote(text, safe="/:")


def element(parent, name, value):
    child = ET.SubElement(parent, name)
    child.text = value
    return child


def package(plugin, kind, filename, data, server_dir):
    entry = ET.SubElement(plugin, "Package")
    element(entry, "PackageType", kind)
    element(entry, "Location", file_uri(server_dir / filename))
    element(entry, "MD5", hashlib.md5(data).hexdigest())


def dependency(plugin, kind, name, minimum, maximum=None):
    dep = ET.SubElement(plugin, "Dependency")
    element(dep, kind, name)
    element(dep, "MinVersion", minimum)
    if maximum:
        element(dep, "MaxVersion", maximum)


def merge_jars(paths):
    """One JAR: the Windows launcher's classpath buffer is only 4096 characters."""
    entries = {}
    for path in paths:
        with zipfile.ZipFile(path) as jar:
            for name in jar.namelist():
                if name.endswith("/") or name == "META-INF/MANIFEST.MF":
                    continue
                data = jar.read(name)
                if entries.setdefault(name, data) != data:
                    raise ValueError("Conflicting JAR entry " + name + " in " + str(path))
    merged = io.BytesIO()
    with zipfile.ZipFile(merged, "w", zipfile.ZIP_DEFLATED) as out:
        out.writestr("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\r\n\r\n")
        for name in sorted(entries):
            out.writestr(name, entries[name])
    return merged.getvalue()


def stamp_version(path, version):
    """Make the sidebar label show the version of the installed plugin."""
    data, count = re.subn(
        rb'(<Attribute Name="MiSageTVVersion"[^>]*>\s*<Value>")[^"<]*(")',
        lambda match: match[1] + version.encode("ascii") + match[2], path.read_bytes())
    if not count:
        raise ValueError("Missing MiSageTVVersion attribute in " + str(path))
    return data


def fresh_plugin(name, identifier, kind):
    plugin = ET.Element("SageTVPlugin")
    for key, value in (("Name", name), ("Identifier", identifier),
                       ("Description", "Local development build; not for publication."),
                       ("Author", "jusjoken"), ("CreationDate", "2026.01.01"),
                       ("ModificationDate", "2026.01.01"), ("Version", read_version()),
                       ("PluginType", kind)):
        element(plugin, key, value)
    return plugin


def write_zip(path, files):
    with zipfile.ZipFile(path, "x", zipfile.ZIP_DEFLATED) as out:
        for name, source in files:
            if isinstance(source, bytes):
                out.writestr(name, source)
            else:
                out.write(source, name)
    return path.read_bytes()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("output", "catalog", "gemstone-release", "gemstone-base",
                 "gemstone-jar", "gemstone-defaults", "phoenix-api", "phoenix-core", "build"):
        parser.add_argument("--" + name, type=Path, required=True)
    parser.add_argument("--server-package-dir", type=server_path, required=True)
    parser.add_argument("--build-number", type=int, required=True)
    args = parser.parse_args()
    if not 1 <= args.build_number <= 2147483647:
        raise ValueError("Build number must be between 1 and 2147483647")
    if not args.server_package_dir.is_absolute() or args.server_package_dir.parent.name != "SageTVPluginsDev.d":
        raise ValueError("Server package directory must be an absolute subdirectory of SageTVPluginsDev.d")
    if args.output.exists():
        raise ValueError("Refusing to overwrite repository: " + str(args.output))
    with zipfile.ZipFile(args.phoenix_api) as bundle:
        if bundle.namelist() != ["phoenix.jar"]:
            raise ValueError("Phoenix API package must contain exactly phoenix.jar")
    with zipfile.ZipFile(args.gemstone_release) as bundle:
        loader = bundle.read("SageTV7/GemstonePlugin.stvi")
    with zipfile.ZipFile(args.gemstone_base) as bundle:
        gemstone = bundle.read("SageTV7/Gemstone.xml")

    catalog = ET.parse(args.catalog).getroot()
    available = {item.findtext("Identifier"): item for item in catalog.findall("SageTVPlugin")}
    plugins = {key: copy.deepcopy(available[key])
               for key in ("DiamondSTVi", "gemstone-api", "phoenix-api", "phoenix-core")}
    args.output.mkdir(parents=True)
    packages = args.output / args.server_package_dir.name
    packages.mkdir()

    gem_zip = "Gemstone1_0701-dev.zip"
    gem_api = "GemstoneAPI1_0701-dev.zip"
    files = [
        ("SageTV7/Gemstone.xml", gemstone),
        ("SageTV7/GemstonePlugin.stvi", loader),
    ]
    gem_data = write_zip(packages / gem_zip, files)
    api_data = write_zip(packages / gem_api, [("Gemstone.jar", args.gemstone_jar)])
    defaults_name = Path(plugins["DiamondSTVi"].findall("Package")[1].findtext("Location")).name
    shutil.copyfile(args.gemstone_defaults, packages / defaults_name)
    for identifier, version, filename, data in (
            ("DiamondSTVi", "4.0701", gem_zip, gem_data),
            ("gemstone-api", "1.0701", gem_api, api_data),
            ("phoenix-api", "3.6.0", args.phoenix_api.name, args.phoenix_api.read_bytes()),
            ("phoenix-core", "3.6.0", args.phoenix_core.name, args.phoenix_core.read_bytes())):
        plugin = plugins[identifier]
        plugin.find("Version").text = version + "." + str(args.build_number)
        entry = plugin.findall("Package")[0]
        entry.find("Location").text = file_uri(args.server_package_dir / filename)
        entry.find("MD5").text = hashlib.md5(data).hexdigest()
        if identifier.startswith("phoenix"):
            (packages / filename).write_bytes(data)
        if identifier == "DiamondSTVi":
            defaults = plugin.findall("Package")[1]
            defaults.find("Location").text = file_uri(args.server_package_dir / defaults_name)
            defaults.find("MD5").text = hashlib.md5(args.gemstone_defaults.read_bytes()).hexdigest()
            for dep in plugin.findall("Dependency"):
                if dep.findtext("Plugin") == "gemstone-api":
                    dep.find("MinVersion").text = "1.0701"
        if identifier == "phoenix-core":
            for dep in plugin.findall("Dependency"):
                if dep.findtext("Plugin") == "phoenix-api":
                    dep.find("MinVersion").text = "3.6.0"

    runtime = fresh_plugin("miSageTV Shared Runtime", "misagetv-runtime", "Library")
    common = [("JARs/misagetv.jar", merge_jars(
        [ROOT / name for name in RUNTIME_JARS] + [args.build / name for name in BUILT_JARS]))]
    for folder in ASSET_DIRS:
        directory = ROOT / folder
        if not directory.is_dir():
            raise FileNotFoundError(directory)
        common.extend(("STVs/SageTV7/" + path.relative_to(ROOT).as_posix(), path)
                      for path in sorted(directory.rglob("*")) if path.is_file())
    common.extend(("STVs/SageTV7/miSageTV/" + name, ROOT / name) for name in ("LICENSE", "NOTICE"))
    runtime_zip = "miSageTV-runtime-0.0.1-dev.zip"
    runtime.find("Version").text += "." + str(args.build_number)
    package(runtime, "System", runtime_zip, write_zip(packages / runtime_zip, common),
            args.server_package_dir)

    for target, label in (("stock", "SageTV 9"), ("gemstone", "Gemstone")):
        plugin = fresh_plugin("miSageTV for " + label, "misagetv-" + target, "STVI")
        plugin.find("Version").text += "." + str(args.build_number)
        dependency(plugin, "STV", "SageTV7", "9.2.9.3", "9.2.9.3")
        # The STVi needs the helper classes from its own build.
        dependency(plugin, "Plugin", "misagetv-runtime", runtime.findtext("Version"))
        if target == "gemstone":
            dependency(plugin, "Plugin", "DiamondSTVi", "4.0701")
        filename = "miSageTV-" + target + "-0.0.1-dev.zip"
        data = write_zip(packages / filename, [
            ("miSageTV-" + target + ".stvi", ROOT / "tools" / ("plugin-" + target + ".stvi")),
            ("miSageTV-" + target + ".patch.xml",
             stamp_version(args.build / ("miSageTV-" + target + ".patch.xml"), plugin.findtext("Version"))),
        ])
        package(plugin, "STVI", filename, data, args.server_package_dir)
        element(plugin, "STVImport", "miSageTV-" + target + ".stvi")
        plugins["misagetv-" + target] = plugin

    repo = ET.Element("PluginRepository", {"version": "1"})
    repo.extend(plugins.values())
    repo.append(runtime)
    ET.indent(repo, space="  ")
    ET.ElementTree(repo).write(args.output / "miSageTV-dev.xml", encoding="utf-8", xml_declaration=True)
    print("Created local repository:", args.output)


if __name__ == "__main__":
    main()
