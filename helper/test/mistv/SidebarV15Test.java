package mistv;

import java.util.Arrays;
import java.util.List;

final class SidebarV15Test {
    static void check(MenuModel model) {
        String setup = model.parent("Appearance");
        List<String> original = model.items(setup);
        List<String> grouped = SidebarV15.nodes(model, setup);
        require(grouped.size() == original.size() - 1
                && grouped.indexOf("Sidebar settings") == original.indexOf("Appearance")
                && !grouped.contains("Appearance") && !grouped.contains("Refresh Menus")
                && !grouped.contains("Sidebar Options"), "Setup must expose only the grouped entry");
        List<String> children = SidebarV15.nodes(model, "Sidebar settings");
        require(children.equals(Arrays.asList("Refresh Menus", "Sidebar Options", "Appearance"))
                && SidebarV15.group(model, "Sidebar settings")
                && SidebarV15.group(model, "Appearance")
                && !SidebarV15.group(model, "Sidebar Options")
                && !SidebarV15.group(model, "Refresh Menus"), "Grouped children lost their action types");
        require("Sidebar settings".equals(SidebarV15.parent(model, "Appearance"))
                && "Sidebar settings".equals(SidebarV15.parent(model, "Sidebar Options"))
                && "Sidebar settings".equals(SidebarV15.parent(model, "Refresh Menus"))
                && setup.equals(SidebarV15.parent(model, "Sidebar settings"))
                && model.parent(setup).equals(SidebarV15.parent(model, setup)),
                "Parent navigation must traverse Appearance, grouped settings, Setup and root");
        grouped.clear();
        children.clear();
        require(model.items(setup).equals(original)
                && SidebarV15.nodes(model, "Sidebar settings").size() == 3
                && SidebarV15.nodes(model, setup).size() == original.size() - 1,
                "Repeated refresh must preserve the native model and fresh lists");
        require("Options".equals(SidebarV15.text(model, "Sidebar Options"))
                && "Sidebar settings".equals(SidebarV15.heading(model, "Sidebar settings"))
                && "settings".equals(SidebarV15.image("Sidebar settings"))
                && SidebarV15.nodes(null, "Root").equals(Sidebar.nodes(null, "Root"))
                && !SidebarV15.group(null, "Sidebar settings"),
                "Synthetic presentation and initialization bindings must remain safe");
        System.out.println("PASS: grouped sidebar settings, unchanged native model and nested parent navigation");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
