# miSageTV

**Modern interface for SageTV**: a native dashboard and sidebar sharing one UI
source across stock SageTV7 and released Gemstone 1.0606. This project lives in
[miSageTV](https://github.com/jusjoken/miSageTV); the separate browser application
is [miSageTVWeb](https://github.com/jusjoken/miSageTVWeb).

**Current development snapshots are stock V71 and Gemstone V9t.** The V58
packages described below are older stock-only packages. The new shared-target
work is not yet a published SageTV plugin; earlier snapshots remain for rollback.
No SageTV core, Jetty, Phoenix, or installed third-party theme changes are needed.

## Features

- Phoenix-backed shelves, including Continue Watching, recordings, imported
  media, and configurable sections.
- Asynchronous, reduced-size artwork with placeholders while loading.
- Series and `S01E02 Episode title` captions for individual TV episodes.
- Native watched status and the current theme's watched icon.
- The actual native STV header, including its installed header customizations,
  clock, indicators and mouse actions.
- A sidebar using native menus/actions and the current theme's submenu artwork,
  scaling insets, and transparency.
- Optional **miSageTV Dark** and **miSageTV Light** themes, selected through
  the stock theme chooser. Standard and third-party themes remain available.

The sidebar's **Dashboard** entry opens the dashboard. The remote/keyboard
**Home command** opens the sidebar; pressing Home again closes it and restores
the previous content/focus rather than navigating to the dashboard.

To remove the collapsed sidebar completely, open:

**Home > sidebar footer Options > Hide Collapsed Sidebar**

This per-client setting is off by default. Hidden mode reclaims the sidebar's
space while retaining Home activation and the fully expanded menu. The guide's
cached content bounds are updated without leaving the guide.

The expanded sidebar has the common footer **miSageTV v:0.0.1 : Options** on
stock and Gemstone. Only **Options** is focusable; Down from the last menu entry
reaches it and Up returns to the menu. It replaces the former Sidebar Options
menu entries. The collapsed icon rail does not display the footer.

On both targets, the expanded sidebar stays visible behind Sidebar Options.
Closing settings with Back, Options or Close returns focus to the footer's
Options item without closing the sidebar. Back then follows normal sidebar
navigation: close from the root, or return to the parent from a submenu.
Closing the sidebar restores the original content focus.

Sidebar Options and Dashboard Settings use the current STV's native translucent
Options backgrounds, section-header text and button highlight/text assets on
both targets. Close and Back retain their explicit bottom-button geometry:
their native focus conditional is referenced directly, rather than inheriting
an Item template that can replace their anchors.
Gemstone bindings also preserve the settings panels' explicit positioning and
padding, keeping controls inside the background without changing native menus.

The dashboard references the native header widgets rather than copying them.
UI mods that patch native header insertion points can therefore also appear
on the dashboard. Java Heap Monitor 1.21 was verified on both targets, including
its rendered meter after UI reloads. This does not guarantee compatibility
with arbitrary mods that customize unrelated menus.
The Gemstone collapsed rail's input container is limited to its visible width
(zero when hidden), so it does not intercept header or dashboard mouse clicks.

The release version is maintained once in [VERSION](./VERSION). Bump it once
before building a new release, then build both targets from that same value.
Builders validate `x.x.x` and embed it in the shared footer; they do not increment
it independently, so stock/Gemstone builds remain reproducible and consistent.
Prototype runtime/STV suffixes are not the product version.

Native branding is miSageTV; browser branding is miSageTVWeb. Older retained
snapshots, installed preference keys, helper names and historical filenames are
not renamed, preserving rollback and existing settings.

## Historical V58 installation

Requires an existing SageTV installation with the Phoenix APIs/views used by
the dashboard. The supplied helpers are Java 8-compatible and are developed
with JDK 11. Development does not require changing the system Java.

Each package contains the same runtime helpers, artwork, and theme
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
   normal STV import facility. Do not import it into an existing miSageTV STV.
6. Select the desired native theme. No theme selection is automatically changed.

Never overwrite a loaded STV/JAR. A browser MiniClient may need **Reconnect**
after loading/importing an STV to reset its graphics connection; this was
required during the V58 Vibe import test, without restarting the server.
To roll back, select a retained full STV or the original stock STV.

SageTV starts a loaded STV at its native Main Menu, including when UI plugins
cause a reload. Current Gemstone dashboard builds append a one-shot startup
redirect to the existing native hooks. Native initialization runs first; the
dashboard is then opened before the original Main Menu is drawn. The redirect
does not interrupt an open Options popup or override a different setup menu,
and normal later Main Menu navigation is not permanently redirected.
Stock's dashboard remains its Main Menu, with no added startup redirect.
Configured-client reloads were tested; first-run setup was not exercised.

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
No Gemstone STVi import was tested; the separate full-STV prototype is described below.

The current shared Gemstone dashboard is a separately generated full-STV
prototype; it is not a validated Gemstone STVi or published plugin.

## Development and validation

### Current shared-source workflow

Maintain common UI widgets in [ui/miSageTV.xml](./ui/miSageTV.xml), the single
stock-based authoring STV. It is seeded from accepted V58; the retained V55-V58
snapshots are historical references, not separate development branches. Studio
edits can be made in a working copy and brought back to this source. Preserve
widget symbols when editing; never edit an installed, loaded snapshot.

Two current builders consume that same source:

```sh
python tools/build-stock.py --dashboard-runtime 65 /path/to/new-stock.xml
python tools/build-gemstone.py --dashboard /path/to/Gemstone1_0606.zip /path/to/new-gemstone.xml
python tools/build-gemstone-proof-v7.py /path/to/Gemstone1_0606.zip /path/to/accepted-gemstone-v7.xml
python tools/test_targets.py /path/to/Gemstone1_0606.zip /path/to/accepted-gemstone-v7.xml
python tools/test_dashboard.py
```

Both builders accept `--source /path/to/working-copy.xml`. The stock builder
embeds the shared release version in the authoring STV. `--dashboard-runtime 65`
binds a new stock snapshot to the isolated shared runtime without replacing
historical V51 JARs or changing the authoring source's helper names.
The Gemstone builder extracts its shared
sidebar widgets and applies only Gemstone bindings, global Home/QLM hooks and
dynamic empty states. It does not replay the V2/V3/V4/V5/V7 generator chain.
Existing V7 runtime helpers and their dependencies remain unchanged for now.

Common visual changes belong in the authoring STV; Gemstone-only routing and
geometry changes belong in [tools/build-gemstone.py](./tools/build-gemstone.py).
The Gemstone adapter deliberately overrides sidebar width/visibility and
navigation expressions rather than copying stock behavior. Stable mappings
preserve existing Gemstone widget identities; new shared widgets derive their
identities from their source symbols, so inserting a widget does not renumber
unrelated bindings.

Target tests reproduce the accepted stock/V7 graphs and verify that both a
shared visual-property edit and a new shared widget reach both targets without
changing unrelated Gemstone definitions. Wrong archives, missing bindings and
existing outputs fail explicitly. The dashboard adds specifically tested native
hook changes to the seven sidebar-only changes.

Treat generated target STVs and release STVis as outputs, not authoring sources.
For a shared fix, build/test both targets from one source change. For a target
fix, change its binding layer and still run both target checks. Update an
accepted reference only after reviewing its intentional differences.

The shared shelf-scrolling correction counts **two fully visible rows**:
each media shelf occupies 43% of the viewport, so three logical rows incorrectly
allowed focus to scroll into a clipped third shelf. This is one authoring
change, copied into the stock scroll V59 and Gemstone V9e full-STV proofs;
neither target needs separate scrolling code or a new runtime JAR.
Live Charmed folder/parent navigation was checked on both targets: the shelf
remained fully visible before, after and following asynchronous refresh.
Historical V58 packages/STVis remain unchanged; these new full-STV proofs do
not imply a newly validated stock STVi or published plugin.

The shared runtime now preserves an enabled Phoenix shelf's visible slot
across folder selection, season drill-down, parent navigation and asynchronous
refresh. It captures the outer shelf's `TableRow - VScrollIndex` before refresh
and restores that slot before restoring card focus. Disabled shelves retain
the existing focus fallback. Both current stock and Gemstone footer snapshots use
the same isolated Dashboard/Phoenix/Layout V65 runtime.
Live checks on both targets verify row 1 remains at row 1 and row 2 remains
at row 2, with the entire shelf visible through drill-down and return to root.
Parent navigation also restores the exited folder's poster, including Charmed
at the view root and Season 05 at the series level, rather than selecting the
first poster. The original parent page is retained when entering a folder.
Both targets reserve the rail once and use a small shared content inset:
the header and shelves start 15 pixels beyond the 89-pixel rail at the tested
resolution, reclaiming the extra gutter without overlapping the sidebar.

This step establishes the XML source/build boundary, not release packaging.
The optional Gemstone dashboard proof below uses the same authoring source.
Gemstone STVi export/import and plugin manifests remain unvalidated. The
existing exporter below is validated for stock only; do not use the stock patch
over Gemstone. Prototype-named Java helpers and release packaging can be
consolidated separately without reopening the shared UI design.

### Shared Gemstone dashboard, sidebar and footer proof

The optional dashboard target adds a separate **miSageTV Dashboard** menu and
a Dashboard destination to the ADM sidebar. Gemstone's Main Menu remains intact.
The shared shelves, artwork, captions, Phoenix navigation and settings are
reused; a standalone flag permits shelves without discovering stock menus.
Stock shortcuts and their configuration are omitted. Browse actions currently
open the root ADM sidebar rather than a section-specific destination.

```sh
JAVA_HOME=/path/to/jdk11 bash helper/build-gemstone-dashboard-v8.sh \
  /path/to/sagetv /path/to/new-scratch /path/to/new-dashboard-v65.jar \
  /path/to/mistagetv-gemstone-sidebar-v7.jar
python tools/build-gemstone.py --dashboard --source ui/miSageTV.xml \
  /path/to/Gemstone1_0606.zip /path/to/new-dashboard.xml
```

The build generates isolated Dashboard/Phoenix/Layout V65 classes together,
avoiding private-type access across older helper classloaders. The same JAR
is used by both current targets, preserving loaded historical helpers.
Its focused suites check slot capture/restoration and explicit restoration
failure alongside existing Phoenix navigation and standalone behavior.
GemstoneSidebarV11 and GemstoneRailV12 are generated from their authoritative
V8/V9 sources, not maintained separately. Gemstone's expanded sidebar
uses the common version/Options footer and shared settings panel, with a
Gemstone-specific close/focus binding. Press Home and select **Options** in
the footer. Navigation and Hide Collapsed Sidebar are usable there; Home
still reaches settings when the collapsed rail is hidden. Live checks verify
both toggles, content focus restoration and exact restoration of test preferences.
The same settings route also passes from Guide, preserving native focus on close.
The collapsed rail opens the ADM sidebar at the selected entry and restores
content focus when closed. Native content is placed in the reserved area;
coverage includes stock shared-shell menus and selected Gemstone screens,
not fullscreen playback/pictures or every setup wizard.

Two plugin manifests, Gemstone STVi import validation and ADM-aware
dashboard shortcuts remain follow-up work.

The V7 helper required above depends on the earlier V2/V3/V4/V5 helper JARs.
Their build scripts and tests remain in `helper/`: run the scripts in version
order with their displayed arguments, the SageTV build classes, Gemstone and
Sagex JARs, and the released Gemstone/defaults archives. These versioned
helpers are runtime dependencies, not obsolete generated output.

### Retained snapshot tools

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

The seven V58 runtime JARs are included alongside their source. Current
Gemstone helpers additionally require the Gemstone and Sagex dependencies
and the versioned helper chain described above.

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

SageTV-derived STVs and miSageTV code are distributed under the
[Apache License 2.0](./LICENSE). See [NOTICE](./NOTICE) and the notices bundled
with artwork for SageTV, Lucide/Feather, and author-supplied Gemstone assets.
