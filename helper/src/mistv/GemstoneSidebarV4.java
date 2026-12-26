package mistv;

import Gemstone.ADMAction;
import Gemstone.ADMMenuNode;
import Gemstone.ADMutil;
import Gemstone.Flow;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.function.Supplier;
import javax.swing.tree.DefaultMutableTreeNode;
import sage.ZPseudoComp;
import sagex.SageAPI;
import sagex.UIContext;

/** Read-only V4 source fixes empty Flows without changing the loaded V2/V3 classes. */
public final class GemstoneSidebarV4 {
    private static final class Model {
        final Source source;
        final GemstoneSidebarV2.Model menu;

        Model(ZPseudoComp ui) {
            source = new Source(ui);
            menu = new GemstoneSidebarV2.Model(source);
            menu.nodes("Root");
        }
    }

    private static final class Source implements GemstoneSidebarV2.Source {
        private final UIContext context;

        Source(ZPseudoComp ui) {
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

        public List<GemstoneSidebarV2.Row> list(String parent) {
            return call(() -> {
                DefaultMutableTreeNode root = ADMMenuNode.UIroot.get(sagex.api.Global.GetUIContextName());
                if (root == null)
                    throw new IllegalStateException("Gemstone has not loaded this client's ADM tree");
                DefaultMutableTreeNode node = ADMMenuNode.FindNode(root, parent);
                if (node == null)
                    throw new IllegalStateException("ADM menu no longer exists: " + parent);
                List<GemstoneSidebarV2.Row> rows = new ArrayList<>();
                readChildren(node, sagex.api.Security.GetActiveSecurityProfile(), rows);
                return rows;
            });
        }

        private void readChildren(DefaultMutableTreeNode parent, String profile,
                List<GemstoneSidebarV2.Row> rows) {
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
                    int before = rows.size();
                    readChildren(node, profile, rows);
                    int visible = rows.size() - before;
                    Integer inventory = visible == 0 && ADMAction.DynamicGemstoneFlows.equals(action)
                            ? Flow.GetFlows(true).size() : null;
                    requireDynamicEntries(action, visible, inventory);
                } else {
                    String submenu = ADMMenuNode.GetMenuItemSubMenu(id);
                    rows.add(new GemstoneSidebarV2.Row(id, ADMMenuNode.GetMenuItemButtonText(id),
                            image(id, type, action, submenu), submenu,
                            Boolean.TRUE.equals(ADMutil.IsSageSubMenu(submenu)), type, action,
                            ADMMenuNode.GetMenuItemActionObject(id)));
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

    static void requireDynamicEntries(String type, int visible, Integer inventory) {
        if (visible > 0) return;
        // An empty native Flows inventory is valid, not a failed materialization.
        if (ADMAction.DynamicGemstoneFlows.equals(type) && Integer.valueOf(0).equals(inventory)) return;
        throw new IllegalStateException("Open the dynamic menu in native Gemstone first: " + type);
    }

    static String image(String id, String type, String action, String submenu) {
        if (ADMAction.ActionTypeDefault.equals(type) && id != null && id.equals(submenu)) {
            if ("admiel2nrfcmj".equals(id)) return "search";
            if ("adm5vgvz3ptox".equals(id)) return "settings";
        }
        return GemstoneSidebarV3.image(type, action);
    }

    private GemstoneSidebarV4() {}

    private static Model model(Object value) {
        if (!(value instanceof Model))
            throw new IllegalStateException("The global Gemstone sidebar has not loaded");
        return (Model) value;
    }

    public static Object create(Object ui) {
        if (!(ui instanceof ZPseudoComp))
            throw new IllegalArgumentException("Sidebar discovery requires a live UI component");
        return new Model((ZPseudoComp) ui);
    }

    public static List<String> nodes(Object value, String level) {
        return model(value).menu.nodes(level);
    }
    public static boolean group(Object value, String key) { return model(value).menu.group(key); }
    public static boolean nativeGroup(Object value, String key) { return model(value).menu.nativeGroup(key); }
    public static String nativeId(Object value, String key) { return model(value).menu.nativeId(key); }
    public static String text(Object value, String key) { return model(value).menu.text(key); }
    public static String parent(Object value, String key) { return model(value).menu.parent(key); }
    public static String icon(Object value, String key) { return model(value).menu.icon(key); }
    public static String heading(Object value, String level) {
        return "Root".equals(level) ? "Gemstone" : text(value, level);
    }
    public static String focus(Object value) {
        List<String> root = nodes(value, "Root");
        return root.isEmpty() ? null : root.get(0);
    }
    public static void activate(Object value, String key) {
        Model model = model(value);
        if (model.menu.nativeGroup(key))
            model.source.execute(model.menu.nativeId(key));
        else
            model.menu.activate(key);
    }
}
