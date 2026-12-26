package mistv;

import Gemstone.ADMAction;
import Gemstone.ADMMenuNode;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.function.Supplier;
import sage.ZPseudoComp;
import sagex.SageAPI;
import sagex.UIContext;

/** Catalogue-derived icons over the unchanged V4 sidebar navigation. */
public final class GemstoneSidebarV5 {
    private static final Properties ICONS = loadIcons();

    private static Properties loadIcons() {
        try (InputStream input = GemstoneSidebarV5.class.getResourceAsStream("gemstone-action-icons-v5.properties")) {
            if (input == null) throw new IllegalStateException("Missing Gemstone standard-action icon catalogue");
            Properties result = new Properties();
            result.load(input);
            return result;
        } catch (IOException error) {
            throw new ExceptionInInitializerError(error);
        }
    }

    private static final class Model {
        final Object menu;
        final UIContext context;
        final Map<String, String> icons = new HashMap<>();

        Model(ZPseudoComp ui) {
            menu = GemstoneSidebarV4.create(ui);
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
    }

    static String catalogueIcon(String type, String action) {
        if (action == null) return null;
        if (ADMAction.StandardMenuAction.equals(type)) return ICONS.getProperty("action." + action);
        if (ADMAction.WidgetbySymbol.equals(type)) {
            String icon = ICONS.getProperty("widget." + action);
            return icon != null ? icon : ICONS.getProperty("action." + action);
        }
        return null;
    }

    static String categoryIcon(Set<String> categories) {
        for (String category : ICONS.getProperty("category-order").split(","))
            if (categories.contains(category)) return ICONS.getProperty("category." + category);
        return "circle-dot";
    }

    static String groupIcon(String id, String type, String submenu) {
        return ADMAction.ActionTypeDefault.equals(type) && id != null && id.equals(submenu)
                ? ICONS.getProperty("group." + id) : null;
    }

    public static String icon(Object value, String key) {
        Model model = model(value);
        GemstoneSidebarV4.text(model.menu, key);
        return model.icons.computeIfAbsent(key, ignored -> model.call(() -> {
            String id = key.substring(key.lastIndexOf("adm:") + 4);
            String type = ADMMenuNode.GetMenuItemActionType(id);
            String action = ADMMenuNode.GetMenuItemAction(id);
            String submenu = ADMMenuNode.GetMenuItemSubMenu(id);
            String group = groupIcon(id, type, submenu);
            if (group != null) return group;
            String icon = catalogueIcon(type, action);
            if (icon != null) return icon;
            icon = GemstoneSidebarV4.image(id, type, action, submenu);
            if (!"circle-dot".equals(icon) || !ADMAction.StandardMenuAction.equals(type)) return icon;
            ADMAction.CustomAction entry = ADMAction.SageMenuActions.get(action);
            if (entry == null) return icon;
            Set<String> categories = new HashSet<>();
            for (String category : ICONS.getProperty("category-order").split(","))
                if (Boolean.TRUE.equals(entry.HasCategory(category))) categories.add(category);
            return categoryIcon(categories);
        }));
    }

    private GemstoneSidebarV5() {}

    private static Model model(Object value) {
        if (!(value instanceof Model))
            throw new IllegalStateException("The Gemstone V5 sidebar has not loaded");
        return (Model) value;
    }

    public static Object create(Object ui) {
        if (!(ui instanceof ZPseudoComp))
            throw new IllegalArgumentException("Sidebar discovery requires a live UI component");
        return new Model((ZPseudoComp) ui);
    }

    public static List<String> nodes(Object value, String level) { return GemstoneSidebarV4.nodes(model(value).menu, level); }
    public static boolean group(Object value, String key) { return GemstoneSidebarV4.group(model(value).menu, key); }
    public static boolean nativeGroup(Object value, String key) { return GemstoneSidebarV4.nativeGroup(model(value).menu, key); }
    public static String nativeId(Object value, String key) { return GemstoneSidebarV4.nativeId(model(value).menu, key); }
    public static String text(Object value, String key) { return GemstoneSidebarV4.text(model(value).menu, key); }
    public static String parent(Object value, String key) { return GemstoneSidebarV4.parent(model(value).menu, key); }
    public static String heading(Object value, String level) { return GemstoneSidebarV4.heading(model(value).menu, level); }
    public static String focus(Object value) { return GemstoneSidebarV4.focus(model(value).menu); }
    public static void activate(Object value, String key) { GemstoneSidebarV4.activate(model(value).menu, key); }
}
