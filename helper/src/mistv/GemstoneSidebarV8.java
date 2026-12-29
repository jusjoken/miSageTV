package mistv;

import java.util.ArrayList;
import java.util.List;
import sage.Catbert;
import sage.Widget;
import sage.ZPseudoComp;

/** Add a dashboard destination without altering the native ADM inventory. */
public final class GemstoneSidebarV8 {
    private static final String DASHBOARD = "mi-dashboard";
    private static final String DASHBOARD_SYMBOL = "MIGEMDASH-1";
    private static final String SIDEBAR_SYMBOL = "MIGEM3-5";
    private static final String SETTINGS_SYMBOL = "MIGEMDASH12-4";

    private static final class Model {
        final ZPseudoComp ui;
        final Object nativeMenu;
        Model(ZPseudoComp ui) {
            this.ui = ui;
            nativeMenu = GemstoneSidebarV7.create(ui);
        }
    }

    private GemstoneSidebarV8() {}

    private static Model model(Object value) {
        if (!(value instanceof Model)) throw new IllegalStateException("Gemstone V8 sidebar has not loaded");
        return (Model) value;
    }

    static List<String> rootRows(List<String> nativeRows) {
        List<String> result = new ArrayList<>();
        result.add(DASHBOARD);
        result.addAll(nativeRows);
        return result;
    }

    private static boolean custom(String key) { return DASHBOARD.equals(key); }

    public static Object create(Object ui) {
        if (!(ui instanceof ZPseudoComp)) throw new IllegalArgumentException("Sidebar requires a live UI component");
        return new Model((ZPseudoComp) ui);
    }

    public static List<String> nodes(Object value, String level) {
        List<String> rows = GemstoneSidebarV7.nodes(model(value).nativeMenu, level);
        return "Root".equals(level) ? rootRows(rows) : rows;
    }
    public static List<String> prepare(Object value, String level) {
        List<String> rows = GemstoneSidebarV7.prepare(model(value).nativeMenu, level);
        return "Root".equals(level) ? rootRows(rows) : rows;
    }
    public static boolean group(Object value, String key) {
        return !custom(key) && GemstoneSidebarV7.group(model(value).nativeMenu, key);
    }
    public static boolean nativeGroup(Object value, String key) {
        return !custom(key) && GemstoneSidebarV7.nativeGroup(model(value).nativeMenu, key);
    }
    public static String nativeId(Object value, String key) {
        if (custom(key)) throw new IllegalArgumentException("miSageTV destination is not a native ADM entry");
        return GemstoneSidebarV7.nativeId(model(value).nativeMenu, key);
    }
    public static String text(Object value, String key) {
        return DASHBOARD.equals(key) ? "Dashboard" : GemstoneSidebarV7.text(model(value).nativeMenu, key);
    }
    public static String icon(Object value, String key) {
        return DASHBOARD.equals(key) ? "layout-dashboard" : GemstoneSidebarV7.icon(model(value).nativeMenu, key);
    }
    public static String parent(Object value, String key) {
        return custom(key) ? "Root" : GemstoneSidebarV7.parent(model(value).nativeMenu, key);
    }
    public static String heading(Object value, String level) {
        return GemstoneSidebarV7.heading(model(value).nativeMenu, level);
    }
    public static String emptyText(Object value, String level) {
        return GemstoneSidebarV7.emptyText(model(value).nativeMenu, level);
    }
    public static String focus(Object value) { return nodes(value, "Root").get(0); }

    /** Load every ancestor of a nested menu key so it can be shown or dispatched directly. */
    public static String level(Object value, String key) {
        if (key == null) return "Root";
        for (int slash = key.indexOf('/'); slash > 0; slash = key.indexOf('/', slash + 1))
            nodes(value, key.substring(0, slash));
        return key;
    }

    public static void activate(Object value, String key) throws Exception {
        Model model = model(value);
        if (!DASHBOARD.equals(key)) {
            GemstoneSidebarV7.activate(model.nativeMenu, key);
            return;
        }
        Widget widget = (Widget) model.ui.getUIMgr().getModuleGroup().symbolMap.get(DASHBOARD_SYMBOL);
        if (widget == null || widget.type() != Widget.MENU)
            throw new IllegalStateException("Gemstone dashboard menu is missing");
        model.ui.getUIMgr().advanceUI(widget);
    }

    public static void openSettings(Object value) throws Exception {
        ZPseudoComp ui = component(value);
        Widget popup = (Widget) ui.getUIMgr().getModuleGroup().symbolMap.get(SETTINGS_SYMBOL);
        if (popup == null || popup.type() != Widget.OPTIONSMENU)
            throw new IllegalStateException("Gemstone sidebar settings popup is missing");
        Catbert.Context context = new Catbert.Context(ui.getUIMgr());
        context.setLocal("MiGemSettingsPopup", popup);
        Catbert.evaluateExpression("ExecuteWidgetChainInCurrentMenuContext(MiGemSettingsPopup)",
                context, ui, null);
    }

    public static void closeSettings(Object value) throws Exception {
        ZPseudoComp ui = component(value);
        Catbert.Context context = new Catbert.Context(ui.getUIMgr());
        Catbert.evaluateExpression("CloseOptionsMenu()", context, ui, null);
        Catbert.evaluateExpression("Refresh()", context, ui, null);
        if (!Boolean.TRUE.equals(Catbert.evaluateExpression(
                "SetFocusForVariable(\"MiSidebarFooter\",true)", context, ui, null)))
            throw new IllegalStateException("Unable to restore Gemstone sidebar footer focus after settings");
    }

    private static ZPseudoComp component(Object value) {
        if (!(value instanceof ZPseudoComp))
            throw new IllegalArgumentException("Sidebar settings require a live UI component");
        return (ZPseudoComp) value;
    }

    public static void openSidebar(Object value) throws Exception {
        if (!(value instanceof ZPseudoComp)) throw new IllegalArgumentException("Sidebar requires a live UI component");
        ZPseudoComp ui = (ZPseudoComp) value;
        Widget popup = (Widget) ui.getUIMgr().getModuleGroup().symbolMap.get(SIDEBAR_SYMBOL);
        if (popup == null || popup.type() != Widget.OPTIONSMENU)
            throw new IllegalStateException("Gemstone sidebar popup is missing");
        Catbert.Context context = new Catbert.Context(ui.getUIMgr());
        context.setLocal("MiDashboardSidebarPopup", popup);
        Catbert.evaluateExpression("ExecuteWidgetChainInCurrentMenuContext(MiDashboardSidebarPopup)", context, ui, null);
    }
}
