package mistv;

import Gemstone.ADMMenuNode;
import Gemstone.ADMAction;
import Gemstone.ADMutil;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import javax.swing.tree.DefaultMutableTreeNode;
import sage.ZPseudoComp;
import sagex.SageAPI;
import sagex.UIContext;

/** Isolated ADM-backed sidebar proof; does not replace the stock menu adapter. */
public final class GemstoneSidebarV2 {
    interface Source {
        List<Row> list(String parent);
        void execute(String id);
    }

    static final class Row {
        final String id, label, icon, submenu, actionType, action;
        final boolean nativeGroup;
        final Object actionObject;

        Row(String id, String label, String icon, String submenu, boolean nativeGroup,
                String actionType, String action, Object actionObject) {
            this.id = Objects.requireNonNull(id, "ADM item identity");
            this.label = Objects.requireNonNull(label, "ADM item label");
            this.icon = icon;
            this.submenu = submenu == null ? "" : submenu;
            // ADM's IsSageSubMenu also returns true for absent submenu names.
            this.nativeGroup = nativeGroup && !this.submenu.isEmpty()
                    && !ADMutil.ListNone.equals(this.submenu);
            this.actionType = actionType;
            this.action = action;
            this.actionObject = actionObject;
        }

        boolean sameBinding(Row other) {
            return nativeGroup == other.nativeGroup && submenu.equals(other.submenu)
                    && Objects.equals(actionType, other.actionType)
                    && Objects.equals(action, other.action)
                    && Objects.equals(actionObject, other.actionObject);
        }
    }

    public static final class Model {
        private final Source source;
        private final Map<String, Row> entries = new LinkedHashMap<>();
        private final Map<String, List<String>> menus = new LinkedHashMap<>();
        private final Map<String, String> parents = new LinkedHashMap<>();
        private final Map<String, String> nativeMenus = new LinkedHashMap<>();

        Model(Source source) {
            this.source = source;
            nativeMenus.put("Root", "xTopMenu");
        }

        List<String> nodes(String level) {
            if (!menus.containsKey(level)) {
                if (!"Root".equals(level) && !nativeMenus.containsKey(level) && !group(level))
                    throw new IllegalStateException("Not an inline ADM submenu: " + level);
                String parent = nativeMenus.get(level);
                if (parent == null)
                    throw new IllegalStateException("Unknown sidebar menu: " + level);
                List<String> result = new ArrayList<>();
                for (Row row : source.list(parent)) {
                    String key = ("Root".equals(level) ? "" : level + "/") + "adm:" + row.id;
                    if (result.contains(key))
                        throw new IllegalStateException("Duplicate ADM item: " + row.id);
                    entries.put(key, row);
                    parents.put(key, level);
                    result.add(key);
                }
                menus.put(level, result);
            }
            return new ArrayList<>(menus.get(level));
        }

        private Row entry(String key) {
            Row row = entries.get(key);
            if (row == null)
                throw new IllegalStateException("ADM item is no longer available: " + key);
            return row;
        }

        String text(String key) { return entry(key).label; }
        String icon(String key) { return entry(key).icon; }
        String parent(String key) {
            entry(key);
            return parents.get(key);
        }

        boolean group(String key) {
            Row row = entry(key);
            if (row.nativeGroup || row.submenu.isEmpty()
                    || ADMutil.ListNone.equals(row.submenu))
                return false;
            String ancestor = parents.get(key);
            while (ancestor != null) {
                if (row.submenu.equals(nativeMenus.get(ancestor)))
                    throw new IllegalStateException("Cyclic ADM submenu: " + row.submenu);
                ancestor = parents.get(ancestor);
            }
            nativeMenus.put(key, row.submenu);
            return true;
        }

        boolean nativeGroup(String key) { return entry(key).nativeGroup; }

        private Row current(String key) {
            Row selected = entry(key);
            String level = parents.get(key);
            if (!"Root".equals(level)) current(level);
            for (Row row : source.list(nativeMenus.get(level))) {
                if (selected.id.equals(row.id)) {
                    if (!selected.sameBinding(row))
                        throw new IllegalStateException("ADM action changed; reopen the sidebar: " + key);
                    return row;
                }
            }
            throw new IllegalStateException("ADM item is hidden or removed; reopen the sidebar: " + key);
        }

        void activate(String key) {
            Row row = current(key);
            if (row.nativeGroup || !row.submenu.isEmpty() && !ADMutil.ListNone.equals(row.submenu))
                throw new IllegalStateException("Submenu cannot be dispatched as a leaf: " + key);
            source.execute(row.id);
        }

        String nativeId(String key) {
            if (entry(key).nativeGroup && !"Root".equals(parents.get(key)))
                throw new IllegalStateException("This proof delegates only top-level native SageTV submenus");
            return current(key).id;
        }
    }

    private static final class ADMSource implements Source {
        private final UIContext context;

        ADMSource(ZPseudoComp ui) {
            context = new UIContext(ui.getUIMgr().getLocalUIClientName());
        }

        private <T> T call(Supplier<T> action) {
            UIContext previous = SageAPI.getUIContext();
            try {
                SageAPI.setUIContext(context);
                return action.get();
            } finally {
                SageAPI.setUIContext(previous);
            }
        }

        public List<Row> list(String parent) {
            return call(() -> {
                // Enumeration APIs also regenerate/save temp items; read the existing tree instead.
                DefaultMutableTreeNode root = ADMMenuNode.UIroot.get(sagex.api.Global.GetUIContextName());
                if (root == null)
                    throw new IllegalStateException("Gemstone has not loaded this client's ADM tree");
                DefaultMutableTreeNode node = ADMMenuNode.FindNode(root, parent);
                if (node == null)
                    throw new IllegalStateException("ADM menu no longer exists: " + parent);
                List<Row> rows = new ArrayList<>();
                readChildren(node, sagex.api.Security.GetActiveSecurityProfile(), rows);
                return rows;
            });
        }

        private void readChildren(DefaultMutableTreeNode parent, String profile, List<Row> rows) {
            Enumeration<?> children = parent.children();
            while (children.hasMoreElements()) {
                Object child = children.nextElement();
                if (!(child instanceof DefaultMutableTreeNode))
                    throw new IllegalStateException("Invalid ADM tree child");
                DefaultMutableTreeNode node = (DefaultMutableTreeNode) child;
                if (!(node.getUserObject() instanceof ADMMenuNode))
                    throw new IllegalStateException("Invalid ADM menu node");
                ADMMenuNode entry = (ADMMenuNode) node.getUserObject();
                String name = entry.Name;
                // Native regeneration can leave obsolete nodes; only current map bindings are live.
                if (ADMMenuNode.MenuNodeList().get(name) != entry) continue;
                ADMutil.TriState active = ADMMenuNode.GetMenuItemIsActive(name);
                if (active != ADMutil.TriState.YES && (active != ADMutil.TriState.OTHER
                        || ADMMenuNode.GetMenuItemBlockedSageUsersListAsList(name).contains(profile)))
                    continue;
                String actionType = ADMMenuNode.GetMenuItemActionType(name);
                if (ADMAction.DynamicList.equals(actionType)) {
                    if (node.getChildCount() == 0)
                        throw new IllegalStateException("Open the dynamic menu in native Gemstone first: " + name);
                    int before = rows.size();
                    readChildren(node, profile, rows);
                    if (rows.size() == before)
                        throw new IllegalStateException("No live dynamic entries; open native Gemstone first: " + name);
                } else {
                    String submenu = ADMMenuNode.GetMenuItemSubMenu(name);
                    rows.add(new Row(name, ADMMenuNode.GetMenuItemButtonText(name),
                            ADMMenuNode.GetMenuItemIcon(name), submenu,
                            Boolean.TRUE.equals(ADMutil.IsSageSubMenu(submenu)), actionType,
                            ADMMenuNode.GetMenuItemAction(name), ADMMenuNode.GetMenuItemActionObject(name)));
                }
            }
        }

        public void execute(String id) {
            call(() -> {
                ADMMenuNode.Execute(id);
                return null;
            });
        }
    }

    private GemstoneSidebarV2() {}

    private static Model model(Object value) {
        if (!(value instanceof Model))
            throw new IllegalStateException("The Gemstone sidebar has not loaded its ADM menu");
        return (Model) value;
    }

    public static Object create(Object ui) {
        if (!(ui instanceof ZPseudoComp))
            throw new IllegalArgumentException("Gemstone menu discovery requires a live UI component");
        Model result = new Model(new ADMSource((ZPseudoComp) ui));
        result.nodes("Root");
        return result;
    }

    public static List<String> nodes(Object value, String level) { return model(value).nodes(level); }
    public static boolean group(Object value, String key) { return model(value).group(key); }
    public static boolean nativeGroup(Object value, String key) { return model(value).nativeGroup(key); }
    public static String text(Object value, String key) { return model(value).text(key); }
    public static String icon(Object value, String key) { return model(value).icon(key); }
    public static String parent(Object value, String key) { return model(value).parent(key); }
    public static String heading(Object value, String level) {
        return "Root".equals(level) ? "Gemstone" : model(value).text(level);
    }
    public static String focus(Object value) {
        List<String> root = model(value).nodes("Root");
        return root.isEmpty() ? null : root.get(0);
    }
    public static String nativeId(Object value, String key) { return model(value).nativeId(key); }
    public static void activate(Object value, String key) { model(value).activate(key); }
}
