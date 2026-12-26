import hashlib
import json
from pathlib import Path
import sys
import zipfile


base = Path(__file__).resolve().parents[1]
files = [(base / name, "JARs/" + name) for name in
         ("modern-menu-v9.jar", "modern-sidebar-v14.jar", "modern-sidebar-v15.jar",
          "modern-dashboard-v51.jar", "modern-dashboard-layout-v51.jar", "modern-artwork-v41.jar",
          "modern-sidebar-artwork-v55.jar")]
stvi = len(sys.argv) > 2 and sys.argv[2] == "stvi"
name = "miStageTV-v58.stvi.xml" if stvi else "miStageTV-v58.xml"
files.append((base / name, "STVs/SageTV7/" + name))
for name in ("LICENSE", "NOTICE"):
    files.append((base / name, "STVs/SageTV7/miStageTV/" + name))
for folder in ("modern-v8-icons", "modern-v19-assets", "modern-v23-assets", "modern-v29-assets",
               "modern-v38-assets", "modern-v40-assets", "Themes/Modern Dark", "Themes/Modern Light",
               "Themes/Modern Dark V53", "Themes/Modern Light V53", "Themes/miStageTV Dark", "Themes/miStageTV Light",
               "Themes/miSageTV Dark", "Themes/miSageTV Light"):
    for path in sorted((base / folder).rglob("*")):
        if path.is_file():
            files.append((path, "STVs/SageTV7/" + path.relative_to(base).as_posix()))
manifest = {"files": [{"path": name, "sha256": hashlib.sha256(path.read_bytes()).hexdigest().upper()}
                      for path, name in files]}
with zipfile.ZipFile(Path(sys.argv[1]), "x", zipfile.ZIP_DEFLATED) as archive:
    for path, name in files:
        archive.write(path, name)
    for name in ("README.md", "tools/install.ps1"):
        archive.write(base / name, Path(name).name)
    archive.writestr("_manifest.json", json.dumps(manifest, indent=2))
print(f"Packaged {len(files)} product files; miStageTV V58 {'STVI' if stvi else 'full STV'}")
