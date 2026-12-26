package mistv;

import Gemstone.ADMAction;
import java.io.InputStream;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Properties;

public final class GemstoneSidebarV5Test {
    private static void icon(String type, String action, String expected) {
        String actual = GemstoneSidebarV5.catalogueIcon(type, action);
        if (!java.util.Objects.equals(expected, actual))
            throw new AssertionError(action + ": " + actual + " != " + expected);
    }

    public static void main(String[] args) throws Exception {
        Properties catalogue = new Properties();
        try (InputStream input = GemstoneSidebarV5.class.getResourceAsStream("gemstone-action-icons-v5.properties")) {
            catalogue.load(input);
        }
        int count = 0;
        for (String key : catalogue.stringPropertyNames()) {
            if (!key.startsWith("action.")) continue;
            count++;
            String image = GemstoneSidebarV5.catalogueIcon(ADMAction.StandardMenuAction, key.substring(7));
            if (image == null || image.isEmpty() || "circle-dot".equals(image))
                throw new AssertionError("Missing standard icon: " + key);
        }
        if (count != 107) throw new AssertionError("Incomplete standard catalogue: " + count);
        String[] actions = {"OPUS4A-174634", "OPUS4A-174635", "OPUS4A-188094",
            "OPUS4A-174636", "OPUS4A-174637", "BASE-51634", "OPUS4A-174618"};
        String[] images = {"list", "disc-3", "tags", "list-music", "folder", "disc-3", "refresh-cw"};
        for (int index = 0; index < actions.length; index++)
            icon(ADMAction.StandardMenuAction, actions[index], images[index]);
        icon(ADMAction.StandardMenuAction, "admMaloreRecordings1", "list-video");
        icon(ADMAction.WidgetbySymbol, "BASE-56346", "list-video");
        icon(ADMAction.StandardMenuAction, "OPUS4A-174604", "calendar-days");
        icon(ADMAction.StandardMenuAction, "OPUS4A-174613", "eighth-notes");
        icon(ADMAction.StandardMenuAction, "not-a-standard-action", null);
        icon(ADMAction.ActionTypeDefault, "OPUS4A-174604", null);
        if (!"calendar-clock".equals(GemstoneSidebarV5.groupIcon(
                "admao25jfjdjg", ADMAction.ActionTypeDefault, "admao25jfjdjg")))
            throw new AssertionError("Bundled Schedule Recordings group needs its stock icon");
        if (!"puzzle".equals(GemstoneSidebarV5.groupIcon(
                "admmm5bp7qaq3", ADMAction.ActionTypeDefault, "admmm5bp7qaq3")))
            throw new AssertionError("Bundled plugin group needs its stock icon");
        if (GemstoneSidebarV5.groupIcon("admmm5bp7qaq3", ADMAction.ActionTypeDefault, "custom") != null
                || GemstoneSidebarV5.groupIcon("admmm5bp7qaq3", ADMAction.TVRecordingView, "admmm5bp7qaq3") != null)
            throw new AssertionError("Rebound groups must not inherit bundled group icons");
        if (!"search".equals(GemstoneSidebarV5.categoryIcon(new HashSet<>(Arrays.asList("Video", "Search")))))
            throw new AssertionError("Search category must take priority over media category");
        if (!"circle-dot".equals(GemstoneSidebarV5.categoryIcon(new HashSet<>(Arrays.asList("custom")))))
            throw new AssertionError("Unknown custom categories must not invent an icon");
        System.out.println("PASS: all 107 standard icons, Videos, aliases, ambiguity choices and category priority");
    }
}
