package mistv;

import Gemstone.ADMAction;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class GemstoneSidebarV7Test {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private static void fails(Runnable action) {
        try {
            action.run();
            throw new AssertionError("A removed/rebound dynamic row must not execute");
        } catch (IllegalStateException expected) {
            check(!expected.getMessage().isEmpty(), "Failure must explain the stale action");
        }
    }

    private static GemstoneSidebarV7Core.Row group(String id) {
        return new GemstoneSidebarV7Core.Row(id, id, "list-music", id, false,
                ADMAction.ActionTypeDefault, null, null);
    }

    private static final class Source implements GemstoneSidebarV7Core.Source {
        final Map<String, List<GemstoneSidebarV7Core.Row>> menus = new HashMap<>();
        final List<String> executed = new ArrayList<>();
        public List<GemstoneSidebarV7Core.Row> list(String id) {
            if (!menus.containsKey(id)) throw new IllegalStateException("Missing menu " + id);
            return menus.get(id);
        }
        public void execute(String id) { executed.add(id); }
    }

    public static void main(String[] args) {
        List<GemstoneSidebarV7Core.Row> noFlows = GemstoneSidebarV7.flowRows(
                "flows", Collections.emptyList(), id -> id);
        check(noFlows.size() == 1 && "Create Default Flows".equals(noFlows.get(0).label)
                && "JUSJOKEN-7763577".equals(noFlows.get(0).action),
                "Empty native inventory must immediately show the real default-Flows action");
        List<GemstoneSidebarV7Core.Row> flows = GemstoneSidebarV7.flowRows(
                "flows", Arrays.asList("A", "B"), id -> "Flow " + id);
        check(flows.size() == 2 && "Flow A".equals(flows.get(0).label)
                && !flows.get(0).id.equals(noFlows.get(0).id), "Use current Flow identities and labels");
        Object first = new Object(), second = new Object();
        GemstoneSidebarV7.PlaylistEntry a = new GemstoneSidebarV7.PlaylistEntry(11, "ABC", 1, true, first);
        GemstoneSidebarV7.PlaylistEntry b = new GemstoneSidebarV7.PlaylistEntry(22, "ABC", 2, true, second);
        GemstoneSidebarV7.PlaylistEntry music = new GemstoneSidebarV7.PlaylistEntry(33, "Music", 1, false, new Object());
        List<GemstoneSidebarV7Core.Row> playlists = GemstoneSidebarV7.playlistRows("playlists", true, Arrays.asList(
                new GemstoneSidebarV7.PlaylistEntry(1, "Empty", 0, true, new Object()),
                new GemstoneSidebarV7.PlaylistEntry(2, "Now Playing", 1, true, new Object()),
                new GemstoneSidebarV7.PlaylistEntry(3, "DVD BURN PLAYLIST", 1, true, new Object()), music, a, b));
        check(playlists.size() == 2 && playlists.get(0).actionObject == first
                && "xVideo".equals(playlists.get(0).action), "Filter empty/reserved/wrong-media playlists");
        List<GemstoneSidebarV7Core.Row> reversed = GemstoneSidebarV7.playlistRows("playlists", true, Arrays.asList(b, a));
        check(playlists.get(0).id.equals(reversed.get(1).id)
                && !playlists.get(0).id.equals(playlists.get(1).id),
                "Use persistent playlist IDs, not row numbers or duplicate display names");
        check(GemstoneSidebarV7.playlistRows("playlists", false, Arrays.asList(a, music)).size() == 1,
                "Keep music and video inventories separate");
        check(GemstoneSidebarV7.playlistRows("playlists", true, Collections.emptyList()).isEmpty(),
                "An empty playlist inventory is a valid empty list");

        Source source = new Source();
        source.menus.put("xTopMenu", Arrays.asList(group("videos")));
        source.menus.put("videos", Arrays.asList(noFlows.get(0), group("playlists")));
        source.menus.put("playlists", Collections.emptyList());
        GemstoneSidebarV7Core.Model old = new GemstoneSidebarV7Core.Model(source);
        old.nodes("Root");
        old.nodes("adm:videos");
        String level = "adm:videos/adm:playlists";
        check(old.nodes(level).isEmpty(), "Initial empty submenu");
        source.menus.put("playlists", playlists);
        GemstoneSidebarV7Core.Model fresh = GemstoneSidebarV7.refreshed(old, source, level);
        check(old.nodes(level).isEmpty() && fresh.nodes(level).size() == 2,
                "Re-entering a submenu must refresh an earlier empty snapshot");
        String key = fresh.nodes(level).get(0);
        fresh.activate(key);
        check(source.executed.equals(Arrays.asList(playlists.get(0).id)), "Dispatch the selected virtual binding");
        source.menus.put("playlists", reversed);
        fresh.activate(key);
        check(source.executed.size() == 2, "Reordering cannot redirect a playlist action");
        source.menus.put("playlists", Arrays.asList(reversed.get(0)));
        fails(() -> fresh.activate(key));
        check(source.executed.size() == 2, "Removed playlists must not dispatch");
        source.menus.put("videos", flows);
        fails(() -> old.activate("adm:videos/adm:" + noFlows.get(0).id));
        check(source.executed.size() == 2, "A stale Create Default Flows row must not execute after Flows exist");
        System.out.println("PASS: immediate default Flows, live/empty playlists, stable IDs, refresh and stale dispatch rejection");
    }
}
