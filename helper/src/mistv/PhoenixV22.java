package mistv;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import sage.Sage;
import sage.MetaImage;

final class PhoenixV22 {
    static final String PREFIX = "phoenix:";
    static final int LIMIT = 12;

    static final class Navigation {
        final String view;
        final List<String> path;
        final int offset;

        Navigation(String view, List<String> path, int offset) {
            this.view = view;
            this.path = Collections.unmodifiableList(new ArrayList<>(path));
            this.offset = offset;
        }
    }

    static final class Result {
        Map<String, List<DashboardV22.Card>> rows;
        final Map<String, String> catalog = new LinkedHashMap<>();
        final Map<String, String> errors = new HashMap<>();
        boolean available;
        String notice = "";
    }

    private PhoenixV22() {}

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

    static List<?> list(Object value) {
        if (value instanceof List<?>) return (List<?>) value;
        if (value instanceof Object[]) return Arrays.asList((Object[]) value);
        throw new IllegalStateException("Phoenix returned no usable list: " + value);
    }

    static String text(Object value) {
        return value == null ? "" : value.toString();
    }

    static Result load(String mode, List<String> sections,
            Map<String, List<DashboardV22.Card>> nativeRows, Map<String, Navigation> navigation,
            DashboardV22.Source source, boolean installed) {
        Result result = new Result();
        result.rows = new LinkedHashMap<>(nativeRows);
        try {
            result.available = installed && Boolean.TRUE.equals(
                    source.get("phoenix_fanart_IsFanartEnabled()", null));
            if ("standard".equals(mode)) return result;
            if (!result.available) {
                result.notice = "Phoenix fanart is unavailable or disabled. Using SageTV artwork.";
                return result;
            }
            Map<Object, Object> artwork = new HashMap<>();
            for (Map.Entry<String, List<DashboardV22.Card>> row : nativeRows.entrySet()) {
                List<DashboardV22.Card> cards = new ArrayList<>();
                for (DashboardV22.Card card : row.getValue()) {
                    boolean album = "album".equals(card.kind);
                    Object item = album ? source.get("GetElement(GetAlbumTracks(MiDashCandidate),0)", card.value)
                            : card.value;
                    cards.add(new DashboardV22.Card(card.value, card.key, card.kind, card.title,
                            card.subtitle, card.score, item == null ? null
                            : cachedArtwork(source, item, album, artwork)));
                }
                result.rows.put(row.getKey(), cards);
            }
            if (!"views".equals(mode)) return result;
            for (Object factory : list(source.get("phoenix_umb_GetViewFactories()", null))) {
                String id = text(source.get("phoenix_umb_GetName(MiDashCandidate)", factory));
                String label = text(source.get("phoenix_umb_GetLabel(MiDashCandidate)", factory));
                if (id.isEmpty() || id.contains("\n"))
                    throw new IllegalStateException("Phoenix returned an invalid view identifier");
                result.catalog.put(id, label.isEmpty() ? id : label);
            }
            for (String section : sections) {
                if (!section.startsWith(PREFIX)) continue;
                String id = section.substring(PREFIX.length());
                try {
                    if (!result.catalog.containsKey(id))
                        throw new IllegalStateException("This Phoenix view is no longer available");
                    Navigation cursor = navigation.get(id);
                    if (cursor == null) cursor = new Navigation(id, Collections.emptyList(), 0);
                    result.rows.put(section, view(cursor, source, artwork));
                } catch (Exception error) {
                    result.errors.put(section, "Unable to load Phoenix view: " + error);
                    System.out.println("Modern STV: " + section + ": " + error);
                }
            }
        } catch (Exception error) {
            result.notice = "Phoenix could not refresh: " + error + ". Native sections remain available.";
            System.out.println("Modern STV: " + result.notice);
        }
        return result;
    }

    static Object artwork(DashboardV22.Source source, Object item, boolean album) throws Exception {
        if (album) return source.get("phoenix_fanart_GetFanartAlbum(MiDashCandidate)", item);
        for (String type : new String[] {"Background", "Banner", "Poster"}) {
            Object value = source.get("phoenix_fanart_GetFanart" + type + "(MiDashCandidate)", item);
            if (value != null && !value.toString().isEmpty()) return value;
        }
        return null;
    }

    private static Object cachedArtwork(DashboardV22.Source source, Object item, boolean album,
            Map<Object, Object> cache) throws Exception {
        if (!cache.containsKey(item)) cache.put(item, artwork(source, item, album));
        return cache.get(item);
    }

    static Object representative(DashboardV22.Source source, Object resource) throws Exception {
        for (int depth = 0; depth < 8; depth++) {
            if (!Boolean.TRUE.equals(source.get("phoenix_umb_IsFolder(MiDashCandidate)", resource)))
                return source.get("phoenix_media_GetSageMediaFile(MiDashCandidate)", resource);
            int count = ((Number) source.get("phoenix_umb_GetChildCount(MiDashCandidate)", resource)).intValue();
            if (count == 0) return null;
            resource = source.get("phoenix_umb_GetChild(MiDashCandidate,0)", resource);
            if (resource == null) return null;
        }
        return null;
    }

    static List<DashboardV22.Card> view(Navigation cursor, DashboardV22.Source source) throws Exception {
        return view(cursor, source, new HashMap<>());
    }

    private static List<DashboardV22.Card> view(Navigation cursor, DashboardV22.Source source,
            Map<Object, Object> artworkCache) throws Exception {
        Object folder = source.get("phoenix_umb_CreateView(" + quote(cursor.view) + ")", null);
        if (folder == null) throw new IllegalStateException("Phoenix could not create the view");
        for (String id : cursor.path) {
            folder = source.get("phoenix_media_GetChildById(MiDashCandidate," + quote(id) + ")", folder);
            if (folder == null) throw new IllegalStateException("View folder changed; remove and reselect the view");
        }
        int count = ((Number) source.get("phoenix_umb_GetChildCount(MiDashCandidate)", folder)).intValue();
        int start = Math.min(cursor.offset, Math.max(0, count - 1));
        List<DashboardV22.Card> cards = new ArrayList<>();
        if (!cursor.path.isEmpty())
            cards.add(navigation("Back to parent", "viewparent",
                    new Navigation(cursor.view, cursor.path.subList(0, cursor.path.size() - 1), 0)));
        if (start > 0)
            cards.add(navigation("Previous items", "viewprevious",
                    new Navigation(cursor.view, cursor.path, Math.max(0, start - 9))));
        int end = Math.min(count, start + LIMIT - 3);
        for (int index = start; index < end; index++) {
            Object child = source.get("phoenix_umb_GetChild(MiDashCandidate," + index + ")", folder);
            if (child == null) throw new IllegalStateException("Phoenix returned an empty child");
            String title = text(source.get("phoenix_media_GetTitle(MiDashCandidate)", child));
            String id = text(source.get("phoenix_media_GetId(MiDashCandidate)", child));
            boolean isFolder = Boolean.TRUE.equals(source.get("phoenix_umb_IsFolder(MiDashCandidate)", child));
            Object nativeItem = isFolder ? null : source.get("phoenix_media_GetSageMediaFile(MiDashCandidate)", child);
            String kind;
            Object value;
            if (isFolder) {
                List<String> path = new ArrayList<>(cursor.path);
                path.add(id);
                value = new Navigation(cursor.view, path, 0);
                kind = "folder";
            } else {
                value = nativeItem;
                kind = "unsupported";
                if (Boolean.TRUE.equals(source.get("IsMediaFileObject(MiDashCandidate)", nativeItem))) {
                    kind = "media";
                    if (Boolean.TRUE.equals(source.get("IsMusicFile(MiDashCandidate)", nativeItem))) kind = "music";
                    if (Boolean.TRUE.equals(source.get("IsPictureFile(MiDashCandidate)", nativeItem))) kind = "photo";
                } else if (Boolean.TRUE.equals(source.get("IsAiringObject(MiDashCandidate)", nativeItem))) {
                    kind = "airing";
                }
            }
            Object artworkItem = isFolder ? representative(source, child) : nativeItem;
            boolean album = artworkItem != null && (isFolder
                    ? Boolean.TRUE.equals(source.get("IsMusicFile(MiDashCandidate)", artworkItem))
                    : "music".equals(kind));
            Object art = artworkItem == null ? null : cachedArtwork(source, artworkItem, album, artworkCache);
            if (art == null && !isFolder) {
                art = source.get("phoenix_media_GetThumbnail(MiDashCandidate)", child);
                if (art instanceof MetaImage && ((MetaImage) art).isNullOrFailed()) art = null;
            }
            if (art == null) art = "modern-v8-icons/" + (isFolder ? "folder" : "images") + ".png";
            cards.add(new DashboardV22.Card(value, PREFIX + cursor.view + "/" + cursor.path + "/" + id,
                    kind, title, isFolder ? "Open folder" : "unsupported".equals(kind)
                            ? "Not a native SageTV item" : "", 0, art));
        }
        if (end < count)
            cards.add(navigation("More items", "viewnext", new Navigation(cursor.view, cursor.path, end)));
        return Collections.unmodifiableList(cards);
    }

    private static DashboardV22.Card navigation(String title, String kind, Navigation value) {
        return new DashboardV22.Card(value, PREFIX + value.view + "/" + value.path + "/" + kind,
                kind, title, "", 0, "modern-v8-icons/chevron-"
                + ("viewnext".equals(kind) ? "right" : "left") + ".png");
    }
}
