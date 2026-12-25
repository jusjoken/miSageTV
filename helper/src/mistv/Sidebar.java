package mistv;

import java.util.Arrays;
import java.util.List;

/** STV bindings also run before the first AfterMenuLoad and before table rows have values. */
public final class Sidebar {
    private Sidebar() {}

    public static boolean current(MenuModel model, Object component) {
        return model != null && model.isCurrent(component);
    }

    public static List<String> nodes(MenuModel model, String level) {
        return model == null ? Arrays.asList("Home", "Classic Home", "Standard STV")
                : model.items(level);
    }

    public static boolean group(MenuModel model, String key) {
        return model != null && key != null && model.isGroup(key);
    }

    public static String text(MenuModel model, String key) {
        return key == null ? "" : model == null ? key : model.label(key);
    }

    public static String image(MenuModel model, String key) {
        return model == null || key == null ? "circle-dot" : model.icon(key);
    }

    public static String heading(MenuModel model, String level) {
        return model == null ? "MENU DISCOVERY FAILED - Classic Home available" : model.heading(level);
    }

    public static String focus(MenuModel model, String page) {
        return model == null ? "Home" : model.focus(page);
    }
}
