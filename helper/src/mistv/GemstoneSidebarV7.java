package mistv;

import Gemstone.ADMAction;
import Gemstone.ADMMenuNode;
import Gemstone.ADMutil;
import Gemstone.Flow;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import javax.swing.tree.DefaultMutableTreeNode;
import sage.Playlist;
import sage.ZPseudoComp;
import sagex.SageAPI;
import sagex.UIContext;

/** Read live dynamic inventories without creating or saving native ADM temp nodes. */
public final class GemstoneSidebarV7 {
    private static final Properties ICONS = loadIcons();

    private static Properties loadIcons() {
        try (InputStream input = GemstoneSidebarV5.class.getResourceAsStream("gemstone-action-icons-v5.properties")) {
            if (input == null) throw new IllegalStateException("Missing standard-action icon catalogue");
            Properties result = new Properties();
            result.load(input);
            return result;
        } catch (IOException error) {
            throw new ExceptionInInitializerError(error);
        }
    }
    static final class PlaylistEntry {
        final int id, items;
        final String name;
        final boolean video;
        final Object playlist;

        PlaylistEntry(int id, String name, int items, boolean video, Object playlist) {
            this.id = id;
            this.name = name;
            this.items = items;
            this.video = video;
            this.playlist = playlist;
        }
    }

    static List<GemstoneSidebarV7Core.Row> flowRows(String parent, List<String> flows,
            Function<String, String> name) {
        List<GemstoneSidebarV7Core.Row> rows = new ArrayList<>();
        if (flows.isEmpty()) {
            rows.add(new GemstoneSidebarV7Core.Row("mi-create-flows:" + parent, "Create Default Flows",
                    "wand-sparkles", "", false, ADMAction.WidgetbySymbol, "JUSJOKEN-7763577", null));
        } else {
            for (String flow : flows)
                rows.add(new GemstoneSidebarV7Core.Row("mi-flow:" + parent + ":" + flow, name.apply(flow),
                        "clapperboard", "", false, ADMAction.GemstoneFlow, flow, null));
        }
        return rows;
    }

    static List<GemstoneSidebarV7Core.Row> playlistRows(String parent, boolean video,
            List<PlaylistEntry> playlists) {
        List<GemstoneSidebarV7Core.Row> rows = new ArrayList<>();
        for (PlaylistEntry playlist : playlists) {
            if (playlist.items == 0 || playlist.video != video
                    || "DVD BURN PLAYLIST".equals(playlist.name) || "Now Playing".equals(playlist.name))
                continue;
            rows.add(new GemstoneSidebarV7Core.Row("mi-playlist:" + parent + ":" + playlist.id,
                    playlist.name, "list-music", "", false, ADMAction.LaunchPlayList,
                    video ? "xVideo" : "xSong", playlist.playlist));
        }
        return rows;
    }

    private static final class Source implements GemstoneSidebarV7Core.Source {
        final UIContext context;
        final Map<String, GemstoneSidebarV7Core.Row> entries = new HashMap<>();
        final Map<String, String> emptyMenus = new HashMap<>();

        Source(ZPseudoComp ui) {
            context = new UIContext(ui.getUIMgr().getLocalUIClientName());
        }

        <T> T call(Supplier<T> action) {
            UIContext previous = SageAPI.getUIContext();
            try {
                SageAPI.setUIContext(context);
                return action.get();
            } finally {
                SageAPI.setUIContext(previous);
            }
        }

        public List<GemstoneSidebarV7Core.Row> list(String parent) {
            return call(() -> {
                DefaultMutableTreeNode root = ADMMenuNode.UIroot.get(sagex.api.Global.GetUIContextName());
                if (root == null)
                    throw new IllegalStateException("Gemstone has not loaded this client's ADM tree");
                DefaultMutableTreeNode node = ADMMenuNode.FindNode(root, parent);
                if (node == null) throw new IllegalStateException("ADM menu no longer exists: " + parent);
                List<GemstoneSidebarV7Core.Row> rows = new ArrayList<>();
                String empty = readChildren(node, sagex.api.Security.GetActiveSecurityProfile(), rows);
                if (rows.isEmpty()) emptyMenus.put(parent, empty);
                else emptyMenus.remove(parent);
                for (GemstoneSidebarV7Core.Row row : rows) entries.put(row.id, row);
                return rows;
            });
        }

        private String readChildren(DefaultMutableTreeNode parent, String profile,
                List<GemstoneSidebarV7Core.Row> rows) {
            String empty = "No menu entries are available.";
            Enumeration<?> children = parent.children();
            while (children.hasMoreElements()) {
                Object child = children.nextElement();
                if (!(child instanceof DefaultMutableTreeNode))
                    throw new IllegalStateException("Invalid ADM tree child");
                DefaultMutableTreeNode node = (DefaultMutableTreeNode) child;
                if (!(node.getUserObject() instanceof ADMMenuNode))
                    throw new IllegalStateException("Invalid ADM menu node");
                ADMMenuNode entry = (ADMMenuNode) node.getUserObject();
                String id = entry.Name;
                if (ADMMenuNode.MenuNodeList().get(id) != entry) continue;
                ADMutil.TriState active = ADMMenuNode.GetMenuItemIsActive(id);
                if (active != ADMutil.TriState.YES && (active != ADMutil.TriState.OTHER
                        || ADMMenuNode.GetMenuItemBlockedSageUsersListAsList(id).contains(profile)))
                    continue;
                String type = ADMMenuNode.GetMenuItemActionType(id);
                String action = ADMMenuNode.GetMenuItemAction(id);
                if (ADMAction.DynamicList.equals(type)) {
                    if (ADMAction.DynamicGemstoneFlows.equals(action)) {
                        rows.addAll(flowRows(id, Flow.GetFlows(), Flow::GetFlowName));
                    } else if (ADMAction.DynamicVideoPlaylist.equals(action)
                            || ADMAction.DynamicMusicPlaylist.equals(action)) {
                        boolean video = ADMAction.DynamicVideoPlaylist.equals(action);
                        rows.addAll(playlistRows(id, video, playlists()));
                        empty = video ? "No video playlists with items." : "No music playlists with items.";
                    } else {
                        int before = rows.size();
                        empty = readChildren(node, profile, rows);
                        if (rows.size() == before)
                            throw new IllegalStateException("Open the dynamic menu in native Gemstone first: " + action);
                    }
                } else {
                    String submenu = ADMMenuNode.GetMenuItemSubMenu(id);
                    rows.add(new GemstoneSidebarV7Core.Row(id, ADMMenuNode.GetMenuItemButtonText(id),
                            image(id, type, action, submenu), submenu,
                            Boolean.TRUE.equals(ADMutil.IsSageSubMenu(submenu)), type, action,
                            ADMMenuNode.GetMenuItemActionObject(id)));
                }
            }
            return empty;
        }

        private List<PlaylistEntry> playlists() {
            List<PlaylistEntry> result = new ArrayList<>();
            for (Object value : sagex.api.PlaylistAPI.GetPlaylists()) {
                if (!(value instanceof Playlist))
                    throw new IllegalStateException("Unexpected playlist inventory entry");
                Playlist playlist = (Playlist) value;
                result.add(new PlaylistEntry(playlist.getID(), sagex.api.PlaylistAPI.GetName(playlist),
                        sagex.api.PlaylistAPI.GetNumberOfPlaylistItems(playlist),
                        sagex.api.PlaylistAPI.DoesPlaylistHaveVideo(playlist), playlist));
            }
            return result;
        }

        public void execute(String id) {
            call(() -> {
                GemstoneSidebarV7Core.Row row = entries.get(id);
                if (row == null) throw new IllegalStateException("Sidebar action is no longer available: " + id);
                if (id.startsWith("mi-create-flows:") || id.startsWith("mi-flow:")
                        || id.startsWith("mi-playlist:")) {
                    for (ADMAction.ActionVariable variable : ADMAction.GetActionVariables(row.actionType))
                        variable.EvaluateVariable("UseAttributeObjectValue".equals(variable.getVal())
                                ? row.actionObject : row.action);
                    String symbol = ADMAction.WidgetbySymbol.equals(row.actionType)
                            ? row.action : ADMAction.GetWidgetSymbol(row.actionType);
                    Object widget = sagex.api.WidgetAPI.FindWidgetBySymbol(context, symbol);
                    if (widget == null)
                        throw new IllegalStateException("Missing native Gemstone action widget: " + symbol);
                    sagex.api.WidgetAPI.ExecuteWidgetChainInCurrentMenuContext(context, widget);
                } else {
                    ADMMenuNode.Execute(id);
                }
                return null;
            });
        }
    }

    private static String image(String id, String type, String action, String submenu) {
        String icon = ADMAction.ActionTypeDefault.equals(type) && id != null && id.equals(submenu)
                ? ICONS.getProperty("group." + id) : null;
        if (icon != null) return icon;
        icon = ADMAction.StandardMenuAction.equals(type) ? ICONS.getProperty("action." + action)
                : ADMAction.WidgetbySymbol.equals(type) ? ICONS.getProperty("widget." + action) : null;
        if (icon == null && ADMAction.WidgetbySymbol.equals(type)) icon = ICONS.getProperty("action." + action);
        if (icon != null) return icon;
        if (ADMAction.TVRecordingView.equals(type)) return "list-video";
        if (ADMAction.GemstoneFlow.equals(type)) return "clapperboard";
        if (ADMAction.BrowseVideoFolder.equals(type) || ADMAction.BrowseFileFolderLocal.equals(type)
                || ADMAction.BrowseFileFolderServer.equals(type) || ADMAction.BrowseFileFolderImports.equals(type)
                || ADMAction.BrowseFileFolderRecDir.equals(type) || ADMAction.BrowseFileFolderNetwork.equals(type))
            return "folder";
        icon = ADMAction.StandardMenuAction.equals(type) || ADMAction.WidgetbySymbol.equals(type)
                ? MenuIcons.image("Root/" + action) : "circle-dot";
        if (!"circle-dot".equals(icon) || !ADMAction.StandardMenuAction.equals(type)) return icon;
        ADMAction.CustomAction entry = ADMAction.SageMenuActions.get(action);
        if (entry == null) return icon;
        Set<String> categories = new HashSet<>();
        for (String category : ICONS.getProperty("category-order").split(","))
            if (Boolean.TRUE.equals(entry.HasCategory(category))) categories.add(category);
        for (String category : ICONS.getProperty("category-order").split(","))
            if (categories.contains(category)) return ICONS.getProperty("category." + category);
        return icon;
    }

    private static final class Model {
        final Source source;
        GemstoneSidebarV7Core.Model menu;

        Model(ZPseudoComp ui) {
            source = new Source(ui);
            menu = new GemstoneSidebarV7Core.Model(source);
            menu.nodes("Root");
        }
    }

    private GemstoneSidebarV7() {}

    private static Model model(Object value) {
        if (!(value instanceof Model))
            throw new IllegalStateException("The Gemstone V7 sidebar has not loaded");
        return (Model) value;
    }

    public static Object create(Object ui) {
        if (!(ui instanceof ZPseudoComp))
            throw new IllegalArgumentException("Sidebar discovery requires a live UI component");
        return new Model((ZPseudoComp) ui);
    }

    static GemstoneSidebarV7Core.Model refreshed(GemstoneSidebarV7Core.Model previous,
            GemstoneSidebarV7Core.Source source, String level) {
        List<String> path = new ArrayList<>();
        for (String parent = level; !"Root".equals(parent); parent = previous.parent(parent)) {
            if (parent == null) throw new IllegalStateException("Unknown sidebar navigation path: " + level);
            path.add(parent);
        }
        Collections.reverse(path);
        GemstoneSidebarV7Core.Model result = new GemstoneSidebarV7Core.Model(source);
        result.nodes("Root");
        for (String parent : path) result.nodes(parent);
        return result;
    }

    public static List<String> prepare(Object value, String level) {
        Model model = model(value);
        GemstoneSidebarV7Core.Model fresh = refreshed(model.menu, model.source, level);
        List<String> rows = fresh.nodes(level);
        model.menu = fresh;
        return rows;
    }

    public static String emptyText(Object value, String level) {
        Model model = model(value);
        if (!model.menu.nodes(level).isEmpty()) return "";
        String parent = "xTopMenu";
        if (!"Root".equals(level)) {
            String id = level.substring(level.lastIndexOf("adm:") + 4);
            GemstoneSidebarV7Core.Row row = model.source.entries.get(id);
            if (row == null) throw new IllegalStateException("Unknown empty sidebar menu: " + level);
            parent = row.submenu;
        }
        return model.source.emptyMenus.getOrDefault(parent, "No menu entries are available.");
    }

    public static List<String> nodes(Object value, String level) { return model(value).menu.nodes(level); }
    public static boolean group(Object value, String key) { return model(value).menu.group(key); }
    public static boolean nativeGroup(Object value, String key) { return model(value).menu.nativeGroup(key); }
    public static String nativeId(Object value, String key) { return model(value).menu.nativeId(key); }
    public static String text(Object value, String key) { return model(value).menu.text(key); }
    public static String icon(Object value, String key) { return model(value).menu.icon(key); }
    public static String parent(Object value, String key) { return model(value).menu.parent(key); }
    public static String heading(Object value, String level) { return "Root".equals(level) ? "Gemstone" : text(value, level); }
    public static String focus(Object value) {
        List<String> root = nodes(value, "Root");
        return root.isEmpty() ? null : root.get(0);
    }
    public static void activate(Object value, String key) {
        Model model = model(value);
        if (model.menu.nativeGroup(key)) model.source.execute(model.menu.nativeId(key));
        else model.menu.activate(key);
    }
}
