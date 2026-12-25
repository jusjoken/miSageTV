# miStageTV

**Modern interface for SageTV**: a native dashboard and sidebar built on the
stock SageTV7 STV. This project lives in
[miSageTV](https://github.com/jusjoken/miSageTV); the separate browser application
is [miSageTV Web](https://github.com/jusjoken/miSageTVWeb).

**V58 is the current candidate.** The last four full STVs, V55 through V58,
are retained. These are development snapshots, not a published SageTV plugin.
No SageTV core, Jetty, Phoenix, or installed third-party theme changes are needed.

## Features

- Phoenix-backed shelves, including Continue Watching, recordings, imported
  media, and configurable sections.
- Asynchronous, reduced-size artwork with placeholders while loading.
- Series and `S01E02 Episode title` captions for individual TV episodes.
- Native watched status and the current theme's watched icon.
- A sidebar using native menus/actions and the current theme's submenu artwork,
  scaling insets, and transparency.
- Optional **miStageTV Dark** and **miStageTV Light** themes, selected through
  the stock theme chooser. Standard and third-party themes remain available.

The sidebar's **Dashboard** entry opens the dashboard. The remote/keyboard
**Home command** opens the sidebar; pressing Home again closes it and restores
the previous content/focus rather than navigating to the dashboard.

To remove the collapsed sidebar completely, open:

**Setup > Sidebar settings > Sidebar Options > Hide Collapsed Sidebar**

This is a per-client setting, off by default. Hidden mode reclaims the sidebar's
space while retaining Home activation and the fully expanded menu. The guide's
cached content bounds are updated when changing this option without leaving
the guide. The theme shortcut remains under **Sidebar settings > Theme**.

## Installation

Requires an existing SageTV installation with the Phoenix APIs/views used by
the dashboard. The supplied helpers are Java 8-compatible and are developed
with JDK 11. Development does not require changing the system Java.

Each package contains the same runtime helpers, artwork, and six theme
directories. The full package supplies [miStageTV-v58.xml](./miStageTV-v58.xml);
the STVi package supplies [miStageTV-v58.stvi.xml](./miStageTV-v58.stvi.xml).

1. Back up the client configuration and note its current STV and theme.
2. Extract the package into a temporary directory, not directly over SageTV.
3. On Windows, use the included protected installer:

   ```powershell
   powershell -NoProfile -File .\install.ps1 -Zip C:\path\to\package.zip
   ```

   Override `-SageRoot` when necessary. The installer verifies manifest hashes,
   refuses to replace differing existing files, and verifies existing XML STVs
   and the Standard theme remain unchanged. On other platforms, copy only the
   manifest's payloads to the corresponding paths below the SageTV root,
   preserving existing differing files.

4. If adding the helper JARs for the first time, restart SageTV during a safe
   maintenance window so its classloader discovers them.
5. Either load the full V58 XML through the native STV chooser, or import the
   V58 STVi into a **separate copy of the tested stock STV** using SageTV's
   normal STV import facility. Do not import it into an existing miStageTV STV.
6. Select the desired native theme. No theme selection is automatically changed.

Never overwrite a loaded STV/JAR. A browser MiniClient may need **Reconnect**
after loading/importing an STV to reset its graphics connection; this was
required during the V58 Vibe import test, without restarting the server.
To roll back, select a retained full STV or the original stock STV.

## Full STV versus STVi

The Studio-generated V58 STVi was imported through SageTV's actual
`ImportSTVFile` API into stock STV **9.2.9.3**, whose SHA-256 is:

```text
57b92eef8ca9996874abf04441f388f240919e339060b785c4de5a877de3d6f5
```

The saved imported result matches the full V58 graph exactly: **75,645 widgets,
zero missing/extra widgets, and zero differences** in types, names, properties,
or ordered child relationships. Numeric serialization IDs and definition
order are intentionally ignored. Populated shelves, scrollbar, Home toggling,
and hidden-sidebar activation were checked on the imported result.

V58 adds three transparent Panels because native import operations reject a
Conditional directly under a TableComponent and Attributes directly under
Shapes, even though full XML loading accepted those structures. The wrappers
retain section and scrollbar geometry. V56/V57 STVi experiments are not
supported packages.

**The STVi is validated only against that stock baseline.** It is not a generic
merge with arbitrary modified STVs. Read-only Gemstone inspection found missing
and already-divergent stock UIDs affected by this patch. Do not install this
stock-derived patch over Gemstone without a separately assessed/adapted package.
No Gemstone import hooks or installation were tested.

For now, use the full STV for the simplest known configuration; the STVi is a
validated alternative for the specified stock baseline. Plugin manifests,
automatic updates, and a Gemstone adaptation remain follow-up packaging work.

## Development and validation

Python 3 and a separately built SageTV checkout are required. From this directory:

```sh
python tools/test_dashboard.py
python tools/build-v58.py /path/to/new-v58.xml
python tools/compare_stv.py miStageTV-v58.xml /path/to/imported-result.xml
python tools/package-v58.py /path/to/new-full.zip
python tools/package-v58.py /path/to/new-stvi.zip stvi
```

Generators refuse to overwrite existing output. V56 derives from retained V55,
V57 from V56, and V58 from V57. Older generators requiring removed snapshots are
not included.

Export a new patch **off-server** using SageTV Studio's UID-diff implementation:

```sh
export JAVA_HOME=/path/to/jdk-11
# First build the core's main/test classes with its existing Gradle wrapper.
bash tools/export-stvi.sh /path/to/sagetv \
  /path/to/updated.xml /path/to/new-output.stvi.xml /path/to/new-scratch
```

The exporter extracts Studio's native generation code, uses the existing core
test bootstrap, and runs an isolated JVM bounded to 1 GiB. **Do not invoke it
inside a running SageTV server.** An in-server experiment stalled and required
an approved server restart; off-server export completed successfully.

The seven versioned runtime JARs are included alongside their source. All
provided helper sources compile against the core's main classes:

```sh
"$JAVA_HOME/bin/javac" --release 8 \
  -cp /path/to/sagetv/buildoutput/classes/java/main \
  -d /path/to/new-classes helper/src/mistv/*.java
```

[helper/build-v55.sh](./helper/build-v55.sh) separately builds/tests the bounded
sidebar artwork helper. Changes to runtime helpers require new versioned JARs
and a new STV rather than replacing installed snapshots.

V58 validation includes nine focused tests, native typed-reference validation,
695 compiled Catbert expressions, helper-source compilation, full/STVi
installation hash checks, and actual stock import equivalence. Core
`bash ./gradlew test` succeeded (UP-TO-DATE). Live checks used the Windows
Java 8 runtime and MBDiamond; earlier theme checks covered Standard and the
Modern variants. No playback or watched-state mutations were performed.

## Licensing

SageTV-derived STVs and miStageTV code are distributed under the
[Apache License 2.0](./LICENSE). See [NOTICE](./NOTICE) and the notices bundled
with artwork for SageTV, Lucide/Feather, and author-supplied Gemstone assets.
