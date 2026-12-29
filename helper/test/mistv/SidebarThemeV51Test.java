package mistv;

import java.io.File;
import java.util.Arrays;
import java.util.List;
import sage.Catbert;
import sage.PredefinedJEPFunction;
import sage.TestUtils;
import tv.sage.ModuleGroup;

public final class SidebarThemeV51Test {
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
        SidebarV15Test.check(model);
        String setup = model.parent("Appearance");
        List<String> original = model.items(setup);
        List<String> settings = DashboardV51.nodes(model, "Sidebar settings");
        check(settings.equals(Arrays.asList("Theme")),
                "Theme shortcut must replace Appearance, not add a second appearance system");
        check(!DashboardV51.nodes(model, setup).contains("Appearance")
                && DashboardV51.nodes(model, setup).contains("Dashboard settings"),
                "Setup lost dashboard settings or retained custom Appearance");
        check(!DashboardV51.group(model, "Theme")
                && "Sidebar settings".equals(DashboardV51.sidebarParent(model, "Theme")),
                "Theme must open a native dialog and retain sidebar parent navigation");
        check("Theme...".equals(DashboardV51.text(model, "Theme"))
                && "Theme...".equals(DashboardV51.shortcutText(model, "Theme"))
                && "palette".equals(DashboardV51.image("Theme"))
                && DashboardV51.choices(model).contains("Theme"),
                "Theme must be available to sidebar and configurable dashboard shortcuts");
        check("Theme...".equals(DashboardV51.settingText(null, "shortcuts", "Theme", model)),
                "Shortcut editor must not resolve synthetic Theme through the native menu model");
        settings.clear();
        check(model.items(setup).equals(original)
                && DashboardV51.nodes(model, "Sidebar settings").size() == 1,
                "Theme shortcut mutated the native menu model");
        check(DashboardV51.nodes(null, "Root").equals(Sidebar.nodes(null, "Root"))
                && !DashboardV51.group(null, "Theme") && DashboardV51.choices(null).isEmpty(),
                "Theme shortcut must preserve explicit initialization fallback");
        System.out.println("PASS: stock theme shortcut, sidebar navigation, dashboard choices and unchanged native model");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
