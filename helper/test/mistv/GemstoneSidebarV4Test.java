package mistv;

import Gemstone.ADMAction;

public final class GemstoneSidebarV4Test {
    private static void fails(Runnable action) {
        try {
            action.run();
            throw new AssertionError("Unmaterialized dynamic content must fail explicitly");
        } catch (IllegalStateException expected) {
            if (!expected.getMessage().contains("native Gemstone")) throw expected;
        }
    }

    private static void icon(String id, String type, String target, String submenu, String expected) {
        String actual = GemstoneSidebarV4.image(id, type, target, submenu);
        if (!expected.equals(actual)) throw new AssertionError(actual + " != " + expected);
    }

    public static void main(String[] args) {
        GemstoneSidebarV4.requireDynamicEntries(ADMAction.DynamicGemstoneFlows, 0, 0);
        GemstoneSidebarV4.requireDynamicEntries(ADMAction.DynamicGemstoneFlows, 2, null);
        fails(() -> GemstoneSidebarV4.requireDynamicEntries(ADMAction.DynamicGemstoneFlows, 0, 1));
        fails(() -> GemstoneSidebarV4.requireDynamicEntries(ADMAction.DynamicGemstoneFlows, 0, null));
        fails(() -> GemstoneSidebarV4.requireDynamicEntries("custom-dynamic", 0, 0));
        icon("admiel2nrfcmj", ADMAction.ActionTypeDefault, null, "admiel2nrfcmj", "search");
        icon("adm5vgvz3ptox", ADMAction.ActionTypeDefault, null, "adm5vgvz3ptox", "settings");
        icon("adm5vgvz3ptox", ADMAction.TVRecordingView, "custom", "adm5vgvz3ptox", "list-video");
        icon("custom-group", ADMAction.ActionTypeDefault, null, "custom-group", "circle-dot");
        icon("admiel2nrfcmj", ADMAction.ActionTypeDefault, null, "custom-group", "circle-dot");
        System.out.println("PASS: empty Flows, missing dynamic content, default group icons and rebound groups");
    }
}
