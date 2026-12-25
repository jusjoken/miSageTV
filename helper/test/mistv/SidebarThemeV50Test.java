package mistv;

import java.io.File;
import java.util.Arrays;
import java.util.List;
import sage.Catbert;
import sage.PredefinedJEPFunction;
import sage.TestUtils;
import tv.sage.ModuleGroup;

public final class SidebarThemeV50Test {
    public static void main(String[] args) throws Throwable {
        TestUtils.initializeSageTVForTesting();
        java.lang.reflect.Field widgetFile = sage.Wizard.class.getDeclaredField("widgetDBFile");
        widgetFile.setAccessible(true);
        widgetFile.set(sage.Wizard.getInstance(), new File(args[0]));
        Catbert.getAPI().put("IsPVR", new PredefinedJEPFunction("Global", "IsPVR") {
            public Object runSafely(Catbert.FastStack stack) { return true; }
        });
        Catbert.getAPI().put("HasPermission", new PredefinedJEPFunction("Security", "HasPermission",
                1, new String[] {"Permission"}) {
            public Object runSafely(Catbert.FastStack stack) {
                stack.pop();
                return true;
            }
        });
        ModuleGroup group = new ModuleGroup();
        group.defaultModule = tv.sage.mod.Module.loadXML(group, group.symbolMap, new File(args[0]));
        MenuModel model = new MenuModel(group.symbolMap.get("BASE-44343"), new Catbert.Context(), null);
        String setup = model.parent("Appearance");
        List<String> original = model.items(setup);
        List<String> settings = DashboardV50.nodes(model, "Sidebar settings");
        check(settings.equals(Arrays.asList("Refresh Menus", "Sidebar Options", "Theme")),
                "Theme shortcut must replace Appearance, not add a second appearance system");
        check(!DashboardV50.nodes(model, setup).contains("Appearance")
                && DashboardV50.nodes(model, setup).contains("Dashboard settings"),
                "Setup lost dashboard settings or retained custom Appearance");
        check(!DashboardV50.group(model, "Theme")
                && "Sidebar settings".equals(DashboardV50.sidebarParent(model, "Theme")),
                "Theme must open a native dialog and retain sidebar parent navigation");
        check("Theme...".equals(DashboardV50.text(model, "Theme"))
                && "Theme...".equals(DashboardV50.shortcutText(model, "Theme"))
                && "palette".equals(DashboardV50.image("Theme"))
                && DashboardV50.choices(model).contains("Theme"),
                "Theme must be available to sidebar and configurable dashboard shortcuts");
        settings.clear();
        check(model.items(setup).equals(original)
                && DashboardV50.nodes(model, "Sidebar settings").size() == 3,
                "Theme shortcut mutated the native menu model");
        check(DashboardV50.nodes(null, "Root").equals(Sidebar.nodes(null, "Root"))
                && !DashboardV50.group(null, "Theme") && DashboardV50.choices(null).isEmpty(),
                "Theme shortcut must preserve explicit initialization fallback");
        System.out.println("PASS: stock theme shortcut, sidebar navigation, dashboard choices and unchanged native model");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
