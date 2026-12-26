package mistv;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class GemstoneSidebarV2Test {
    private static final class Source implements GemstoneSidebarV2.Source {
        final Map<String, List<GemstoneSidebarV2.Row>> menus = new LinkedHashMap<>();
        final List<String> executed = new ArrayList<>();

        public List<GemstoneSidebarV2.Row> list(String parent) {
            if (!menus.containsKey(parent))
                throw new IllegalStateException("Unknown ADM menu " + parent);
            return new ArrayList<>(menus.get(parent));
        }

        public void execute(String id) {
            executed.add(id);
        }
    }

    private static GemstoneSidebarV2.Row row(String id, String label, String submenu,
            boolean nativeGroup, String action, Object actionObject) {
        return new GemstoneSidebarV2.Row(id, label, "custom/" + id + ".png", submenu,
                nativeGroup, "Action", action, actionObject);
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private static void fails(Runnable action) {
        try {
            action.run();
            throw new AssertionError("Expected an explicit changed-menu failure");
        } catch (IllegalStateException expected) {
            check(!expected.getMessage().isEmpty(), "Failure must explain the problem");
        }
    }

    public static void main(String[] args) {
        Source source = new Source();
        source.menus.put("xTopMenu", Arrays.asList(
                row("custom-weather", "My weather", "", false, "weather", null),
                row("my-movies", "Family movies", "movie-folder", false, "", null),
                row("native-tv", "Television", "xSubmenuTV", true, "", null)));
        source.menus.put("movie-folder", Arrays.asList(
                row("flow-0", "My Flow", "", false, "flow-A", null),
                row("playlist-0", "Evening playlist", "", false, "playlist", "playlist-A")));
        GemstoneSidebarV2.Model model = new GemstoneSidebarV2.Model(source);
        List<String> root = model.nodes("Root");
        check(root.equals(Arrays.asList("adm:custom-weather", "adm:my-movies", "adm:native-tv")),
                "ADM ordering and stable native identities must be retained");
        check(model.text("adm:custom-weather").equals("My weather"), "Keep configured labels");
        check(model.icon("adm:custom-weather").equals("custom/custom-weather.png"),
                "Keep configured icon paths");
        check(model.group("adm:my-movies") && !model.group("adm:native-tv"),
                "Inline ADM submenus; delegate native SageTV submenus");
        check(model.nativeGroup("adm:native-tv"), "Native group routing must be explicit");
        check(model.nativeId("adm:native-tv").equals("native-tv"), "Route with the original native ID");
        String flow = "adm:my-movies/adm:flow-0";
        String playlist = "adm:my-movies/adm:playlist-0";
        check(model.nodes("adm:my-movies").equals(Arrays.asList(flow, playlist)),
                "Load the configured submenu, not a stock widget tree");
        check(model.parent(flow).equals("adm:my-movies"), "Retain navigation parent");
        check(model.parent("adm:my-movies").equals("Root"), "Retain root navigation");
        model.activate(flow);
        check(source.executed.equals(Arrays.asList("flow-0")), "Dispatch the original ADM ID");

        source.menus.put("movie-folder", Arrays.asList(
                row("flow-0", "New Flow", "", false, "flow-B", null),
                row("playlist-0", "Evening playlist", "", false, "playlist", "playlist-B")));
        fails(() -> model.activate(flow));
        fails(() -> model.activate(playlist));
        check(source.executed.size() == 1, "Do not execute a rebound dynamic item");
        source.menus.put("xTopMenu", Arrays.asList(
                row("my-movies", "Family movies", "movie-folder", false, "", null)));
        fails(() -> model.activate("adm:custom-weather"));
        check(source.executed.size() == 1, "Recheck current ADM visibility before dispatch");
        source.menus.put("movie-folder", Arrays.asList(row("flow-0", "My Flow", "", false, "flow-A", null)));
        source.menus.put("xTopMenu", new ArrayList<>());
        fails(() -> model.activate(flow));
        check(source.executed.size() == 1, "A hidden ancestor also blocks child dispatch");
        fails(() -> model.activate("adm:native-tv"));
        fails(() -> model.activate("adm:my-movies"));
        root.clear();
        check(model.nodes("Root").size() == 3, "Do not expose cached lists to callers");

        Source second = new Source();
        second.menus.put("xTopMenu", Arrays.asList(
                row("other", "Other client", "", false, "other", null)));
        GemstoneSidebarV2.Model other = new GemstoneSidebarV2.Model(second);
        check(other.nodes("Root").equals(Arrays.asList("adm:other")),
                "Client models must not share menu snapshots");
        check(model.text("adm:custom-weather").equals("My weather"), "First client stays intact");

        Source cyclic = new Source();
        cyclic.menus.put("xTopMenu", Arrays.asList(
                row("loop", "Loop", "xTopMenu", false, "", null)));
        GemstoneSidebarV2.Model loop = new GemstoneSidebarV2.Model(cyclic);
        loop.nodes("Root");
        fails(() -> loop.nodes("adm:loop"));
        Source aliases = new Source();
        aliases.menus.put("xTopMenu", Arrays.asList(
                row("one", "One", "shared-folder", false, "", null),
                row("two", "Two", "shared-folder", false, "", null)));
        aliases.menus.put("shared-folder", Arrays.asList(row("shared", "Shared", "", false, "go", null)));
        GemstoneSidebarV2.Model shared = new GemstoneSidebarV2.Model(aliases);
        shared.nodes("Root");
        String first = shared.nodes("adm:one").get(0);
        String next = shared.nodes("adm:two").get(0);
        check(!first.equals(next) && shared.parent(first).equals("adm:one")
                && shared.parent(next).equals("adm:two"), "Submenu aliases retain their own back paths");

        Source leaves = new Source();
        leaves.menus.put("xTopMenu", Arrays.asList(
                row("all-recordings", "All Recordings", null, true, "recordings", null),
                row("empty", "Empty submenu", "", true, "empty", null),
                row("none", "No submenu", Gemstone.ADMutil.ListNone, true, "none", null),
                row("native", "Native menu", "xSubmenuTV", true, "", null)));
        GemstoneSidebarV2.Model leafModel = new GemstoneSidebarV2.Model(leaves);
        leafModel.nodes("Root");
        for (String id : Arrays.asList("all-recordings", "empty", "none")) {
            String key = "adm:" + id;
            check(!leafModel.group(key) && !leafModel.nativeGroup(key),
                    "Absent submenu names must dispatch as leaves despite ADM's native flag");
            leafModel.activate(key);
        }
        check(leaves.executed.equals(Arrays.asList("all-recordings", "empty", "none")),
                "Dispatch the original leaf actions");
        check(leafModel.nativeGroup("adm:native"), "Preserve real native submenu delegation");
        System.out.println("PASS: ADM order, labels/icons, nesting, native routing, action identity, "
                + "visibility recheck, snapshot isolation, cyclic-menu rejection and absent-submenu dispatch");
    }
}
