package mistv;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class PhoenixV21Test {
    public static void main(String[] args) throws Exception {
        DashboardV21.Card item = new DashboardV21.Card(1, "media:1", "media", "Title", "", 0);
        Map<String, List<DashboardV21.Card>> nativeRows = Collections.singletonMap("recent",
                Arrays.asList(item, item));
        PhoenixV21.Result absent = PhoenixV21.load("views", Collections.emptyList(), nativeRows,
                Collections.emptyMap(), (expression, candidate) -> {
                    throw new AssertionError("Absent Phoenix was called");
                }, false);
        check(absent.rows.equals(nativeRows) && !absent.available && !absent.notice.isEmpty(),
                "Missing Phoenix must preserve native data and report fallback");

        Map<String, Integer> reads = new HashMap<>();
        DashboardV21.Source artwork = (expression, candidate) -> {
            reads.put(expression, reads.getOrDefault(expression, 0) + 1);
            if (expression.equals("phoenix_fanart_IsFanartEnabled()")) return true;
            if (expression.contains("Background")) return null;
            if (expression.contains("Banner")) return "/fanart/banner.png";
            throw new AssertionError("Unexpected artwork query: " + expression);
        };
        PhoenixV21.Result standard = PhoenixV21.load("standard", Collections.emptyList(), nativeRows,
                Collections.emptyMap(), artwork, true);
        check(standard.rows.equals(nativeRows) && reads.size() == 1, "Standard mode queried artwork/views");
        reads.clear();
        PhoenixV21.Result enhanced = PhoenixV21.load("fanart", Collections.emptyList(), nativeRows,
                Collections.emptyMap(), artwork, true);
        check(enhanced.notice.isEmpty() && "/fanart/banner.png".equals(enhanced.rows.get("recent").get(0).artwork),
                "Fanart fallback order failed");
        check(reads.get("phoenix_fanart_GetFanartBackground(MiDashCandidate)") == 1
                && reads.get("phoenix_fanart_GetFanartBanner(MiDashCandidate)") == 1,
                "Repeated media artwork was not deduplicated");
        PhoenixV21.Result failed = PhoenixV21.load("fanart", Collections.emptyList(), nativeRows,
                Collections.emptyMap(), (expression, candidate) -> {
                    throw new IllegalStateException("Plugin failed");
                }, true);
        check(!failed.notice.isEmpty() && failed.rows.equals(nativeRows), "Phoenix failure hid native data");

        DashboardV21.Source views = (expression, candidate) -> {
            if (expression.startsWith("phoenix_umb_CreateView")) return "root";
            if (expression.startsWith("phoenix_umb_GetChildCount")) return "root".equals(candidate) ? 30 : 2;
            if (expression.startsWith("phoenix_umb_GetChild(")) {
                int index = Integer.parseInt(expression.substring(expression.lastIndexOf(',') + 1, expression.length() - 1));
                return "root".equals(candidate) ? index : index + 100;
            }
            if (expression.startsWith("phoenix_media_GetChildById")) return "nested";
            if (expression.startsWith("phoenix_media_GetTitle")) return "Title " + candidate;
            if (expression.startsWith("phoenix_media_GetId")) return candidate.toString();
            if (expression.startsWith("phoenix_umb_IsFolder")) return Integer.valueOf(0).equals(candidate);
            if (expression.startsWith("phoenix_media_GetSageMediaFile")) return candidate;
            if (expression.startsWith("IsMediaFileObject")) return true;
            if (expression.startsWith("IsMusicFile") || expression.startsWith("IsPictureFile")) return false;
            if (expression.startsWith("phoenix_media_GetThumbnail") || expression.startsWith("phoenix_fanart_")) return null;
            throw new AssertionError("Unexpected view query: " + expression);
        };
        List<DashboardV21.Card> first = PhoenixV21.view(new PhoenixV21.Navigation("test",
                Collections.emptyList(), 0), views);
        check(first.size() == 10 && "folder".equals(first.get(0).kind)
                && "viewnext".equals(first.get(9).kind), "View window/folder/more cards incorrect");
        PhoenixV21.Navigation next = (PhoenixV21.Navigation) first.get(9).value;
        List<DashboardV21.Card> second = PhoenixV21.view(next, views);
        check(second.size() == 11 && "viewprevious".equals(second.get(0).kind)
                && "Title 9".equals(second.get(1).title), "View paging skipped items or exceeded limit");
        check(((PhoenixV21.Navigation) second.get(0).value).offset == 0,
                "Previous window does not return to its original start");
        List<DashboardV21.Card> nested = PhoenixV21.view((PhoenixV21.Navigation) first.get(0).value, views);
        check(nested.size() == 3 && "viewparent".equals(nested.get(0).kind)
                && "Title 100".equals(nested.get(1).title), "Grouped view navigation failed");
        check(((PhoenixV21.Navigation) nested.get(0).value).path.isEmpty(), "Parent navigation failed");
        List<DashboardV21.Card> fanartView = PhoenixV21.view(new PhoenixV21.Navigation("test",
                Collections.emptyList(), 0), (expression, candidate) -> {
                    if (expression.contains("GetFanartBackground")) return "background.jpg";
                    if (expression.contains("GetThumbnail"))
                        throw new AssertionError("Native thumbnail requested before available fanart");
                    return views.get(expression, candidate);
                });
        check("background.jpg".equals(fanartView.get(0).artwork)
                && "background.jpg".equals(fanartView.get(1).artwork),
                "Folder representative and leaf fanart were not preferred");
        final int[] depth = {0};
        check(PhoenixV21.representative((expression, candidate) -> {
            if (expression.contains("IsFolder")) return true;
            if (expression.contains("GetChildCount")) return 1;
            depth[0]++;
            return candidate;
        }, "cycle") == null && depth[0] == 8, "Folder artwork traversal is unbounded");
        check(DashboardV21.build(Collections.singletonList("phoenix:test"), (expression, candidate) -> {
            throw new AssertionError("Phoenix section queried native data");
        }).isEmpty(), "Native provider handled a Phoenix section");
        System.out.println("PASS: optional Phoenix gates, artwork dedup/fallback, failure isolation, view windows, folders and parent navigation");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
