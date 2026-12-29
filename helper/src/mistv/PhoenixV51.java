package mistv;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import sage.MetaImage;
import sage.Sage;

final class PhoenixV51 {
    static final String PREFIX = "phoenix:";
    static final String FLOW_PREFIX = "gemstone:";

    static final class Navigation {
        final String view;
        final List<String> path;
        final List<String> labels;
        final int offset;
        final Navigation parent;
        final String focusKey;
        Navigation(String view, List<String> path, int offset) {
            this(view, path, offset, Collections.emptyList());
        }
        Navigation(String view, List<String> path, int offset, List<String> labels) {
            this(view, path, offset, labels, null, "");
        }
        Navigation(String view, List<String> path, int offset, List<String> labels,
                Navigation parent, String focusKey) {
            this.view = view;
            this.path = Collections.unmodifiableList(new ArrayList<>(path));
            this.offset = offset;
            this.labels = Collections.unmodifiableList(new ArrayList<>(labels));
            this.parent = parent;
            this.focusKey = focusKey;
        }
    }

    static final class Result {
        Map<String, List<DashboardV51.Card>> rows;
        final Map<String, String> catalog = new LinkedHashMap<>();
        final Map<String, String> errors = new HashMap<>();
        final Map<String, Object> groups = new LinkedHashMap<>();
        boolean available;
        String notice = "";
    }

    static final class Count {
        final int value;
        final long expires;
        Count(int value) {
            this.value = value;
            expires = System.currentTimeMillis() + 60000;
        }
    }

    private PhoenixV51() {}

    static boolean installed() {
        try {
            Class.forName("phoenix.fanart", false, Sage.extClassLoader);
            return true;
        } catch (ClassNotFoundException absent) {
            return false;
        }
    }

    static String quote(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r") + "\"";
    }

    static String text(Object value) { return value == null ? "" : value.toString(); }

    static List<?> list(Object value) {
        if (value instanceof List<?>) return (List<?>) value;
        if (value instanceof Object[]) return Arrays.asList((Object[]) value);
        throw new IllegalStateException("Phoenix returned no usable list: " + value);
    }

    static boolean yes(DashboardV51.Source source, String expression, Object item) throws Exception {
        return Boolean.TRUE.equals(source.get(expression + "(MiDashCandidate)", item));
    }

    static Result load(String mode, List<String> sections,
            Map<String, List<DashboardV51.Card>> nativeRows, Map<String, Navigation> navigation,
            DashboardV51.Source source, boolean installed, int pageSize) {
        return load(mode, sections, nativeRows, navigation, source, installed, pageSize, false);
    }

    static Result load(String mode, List<String> sections,
            Map<String, List<DashboardV51.Card>> nativeRows, Map<String, Navigation> navigation,
            DashboardV51.Source source, boolean installed, int pageSize, boolean gemstone) {
        Result result = new Result();
        result.rows = new LinkedHashMap<>(nativeRows);
        try {
            result.available = installed && Boolean.TRUE.equals(source.get("phoenix_fanart_IsFanartEnabled()", null));
            if ("standard".equals(mode)) return result;
            if (!result.available) {
                result.notice = "Phoenix fanart is unavailable or disabled. Using SageTV artwork.";
                return result;
            }
            Map<String, Object> cache = new HashMap<>();
            for (Map.Entry<String, List<DashboardV51.Card>> row : nativeRows.entrySet()) {
                List<DashboardV51.Card> cards = new ArrayList<>();
                for (DashboardV51.Card card : row.getValue()) {
                    boolean album = "album".equals(card.kind);
                    Object item = album ? source.get("GetElement(GetAlbumTracks(MiDashCandidate),0)", card.value)
                            : card.value;
                    if (item == null || "photo".equals(card.kind) || "photos".equals(row.getKey())
                            || "upcoming".equals(row.getKey())) {
                        cards.add(card);
                        continue;
                    }
                    boolean video = !album && ("media".equals(card.kind) || "airing".equals(card.kind));
                    String role = album ? "album" : video && !television(source, item) ? "movie" : "episode";
                    Object art = artwork(source, item, role, "", cache);
                    String badge = video && yes(source, "IsWatched", item) ? "watched" : "";
                    cards.add(new DashboardV51.Card(card.value, card.key, card.kind, card.title,
                            card.subtitle, card.score, art, "movie".equals(role), badge, "", card.seriesInHeading));
                }
                result.rows.put(row.getKey(), cards);
            }
            if (!"views".equals(mode)) return result;
            Map<String, String> catalog = new HashMap<>();
            for (Object factory : list(source.get("phoenix_umb_GetViewFactories()", null))) {
                if (!yes(source, "phoenix_umb_IsVisibleView", factory)) continue;
                String id = text(source.get("phoenix_umb_GetName(MiDashCandidate)", factory));
                String label = text(source.get("phoenix_umb_GetLabel(MiDashCandidate)", factory));
                if (id.isEmpty() || id.contains("\n"))
                    throw new IllegalStateException("Phoenix returned an invalid view identifier");
                catalog.put(id, label.isEmpty() ? id : label);
            }
            if (gemstone) {
                try {
                    for (Object flow : list(source.get("Gemstone_Flow_GetFlows()", null))) {
                        String id = text(flow);
                        if (id.isEmpty() || id.contains("\n"))
                            throw new IllegalStateException("Gemstone returned an invalid flow identifier");
                        String label = text(source.get("Gemstone_Flow_GetFlowName(MiDashCandidate)", flow));
                        catalog.put(FLOW_PREFIX + id, "Flow: " + (label.isEmpty() ? id : label));
                    }
                } catch (Exception error) {
                    result.notice = "Gemstone flows could not refresh: " + error + ". Phoenix views remain available.";
                    System.out.println("Modern STV: " + result.notice);
                }
            }
            List<String> ids = new ArrayList<>(catalog.keySet());
            ids.sort(Comparator.comparing((String id) -> catalog.get(id), String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(Comparator.naturalOrder()));
            for (String id : ids) result.catalog.put(id, catalog.get(id));
            for (String section : sections) {
                if (!section.startsWith(PREFIX)) continue;
                String id = section.substring(PREFIX.length());
                if (!result.catalog.containsKey(id)) continue;
                try {
                    Navigation cursor = navigation.get(id);
                    if (cursor == null) cursor = new Navigation(id, Collections.emptyList(), 0);
                    result.rows.put(section, view(cursor, source, cache, result.groups, pageSize));
                } catch (Exception error) {
                    result.errors.put(section, "Unable to load view: " + error);
                    System.out.println("Modern STV: " + section + ": " + error);
                }
            }
        } catch (Exception error) {
            result.notice = "Phoenix could not refresh: " + error + ". Native sections remain available.";
            System.out.println("Modern STV: " + result.notice);
        }
        return result;
    }

    static Object artwork(DashboardV51.Source source, Object item, String role, String title,
            Map<String, Object> cache) throws Exception {
        String key = role + ":" + title + ":" + text(item);
        if (cache.containsKey(key)) return cache.get(key);
        Object art = null;
        if ("collection".equals(role)) {
            art = source.get("phoenix_fanart_GetFanartMovieCollection(" + quote(title) + ",\"poster\")", null);
        } else if ("series".equals(role)) {
            art = source.get("phoenix_fanart_GetSeriesPoster(MiDashCandidate)", item);
        } else if ("movie".equals(role) || "season".equals(role)) {
            art = source.get("phoenix_fanart_GetFanartPoster(MiDashCandidate)", item);
        } else if ("album".equals(role)) {
            art = source.get("phoenix_fanart_GetFanartAlbum(MiDashCandidate)", item);
        } else if ("episode".equals(role)) {
            art = source.get("phoenix_fanart_GetEpisode(MiDashCandidate)", item);
            if (!usable(art))
                art = source.get("mistv_DashboardV51_existingThumbnail(MiDashCandidate)", item);
        }
        if (!usable(art) && !"collection".equals(role)) {
            art = source.get("phoenix_fanart_GetFanartBackground(MiDashCandidate)", item);
        }
        if (!usable(art) && "episode".equals(role)) {
            art = source.get("GetShowImage(GetShow(MiDashCandidate),\"PhotoWide\",0,0)", item);
            if (!usable(art)) art = "modern-v8-icons/images.png";
        }
        if (!usable(art)) art = null;
        cache.put(key, art);
        return art;
    }

    static boolean usable(Object value) {
        return value != null && !value.toString().isEmpty()
                && (!(value instanceof MetaImage) || !((MetaImage) value).isNullOrFailed());
    }

    static boolean television(DashboardV51.Source source, Object item) throws Exception {
        return Boolean.TRUE.equals(source.get("phoenix_media_IsMediaType(MiDashCandidate,\"TV\")", item));
    }

    static Object representative(DashboardV51.Source source, Object resource) throws Exception {
        for (int depth = 0; depth < 8; depth++) {
            if (!yes(source, "phoenix_umb_IsFolder", resource))
                return source.get("phoenix_media_GetSageMediaFile(MiDashCandidate)", resource);
            if (((Number) source.get("phoenix_umb_GetChildCount(MiDashCandidate)", resource)).intValue() == 0)
                return null;
            resource = source.get("phoenix_umb_GetChild(MiDashCandidate,0)", resource);
            if (resource == null) return null;
        }
        return null;
    }

    static String groupRole(DashboardV51.Source source, Object folder) throws Exception {
        for (Object grouper : list(source.get("phoenix_umb_GetGroupers(MiDashCandidate)", folder))) {
            String id = text(source.get("phoenix_umb_GetName(MiDashCandidate)", grouper));
            if ("season".equals(id)) return "season";
            if ("show".equals(id) || "title".equals(id)) return "series";
            if ("moviecollection".equals(id)) return "collection";
        }
        return "group";
    }

    static void initializeFlowSource(DashboardV51.Source source, String id) throws Exception {
        String argument = quote(id);
        String configured = text(source.get("Gemstone_Flow_GetFlowSource(" + argument + ")", null));
        if (!configured.isEmpty() && !"Option not Found".equals(configured)) return;
        String type = text(source.get("Gemstone_Flow_GetFlowType(" + argument + ")", null));
        String fallback = "360 Flow".equals(type) ? "gemstone.source.videosbygenre"
                : "Simplified Flow".equals(type) ? "gemstone.source.allTVseasons"
                : "Inline Flow".equals(type) || "Dual Flow".equals(type) ? "gemstone.source.allTV"
                : "gemstone.source.allMovies";
        if (!Boolean.TRUE.equals(source.get("Gemstone_Flow_IsValidSource(" + quote(fallback) + ",true)", null)))
            throw new IllegalStateException("Gemstone default flow source is unavailable: " + fallback);
        source.get("Gemstone_Flow_SetFlowSource(" + argument + "," + quote(fallback) + ")", null);
    }

    static List<DashboardV51.Card> view(Navigation cursor, DashboardV51.Source source,
            Map<String, Object> cache, Map<String, Object> groups, int pageSize) throws Exception {
        if (pageSize < 1) throw new IllegalArgumentException("Items per batch must be positive");
        boolean flow = cursor.view.startsWith(FLOW_PREFIX);
        if (flow) initializeFlowSource(source, cursor.view.substring(FLOW_PREFIX.length()));
        String expression = flow
                ? "Gemstone_Source_LoadView(" + quote(cursor.view.substring(FLOW_PREFIX.length())) + ")"
                : "phoenix_umb_CreateView(" + quote(cursor.view) + ")";
        Object folder = source.get(expression, null);
        if (folder == null) throw new IllegalStateException(flow
                ? "Gemstone could not create the flow view" : "Phoenix could not create the view");
        List<String> labels = new ArrayList<>();
        boolean seriesInHeading = false;
        String groupRole = groupRole(source, folder);
        for (String id : cursor.path) {
            // A season-number bucket alone can still contain several shows.
            seriesInHeading |= "series".equals(groupRole);
            folder = source.get("phoenix_media_GetChildById(MiDashCandidate," + quote(id) + ")", folder);
            if (folder == null) throw new IllegalStateException("View folder changed; remove and reselect the view");
            String label = text(source.get("phoenix_media_GetTitle(MiDashCandidate)", folder));
            labels.add(label.isEmpty() ? id : label);
            groupRole = groupRole(source, folder);
        }
        int count = ((Number) source.get("phoenix_umb_GetChildCount(MiDashCandidate)", folder)).intValue();
        int start = Math.min(cursor.offset, Math.max(0, count - 1));
        List<DashboardV51.Card> cards = new ArrayList<>();
        if (!cursor.path.isEmpty()) {
            Navigation parent = cursor.parent == null
                    ? new Navigation(cursor.view, cursor.path.subList(0, cursor.path.size() - 1), 0,
                            labels.subList(0, labels.size() - 1)) : cursor.parent;
            cards.add(navigation("Back to parent", "viewparent",
                    new Navigation(parent.view, parent.path, parent.offset, parent.labels, parent.parent,
                            PREFIX + cursor.view + "/" + parent.path + "/"
                                    + cursor.path.get(cursor.path.size() - 1))));
        }
        if (start > 0) cards.add(navigation("Previous items", "viewprevious",
                new Navigation(cursor.view, cursor.path, Math.max(0, start - pageSize), labels,
                        cursor.parent, "")));
        int end = (int) Math.min(count, (long) start + pageSize);
        for (int index = start; index < end; index++) {
            Object child = source.get("phoenix_umb_GetChild(MiDashCandidate," + index + ")", folder);
            if (child == null) throw new IllegalStateException("Phoenix returned an empty child");
            String title = text(source.get("phoenix_media_GetTitle(MiDashCandidate)", child));
            String id = text(source.get("phoenix_media_GetId(MiDashCandidate)", child));
            boolean isFolder = yes(source, "phoenix_umb_IsFolder", child);
            Object nativeItem = isFolder ? null : source.get("phoenix_media_GetSageMediaFile(MiDashCandidate)", child);
            String kind = "unsupported";
            Object value = nativeItem;
            if (isFolder) {
                List<String> path = new ArrayList<>(cursor.path);
                path.add(id);
                List<String> childLabels = new ArrayList<>(labels);
                childLabels.add(title.isEmpty() ? id : title);
                value = new Navigation(cursor.view, path, 0, childLabels, cursor, "");
                kind = "folder";
            } else if (yes(source, "IsMediaFileObject", nativeItem)) {
                kind = yes(source, "IsMusicFile", nativeItem) ? "music"
                        : yes(source, "IsPictureFile", nativeItem) ? "photo" : "media";
            } else if (yes(source, "IsAiringObject", nativeItem)) {
                kind = "airing";
            }
            Object item = isFolder ? representative(source, child) : nativeItem;
            boolean video = item != null && (yes(source, "IsMediaFileObject", item) || yes(source, "IsAiringObject", item))
                    && !yes(source, "IsMusicFile", item) && !yes(source, "IsPictureFile", item);
            boolean tv = video && television(source, item);
            String role = isFolder ? video ? tv ? groupRole
                    : "series".equals(groupRole) ? "movie" : "collection" : "group"
                    : video ? tv ? "episode" : "movie" : "music".equals(kind) ? "album" : "other";
            boolean poster = Arrays.asList("series", "season", "movie", "collection").contains(role);
            Object art = item == null ? null : artwork(source, item, role, title, cache);
            if (!usable(art) && !isFolder && !video)
                art = source.get("phoenix_media_GetThumbnail(MiDashCandidate)", child);
            if (!usable(art)) art = null;
            String badge = !isFolder && video && yes(source, "IsWatched", item) ? "watched" : "";
            String key = PREFIX + cursor.view + "/" + cursor.path + "/" + id;
            if (isFolder && video) {
                groups.put(key, child);
                badge = "...";
            }
            String frameText = "";
            if (poster && art == null && "season".equals(role)) {
                String series = text(source.get("GetShowTitle(MiDashCandidate)", item));
                if (!series.equalsIgnoreCase(title)) frameText = series;
            }
            if (poster && art == null && frameText.isEmpty())
                art = "modern-v23-assets/PosterBlank.png";
            cards.add(new DashboardV51.Card(value, key, kind, title,
                    "unsupported".equals(kind) ? "Not a native SageTV item" : "",
                    0, art, poster, badge, frameText, seriesInHeading));
        }
        if (end < count) cards.add(navigation("More items", "viewnext",
                new Navigation(cursor.view, cursor.path, end, labels, cursor.parent, "")));
        return Collections.unmodifiableList(cards);
    }

    static int unwatched(DashboardV51.Source source, Object folder, BooleanSupplier current) throws Exception {
        return count(source, folder, current, Collections.newSetFromMap(new IdentityHashMap<>()),
                new HashSet<>(), 0, new int[1]);
    }

    private static int count(DashboardV51.Source source, Object item, BooleanSupplier current,
            Set<Object> ancestors, Set<String> media, int depth, int[] visited) throws Exception {
        if (!current.getAsBoolean()) throw new CancellationException();
        if (++visited[0] > 100000 || depth > 64)
            throw new IllegalStateException("Folder exceeds the safe watched-count traversal budget");
        if (yes(source, "phoenix_umb_IsFolder", item)) {
            if (!ancestors.add(item)) throw new IllegalStateException("Cyclic Phoenix folder");
            int total = 0;
            int size = ((Number) source.get("phoenix_umb_GetChildCount(MiDashCandidate)", item)).intValue();
            try {
                for (int i = 0; i < size; i++)
                    total += count(source, source.get("phoenix_umb_GetChild(MiDashCandidate," + i + ")", item),
                            current, ancestors, media, depth + 1, visited);
            } finally {
                ancestors.remove(item);
            }
            return total;
        }
        Object nativeItem = source.get("phoenix_media_GetSageMediaFile(MiDashCandidate)", item);
        if (nativeItem == null) throw new IllegalStateException("Watched count unavailable for non-native media");
        if (yes(source, "IsMusicFile", nativeItem) || yes(source, "IsPictureFile", nativeItem)) return 0;
        String id = text(source.get("GetMediaFileID(MiDashCandidate)", nativeItem));
        if (id.isEmpty() || "0".equals(id))
            throw new IllegalStateException("Watched count requires a native media-file identifier");
        return media.add(id) && !yes(source, "IsWatched", nativeItem) ? 1 : 0;
    }

    private static DashboardV51.Card navigation(String title, String kind, Navigation value) {
        return new DashboardV51.Card(value, PREFIX + value.view + "/" + value.path + "/" + kind,
                kind, title, "", 0, "modern-v8-icons/chevron-"
                + ("viewnext".equals(kind) ? "right" : "left") + ".png");
    }
}
