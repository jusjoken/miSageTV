package mistv;

import sage.Catbert;
import sage.ZPseudoComp;

public final class GemstoneRailV9 {
    private GemstoneRailV9() {}

    public static void open(Object value, String key) throws Exception {
        if (!(value instanceof ZPseudoComp))
            throw new IllegalArgumentException("Sidebar requires a live UI component");
        ZPseudoComp ui = (ZPseudoComp) value;
        Catbert.Context context = new Catbert.Context(ui.getUIMgr());
        context.setLocal("MiGemRailKey", key);
        Catbert.evaluateExpression("AddGlobalContext(\"MiGemSidebarFocus\",MiGemRailKey)", context, ui, null);
        boolean opened = false;
        try {
            GemstoneSidebarV8.openSidebar(ui);
            opened = true;
        } finally {
            if (!opened)
                Catbert.evaluateExpression("AddGlobalContext(\"MiGemSidebarFocus\",null)", context, ui, null);
        }
    }

    public static void content(Object value) throws Exception {
        if (!(value instanceof ZPseudoComp))
            throw new IllegalArgumentException("Sidebar requires a live UI component");
        ZPseudoComp ui = (ZPseudoComp) value;
        Catbert.Context context = new Catbert.Context(ui.getUIMgr());
        Object focus = Catbert.evaluateExpression(
                "GetUIComponentLastFocusedChild(GetUIComponentForVariable(\"MiContent\",true))",
                context, ui, null);
        context.setLocal("MiGemContentFocus", focus);
        Object restored = Catbert.evaluateExpression("SetFocusToUIComponent(MiGemContentFocus)", context, ui, null);
        if (!Boolean.TRUE.equals(restored))
            throw new IllegalStateException("Unable to restore Gemstone content focus");
    }
}
