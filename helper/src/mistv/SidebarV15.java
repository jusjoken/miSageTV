package mistv;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Groups sidebar controls while retaining the discovered native hierarchy. */
public final class SidebarV15 {
    private static final String SETTINGS = "Sidebar settings";

    private SidebarV15() {}

    public static List<String> nodes(MenuModel model, String level) {
        if (model != null && SETTINGS.equals(level))
            return new ArrayList<>(Arrays.asList("Refresh Menus", "Sidebar Options", "Appearance"));
        List<String> nodes = Sidebar.nodes(model, level);
        if (model != null && model.parent("Appearance").equals(level)) {
            int position = nodes.indexOf("Appearance");
            nodes.remove("Appearance");
            nodes.remove("Refresh Menus");
            nodes.add(position, SETTINGS);
        }
        return nodes;
    }

    public static boolean group(MenuModel model, String key) {
        return (model != null && SETTINGS.equals(key)) || SidebarV14.group(model, key);
    }

    public static String text(MenuModel model, String key) {
        if (SETTINGS.equals(key)) return SETTINGS;
        if ("Sidebar Options".equals(key)) return "Options";
        return SidebarV14.text(model, key);
    }

    public static String image(String key) {
        return SETTINGS.equals(key) ? "settings" : SidebarV14.image(key);
    }

    public static String heading(MenuModel model, String level) {
        return model != null && SETTINGS.equals(level) ? SETTINGS : Sidebar.heading(model, level);
    }

    public static String parent(MenuModel model, String level) {
        if (SETTINGS.equals(level)) return model.parent("Appearance");
        if ("Appearance".equals(level) || "Sidebar Options".equals(level) || "Refresh Menus".equals(level))
            return SETTINGS;
        return model.parent(level);
    }
}
