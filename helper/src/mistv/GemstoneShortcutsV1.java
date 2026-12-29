package mistv;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import sage.ZPseudoComp;

/** Dashboard shortcuts taken from this client's Gemstone dynamic menus. */
public final class GemstoneShortcutsV1 implements DashboardV51.Shortcuts {
    private static final int DEPTH = 3;
    private final ZPseudoComp ui;
    private List<String> choices;
    private Object model;

    private GemstoneShortcutsV1(ZPseudoComp ui) { this.ui = ui; }

    public static Object create(Object ui) {
        if (!(ui instanceof ZPseudoComp))
            throw new IllegalArgumentException("Shortcuts require a live UI component");
        return new GemstoneShortcutsV1((ZPseudoComp) ui);
    }

    @Override
    public synchronized List<String> choices() {
        if (choices == null) {
            model = GemstoneSidebarV8.create(ui);
            List<String> result = new ArrayList<>();
            collect("Root", 1, result);
            choices = Collections.unmodifiableList(result);
        }
        return choices;
    }

    private void collect(String level, int depth, List<String> result) {
        for (String key : GemstoneSidebarV8.nodes(model, level)) {
            if (!key.startsWith("adm:")) continue;
            result.add(key);
            if (depth == DEPTH) continue;
            try {
                if (GemstoneSidebarV8.group(model, key)) collect(key, depth + 1, result);
            } catch (IllegalStateException unavailable) {
                // Gemstone fills some dynamic menus only after its own screen has been opened.
                System.out.println("miSageTV: shortcut menu skipped: " + unavailable.getMessage());
            }
        }
    }

    @Override
    public synchronized String label(String key) {
        choices();
        return GemstoneSidebarV8.text(model, key);
    }

    @Override
    public synchronized String listLabel(String key) {
        String result = label(key);
        for (String parent = GemstoneSidebarV8.parent(model, key); !"Root".equals(parent);
                parent = GemstoneSidebarV8.parent(model, parent))
            result = GemstoneSidebarV8.text(model, parent) + " > " + result;
        return result;
    }

    @Override
    public List<String> defaults() {
        List<String> result = new ArrayList<>();
        for (String key : choices())
            if (key.indexOf('/') < 0 && result.size() < 6) result.add(key);
        return result;
    }

    public static synchronized String image(Object value, String key) {
        GemstoneShortcutsV1 source = (GemstoneShortcutsV1) value;
        return source.choices().contains(key) ? GemstoneSidebarV8.icon(source.model, key) : "circle-dot";
    }

    public static void activate(Object value, String key) throws Exception {
        GemstoneRailV9.open(((GemstoneShortcutsV1) value).ui, key);
    }
}
