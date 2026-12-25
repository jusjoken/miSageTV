package mistv;

import java.util.Collections;
import java.util.List;

final class SidebarV14Test {
    static void check(MenuModel model) {
        String setup = model.parent("Appearance");
        List<String> original = model.items(setup);
        List<String> options = SidebarV14.nodes(model, setup);
        require(options.size() == original.size() + 1
                && options.indexOf("Sidebar Options") == options.indexOf("Appearance") + 1,
                "Settings must appear once beside Appearance in discovered Setup");
        options.clear();
        require(model.items(setup).equals(original)
                && Collections.frequency(SidebarV14.nodes(model, setup), "Sidebar Options") == 1,
                "Refresh must not mutate the source model or duplicate the settings entry");
        for (String root : model.items("Root")) {
            if (model.isGroup(root) && !root.equals(setup))
                require(!SidebarV14.nodes(model, root).contains("Sidebar Options"),
                        "Settings leaked into " + model.label(root));
        }
        require(!SidebarV14.nodes(model, "Root").contains("Sidebar Options")
                && !SidebarV14.group(model, "Sidebar Options")
                && "Sidebar Options".equals(SidebarV14.text(model, "Sidebar Options"))
                && "settings".equals(SidebarV14.image("Sidebar Options")),
                "Synthetic leaf bindings must not call native entry lookups");
        require(SidebarV14.nodes(null, "Root").equals(Sidebar.nodes(null, "Root"))
                && !SidebarV14.group(null, null)
                && "".equals(SidebarV14.text(null, null))
                && "circle-dot".equals(SidebarV14.image(null)),
                "Pre-initialization and empty rows must retain existing behavior");
        System.out.println("PASS: sidebar-only settings, refresh isolation, native groups and safe row bindings");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
