package mistv;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;

public final class PhoenixV37Test {
    private static final class Node {
        final String id;
        final Integer media;
        final List<Node> children = new ArrayList<>();
        String grouper = "show";
        Node(String id, Integer media) { this.id = id; this.media = media; }
    }

    private static final class Fake implements DashboardV37.Source {
        final Node root = new Node("root", null);
        final Map<String, Integer> reads = new HashMap<>();
        boolean noArt;
        public Object get(String e, Object candidate) {
            reads.put(e, reads.getOrDefault(e, 0) + 1);
            Node node = candidate instanceof Node ? (Node) candidate : null;
            if (e.equals("phoenix_fanart_IsFanartEnabled()")) return true;
            if (e.equals("phoenix_umb_GetViewFactories()")) return Arrays.asList("z", "hidden", "a", "b");
            if (e.startsWith("phoenix_umb_IsVisibleView")) return !"hidden".equals(candidate);
            if (e.startsWith("phoenix_umb_GetLabel")) return "z".equals(candidate) ? "Zulu" : "alpha";
            if (e.startsWith("phoenix_umb_GetName")) return candidate;
            if (e.startsWith("phoenix_umb_CreateView")) return root;
            if (e.startsWith("phoenix_umb_GetGroupers")) return Collections.singletonList(node.grouper);
            if (e.startsWith("phoenix_umb_IsFolder")) return node.media == null;
            if (e.startsWith("phoenix_umb_GetChildCount")) return node.children.size();
            if (e.startsWith("phoenix_umb_GetChild(")) {
                int i = Integer.parseInt(e.substring(e.lastIndexOf(',') + 1, e.length() - 1));
                return node.children.get(i);
            }
            if (e.startsWith("phoenix_media_GetChildById")) return root.children.get(0);
            if (e.startsWith("phoenix_media_GetSageMediaFile")) return node.media;
            if (e.startsWith("phoenix_media_GetTitle") || e.startsWith("phoenix_media_GetId")) return node.id;
            if (e.startsWith("IsMediaFileObject") || e.startsWith("IsAiringObject"))
                return candidate instanceof Integer;
            if (e.startsWith("IsTVFile")) return false;
            if (e.startsWith("phoenix_media_IsMediaType")) return ((Integer) candidate) < 1000;
            if (e.startsWith("IsMusicFile") || e.startsWith("IsPictureFile")) return false;
            if (e.startsWith("GetMediaFileID")) return candidate;
            if (e.startsWith("IsWatched")) return Integer.valueOf(2).equals(candidate);
            if (e.startsWith("GetShowTitle")) return "Series title";
            if (e.startsWith("phoenix_fanart_GetFanartMovieCollection")) return null;
            if (e.startsWith("phoenix_fanart_GetSeriesPoster")) return noArt ? null : "series.jpg";
            if (e.startsWith("phoenix_fanart_GetFanartPoster")) return noArt ? null : "poster.jpg";
            if (e.startsWith("phoenix_fanart_GetEpisode")) return noArt ? null : "episode.jpg";
            if (e.startsWith("mistv_DashboardV37_existingThumbnail") || e.startsWith("GetShowImage")) return null;
            if (e.startsWith("phoenix_fanart_")) return null;
            if (e.startsWith("phoenix_media_GetThumbnail")) return null;
            throw new AssertionError("Unexpected source query " + e);
        }
    }

    public static void main(String[] args) throws Exception {
        artworkFallbacks();
        for (String invalid : Arrays.asList("", "0", "-1", "1.5", "abc", "2147483648")) {
            try {
                DashboardV37.parsePageSize(invalid);
                throw new AssertionError("Invalid batch accepted: " + invalid);
            } catch (IllegalArgumentException expected) { }
        }
        check(DashboardV37.parsePageSize("12") == 12 && DashboardV37.parsePageSize("37") == 37
                && DashboardV37.parsePageSize("2147483647") == Integer.MAX_VALUE,
                "Batch input must accept arbitrary positive integers, not presets");
        Fake source = new Fake();
        check(PhoenixV37.television(source, 1),
                "Imported TV must use Phoenix metadata, not the recording-only IsTVFile flag");
        Node series = new Node("A series", null);
        series.grouper = "season";
        series.children.add(new Node("Episode one", 1));
        series.children.add(new Node("Episode two", 2));
        source.root.children.add(series);
        for (int i = 1; i < 30; i++) source.root.children.add(new Node("Episode " + i, i));
        Map<String, Object> groups = new LinkedHashMap<>();
        PhoenixV37.Navigation cursor = new PhoenixV37.Navigation("test", Collections.emptyList(), 0);
        List<DashboardV37.Card> cards = PhoenixV37.view(cursor, source, new HashMap<>(), groups, 12);
        check(cards.size() == 13 && "viewnext".equals(cards.get(12).kind), "Default batch arithmetic");
        check(cards.get(0).poster && "series.jpg".equals(cards.get(0).artwork)
                && "".equals(cards.get(0).subtitle) && "...".equals(cards.get(0).badge),
                "Series must use series poster without Open folder and with pending count");
        check(!cards.get(1).poster && "episode.jpg".equals(cards.get(1).artwork), "Episode image preference");
        check("watched".equals(cards.get(2).badge) && cards.get(1).badge.isEmpty(), "Leaf watched badges");
        List<DashboardV37.Card> second = PhoenixV37.view((PhoenixV37.Navigation) cards.get(12).value,
                source, new HashMap<>(), new HashMap<>(), 12);
        check("viewprevious".equals(second.get(0).kind) && "Episode 12".equals(second.get(1).title),
                "More skipped or duplicated an item");
        check(((PhoenixV37.Navigation) second.get(0).value).offset == 0, "Previous page size");
        check(PhoenixV37.view(cursor, source, new HashMap<>(), new HashMap<>(), Integer.MAX_VALUE).size() == 30,
                "Large batch overflowed");
        Map<String, List<DashboardV37.Card>> nativeRows = Collections.singletonMap("recent",
                Arrays.asList(new DashboardV37.Card(1, "one", "media", "Episode", "", 0),
                        new DashboardV37.Card(1, "two", "media", "Episode", "", 0)));
        PhoenixV37.Result loaded = PhoenixV37.load("views", Collections.singletonList("phoenix:test"),
                nativeRows, Collections.emptyMap(), source, true, 12);
        check(new ArrayList<>(loaded.catalog.keySet()).equals(Arrays.asList("a", "b", "z")),
                "Chooser must filter visibility and sort label with ID tie-break");
        PhoenixV37.Result standard = PhoenixV37.load("standard", Collections.emptyList(), nativeRows,
                Collections.emptyMap(), (e, c) -> {
                    if (e.equals("phoenix_fanart_IsFanartEnabled()")) return true;
                    throw new AssertionError("Standard mode queried Phoenix data/artwork");
                }, true, 12);
        check(standard.rows.equals(nativeRows), "Standard mode changed");
        PhoenixV37.Result absent = PhoenixV37.load("views", Collections.emptyList(), nativeRows,
                Collections.emptyMap(), (e, c) -> { throw new AssertionError("Absent plugin called"); }, false, 12);
        check(absent.rows.equals(nativeRows) && !absent.notice.isEmpty(), "Missing Phoenix fallback");
        series.children.add(new Node("Duplicate", 1));
        check(PhoenixV37.unwatched(source, series, () -> true) == 1, "Unwatched descendants must deduplicate");
        try {
            PhoenixV37.unwatched(source, series, () -> false);
            throw new AssertionError("Stale counting was not cancelled");
        } catch (CancellationException expected) { }
        series.children.add(series);
        try {
            PhoenixV37.unwatched(source, series, () -> true);
            throw new AssertionError("Cycle reported as an exact count");
        } catch (IllegalStateException expected) { }
        series.children.remove(series);
        source.root.children.clear();
        source.root.grouper = "moviecollection";
        source.root.children.add(new Node("Collection", null));
        source.root.children.get(0).children.add(new Node("Movie", 1001));
        List<DashboardV37.Card> collection = PhoenixV37.view(cursor, source,
                new HashMap<>(), new HashMap<>(), 12);
        check(collection.get(0).poster && "modern-v23-assets/PosterBlank.png".equals(collection.get(0).artwork),
                "Collection must not borrow the first movie poster");
        source.noArt = true;
        source.root.grouper = "season";
        List<DashboardV37.Card> fallback = PhoenixV37.view(cursor, source,
                new HashMap<>(), new HashMap<>(), 12);
        check(fallback.get(0).poster, "Missing poster must retain poster geometry");
        final boolean[] visible = {false};
        check(DashboardV37.focusNavigation((e, c) -> {
            if (e.startsWith("EnsureVisibility")) return visible[0] = true;
            if (e.startsWith("SetFocus")) return visible[0];
            throw new AssertionError(e);
        }, cards.get(1)), "Virtualized navigation focus regression");
        System.out.println("PASS: arbitrary batches, windows, poster roles/fallbacks, episode art, badges, exact counts, cancellation, cycles, visibility/sort, optional gates and navigation focus");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private static void artworkFallbacks() throws Exception {
        String episode = "phoenix_fanart_GetEpisode(MiDashCandidate)";
        String thumbnail = "mistv_DashboardV37_existingThumbnail(MiDashCandidate)";
        String background = "phoenix_fanart_GetFanartBackground(MiDashCandidate)";
        String photo = "GetShowImage(GetShow(MiDashCandidate),\"PhotoWide\",0,0)";
        Map<String, Object> answers = new HashMap<>();
        List<String> reads = new ArrayList<>();
        DashboardV37.Source source = (e, item) -> {
            reads.add(e);
            if (e.contains("Banner") || e.contains("GenerateThumbnail") || e.contains(",true)"))
                throw new AssertionError("Forbidden dashboard artwork query: " + e);
            if (!answers.containsKey(e)) throw new AssertionError("Unexpected fallback: " + e);
            return answers.get(e);
        };
        answers.put(episode, "episode.jpg");
        Map<String, Object> cache = new HashMap<>();
        check("episode.jpg".equals(PhoenixV37.artwork(source, 1, "episode", "", cache)),
                "Existing episode artwork must win");
        PhoenixV37.artwork(source, 1, "episode", "", cache);
        check(reads.equals(Collections.singletonList(episode)), "Artwork snapshot must reuse cache");
        answers.put(episode, null);
        answers.put(thumbnail, "still.jpg");
        reads.clear();
        check("still.jpg".equals(PhoenixV37.artwork(source, 1, "episode", "", new HashMap<>())),
                "A content thumbnail must precede show-wide artwork");
        check(reads.equals(Arrays.asList(episode, thumbnail)), "Unexpected still lookup order");
        answers.put(thumbnail, null);
        answers.put(background, "background.jpg");
        reads.clear();
        check("background.jpg".equals(PhoenixV37.artwork(source, 1, "episode", "", new HashMap<>())),
                "Missing still must use a background");
        check(!reads.contains("GetThumbnail(MiDashCandidate)"), "Do not trigger thumbnail extraction");
        answers.put(background, null);
        answers.put(photo, "show-photo.jpg");
        check("show-photo.jpg".equals(PhoenixV37.artwork(source, 1, "episode", "", new HashMap<>())),
                "Wide EPG photo fallback");
        answers.put(photo, null);
        check("modern-v8-icons/images.png".equals(
                PhoenixV37.artwork(source, 1, "episode", "", new HashMap<>())),
                "Missing art must use a neutral landscape placeholder, not a poster/banner");
        answers.put("phoenix_fanart_GetFanartPoster(MiDashCandidate)", "poster.jpg");
        check("poster.jpg".equals(PhoenixV37.artwork(source, 1001, "movie", "", new HashMap<>())),
                "Movie poster preference must remain unchanged");
    }
}
