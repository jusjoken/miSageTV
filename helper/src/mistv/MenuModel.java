package mistv;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import sage.Catbert;
import sage.Widget;
import sage.ZPseudoComp;

/** Adapts the retained SageTV7 main-menu widget contract, not arbitrary STV screens. */
public final class MenuModel {
    private static final String ROOT = "Root";
    private static final Set<String> READ_FUNCTIONS = new HashSet<>(Arrays.asList(
            "GetProperty", "If", "GetElement", "GetConfiguredCaptureDeviceInputs",
            "GetLineupForCaptureDeviceInput", "Substring", "StringLastIndexOf", "GetName",
            "Size", "Min", "Max"));
    private static final Pattern CALL = Pattern.compile("([A-Za-z_][A-Za-z_0-9]*)\\s*\\(");
    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private final Map<String, Widget> submenus = new HashMap<>();
    private final Map<Widget, Boolean> containsItem = new HashMap<>();
    private final List<String> warnings = new ArrayList<>();
    private final Widget source;
    private final ZPseudoComp ui;
    private String tvKey = "Home";
    private String setupKey = ROOT;
    private int visited;

    private static final class Entry {
        final String key;
        final String parent;
        final String label;
        final Catbert.Context context;
        final Widget action;
        final List<String> children = new ArrayList<>();

        Entry(String key, String parent, String label, Catbert.Context context, Widget action) {
            this.key = key;
            this.parent = parent;
            this.label = label;
            this.context = context;
            this.action = action;
        }
    }

    public static MenuModel discover(Object component) throws Exception {
        if (!(component instanceof ZPseudoComp))
            throw new IllegalArgumentException("Menu discovery requires a live SageTV UI component");
        ZPseudoComp ui = (ZPseudoComp) component;
        Widget root = (Widget) ui.getUIMgr().getModuleGroup().symbolMap.get("BASE-44343");
        if (root == null)
            throw new IllegalStateException("Retained SageTV7 main menu BASE-44343 is missing");
        return new MenuModel(root, ui.getRelatedContext().createChild(), ui);
    }

    MenuModel(Widget source, Catbert.Context context, ZPseudoComp ui) throws Exception {
        this.source = source;
        this.ui = ui;
        entries.put(ROOT, new Entry(ROOT, ROOT, "MENU", context, null));
        addBuiltin("Home", ROOT);
        Map<String, Widget> index = new HashMap<>();
        index(source, index, new HashSet<Widget>());
        for (String symbol : new String[] {"OPUS4A-125602", "OPUS4A-126139"}) {
            Widget dispatch = index.get(symbol);
            if (dispatch == null)
                throw new IllegalStateException("Native submenu dispatcher is missing: " + symbol);
            for (Widget branch : dispatch.contents(Widget.BRANCH)) {
                String expression = branch.getName();
                if (!expression.matches("\"[^\"]*\"")) continue;
                submenus.put(expression.substring(1, expression.length() - 1), branch);
            }
        }
        Widget top = index.get("OPUS4A-125521");
        if (top == null)
            throw new IllegalStateException("Native top-menu panel is missing");
        loadAttributes(source, context);
        collect(top, ROOT, context, new HashSet<String>(), new HashSet<Widget>());
        if (!entries.containsKey(setupKey)) setupKey = ROOT;
        if (!entries.containsKey(tvKey)) tvKey = "Home";
        addBuiltin("Appearance", setupKey);
        addBuiltin("Refresh Menus", setupKey);
        addBuiltin("Dark", "Appearance");
        addBuiltin("Light", "Appearance");
        addBuiltin("SageTV", "Appearance");
        addBuiltin("Classic Home", ROOT);
        addBuiltin("Standard STV", ROOT);
    }

    private void index(Widget widget, Map<String, Widget> index, Set<Widget> seen) {
        if (!seen.add(widget)) return;
        index.put(widget.symbol(), widget);
        for (Widget child : widget.contents()) {
            if (child.type() != Widget.MENU && child.type() != Widget.OPTIONSMENU
                    && child.type() != Widget.HOOK && child.type() != Widget.LISTENER
                    && child.type() != Widget.THEME)
                index(child, index, seen);
        }
    }

    private boolean containsItem(Widget widget, Set<Widget> path) {
        if (widget.type() == Widget.ITEM) return true;
        byte type = widget.type();
        if (type != Widget.PANEL && type != Widget.ACTION && type != Widget.CONDITIONAL
                && type != Widget.BRANCH) return false;
        Boolean cached = containsItem.get(widget);
        if (cached != null) return cached;
        if (!path.add(widget)) return false;
        boolean found = false;
        for (Widget child : widget.contents())
            found |= containsItem(child, path);
        path.remove(widget);
        containsItem.put(widget, found);
        return found;
    }

    private Object evaluate(String expression, Catbert.Context context, Widget widget) throws Exception {
        return Catbert.evaluateExpression(expression, context, ui, widget);
    }

    private void loadAttributes(Widget widget, Catbert.Context context) throws Exception {
        for (Widget attribute : widget.contents(Widget.ATTRIBUTE))
            context.setLocal(attribute.getName(),
                    evaluate(attribute.getProperty(Widget.VALUE), context, attribute));
    }

    private void collect(Widget widget, String parent, Catbert.Context inherited,
            Set<String> groups, Set<Widget> path) throws Exception {
        if (!containsItem(widget, new HashSet<Widget>())) return;
        if (++visited > 10000 || !path.add(widget)) {
            warn("Cyclic or oversized menu path at " + widget.symbol());
            return;
        }
        try {
            Catbert.Context context = inherited.createChild();
            byte type = widget.type();
            if (type == Widget.ITEM) {
                addItem(widget, parent, context, groups);
                return;
            }
            if (type == Widget.ACTION && !widget.getName().startsWith("\"REM")) {
                if (!evaluatePrelude(widget, context)) {
                    warn("Unsupported menu-building action " + widget.symbol() + ": " + widget.getName());
                    return;
                }
            }
            loadAttributes(widget, context);
            if (type == Widget.CONDITIONAL) {
                Object value = evaluate(widget.getName(), context, widget);
                Widget[] branches = widget.contents(Widget.BRANCH);
                if (branches.length == 0) {
                    if (Catbert.evalBool(value))
                        collectChildren(widget, parent, context, groups, path);
                } else {
                    boolean matched = false;
                    Widget otherwise = null;
                    for (Widget branch : branches) {
                        if ("else".equals(branch.getName())) {
                            otherwise = branch;
                        } else {
                            Object choice = evaluate(branch.getName(), context, branch);
                            if (value == choice || (value != null && choice != null
                                    && value.toString().equals(choice.toString()))) {
                                matched = true;
                                collectChildren(branch, parent, context, groups, path);
                            }
                        }
                    }
                    if (!matched && otherwise != null)
                        collectChildren(otherwise, parent, context, groups, path);
                }
            } else {
                collectChildren(widget, parent, context, groups, path);
            }
        } finally {
            path.remove(widget);
        }
    }

    private boolean evaluatePrelude(Widget widget, Catbert.Context context) throws Exception {
        String expression = widget.getName();
        String variable = Catbert.precompileExpression(expression).getAssignmentVar();
        if (variable == null) return false;
        Matcher calls = CALL.matcher(expression.replaceAll("\"(?:\\\\.|[^\"\\\\])*\"", "\"\""));
        while (calls.find())
            if (!READ_FUNCTIONS.contains(calls.group(1))) return false;
        if ("ButtonText".equals(variable)) {
            context.setLocal("MiDiscoveredButtonExpression", expression);
            return true;
        }
        // Localize assignment targets so discovery cannot mutate the live menu's context.
        context.setLocal(variable, context.get(variable));
        evaluate(expression, context, widget);
        return true;
    }

    private void collectChildren(Widget widget, String parent, Catbert.Context context,
            Set<String> groups, Set<Widget> path) throws Exception {
        for (Widget child : widget.contents())
            collect(child, parent, context, groups, path);
    }

    private void addItem(Widget widget, String parent, Catbert.Context context,
            Set<String> groups) throws Exception {
        context.setLocal("ButtonText", null);
        context.setLocal("SubMenuType", null);
        loadAttributes(widget, context);
        Object labelExpression = context.get("MiDiscoveredButtonExpression");
        if (labelExpression instanceof String)
            evaluate((String) labelExpression, context, widget);
        context.setLocal("MiDiscoveredButtonExpression", null);
        Object text = context.get("ButtonText");
        String label = text == null ? widget.getName() : text.toString();
        String key = parent + "/" + widget.symbol();
        if (entries.containsKey(key)) return;
        Widget action = null;
        for (Widget child : widget.contents())
            if (child.isProcessChainType()) action = child;
        Entry entry = new Entry(key, parent, label, context, action);
        entries.put(key, entry);
        Object submenu = context.get("SubMenuType");
        if ("xSubmenuTV".equals(submenu)) tvKey = key;
        if ("xSubmenuSetup".equals(submenu)) setupKey = key;
        if (submenu != null) {
            String name = submenu.toString();
            Widget branch = submenus.get(name);
            if (branch == null || !groups.add(name)) {
                warn("Unsupported submenu " + name + " at " + widget.symbol());
            } else {
                try {
                    collectChildren(branch, key, context.createChild(), groups, new HashSet<Widget>());
                } finally {
                    groups.remove(name);
                }
            }
        }
        if (entry.children.isEmpty() && action == null) {
            warn("No supported children or launch action for " + label + " (" + widget.symbol() + ")");
            entries.remove(key);
        } else {
            entries.get(parent).children.add(key);
        }
    }

    private void addBuiltin(String key, String parent) {
        Entry entry = new Entry(key, parent, key, null, null);
        entries.put(key, entry);
        entries.get(parent).children.add(key);
    }

    private void warn(String message) {
        warnings.add(message);
        System.out.println("Modern STV menu discovery: " + message + "; use Classic Home for this item.");
    }

    public List<String> items(String key) { return new ArrayList<>(entry(key).children); }
    public boolean isGroup(String key) { return !entry(key).children.isEmpty(); }
    public String parent(String key) { return entry(key).parent; }
    public String label(String key) { return entry(key).label; }
    public String focus(String page) {
        return "Guide".equals(page) ? tvKey : "Setup".equals(page) ? setupKey : "Home";
    }
    public String heading(String key) {
        return entry(key).label + (warnings.isEmpty() ? "" : " (" + warnings.size() + " unsupported)");
    }
    public List<String> warnings() { return new ArrayList<>(warnings); }
    public boolean isCurrent(Object component) {
        return component instanceof ZPseudoComp && source == ((ZPseudoComp) component)
                .getUIMgr().getModuleGroup().symbolMap.get("BASE-44343");
    }

    public String icon(String key) {
        String label = label(key);
        if ("Home".equals(label)) return "house";
        if ("TV".equals(label)) return "tv";
        if ("Setup".equals(label) || "Detailed Setup".equals(label)) return "settings";
        if ("Appearance".equals(label)) return "palette";
        if ("Dark".equals(label)) return "moon";
        if ("Light".equals(label)) return "sun";
        if ("SageTV".equals(label)) return "monitor";
        if ("Classic Home".equals(label)) return "layout-dashboard";
        if ("Standard STV".equals(label) || "Refresh Menus".equals(label)) return "undo-2";
        if (label.contains("Guide")) return "calendar-days";
        if (label.contains("Schedule")) return "calendar-clock";
        if (label.contains("Record")) return "list-video";
        if (label.contains("Video") || label.contains("Movie")) return "clapperboard";
        if (label.contains("Information")) return "info";
        return "circle-dot";
    }

    public void activate(String key, Object component) throws Exception {
        // Recheck native visibility/permissions instead of trusting the startup snapshot.
        if (!(component instanceof ZPseudoComp))
            throw new IllegalArgumentException("Menu activation requires a live SageTV UI component");
        ZPseudoComp current = (ZPseudoComp) component;
        MenuModel fresh = new MenuModel(source, current.getRelatedContext().createChild(), current);
        Entry selected = fresh.entry(key);
        if (!selected.children.isEmpty() || selected.action == null)
            throw new IllegalStateException("Not a native leaf action: " + key);
        Catbert.ExecutionPosition suspended = ZPseudoComp.processChain(
                selected.action, selected.context.createChild(), null, current, false);
        if (suspended != null) suspended.markSafe();
    }

    private Entry entry(String key) {
        Entry entry = entries.get(key);
        if (entry == null)
            throw new IllegalArgumentException("Menu entry is no longer available: " + key);
        return entry;
    }
}
