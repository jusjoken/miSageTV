package mistv;

import Gemstone.ADMAction;
import Gemstone.ADMMenuNode;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import sage.ZPseudoComp;
import sagex.SageAPI;
import sagex.UIContext;

/** Global modal presentation using the validated V2 ADM model. */
public final class GemstoneSidebarV3 {
    private static final class Model {
        final Object menu;
        final UIContext context;
        final Map<String, String> icons = new HashMap<>();

        Model(ZPseudoComp ui) {
            menu = GemstoneSidebarV2.create(ui);
            context = new UIContext(ui.getUIMgr().getLocalUIClientName());
        }

        <T> T call(Supplier<T> action) {
            UIContext previous = SageAPI.getUIContext();
            try {
                SageAPI.setUIContext(context);
                return action.get();
            } finally {
                SageAPI.setUIContext(previous);
            }
        }
    }

    private GemstoneSidebarV3() {}

    private static Model model(Object value) {
        if (!(value instanceof Model))
            throw new IllegalStateException("The global Gemstone sidebar has not loaded");
        return (Model) value;
    }

    public static Object create(Object ui) {
        if (!(ui instanceof ZPseudoComp))
            throw new IllegalArgumentException("Sidebar discovery requires a live UI component");
        return new Model((ZPseudoComp) ui);
    }

    public static java.util.List<String> nodes(Object value, String level) {
        return GemstoneSidebarV2.nodes(model(value).menu, level);
    }
    public static boolean group(Object value, String key) {
        return GemstoneSidebarV2.group(model(value).menu, key);
    }
    public static String text(Object value, String key) {
        return GemstoneSidebarV2.text(model(value).menu, key);
    }
    public static String parent(Object value, String key) {
        return GemstoneSidebarV2.parent(model(value).menu, key);
    }
    public static String heading(Object value, String level) {
        return GemstoneSidebarV2.heading(model(value).menu, level);
    }
    public static String focus(Object value) {
        return GemstoneSidebarV2.focus(model(value).menu);
    }
    public static boolean nativeGroup(Object value, String key) {
        return GemstoneSidebarV2.nativeGroup(model(value).menu, key);
    }
    public static String nativeId(Object value, String key) {
        return GemstoneSidebarV2.nativeId(model(value).menu, key);
    }

    public static String icon(Object value, String key) {
        Model model = model(value);
        // Validate the row belongs to this snapshot before consulting native metadata.
        GemstoneSidebarV2.text(model.menu, key);
        if (!model.icons.containsKey(key)) {
            String id = key.substring(key.lastIndexOf("adm:") + 4);
            model.icons.put(key, model.call(() -> image(
                    ADMMenuNode.GetMenuItemActionType(id), ADMMenuNode.GetMenuItemAction(id))));
        }
        return model.icons.get(key);
    }

    static String image(String type, String target) {
        if (ADMAction.TVRecordingView.equals(type)) return "list-video";
        if (ADMAction.GemstoneFlow.equals(type)) return "clapperboard";
        if (ADMAction.BrowseVideoFolder.equals(type)) return "folder";
        if (ADMAction.BrowseFileFolderLocal.equals(type)
                || ADMAction.BrowseFileFolderServer.equals(type)
                || ADMAction.BrowseFileFolderImports.equals(type)
                || ADMAction.BrowseFileFolderRecDir.equals(type)
                || ADMAction.BrowseFileFolderNetwork.equals(type)) return "folder";
        if (!ADMAction.StandardMenuAction.equals(type) && !ADMAction.WidgetbySymbol.equals(type))
            return "circle-dot";
        if (target == null) return "circle-dot";
        // Released ADM standard actions target Action widgets; stock icons key their Item parents.
        String item;
        switch (target) {
            case "OPUS4A-174600": item = "OPUS4A-125532"; break;
            case "JUSJOKEN-2856388":
            case "OPUS4A-174615": item = "OPUS4A-125533"; break;
            case "OPUS4A-174613": item = "OPUS4A-125543"; break;
            case "OPUS4A-174617": item = "OPUS4A-125544"; break;
            case "OPUS4-89207": item = "OPUS4A-125545"; break;
            case "OPUS4A-174672": item = "OPUS4A-125546"; break;
            case "OPUS4A-174758": item = "OPUS4A-125547"; break;
            case "OPUS4A-174790": item = "OPUS4A-125548"; break;
            case "OPUS4A-174604":
            case "BASE-64835":
            case "BASE-64840":
            case "BASE-64845": item = "OPUS4A-125736"; break;
            case "OPUS4A-174607":
            case "xByDay":
            case "xInterleaved":
            case "xParallel": item = "OPUS4A-125742"; break;
            case "OPUS4A-174167":
            case "OPUS4A-174125":
            case "OPUS4A-174606":
            case "OPUS4A-174179": item = "OPUS4A-125733"; break;
            case "OPUS4A-174662":
            case "OPUS4A-220840":
            case "BASE-71244":
            case "JUSJOKEN-10439223":
            case "JUSJOKEN-10445067": item = "OPUS4A-125825"; break;
            case "OPUS4A-174619": item = "OPUS4A-126044"; break;
            case "OPUS4A-174620": item = "OPUS4A-126037"; break;
            default: item = target; break;
        }
        return MenuIcons.image("Root/" + item);
    }

    public static void activate(Object value, String key) {
        Model model = model(value);
        if (GemstoneSidebarV2.nativeGroup(model.menu, key)) {
            String id = GemstoneSidebarV2.nativeId(model.menu, key);
            model.call(() -> {
                ADMMenuNode.Execute(id);
                return null;
            });
        } else {
            GemstoneSidebarV2.activate(model.menu, key);
        }
    }
}
