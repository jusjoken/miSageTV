package mistv;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;

public final class PhoenixV51Test {
    private static final class Node {
        final String id;
        final Integer media;
        final List<Node> children = new ArrayList<>();
        String grouper = "show";
        String title;
        Node(String id, Integer media) { this.id = id; this.title = id; this.media = media; }
    }

    private static final class Fake implements DashboardV51.Source {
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
            if (e.equals("Gemstone_Flow_GetFlows()")) return Arrays.asList("flow1", "broken");
            if (e.startsWith("Gemstone_Flow_GetFlowName")) return candidate;
            if (e.startsWith("Gemstone_Flow_GetFlowSource")) return "configured";
            if (e.startsWith("Gemstone_Source_LoadView")) return e.contains("broken") ? null : root;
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
            if (e.startsWith("mistv_DashboardV51_existingThumbnail") || e.startsWith("GetShowImage")) return null;
            if (e.startsWith("phoenix_fanart_")) return null;
            if (e.startsWith("phoenix_media_GetThumbnail")) return null;
            throw new AssertionError("Unexpected source query " + e);
        }
    }

    private static void flowDefaults() throws Exception {
        String[][] cases = {
            {"360 Flow", "gemstone.source.videosbygenre"},
            {"Simplified Flow", "gemstone.source.allTVseasons"},
            {"Inline Flow", "gemstone.source.allTV"},
            {"Dual Flow", "gemstone.source.allTV"},
            {"Stage Flow", "gemstone.source.allMovies"}
        };
        for (String[] test : cases) {
            String[] configured = {"Option not Found"};
            List<String> operations = new ArrayList<>();
            DashboardV51.Source source = (e, item) -> {
                operations.add(e);
                if (e.startsWith("Gemstone_Flow_GetFlowSource")) return configured[0];
                if (e.startsWith("Gemstone_Flow_GetFlowType")) return test[0];
                if (e.startsWith("Gemstone_Flow_IsValidSource"))
                    return e.equals("Gemstone_Flow_IsValidSource(\"" + test[1] + "\",true)");
                if (e.startsWith("Gemstone_Flow_SetFlowSource")) {
                    check(e.equals("Gemstone_Flow_SetFlowSource(\"new-flow\",\"" + test[1] + "\")"),
                            "Wrong default flow source");
                    configured[0] = test[1];
                    return null;
                }
                throw new AssertionError("Unexpected flow query " + e);
            };
            PhoenixV51.initializeFlowSource(source, "new-flow");
            check(configured[0].equals(test[1]), "Unopened flow did not receive its native default");
            operations.clear();
            PhoenixV51.initializeFlowSource(source, "new-flow");
            check(operations.size() == 1, "Existing flow source must not be overwritten");
        }
        Fake fake = new Fake();
        fake.root.children.add(new Node("First movie", 1));
        String[] configured = {""};
        DashboardV51.Source firstUse = (e, item) -> {
            if (e.startsWith("Gemstone_Flow_GetFlowSource")) return configured[0];
            if (e.startsWith("Gemstone_Flow_GetFlowType")) return "Stage Flow";
            if (e.startsWith("Gemstone_Flow_IsValidSource")) return true;
            if (e.startsWith("Gemstone_Flow_SetFlowSource")) {
                configured[0] = "gemstone.source.allMovies";
                return null;
            }
            if (e.startsWith("Gemstone_Source_LoadView"))
                check("gemstone.source.allMovies".equals(configured[0]), "Flow must be initialized before loading");
            return fake.get(e, item);
        };
        List<DashboardV51.Card> cards = PhoenixV51.view(
                new PhoenixV51.Navigation("gemstone:new-flow", Collections.emptyList(), 0),
                firstUse, new HashMap<>(), new HashMap<>(), 12);
        check(cards.size() == 1 && "First movie".equals(cards.get(0).title),
                "Unopened flow must load its dashboard row");
        DashboardV51.Source unavailable = (e, item) -> {
            if (e.startsWith("Gemstone_Flow_GetFlowSource")) return "";
            if (e.startsWith("Gemstone_Flow_GetFlowType")) return "Stage Flow";
            if (e.startsWith("Gemstone_Flow_IsValidSource")) return false;
            throw new AssertionError("Unavailable source must not be saved: " + e);
        };
        try {
            PhoenixV51.initializeFlowSource(unavailable, "new-flow");
            throw new AssertionError("Unavailable default source was accepted");
        } catch (IllegalStateException expected) {
            check(expected.getMessage().contains("gemstone.source.allMovies"), "Missing source not reported");
        }
    }

    private static void nativeBadges() throws Exception {
        boolean[] watched = {true};
        List<String> watchedReads = new ArrayList<>();
        DashboardV51.Source source = (e, item) -> {
            if (e.startsWith("GetMediaFiles(") || e.equals("GetCurrentlyRecordingMediaFiles()")
                    || e.equals("GetScheduledRecordings()") || e.equals("GetAlbums()"))
                return Arrays.asList(1, 2);
            if (e.equals("Time()")) return 0L;
            if (e.startsWith("IsCompleteRecording")) return true;
            if (e.startsWith("IsFileCurrentlyRecording")) return false;
            if (e.equals("IsWatched(MiDashCandidate)")) {
                watchedReads.add(String.valueOf(item));
                return watched[0] && Integer.valueOf(2).equals(item);
            }
            if (e.startsWith("GetFileStartTime") || e.startsWith("GetScheduleStartTime")
                    || e.startsWith("GetMediaFileID") || e.startsWith("GetAiringID"))
                return ((Integer) item).longValue();
            if (e.startsWith("GetMediaTitle") || e.startsWith("GetAiringTitle")
                    || e.startsWith("GetAlbumName") || e.startsWith("GetAlbumArtist")
                    || e.startsWith("PrintDateShort")) return "Title " + item;
            throw new AssertionError("Unexpected native badge query " + e);
        };
        Map<String, List<DashboardV51.Card>> rows = DashboardV51.build(
                Arrays.asList("videos", "recent", "recording"), source);
        for (String section : rows.keySet()) {
            List<DashboardV51.Card> cards = rows.get(section);
            check(cards.size() == 2 && cards.get(0).value.equals(2),
                    "Badge metadata changed native order or row size");
            check("watched".equals(cards.get(0).badge) && cards.get(1).badge.isEmpty(),
                    "Native watched/unwatched media badges must not depend on Phoenix");
            check(cards.get(0).artwork == null && !cards.get(0).poster,
                    "Watched metadata must not change SageTV artwork or card role");
        }
        check(watchedReads.size() == 6, "Only selected native video cards need watched metadata");
        for (String mode : Arrays.asList("standard", "fanart", "views")) {
            for (boolean installed : Arrays.asList(false, true)) {
                PhoenixV51.Result fallback = PhoenixV51.load(mode, Collections.emptyList(), rows,
                        Collections.emptyMap(), (e, c) -> {
                            if (e.equals("phoenix_fanart_IsFanartEnabled()")) return false;
                            throw new AssertionError("Fallback queried Phoenix data/artwork");
                        }, installed, 12);
                check("watched".equals(fallback.rows.get("videos").get(0).badge),
                        "Native watched badge lost in " + mode + " fallback");
            }
        }
        PhoenixV51.Result failed = PhoenixV51.load("fanart", Collections.emptyList(), rows,
                Collections.emptyMap(), (e, c) -> { throw new IllegalStateException("Unavailable"); },
                true, 12);
        check(!failed.notice.isEmpty() && "watched".equals(failed.rows.get("videos").get(0).badge),
                "Phoenix failure must retain native watched badges and report the failure");
        watched[0] = false;
        check(DashboardV51.build(Collections.singletonList("videos"), source).get("videos")
                .stream().allMatch(card -> card.badge.isEmpty()),
                "Refreshing native rows must clear a removed watched flag");
        watchedReads.clear();
        Map<String, List<DashboardV51.Card>> excluded = DashboardV51.build(
                Arrays.asList("music", "photos", "upcoming"), source);
        check(watchedReads.isEmpty() && excluded.values().stream().flatMap(List::stream)
                .allMatch(card -> card.badge.isEmpty()),
                "Album/photo/upcoming behavior must stay unchanged");
        System.out.println("PASS: native watched badges, Phoenix-independent fallback, refresh and non-video guards");
    }

    public static void main(String[] args) throws Exception {
        nativeBadges();
        flowDefaults();
        captions();
        breadcrumbs();
        captionPolicy();
        captionGrouping();
        artworkFallbacks();
        for (String invalid : Arrays.asList("", "0", "-1", "1.5", "abc", "2147483648")) {
            try {
                DashboardV51.parsePageSize(invalid);
                throw new AssertionError("Invalid batch accepted: " + invalid);
            } catch (IllegalArgumentException expected) { }
        }
        check(DashboardV51.parsePageSize("12") == 12 && DashboardV51.parsePageSize("37") == 37
                && DashboardV51.parsePageSize("2147483647") == Integer.MAX_VALUE,
                "Batch input must accept arbitrary positive integers, not presets");
        Fake source = new Fake();
        check(PhoenixV51.television(source, 1),
                "Imported TV must use Phoenix metadata, not the recording-only IsTVFile flag");
        Node series = new Node("A series", null);
        series.grouper = "season";
        series.children.add(new Node("Episode one", 1));
        series.children.add(new Node("Episode two", 2));
        source.root.children.add(series);
        for (int i = 1; i < 30; i++) source.root.children.add(new Node("Episode " + i, i));
        Map<String, Object> groups = new LinkedHashMap<>();
        PhoenixV51.Navigation cursor = new PhoenixV51.Navigation("test", Collections.emptyList(), 0);
        List<DashboardV51.Card> cards = PhoenixV51.view(cursor, source, new HashMap<>(), groups, 12);
        check(cards.size() == 13 && "viewnext".equals(cards.get(12).kind), "Default batch arithmetic");
        check(cards.get(0).poster && "series.jpg".equals(cards.get(0).artwork)
                && "".equals(cards.get(0).subtitle) && "...".equals(cards.get(0).badge),
                "Series must use series poster without Open folder and with pending count");
        PhoenixV51.Navigation folder = (PhoenixV51.Navigation) cards.get(0).value;
        check(folder.labels.equals(Collections.singletonList("A series")),
                "Folder breadcrumbs must use the visible label");
        List<DashboardV51.Card> nested = PhoenixV51.view(folder, source,
                new HashMap<>(), new HashMap<>(), 1);
        check(((PhoenixV51.Navigation) nested.get(0).value).labels.isEmpty(),
                "Back to root must clear breadcrumbs");
        check(((PhoenixV51.Navigation) nested.get(nested.size() - 1).value).labels
                .equals(Collections.singletonList("A series")), "More items must retain breadcrumbs");
        check(!cards.get(1).poster && "episode.jpg".equals(cards.get(1).artwork), "Episode image preference");
        check("watched".equals(cards.get(2).badge) && cards.get(1).badge.isEmpty(), "Leaf watched badges");
        List<DashboardV51.Card> second = PhoenixV51.view((PhoenixV51.Navigation) cards.get(12).value,
                source, new HashMap<>(), new HashMap<>(), 12);
        check("viewprevious".equals(second.get(0).kind) && "Episode 12".equals(second.get(1).title),
                "More skipped or duplicated an item");
        check(((PhoenixV51.Navigation) second.get(0).value).offset == 0, "Previous page size");
        check(PhoenixV51.view(cursor, source, new HashMap<>(), new HashMap<>(), Integer.MAX_VALUE).size() == 30,
                "Large batch overflowed");
        Map<String, List<DashboardV51.Card>> nativeRows = Collections.singletonMap("recent",
                Arrays.asList(new DashboardV51.Card(1, "one", "media", "Episode", "", 0),
                        new DashboardV51.Card(1, "two", "media", "Episode", "", 0)));
        PhoenixV51.Result loaded = PhoenixV51.load("views", Collections.singletonList("phoenix:test"),
                nativeRows, Collections.emptyMap(), source, true, 12);
        check(new ArrayList<>(loaded.catalog.keySet()).equals(Arrays.asList("a", "b", "z")),
                "Chooser must filter visibility and sort label with ID tie-break");
        check(!source.reads.containsKey("Gemstone_Flow_GetFlows()"), "Stock must not query Gemstone");
        PhoenixV51.Result gemstone = PhoenixV51.load("views",
                Arrays.asList("phoenix:gemstone:flow1", "phoenix:gemstone:broken"),
                nativeRows, Collections.emptyMap(), source, true, 12, true);
        check("Flow: flow1".equals(gemstone.catalog.get("gemstone:flow1")),
                "Gemstone flow must appear in the view chooser");
        check(gemstone.rows.get("phoenix:gemstone:flow1").get(0).title.equals("A series"),
                "Flow row must use Gemstone's resulting view");
        check(gemstone.errors.containsKey("phoenix:gemstone:broken")
                && gemstone.rows.containsKey("recent"), "Invalid flows must not break native rows");
        check(source.reads.containsKey("Gemstone_Source_LoadView(\"flow1\")"),
                "Flow must load its configured presentation, not just its source");
        PhoenixV51.Result failedFlows = PhoenixV51.load("views", Collections.singletonList("phoenix:a"),
                nativeRows, Collections.emptyMap(), (e, item) -> {
                    if (e.equals("Gemstone_Flow_GetFlows()")) throw new IllegalStateException("flow failure");
                    return source.get(e, item);
                }, true, 12, true);
        check(failedFlows.notice.contains("flow failure") && failedFlows.catalog.containsKey("a")
                && failedFlows.rows.containsKey("phoenix:a") && failedFlows.rows.containsKey("recent"),
                "Flow catalogue failure must be reported without breaking Phoenix or native rows");
        PhoenixV51.Result standard = PhoenixV51.load("standard", Collections.emptyList(), nativeRows,
                Collections.emptyMap(), (e, c) -> {
                    if (e.equals("phoenix_fanart_IsFanartEnabled()")) return true;
                    throw new AssertionError("Standard mode queried Phoenix data/artwork");
                }, true, 12);
        check(standard.rows.equals(nativeRows), "Standard mode changed");
        PhoenixV51.Result absent = PhoenixV51.load("views", Collections.emptyList(), nativeRows,
                Collections.emptyMap(), (e, c) -> { throw new AssertionError("Absent plugin called"); }, false, 12);
        check(absent.rows.equals(nativeRows) && !absent.notice.isEmpty(), "Missing Phoenix fallback");
        series.children.add(new Node("Duplicate", 1));
        check(PhoenixV51.unwatched(source, series, () -> true) == 1, "Unwatched descendants must deduplicate");
        try {
            PhoenixV51.unwatched(source, series, () -> false);
            throw new AssertionError("Stale counting was not cancelled");
        } catch (CancellationException expected) { }
        series.children.add(series);
        try {
            PhoenixV51.unwatched(source, series, () -> true);
            throw new AssertionError("Cycle reported as an exact count");
        } catch (IllegalStateException expected) { }
        series.children.remove(series);
        source.root.children.clear();
        source.root.grouper = "moviecollection";
        source.root.children.add(new Node("Collection", null));
        source.root.children.get(0).children.add(new Node("Movie", 1001));
        List<DashboardV51.Card> collection = PhoenixV51.view(cursor, source,
                new HashMap<>(), new HashMap<>(), 12);
        check(collection.get(0).poster && "modern-v23-assets/PosterBlank.png".equals(collection.get(0).artwork),
                "Collection must not borrow the first movie poster");
        source.noArt = true;
        source.root.grouper = "season";
        List<DashboardV51.Card> fallback = PhoenixV51.view(cursor, source,
                new HashMap<>(), new HashMap<>(), 12);
        check(fallback.get(0).poster, "Missing poster must retain poster geometry");
        final boolean[] visible = {false};
        check(DashboardV51.focusNavigation((e, c) -> {
            if (e.startsWith("EnsureVisibility")) return visible[0] = true;
            if (e.startsWith("SetFocus")) return visible[0];
            throw new AssertionError(e);
        }, cards.get(1)), "Virtualized navigation focus regression");
        shelfPosition();
        parentFocus();
        check(!DashboardV51.nodes(null, "Root").contains("Sidebar Options"),
                "Sidebar options must not appear in the fallback menu");
        System.out.println("PASS: episode captions, folder-label breadcrumbs, arbitrary batches, windows, poster roles/fallbacks, episode art, badges, exact counts, cancellation, cycles, visibility/sort, optional gates and navigation focus");
    }

    private static void shelfPosition() throws Exception {
        String section = "phoenix:test";
        for (int slot = 0; slot < 2; slot++) {
            final int expected = slot;
            final boolean[] refreshed = {false};
            DashboardV51.Source source = (expression, candidate) -> {
                check(section.equals(candidate), "Use the outer shelf, not its nested card table");
                if (expression.endsWith(",\"TableRow\")")) return 5;
                if (expression.endsWith(",\"VScrollIndex\")")) return refreshed[0] ? 5 : 5 - expected;
                check(expression.equals("EnsureVisibilityForVariable(\"MiDashboardSection\",MiDashCandidate,"
                        + expected + ")"), "Restore the slot captured before refresh");
                return true;
            };
            int position = DashboardV51.shelfPosition(source, section);
            refreshed[0] = true;
            DashboardV51.restoreShelfPosition(source, section, position);
        }
        try {
            DashboardV51.restoreShelfPosition((expression, candidate) -> false, section, 1);
            throw new AssertionError("Failed shelf restoration must be reported");
        } catch (IllegalStateException expected) {
            check(expected.getMessage().contains("restore"), "Restoration failure");
        }
    }

    private static void parentFocus() throws Exception {
        for (int offset : Arrays.asList(0, 2)) {
            Fake source = new Fake();
            for (int i = 0; i < 3; i++) source.root.children.add(new Node("Left " + i, i + 1));
            Node series = new Node("Charmed", null);
            series.grouper = "season";
            Node season = new Node("Season 05", null);
            season.children.add(new Node("Episode", 1));
            series.children.add(season);
            source.root.children.add(series);
            source.root.children.add(new Node("Right", 4));
            PhoenixV51.Navigation root = new PhoenixV51.Navigation("test", Collections.emptyList(), offset);
            List<DashboardV51.Card> roots = PhoenixV51.view(root, source, new HashMap<>(), new HashMap<>(), 12);
            DashboardV51.Card charmed = roots.stream().filter(card -> "Charmed".equals(card.title))
                    .findFirst().get();
            List<DashboardV51.Card> seasons = PhoenixV51.view((PhoenixV51.Navigation) charmed.value,
                    source, new HashMap<>(), new HashMap<>(), 12);
            DashboardV51.Card seasonCard = seasons.get(1);
            List<DashboardV51.Card> episodes = PhoenixV51.view((PhoenixV51.Navigation) seasonCard.value,
                    source, new HashMap<>(), new HashMap<>(), 12);
            PhoenixV51.Navigation backToSeries = (PhoenixV51.Navigation) episodes.get(0).value;
            check(seasonCard.key.equals(backToSeries.focusKey), "Restore the season exited, not its neighbor");
            seasons = PhoenixV51.view(backToSeries, source, new HashMap<>(), new HashMap<>(), 12);
            check(DashboardV51.navigationCard(seasons, backToSeries.focusKey).key.equals(seasonCard.key),
                    "Parent season selection must skip the Back card");
            PhoenixV51.Navigation backToRoot = (PhoenixV51.Navigation) seasons.get(0).value;
            check(backToRoot.path.isEmpty() && backToRoot.offset == offset,
                    "Return to the original parent page");
            roots = PhoenixV51.view(backToRoot, source, new HashMap<>(), new HashMap<>(), 12);
            DashboardV51.Card restored = DashboardV51.navigationCard(roots, backToRoot.focusKey);
            check(restored.key.equals(charmed.key), "Root must restore Charmed instead of its left neighbor");
            check(DashboardV51.focusNavigation((expression, candidate) -> {
                if (expression.startsWith("EnsureVisibility")) return candidate == restored;
                check(charmed.key.equals(candidate), "Focus must use the exited folder's stable key");
                return true;
            }, restored), "Restore the actual parent poster focus");
            check(DashboardV51.navigationCard(roots, "").key.equals(roots.get(offset > 0 ? 1 : 0).key),
                    "Forward navigation must retain its first-content behavior");
            check(DashboardV51.navigationCard(roots, "removed").key.equals(
                    DashboardV51.navigationCard(roots, "").key), "Removed folders retain existing fallback");
        }
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private static void captions() {
        check("S01E02 Get Me A Lawyer".equals(
                DashboardV51.episodeTitle("Damages", "Get Me A Lawyer", 1, 2)), "Episode caption");
        check("S03E02 Franny and the Professor".equals(
                DashboardV51.episodeTitle("The Nanny", "Franny and the Professor", 3, 2)),
                "Scheduled episode caption");
        check("E02 Title".equals(DashboardV51.episodeTitle("Series", "Title", 0, 2)),
                "Do not invent an unknown season");
        check("Title".equals(DashboardV51.episodeTitle("Series", "Title", 0, 0)),
                "Episode title remains useful without numbers");
        check("S01E02 Series".equals(DashboardV51.episodeTitle("Series", "", 1, 2)),
                "Missing episode title retains the original name");
        check("Series".equals(DashboardV51.episodeTitle("Series", null, 0, 0)),
                "Missing metadata retains the original caption");
        check("S12E103 Title".equals(DashboardV51.episodeTitle("Series", "Title", 12, 103)),
                "Numbers wider than two digits must not be truncated");
        check("Folder".equals(DashboardV51.title(new DashboardV51.Card(null, "folder", "folder",
                "Folder", "", 0))), "Do not rename folders");
        check("Movie".equals(DashboardV51.title(new DashboardV51.Card(null, "movie", "media",
                "Movie", "", 0, null, true, "", ""))), "Do not rename posters");
        check("TV Shows (Seasons) : Damages : Season 1".equals(DashboardV51.breadcrumb(
                "TV Shows (Seasons)", Arrays.asList("Damages", "Season 1"))), "Folder header");
        check("Root".equals(DashboardV51.breadcrumb("Root", Collections.emptyList())), "Root header");
        check("Root : Show, With Commas : Season 2".equals(DashboardV51.breadcrumb(
                "Root", Arrays.asList("Show, With Commas", "Season 2"))), "Do not parse labels from IDs");
    }

    private static void captionPolicy() {
        check("The Nanny".equals(DashboardV51.episodeSeries(
                "The Nanny", "Franny and the Professor", 2, false)), "Mixed-row episode needs series");
        check("The Nanny".equals(DashboardV51.episodeSeries(
                "The Nanny", "Franny and the Professor", 0, false)), "Named episode without numbers");
        check("".equals(DashboardV51.episodeSeries(
                "The Nanny", "Franny and the Professor", 2, true)), "Series header keeps captions compact");
        check("".equals(DashboardV51.episodeSeries(
                "A Country Wedding", "A Country Wedding", 0, false)), "Legacy movie metadata is not an episode");
        check("".equals(DashboardV51.episodeSeries(
                "Series", null, 0, false)), "Do not invent missing episode data");
        check("".equals(DashboardV51.episodeSeries(
                null, "Title", 2, false)), "Do not invent a missing series");
        check("Series".equals(DashboardV51.episodeSeries(
                "Series", null, 2, false)), "Known episode number retains the existing fallback");
    }

    private static void captionGrouping() throws Exception {
        Fake source = new Fake();
        Node series = new Node("opaque-series", null);
        series.title = "Damages";
        series.grouper = "season";
        Node season = new Node("opaque-season", null);
        season.title = "Season 1";
        season.grouper = "episode";
        season.children.add(new Node("One", 1));
        season.children.add(new Node("Two", 2));
        series.children.add(season);
        source.root.children.add(series);
        source.root.children.add(new Node("Ungrouped episode", 3));
        PhoenixV51.Navigation root = new PhoenixV51.Navigation("test", Collections.emptyList(), 0);
        List<DashboardV51.Card> roots = PhoenixV51.view(root, source, new HashMap<>(), new HashMap<>(), 12);
        check(!roots.get(1).seriesInHeading, "A flat leaf is not scoped by the root's grouper");
        List<DashboardV51.Card> seasons = PhoenixV51.view((PhoenixV51.Navigation) roots.get(0).value,
                source, new HashMap<>(), new HashMap<>(), 1);
        List<DashboardV51.Card> episodes = PhoenixV51.view((PhoenixV51.Navigation) seasons.get(1).value,
                source, new HashMap<>(), new HashMap<>(), 1);
        check(episodes.get(1).seriesInHeading, "Series/season ancestors supply series context");
        List<DashboardV51.Card> next = PhoenixV51.view((PhoenixV51.Navigation) episodes.get(2).value,
                source, new HashMap<>(), new HashMap<>(), 1);
        check(next.get(2).seriesInHeading, "Paging must retain the series context");
        List<DashboardV51.Card> previous = PhoenixV51.view((PhoenixV51.Navigation) next.get(1).value,
                source, new HashMap<>(), new HashMap<>(), 1);
        check(previous.get(1).seriesInHeading, "Previous must retain the series context");
        List<DashboardV51.Card> parent = PhoenixV51.view((PhoenixV51.Navigation) seasons.get(0).value,
                source, new HashMap<>(), new HashMap<>(), 12);
        check(!parent.get(1).seriesInHeading, "Returning to root must restore mixed-row captions");
        source.root.grouper = "genre";
        source.root.children.clear();
        Node genre = new Node("opaque-genre", null);
        genre.title = "Damages";
        genre.grouper = "episode";
        genre.children.add(new Node("Leaf", 1));
        source.root.children.add(genre);
        List<DashboardV51.Card> genres = PhoenixV51.view(root, source, new HashMap<>(), new HashMap<>(), 12);
        List<DashboardV51.Card> leaves = PhoenixV51.view((PhoenixV51.Navigation) genres.get(0).value,
                source, new HashMap<>(), new HashMap<>(), 12);
        check(!leaves.get(1).seriesInHeading,
                "An arbitrary folder, even one named like a series, must not suppress the series caption");
        source.root.grouper = "season";
        genre.title = "Season 1";
        List<DashboardV51.Card> buckets = PhoenixV51.view(root, source, new HashMap<>(), new HashMap<>(), 12);
        List<DashboardV51.Card> mixedSeason = PhoenixV51.view((PhoenixV51.Navigation) buckets.get(0).value,
                source, new HashMap<>(), new HashMap<>(), 12);
        check(!mixedSeason.get(1).seriesInHeading,
                "A season-number bucket without a series ancestor can contain several shows");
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
        PhoenixV51.Navigation root = new PhoenixV51.Navigation("test", Collections.emptyList(), 0);
        PhoenixV51.Navigation show = (PhoenixV51.Navigation) PhoenixV51.view(root, source,
                new HashMap<>(), new HashMap<>(), 1).get(0).value;
        PhoenixV51.Navigation episodes = (PhoenixV51.Navigation) PhoenixV51.view(show, source,
                new HashMap<>(), new HashMap<>(), 1).get(1).value;
        check(episodes.path.equals(Arrays.asList("opaque-series-id", "opaque-season-id"))
                && episodes.labels.equals(Arrays.asList("Show, With Commas", "Season 1")),
                "Breadcrumbs must preserve actual labels independently of navigation IDs");
        List<DashboardV51.Card> first = PhoenixV51.view(episodes, source,
                new HashMap<>(), new HashMap<>(), 1);
        check(((PhoenixV51.Navigation) first.get(0).value).labels.equals(show.labels),
                "Parent navigation must remove only the final folder label");
        PhoenixV51.Navigation more = (PhoenixV51.Navigation) first.get(2).value;
        List<DashboardV51.Card> second = PhoenixV51.view(more, source,
                new HashMap<>(), new HashMap<>(), 1);
        check(more.labels.equals(episodes.labels)
                && ((PhoenixV51.Navigation) second.get(1).value).labels.equals(episodes.labels),
                "More and Previous items must preserve the complete breadcrumb");
    }

    private static void artworkFallbacks() throws Exception {
        String episode = "phoenix_fanart_GetEpisode(MiDashCandidate)";
        String thumbnail = "mistv_DashboardV51_existingThumbnail(MiDashCandidate)";
        String background = "phoenix_fanart_GetFanartBackground(MiDashCandidate)";
        String photo = "GetShowImage(GetShow(MiDashCandidate),\"PhotoWide\",0,0)";
        Map<String, Object> answers = new HashMap<>();
        List<String> reads = new ArrayList<>();
        DashboardV51.Source source = (e, item) -> {
            reads.add(e);
            if (e.contains("Banner") || e.contains("GenerateThumbnail") || e.contains(",true)"))
                throw new AssertionError("Forbidden dashboard artwork query: " + e);
            if (!answers.containsKey(e)) throw new AssertionError("Unexpected fallback: " + e);
            return answers.get(e);
        };
        answers.put(episode, "episode.jpg");
        Map<String, Object> cache = new HashMap<>();
        check("episode.jpg".equals(PhoenixV51.artwork(source, 1, "episode", "", cache)),
                "Existing episode artwork must win");
        PhoenixV51.artwork(source, 1, "episode", "", cache);
        check(reads.equals(Collections.singletonList(episode)), "Artwork snapshot must reuse cache");
        answers.put(episode, null);
        answers.put(thumbnail, "still.jpg");
        reads.clear();
        check("still.jpg".equals(PhoenixV51.artwork(source, 1, "episode", "", new HashMap<>())),
                "A content thumbnail must precede show-wide artwork");
        check(reads.equals(Arrays.asList(episode, thumbnail)), "Unexpected still lookup order");
        answers.put(thumbnail, null);
        answers.put(background, "background.jpg");
        reads.clear();
        check("background.jpg".equals(PhoenixV51.artwork(source, 1, "episode", "", new HashMap<>())),
                "Missing still must use a background");
        check(!reads.contains("GetThumbnail(MiDashCandidate)"), "Do not trigger thumbnail extraction");
        answers.put(background, null);
        answers.put(photo, "show-photo.jpg");
        check("show-photo.jpg".equals(PhoenixV51.artwork(source, 1, "episode", "", new HashMap<>())),
                "Wide EPG photo fallback");
        answers.put(photo, null);
        check("modern-v8-icons/images.png".equals(
                PhoenixV51.artwork(source, 1, "episode", "", new HashMap<>())),
                "Missing art must use a neutral landscape placeholder, not a poster/banner");
        answers.put("phoenix_fanart_GetFanartPoster(MiDashCandidate)", "poster.jpg");
        check("poster.jpg".equals(PhoenixV51.artwork(source, 1001, "movie", "", new HashMap<>())),
                "Movie poster preference must remain unchanged");
    }
}
