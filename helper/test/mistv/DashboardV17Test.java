package mistv;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import sage.Catbert;

public final class DashboardV17Test {
    public static void check(MenuModel model) throws Exception {
        List<String> root = model.items("Root");
        List<String> setup = model.items(model.parent("Appearance"));
        List<String> sidebar = DashboardV17.nodes(model, model.parent("Appearance"));
        check(sidebar.contains("Dashboard settings") && sidebar.contains("Sidebar settings")
                && !DashboardV17.group(model, "Dashboard settings"), "Dashboard settings sidebar entry");
        check("layout-dashboard".equals(DashboardV17.image("Dashboard settings")),
                "Dashboard settings icon");
        check(setup.equals(model.items(model.parent("Appearance"))), "Setup model mutated");
        List<String> choices = DashboardV17.choices(model);
        check(choices.contains("Root/OPUS4A-125532/OPUS4A-125736"), "Guide shortcut missing");
        check(choices.contains("Root/OPUS4A-125543/OPUS4A-174485"), "Album shortcut missing");
        for (String choice : choices)
            check(!choice.startsWith("Root/OPUS4A-125548") && !choice.endsWith("OPUS4A-125866"),
                    "Destructive/maintenance shortcut offered");
        check(root.equals(model.items("Root")), "Shortcut discovery mutated native model");

        List<String> order = new ArrayList<>(Arrays.asList("recent", "continue", "upcoming"));
        DashboardV17.move(order, "continue", -1);
        check(order.equals(Arrays.asList("continue", "recent", "upcoming")), "Section reorder failed");
        DashboardV17.move(order, "continue", -1);
        check(order.get(0).equals("continue"), "First section moved out of range");
        check(DashboardV17.parse("", order, 3).isEmpty(), "All sections cannot be disabled");
        try {
            DashboardV17.parse("continue\ncontinue", order, 3);
            throw new AssertionError("Duplicate saved section accepted");
        } catch (IllegalArgumentException expected) { }
        try {
            DashboardV17.parse("continue\nrecent\nupcoming", order, 2);
            throw new AssertionError("Saved item limit not enforced");
        } catch (IllegalArgumentException expected) { }

        Map<String, Integer> reads = new HashMap<>();
        DashboardV17.Source source = (expression, candidate) -> {
            Catbert.precompileExpression(expression);
            reads.put(expression, reads.getOrDefault(expression, 0) + 1);
            if (expression.startsWith("GetMediaFiles(") || expression.equals("GetScheduledRecordings()")) {
                Integer[] values = new Integer[40];
                for (int i = 0; i < values.length; i++) values[i] = i;
                return values;
            }
            if (expression.equals("Time()")) return 5L;
            if (expression.startsWith("IsCompleteRecording")) return true;
            if (expression.startsWith("IsWatched") || expression.startsWith("IsFileCurrently")) return false;
            if (expression.startsWith("GetWatchedDuration")) return 10L;
            if (expression.startsWith("GetMediaTitle") || expression.startsWith("GetAiringTitle")) return "Title " + candidate;
            if (expression.startsWith("PrintDateShort")) return "Date and time";
            if (expression.startsWith("GetRealWatchedEndTime")) return 100L + ((Integer) candidate);
            if (expression.startsWith("GetFileStartTime") || expression.startsWith("GetScheduleStartTime")
                    || expression.startsWith("GetMediaFileID") || expression.startsWith("GetAiringID"))
                return ((Integer) candidate).longValue();
            throw new AssertionError("Unexpected query: " + expression);
        };
        check(DashboardV17.build(Collections.emptyList(), source).isEmpty() && reads.isEmpty(),
                "Disabled sections queried data");
        Map<String, List<DashboardV17.Card>> rows = DashboardV17.build(
                Arrays.asList("shortcuts", "continue", "recent", "upcoming", "videos"), source);
        for (List<DashboardV17.Card> cards : rows.values()) {
            check(cards.size() == 12, "Unbounded or incomplete row");
            check(cards.stream().map(card -> card.key).distinct().count() == 12, "Duplicate cards");
        }
        check(rows.get("recent").get(0).value.equals(39), "Recent row is not newest first");
        check(rows.get("continue").get(0).value.equals(39), "Continue row is not real-watch-time ordered");
        check(rows.get("upcoming").get(0).value.equals(5), "Upcoming row includes past recordings or has wrong order");
        check(rows.get("upcoming").get(0).title.equals("Title 5"), "Scheduled airing title missing");
        check(reads.get("GetMediaFiles(\"T\")") == 1 && reads.get("GetMediaFiles(\"VDL\")") == 1,
                "Shared sources repeatedly queried");
        check(!reads.containsKey("GetAlbums()") && !reads.containsKey("GetMediaFiles(\"P\")"),
                "Disabled music/photos queried");
        try {
            DashboardV17.build(Collections.singletonList("recent"), (expression, candidate) -> {
                throw new IllegalStateException("Data source unavailable");
            });
            throw new AssertionError("Source failure silently converted to success");
        } catch (IllegalStateException expected) { }
        System.out.println("PASS: bounded dashboard rows, source deduplication, disabled sections, resume/schedule ordering and shortcut safety");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
