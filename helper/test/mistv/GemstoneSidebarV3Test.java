package mistv;

import Gemstone.ADMAction;

public final class GemstoneSidebarV3Test {
    private static void check(String type, String target, String expected) {
        String actual = GemstoneSidebarV3.image(type, target);
        if (!expected.equals(actual))
            throw new AssertionError(type + "/" + target + ": " + actual + " != " + expected);
    }

    public static void main(String[] args) {
        check(ADMAction.StandardMenuAction, "OPUS4A-174600", "tv");
        check(ADMAction.StandardMenuAction, "OPUS4A-174604", "calendar-days");
        check(ADMAction.StandardMenuAction, "OPUS4A-174617", "images");
        check(ADMAction.StandardMenuAction, "OPUS4A-174613", "eighth-notes");
        check(ADMAction.StandardMenuAction, "OPUS4A-174758", "settings");
        check(ADMAction.TVRecordingView, "custom-view", "list-video");
        check(ADMAction.GemstoneFlow, "custom-flow", "clapperboard");
        check(ADMAction.WidgetbySymbol, "OPUS4A-220840", "cloud-sun");
        check(ADMAction.StandardMenuAction, "custom-action", "circle-dot");
        check("custom-type", "OPUS4A-174600", "circle-dot");
        check(ADMAction.StandardMenuAction, null, "circle-dot");
        System.out.println("PASS: standard ADM targets, typed destinations and generic custom icons");
    }
}
