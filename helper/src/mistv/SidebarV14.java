package mistv;

import java.util.List;

/** Adds sidebar-only settings without changing the discovered native menu model. */
public final class SidebarV14 {
    private static final String OPTIONS = "Sidebar Options";

    private SidebarV14() {}

    public static List<String> nodes(MenuModel model, String level) {
        List<String> nodes = Sidebar.nodes(model, level);
        if (model != null && model.parent("Appearance").equals(level))
            nodes.add(nodes.indexOf("Appearance") + 1, OPTIONS);
        return nodes;
    }

    public static boolean group(MenuModel model, String key) {
        return !OPTIONS.equals(key) && Sidebar.group(model, key);
    }

    public static String text(MenuModel model, String key) {
        return OPTIONS.equals(key) ? OPTIONS : Sidebar.text(model, key);
    }

    public static String image(String key) {
        return OPTIONS.equals(key) ? "settings" : MenuIcons.image(key);
    }
}
