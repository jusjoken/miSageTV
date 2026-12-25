package mistv;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;

public final class PhoenixV42Test {
    private static final class Node {
        final String id;
        final Integer media;
        final List<Node> children = new ArrayList<>();
        String grouper = "show";
        String title;
        Node(String id, Integer media) { this.id = id; this.title = id; this.media = media; }
    }

    private static final class Fake implements DashboardV42.Source {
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
            if (e.startsWith("phoenix_media_GetChildById")) {
                String id = e.substring(e.indexOf('"') + 1, e.lastIndexOf('"'));
                for (Node child : node.children) if (child.id.equals(id)) return child;
                return null;
            }
            if (e.startsWith("phoenix_media_GetSageMediaFile")) return node.media;
            if (e.startsWith("phoenix_media_GetTitle")) return node.title;
            if (e.startsWith("phoenix_media_GetId")) return node.id;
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
            if (e.startsWith("mistv_DashboardV42_existingThumbnail") || e.startsWith("GetShowImage")) return null;
            if (e.startsWith("phoenix_fanart_")) return null;
            if (e.startsWith("phoenix_media_GetThumbnail")) return null;
            throw new AssertionError("Unexpected source query " + e);
        }
    }

    public static void main(String[] args) throws Exception {
        captions();
        breadcrumbs();
        artworkFallbacks();
        for (String invalid : Arrays.asList("", "0", "-1", "1.5", "abc", "2147483648")) {
            try {
                DashboardV42.parsePageSize(invalid);
                throw new AssertionError("Invalid batch accepted: " + invalid);
            } catch (IllegalArgumentException expected) { }
        }
        check(DashboardV42.parsePageSize("12") == 12 && DashboardV42.parsePageSize("37") == 37
                && DashboardV42.parsePageSize("2147483647") == Integer.MAX_VALUE,
                "Batch input must accept arbitrary positive integers, not presets");
        Fake source = new Fake();
        check(PhoenixV42.television(source, 1),
                "Imported TV must use Phoenix metadata, not the recording-only IsTVFile flag");
        Node series = new Node("A series", null);
        series.grouper = "season";
        series.children.add(new Node("Episode one", 1));
        series.children.add(new Node("Episode two", 2));
        source.root.children.add(series);
        for (int i = 1; i < 30; i++) source.root.children.add(new Node("Episode " + i, i));
        Map<String, Object> groups = new LinkedHashMap<>();
        PhoenixV42.Navigation cursor = new PhoenixV42.Navigation("test", Collections.emptyList(), 0);
        List<DashboardV42.Card> cards = PhoenixV42.view(cursor, source, new HashMap<>(), groups, 12);
        check(cards.size() == 13 && "viewnext".equals(cards.get(12).kind), "Default batch arithmetic");
        check(cards.get(0).poster && "series.jpg".equals(cards.get(0).artwork)
                && "".equals(cards.get(0).subtitle) && "...".equals(cards.get(0).badge),
                "Series must use series poster without Open folder and with pending count");
        PhoenixV42.Navigation folder = (PhoenixV42.Navigation) cards.get(0).value;
        check(folder.labels.equals(Collections.singletonList("A series")),
                "Folder breadcrumbs must use the visible label");
        List<DashboardV42.Card> nested = PhoenixV42.view(folder, source,
                new HashMap<>(), new HashMap<>(), 1);
        check(((PhoenixV42.Navigation) nested.get(0).value).labels.isEmpty(),
                "Back to root must clear breadcrumbs");
        check(((PhoenixV42.Navigation) nested.get(nested.size() - 1).value).labels
                .equals(Collections.singletonList("A series")), "More items must retain breadcrumbs");
        check(!cards.get(1).poster && "episode.jpg".equals(cards.get(1).artwork), "Episode image preference");
        check("watched".equals(cards.get(2).badge) && cards.get(1).badge.isEmpty(), "Leaf watched badges");
        List<DashboardV42.Card> second = PhoenixV42.view((PhoenixV42.Navigation) cards.get(12).value,
                source, new HashMap<>(), new HashMap<>(), 12);
        check("viewprevious".equals(second.get(0).kind) && "Episode 12".equals(second.get(1).title),
                "More skipped or duplicated an item");
        check(((PhoenixV42.Navigation) second.get(0).value).offset == 0, "Previous page size");
        check(PhoenixV42.view(cursor, source, new HashMap<>(), new HashMap<>(), Integer.MAX_VALUE).size() == 30,
                "Large batch overflowed");
        Map<String, List<DashboardV42.Card>> nativeRows = Collections.singletonMap("recent",
                Arrays.asList(new DashboardV42.Card(1, "one", "media", "Episode", "", 0),
                        new DashboardV42.Card(1, "two", "media", "Episode", "", 0)));
        PhoenixV42.Result loaded = PhoenixV42.load("views", Collections.singletonList("phoenix:test"),
                nativeRows, Collections.emptyMap(), source, true, 12);
        check(new ArrayList<>(loaded.catalog.keySet()).equals(Arrays.asList("a", "b", "z")),
                "Chooser must filter visibility and sort label with ID tie-break");
        PhoenixV42.Result standard = PhoenixV42.load("standard", Collections.emptyList(), nativeRows,
                Collections.emptyMap(), (e, c) -> {
                    if (e.equals("phoenix_fanart_IsFanartEnabled()")) return true;
                    throw new AssertionError("Standard mode queried Phoenix data/artwork");
                }, true, 12);
        check(standard.rows.equals(nativeRows), "Standard mode changed");
        PhoenixV42.Result absent = PhoenixV42.load("views", Collections.emptyList(), nativeRows,
                Collections.emptyMap(), (e, c) -> { throw new AssertionError("Absent plugin called"); }, false, 12);
        check(absent.rows.equals(nativeRows) && !absent.notice.isEmpty(), "Missing Phoenix fallback");
        series.children.add(new Node("Duplicate", 1));
        check(PhoenixV42.unwatched(source, series, () -> true) == 1, "Unwatched descendants must deduplicate");
        try {
            PhoenixV42.unwatched(source, series, () -> false);
            throw new AssertionError("Stale counting was not cancelled");
        } catch (CancellationException expected) { }
        series.children.add(series);
        try {
            PhoenixV42.unwatched(source, series, () -> true);
            throw new AssertionError("Cycle reported as an exact count");
        } catch (IllegalStateException expected) { }
        series.children.remove(series);
        source.root.children.clear();
        source.root.grouper = "moviecollection";
        source.root.children.add(new Node("Collection", null));
        source.root.children.get(0).children.add(new Node("Movie", 1001));
        List<DashboardV42.Card> collection = PhoenixV42.view(cursor, source,
                new HashMap<>(), new HashMap<>(), 12);
        check(collection.get(0).poster && "modern-v23-assets/PosterBlank.png".equals(collection.get(0).artwork),
                "Collection must not borrow the first movie poster");
        source.noArt = true;
        source.root.grouper = "season";
        List<DashboardV42.Card> fallback = PhoenixV42.view(cursor, source,
                new HashMap<>(), new HashMap<>(), 12);
        check(fallback.get(0).poster, "Missing poster must retain poster geometry");
        final boolean[] visible = {false};
        check(DashboardV42.focusNavigation((e, c) -> {
            if (e.startsWith("EnsureVisibility")) return visible[0] = true;
            if (e.startsWith("SetFocus")) return visible[0];
            throw new AssertionError(e);
        }, cards.get(1)), "Virtualized navigation focus regression");
        System.out.println("PASS: episode captions, folder-label breadcrumbs, arbitrary batches, windows, poster roles/fallbacks, episode art, badges, exact counts, cancellation, cycles, visibility/sort, optional gates and navigation focus");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private static void captions() {
        check("S01E02 Get Me A Lawyer".equals(
                DashboardV42.episodeTitle("Damages", "Get Me A Lawyer", 1, 2)), "Episode caption");
        check("S03E02 Franny and the Professor".equals(
                DashboardV42.episodeTitle("The Nanny", "Franny and the Professor", 3, 2)),
                "Scheduled episode caption");
        check("E02 Title".equals(DashboardV42.episodeTitle("Series", "Title", 0, 2)),
                "Do not invent an unknown season");
        check("Title".equals(DashboardV42.episodeTitle("Series", "Title", 0, 0)),
                "Episode title remains useful without numbers");
        check("S01E02 Series".equals(DashboardV42.episodeTitle("Series", "", 1, 2)),
                "Missing episode title retains the original name");
        check("Series".equals(DashboardV42.episodeTitle("Series", null, 0, 0)),
                "Missing metadata retains the original caption");
        check("S12E103 Title".equals(DashboardV42.episodeTitle("Series", "Title", 12, 103)),
                "Numbers wider than two digits must not be truncated");
        check("Folder".equals(DashboardV42.title(new DashboardV42.Card(null, "folder", "folder",
                "Folder", "", 0))), "Do not rename folders");
        check("Movie".equals(DashboardV42.title(new DashboardV42.Card(null, "movie", "media",
                "Movie", "", 0, null, true, "", ""))), "Do not rename posters");
        check("TV Shows (Seasons) : Damages : Season 1".equals(DashboardV42.breadcrumb(
                "TV Shows (Seasons)", Arrays.asList("Damages", "Season 1"))), "Folder header");
        check("Root".equals(DashboardV42.breadcrumb("Root", Collections.emptyList())), "Root header");
        check("Root : Show, With Commas : Season 2".equals(DashboardV42.breadcrumb(
                "Root", Arrays.asList("Show, With Commas", "Season 2"))), "Do not parse labels from IDs");
    }

    private static void breadcrumbs() throws Exception {
        Fake source = new Fake();
        Node series = new Node("opaque-series-id", null);
        series.title = "Show, With Commas";
        Node season = new Node("opaque-season-id", null);
        season.title = "Season 1";
        season.children.add(new Node("Episode one", 1));
        season.children.add(new Node("Episode two", 2));
        series.children.add(season);
        source.root.children.add(series);
        PhoenixV42.Navigation root = new PhoenixV42.Navigation("test", Collections.emptyList(), 0);
        PhoenixV42.Navigation show = (PhoenixV42.Navigation) PhoenixV42.view(root, source,
                new HashMap<>(), new HashMap<>(), 1).get(0).value;
        PhoenixV42.Navigation episodes = (PhoenixV42.Navigation) PhoenixV42.view(show, source,
                new HashMap<>(), new HashMap<>(), 1).get(1).value;
        check(episodes.path.equals(Arrays.asList("opaque-series-id", "opaque-season-id"))
                && episodes.labels.equals(Arrays.asList("Show, With Commas", "Season 1")),
                "Breadcrumbs must preserve actual labels independently of navigation IDs");
        List<DashboardV42.Card> first = PhoenixV42.view(episodes, source,
                new HashMap<>(), new HashMap<>(), 1);
        check(((PhoenixV42.Navigation) first.get(0).value).labels.equals(show.labels),
                "Parent navigation must remove only the final folder label");
        PhoenixV42.Navigation more = (PhoenixV42.Navigation) first.get(2).value;
        List<DashboardV42.Card> second = PhoenixV42.view(more, source,
                new HashMap<>(), new HashMap<>(), 1);
        check(more.labels.equals(episodes.labels)
                && ((PhoenixV42.Navigation) second.get(1).value).labels.equals(episodes.labels),
                "More and Previous items must preserve the complete breadcrumb");
    }

    private static void artworkFallbacks() throws Exception {
        String episode = "phoenix_fanart_GetEpisode(MiDashCandidate)";
        String thumbnail = "mistv_DashboardV42_existingThumbnail(MiDashCandidate)";
        String background = "phoenix_fanart_GetFanartBackground(MiDashCandidate)";
        String photo = "GetShowImage(GetShow(MiDashCandidate),\"PhotoWide\",0,0)";
        Map<String, Object> answers = new HashMap<>();
        List<String> reads = new ArrayList<>();
        DashboardV42.Source source = (e, item) -> {
            reads.add(e);
            if (e.contains("Banner") || e.contains("GenerateThumbnail") || e.contains(",true)"))
                throw new AssertionError("Forbidden dashboard artwork query: " + e);
            if (!answers.containsKey(e)) throw new AssertionError("Unexpected fallback: " + e);
            return answers.get(e);
        };
        answers.put(episode, "episode.jpg");
        Map<String, Object> cache = new HashMap<>();
        check("episode.jpg".equals(PhoenixV42.artwork(source, 1, "episode", "", cache)),
                "Existing episode artwork must win");
        PhoenixV42.artwork(source, 1, "episode", "", cache);
        check(reads.equals(Collections.singletonList(episode)), "Artwork snapshot must reuse cache");
        answers.put(episode, null);
        answers.put(thumbnail, "still.jpg");
        reads.clear();
        check("still.jpg".equals(PhoenixV42.artwork(source, 1, "episode", "", new HashMap<>())),
                "A content thumbnail must precede show-wide artwork");
        check(reads.equals(Arrays.asList(episode, thumbnail)), "Unexpected still lookup order");
        answers.put(thumbnail, null);
        answers.put(background, "background.jpg");
        reads.clear();
        check("background.jpg".equals(PhoenixV42.artwork(source, 1, "episode", "", new HashMap<>())),
                "Missing still must use a background");
        check(!reads.contains("GetThumbnail(MiDashCandidate)"), "Do not trigger thumbnail extraction");
        answers.put(background, null);
        answers.put(photo, "show-photo.jpg");
        check("show-photo.jpg".equals(PhoenixV42.artwork(source, 1, "episode", "", new HashMap<>())),
                "Wide EPG photo fallback");
        answers.put(photo, null);
        check("modern-v8-icons/images.png".equals(
                PhoenixV42.artwork(source, 1, "episode", "", new HashMap<>())),
                "Missing art must use a neutral landscape placeholder, not a poster/banner");
        answers.put("phoenix_fanart_GetFanartPoster(MiDashCandidate)", "poster.jpg");
        check("poster.jpg".equals(PhoenixV42.artwork(source, 1001, "movie", "", new HashMap<>())),
                "Movie poster preference must remain unchanged");
    }
}
