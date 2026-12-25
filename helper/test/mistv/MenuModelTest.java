package mistv;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import sage.Catbert;
import sage.PredefinedJEPFunction;
import sage.TestUtils;
import sage.Widget;
import sage.WidgetFidget;
import tv.sage.ModuleGroup;

public final class MenuModelTest {
    private static boolean allowed = true;

    public static void main(String[] args) throws Throwable {
        TestUtils.initializeSageTVForTesting();
        check(!Sidebar.current(null, null) && !Sidebar.group(null, null),
                "Uninitialized UI state must not invoke instance methods");
        check(Sidebar.nodes(null, "Root").contains("Classic Home")
                && Sidebar.heading(null, "Root").contains("FAILED"), "Missing explicit failure UI");
        check("".equals(Sidebar.text(null, null)) && "circle-dot".equals(Sidebar.image(null, null)),
                "Unpopulated table rows must be safe during construction");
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
                return allowed;
            }
        });
        ModuleGroup group = new ModuleGroup();
        group.defaultModule = tv.sage.mod.Module.loadXML(group, group.symbolMap, new File(args[0]));
        checkShell(group, new File(args[0]));
        File icons = new File(new File(args[0]).getParentFile(), "modern-v8-icons");
        int stockIcons = 0;
        for (Object value : group.symbolMap.values()) {
            Widget widget = (Widget) value;
            if (widget.type() != Widget.ITEM) continue;
            for (Widget attribute : widget.contents(Widget.ATTRIBUTE)) {
                if (!"ThisItem".equals(attribute.getName())) continue;
                String icon = MenuIcons.image("Root/AnyParent/" + widget.symbol());
                check(!"circle-dot".equals(icon), "Missing stock icon for " + widget.symbol());
                check(new File(icons, icon + ".png").isFile(), "Missing icon asset: " + icon);
                stockIcons++;
            }
        }
        check(stockIcons > 100, "Stock icon inventory did not cover nested native menu items");
        check("tv".equals(MenuIcons.image("Root/RenamedOrTranslated/OPUS4A-125532")),
                "Stock icons must not depend on parent paths or displayed labels");
        check("circle-dot".equals(MenuIcons.image("Root/PLUGIN-ProgramGuide"))
                && "circle-dot".equals(MenuIcons.image(null)),
                "Unknown imports and unpopulated rows need the generic icon");
        System.out.println("PASS: " + stockIcons + " stock menu icons, assets, stable identities and generic fallback");
        Widget root = group.symbolMap.get("BASE-44343");
        MenuModel model = new MenuModel(root, new Catbert.Context(), null);
        SidebarV14Test.check(model);
        SidebarV15Test.check(model);
        DashboardV17Test.check(model);
        DashboardV18Test.check(model);
        check(model.items("Root").size() >= 10, "Native root branches were not discovered");
        String tv = model.focus("Guide");
        check("TV".equals(model.label(tv)), "Guide Home focus target");
        check(find(model, tv, "Program Guide") != null, "Guide is missing");
        check(tv.equals(ShellV9.focus(model, "TV"))
                && tv.equals(ShellV9.focus(model, "Guide")), "Native TV shell focus");
        check(model.focus("Setup").equals(ShellV9.focus(model, "Setup")), "Native setup shell focus");
        for (String page : new String[] {"Videos", "Music", "Photos", "Search", "Online"})
            check(page.equals(model.label(ShellV9.focus(model, page))), "Shell focus for " + page);
        check("Home".equals(ShellV9.focus(null, "TV"))
                && "Home".equals(ShellV9.focus(model, "Home")), "Shell lifecycle fallback");
        System.out.println("PASS: shared-shell category focus and pre-initialization binding");
        String recordings = find(model, tv, "Recordings");
        check(recordings != null && model.isGroup(recordings), "Recordings submenu is missing");
        for (String child : model.items(recordings))
            check(recordings.equals(model.parent(child)), "Parent navigation lost native context");
        System.out.println("PASS: native root, TV, tertiary submenu and parent-focus discovery");

        Widget item = group.addWidget(Widget.ITEM, "MISTV7TEST-ITEM");
        WidgetFidget.setName(item, "Added by test import");
        Widget label = group.addWidget(Widget.ATTRIBUTE, "MISTV7TEST-LABEL");
        WidgetFidget.setName(label, "ButtonText");
        WidgetFidget.setProperty(label, Widget.VALUE, "\"Plugin test entry\"");
        WidgetFidget.contain(item, label);
        Widget action = group.addWidget(Widget.ACTION, "MISTV7TEST-ACTION");
        WidgetFidget.setName(action, "SetProperty(\"mistv_test_action_must_not_run\", true)");
        WidgetFidget.contain(item, action);
        Widget guard = group.addWidget(Widget.CONDITIONAL, "MISTV7TEST-GUARD");
        WidgetFidget.setName(guard, "HasPermission(\"GeneralSetup\")");
        WidgetFidget.contain(guard, item);
        Widget top = group.symbolMap.get("OPUS4A-125521");
        WidgetFidget.contain(top, guard);
        check(find(model, "Root", "Plugin test entry") == null, "Snapshot changed without refresh");
        model = new MenuModel(root, new Catbert.Context(), null);
        String pluginKey = find(model, "Root", "Plugin test entry");
        check(pluginKey != null && !model.isGroup(pluginKey), "Imported leaf was not discovered");
        check("circle-dot".equals(MenuIcons.image(pluginKey)), "Imported entry did not use generic icon");
        check("Root".equals(model.parent(pluginKey)), "Imported item inherited the wrong parent");
        check(!sage.Sage.getBoolean("mistv_test_action_must_not_run", false),
                "Discovery executed a destination action");
        allowed = false;
        model = new MenuModel(root, new Catbert.Context(), null);
        check(find(model, "Root", "Plugin test entry") == null, "Permission guard was ignored");
        System.out.println("PASS: imported entry, refresh, labels, permissions, no launch side effects");

        Widget unsafe = group.addWidget(Widget.ACTION, "MISTV7TEST-UNSUPPORTED");
        WidgetFidget.setName(unsafe, "SetProperty(\"mistv_test_action_must_not_run\", true)");
        WidgetFidget.contain(unsafe, item);
        WidgetFidget.contain(top, unsafe);
        model = new MenuModel(root, new Catbert.Context(), null);
        check(find(model, "Root", "Plugin test entry") == null, "Unsafe construction chain was run");
        check(!model.warnings().isEmpty(), "Unsupported pattern was not reported");
        check(model.heading("Root").contains("unsupported"), "UI compatibility warning is missing");
        check(!sage.Sage.getBoolean("mistv_test_action_must_not_run", false),
                "Unsupported construction chain had side effects");
        check(model.items("Root").contains("Classic Home"), "Classic fallback disappeared");
        System.out.println("PASS: unsupported construction is reported, not executed; fallback retained");
        for (String key : flatten(model, "Root", new ArrayList<String>()))
            System.out.println("MENU: " + key + " => " + model.label(key));
        System.out.println("MENU_MODEL_TESTS_PASSED");
        System.exit(0);
    }

    private static String find(MenuModel model, String parent, String label) {
        for (String key : model.items(parent))
            if (label.equals(model.label(key))) return key;
        return null;
    }

    private static List<String> flatten(MenuModel model, String parent, List<String> keys) {
        for (String key : model.items(parent)) {
            keys.add(key);
            flatten(model, key, keys);
        }
        return keys;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void checkShell(ModuleGroup group, File file) throws Exception {
        ModuleGroup previous = new ModuleGroup();
        previous.defaultModule = tv.sage.mod.Module.loadXML(previous, previous.symbolMap,
                new File(file.getParentFile(), "SageTV7-modern-prototype-v8.xml"));
        int adapted = 0;
        for (Object value : group.symbolMap.values()) {
            Widget widget = (Widget) value;
            if (widget.type() != Widget.PANEL || !widget.getName().startsWith("V9 Native Content: "))
                continue;
            Widget menu = widget.containers(Widget.MENU)[0];
            Widget oldMenu = previous.symbolMap.get(menu.symbol());
            check(oldMenu != null, "Shell lost original menu identity");
            check(widget.getProperty(Widget.FIXED_WIDTH).equals("0.95"), "Native pane width");
            check(widget.getProperty(Widget.ANCHOR_X).equals("0.05"), "Native pane offset");
            check(hasChild(menu, "MISTV3-24"), "Missing shared sidebar: " + menu.getName());
            check(hasChild(menu, "MISTV4-4"), "Home must open the sidebar: " + menu.getName());
            check(hasChild(widget, "MISTV4-21"), "Missing content focus scope: " + menu.getName());
            for (Widget old : oldMenu.contents()) {
                if (old.isUIComponent() || old.type() == Widget.SHAPE || old.type() == Widget.EFFECT
                        || old.type() == Widget.ACTION || old.type() == Widget.CONDITIONAL)
                    check(hasChild(widget, old.symbol()), "Native content was lost: " + old.symbol());
                if (old.type() == Widget.HOOK) {
                    Widget hook = menu.contentsSingularName(Widget.HOOK, old.getName());
                    check(hook != null, "Native hook was lost: " + old.getName());
                    for (Widget action : old.contents())
                        check(hasChild(hook, action.symbol()), "Native hook action lost: " + action.symbol());
                }
            }
            adapted++;
        }
        check(adapted >= 50, "Shared shell screen inventory is incomplete");
        for (String symbol : new String[] {"BASE-44375", "BASE-64613", "BASE-45443"})
            check(!hasChild(group.symbolMap.get(symbol), "MISTV3-24"),
                    "Fullscreen/workflow screen was unintentionally embedded: " + symbol);
        Widget classic = group.symbolMap.get("BASE-44343");
        boolean classicShell = classic.contentsSingularName(Widget.ATTRIBUTE, "MiSharedShell") != null;
        check(hasChild(classic, "MISTV3-24") == classicShell, "Classic shell/sidebar mismatch");
        if (classicShell)
            check(hasChild(classic, "MISTV4-4"), "Classic Home must open the sidebar");
        for (String symbol : new String[] {"BASE-44359", "BASE-52048"}) {
            Widget[] before = previous.symbolMap.get(symbol)
                    .contentsSingularName(Widget.HOOK, "AfterMenuLoad").contents();
            Widget[] after = group.symbolMap.get(symbol)
                    .contentsSingularName(Widget.HOOK, "AfterMenuLoad").contents();
            check(before.length == after.length, "Existing adapter lifecycle changed: " + symbol);
            for (int i = 0; i < before.length; i++)
                check(before[i].symbol().equals(after[i].symbol()),
                        "Existing adapter hook order changed: " + symbol);
        }
        Catbert.Context context = new Catbert.Context();
        context.setLocal("MiAppearance", "Light");
        File lightTheme = new File(file.getParentFile(), "Themes/Modern Light/theme.properties");
        if (lightTheme.isFile()) {
            java.util.Properties colors = new java.util.Properties();
            try (java.io.InputStream input = new java.io.FileInputStream(lightTheme)) {
                colors.load(input);
            }
            for (String key : colors.stringPropertyNames())
                if (key.startsWith("ColorValue/"))
                    context.setLocal(key.substring("ColorValue/".length()), colors.getProperty(key));
            context.setLocal("gCurThemeLoaded", "Modern Light");
        }
        for (int i = 38; i <= 45; i++) {
            Widget expression = group.symbolMap.get("MISTV6-" + i);
            Catbert.evaluateExpression(expression.getName(), context, null, expression);
        }
        for (String surface : new String[] {"MiPanel", "MiCard", "MiHighlight"}) {
            double background = luminance((String) context.get(surface));
            for (String text : new String[] {"MiText", "MiSelectedText"}) {
                double foreground = luminance((String) context.get(text));
                double contrast = (Math.max(foreground, background) + 0.05)
                        / (Math.min(foreground, background) + 0.05);
                check(contrast >= 4.5, "Light contrast below 4.5:1: " + text + "/" + surface);
            }
        }
        System.out.println("PASS: " + adapted + " shared native panes, retained hooks/content, exceptions,"
                + " and Light normal/selected text contrast >= 4.5:1");
    }

    private static boolean hasChild(Widget parent, String symbol) {
        for (Widget child : parent.contents())
            if (symbol.equals(child.symbol())) return true;
        return false;
    }

    private static double luminance(String hex) {
        java.awt.Color color = java.awt.Color.decode(hex);
        double result = 0;
        int[] rgb = {color.getRed(), color.getGreen(), color.getBlue()};
        double[] weights = {0.2126, 0.7152, 0.0722};
        for (int i = 0; i < rgb.length; i++) {
            double channel = rgb[i] / 255.0;
            result += weights[i] * (channel <= 0.04045 ? channel / 12.92
                    : Math.pow((channel + 0.055) / 1.055, 2.4));
        }
        return result;
    }
}
