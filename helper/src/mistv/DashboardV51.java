package mistv;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.WeakHashMap;
import sage.Catbert;
import sage.UIManager;
import sage.ZPseudoComp;

public final class DashboardV51 {
    private static final String PREFIX = "misagetv/dashboard/";
    private static final String UNSET = "__default__";
    private static final int LIMIT = 12;
    private static final List<String> SECTIONS = Collections.unmodifiableList(Arrays.asList(
            "shortcuts", "continue", "recording", "recent", "upcoming",
            "videos", "unwatched", "music", "photos"));
    private static final String DEFAULT_ENABLED = "shortcuts\ncontinue\nrecording\nrecent\nupcoming";
    private static final Map<UIManager, State> STATES = new WeakHashMap<>();

    interface Source {
        Object get(String expression, Object candidate) throws Exception;
    }

    /** Shortcut targets for a skin that has no stock MenuModel. */
    public interface Shortcuts {
        List<String> choices();
        String label(String key);
        String listLabel(String key);
        List<String> defaults();
    }

    public static final class Card {
        final Object value;
        final String key, kind, title, subtitle;
        final long score;
        final Object artwork;
        final boolean poster;
        final boolean seriesInHeading;
        final String badge, frameText;

        Card(Object value, String key, String kind, String title, String subtitle, long score) {
            this(value, key, kind, title, subtitle, score, null);
        }

        Card(Object value, String key, String kind, String title, String subtitle, long score, Object artwork) {
            this(value, key, kind, title, subtitle, score, artwork, false, "", "");
        }

        Card(Object value, String key, String kind, String title, String subtitle, long score,
                Object artwork, boolean poster, String badge, String frameText) {
            this(value, key, kind, title, subtitle, score, artwork, poster, badge, frameText, false);
        }

        Card(Object value, String key, String kind, String title, String subtitle, long score,
                Object artwork, boolean poster, String badge, String frameText, boolean seriesInHeading) {
            this.value = value;
            this.key = key;
            this.kind = kind;
            this.title = title;
            this.subtitle = subtitle;
            this.score = score;
            this.artwork = artwork;
            this.poster = poster;
            this.badge = badge;
            this.frameText = frameText;
            this.seriesInHeading = seriesInHeading;
        }
    }

    private static final class State {
        State() {}
        WeakReference<ZPseudoComp> component = new WeakReference<>(null);
        Map<String, List<Card>> rows = Collections.emptyMap();
        boolean active, loading, needsRefresh;
        long expires;
        int revision;
        String error = "";
        String navigationFocus = "";
        String navigationFocusKey = "";
        PhoenixV51.Result phoenix = new PhoenixV51.Result();
        final Map<String, PhoenixV51.Navigation> navigation = new HashMap<>();
        final Map<String, PhoenixV51.Count> counts = new LinkedHashMap<>();
    }

    private DashboardV51() {}

    private static ZPseudoComp component(Object value) {
        if (!(value instanceof ZPseudoComp))
            throw new IllegalArgumentException("Dashboard requires a live UI component");
        return (ZPseudoComp) value;
    }

    private static Source source(final ZPseudoComp ui) {
        final Catbert.Context context = new Catbert.Context(ui.getUIMgr());
        return (expression, candidate) -> {
            context.setLocal("MiDashCandidate", candidate);
            return Catbert.evaluateExpression(expression, context, ui, null);
        };
    }

    private static State state(ZPseudoComp ui) {
        synchronized (STATES) {
            State result = STATES.get(ui.getUIMgr());
            if (result == null) {
                result = new State();
                STATES.put(ui.getUIMgr(), result);
            }
            return result;
        }
    }

    private static String property(Object ui, String key, String fallback) throws Exception {
        Source source = source(component(ui));
        return String.valueOf(source.get("GetProperty(\"" + PREFIX + key + "\",\""
                + fallback.replace("\n", "\\n") + "\")", null));
    }

    private static void property(Object ui, String key, List<String> values) throws Exception {
        Source source = source(component(ui));
        source.get("SetProperty(\"" + PREFIX + key + "\",\""
                + String.join("\n", values).replace("\\", "\\\\").replace("\n", "\\n")
                  .replace("\"", "\\\"") + "\")", null);
    }

    static List<String> parse(String value, List<String> allowed, int limit) {
        List<String> result = new ArrayList<>();
        if (!value.isEmpty()) {
            for (String key : value.split("\n", -1)) {
                if (!allowed.contains(key) || result.contains(key) || result.size() == limit)
                    throw new IllegalArgumentException("Invalid saved dashboard selection: " + key);
                result.add(key);
            }
        }
        return result;
    }

    public static List<String> sections(Object ui) throws Exception {
        if (ui == null) return new ArrayList<>(SECTIONS);
        List<String> allowed = new ArrayList<>(SECTIONS);
        allowed.addAll(selectedViews(ui));
        List<String> order = parse(property(ui, "v24_order",
                property(ui, "v23_order", property(ui, "v22_order",
                        property(ui, "order", String.join("\n", SECTIONS))))), allowed, allowed.size());
        for (String section : allowed)
            if (!order.contains(section)) order.add(section);
        return order;
    }

    private static List<String> enabled(Object ui) throws Exception {
        List<String> result = parse(property(ui, "enabled", DEFAULT_ENABLED), SECTIONS, 9);
        if ("views".equals(mode(ui)))
            result.addAll(parse(property(ui, "view_enabled", String.join("\n", selectedViews(ui))),
                    selectedViews(ui), Integer.MAX_VALUE));
        return result;
    }

    private static List<String> selectedViews(Object ui) throws Exception {
        String saved = property(ui, "views", "");
        List<String> result = new ArrayList<>();
        if (!saved.isEmpty()) for (String id : saved.split("\n")) {
            if (!id.startsWith(PhoenixV51.PREFIX) || result.contains(id))
                throw new IllegalArgumentException("Invalid saved Phoenix view: " + id);
            result.add(id);
        }
        return result;
    }

    public static String mode(Object ui) throws Exception {
        String mode = property(ui, "presentation", "standard");
        if (!Arrays.asList("standard", "fanart", "views").contains(mode))
            throw new IllegalArgumentException("Invalid dashboard presentation: " + mode);
        return mode;
    }

    public static String heading(Object ui, String section) {
        if (section == null) return "";
        if (!section.startsWith(PhoenixV51.PREFIX)) return heading(section);
        if (!(ui instanceof ZPseudoComp)) return section.substring(PhoenixV51.PREFIX.length());
        State state = state(component(ui));
        synchronized (state) {
            String id = section.substring(PhoenixV51.PREFIX.length());
            PhoenixV51.Navigation cursor = state.navigation.get(id);
            return breadcrumb(state.phoenix.catalog.getOrDefault(id, id),
                    cursor == null ? Collections.emptyList() : cursor.labels);
        }
    }

    static String breadcrumb(String heading, List<String> labels) {
        return labels.isEmpty() ? heading : heading + " : " + String.join(" : ", labels);
    }

    public static String notice(Object ui) {
        if (!(ui instanceof ZPseudoComp)) return "";
        State state = state(component(ui));
        synchronized (state) { return state.phoenix.notice; }
    }

    public static void navigate(Object ui, Card card) throws Exception {
        if (!(card.value instanceof PhoenixV51.Navigation))
            throw new IllegalArgumentException("Not a Phoenix folder/navigation card");
        PhoenixV51.Navigation next = (PhoenixV51.Navigation) card.value;
        State state = state(component(ui));
        synchronized (state) {
            state.navigation.put(next.view, next);
            state.navigationFocus = PhoenixV51.PREFIX + next.view;
            state.navigationFocusKey = next.focusKey;
        }
        invalidate(ui);
        tick(ui);
    }

    public static List<String> rows(Object ui) throws Exception {
        if (ui == null) return Collections.emptyList();
        List<String> order = sections(ui);
        order.retainAll(enabled(ui));
        Object nativeModel = component(ui).getRelatedContext().get("MiNativeMenu");
        MenuModel model = nativeModel instanceof MenuModel ? (MenuModel) nativeModel : null;
        order = visibleRows(order, model, Boolean.TRUE.equals(
                component(ui).getRelatedContext().get("MiDashboardStandalone")),
                component(ui).getRelatedContext().get("MiShortcuts") instanceof Shortcuts);
        State state = state(component(ui));
        synchronized (state) {
            if (state.phoenix.available)
                order.removeIf(section -> section.startsWith(PhoenixV51.PREFIX)
                        && !state.phoenix.catalog.containsKey(section.substring(PhoenixV51.PREFIX.length())));
        }
        return order;
    }

    static List<String> visibleRows(List<String> order, MenuModel model, boolean standalone) {
        return visibleRows(order, model, standalone, false);
    }

    static List<String> visibleRows(List<String> order, MenuModel model, boolean standalone, boolean shortcuts) {
        if (model == null && !standalone) return Collections.emptyList();
        if (model == null) {
            if (!shortcuts) order.remove("shortcuts");
        } else order.removeIf(section -> !section.startsWith(PhoenixV51.PREFIX)
                && !"shortcuts".equals(section) && target(model, section).isEmpty());
        return order;
    }

    public static String heading(String section) {
        int index = SECTIONS.indexOf(section);
        return index < 0 ? "" : new String[] {"Shortcuts", "Continue Watching", "Recording Now",
                "Recent Recordings", "Upcoming Recordings", "Imported Videos",
                "Unwatched Recordings", "Music / Albums", "Photos"}[index];
    }

    public static void enter(Object value) throws Exception {
        ZPseudoComp ui = component(value);
        State state = state(ui);
        synchronized (state) {
            state.component = new WeakReference<>(ui);
            state.active = true;
        }
        tick(value);
    }

    public static void leave(Object value) {
        if (!(value instanceof ZPseudoComp)) return;
        State state = state((ZPseudoComp) value);
        synchronized (state) {
            state.active = false;
            state.component.clear();
        }
    }

    public static void invalidate(Object value) {
        if (!(value instanceof ZPseudoComp)) return;
        State state = state((ZPseudoComp) value);
        synchronized (state) {
            state.revision++;
            state.expires = 0;
        }
    }

    public static void tick(Object value) throws Exception {
        if (!(value instanceof ZPseudoComp)) return;
        final ZPseudoComp ui = (ZPseudoComp) value;
        if (Boolean.TRUE.equals(source(ui).get("IsOptionsMenuOpen()", null))) return;
        if (Boolean.TRUE.equals(source(ui).get(
                "GetVariableFromContext(\"MiSidebar\",true,\"MiSidebarExpanded\")", null))) return;
        final State state = state(ui);
        boolean refresh;
        synchronized (state) {
            refresh = state.active && state.needsRefresh;
            state.needsRefresh = false;
        }
        if (refresh) refresh(ui);
        final List<String> enabled = rows(ui);
        final String mode = mode(ui);
        final int pageSize = pageSize(ui);
        final Map<String, PhoenixV51.Navigation> navigation;
        final int revision;
        synchronized (state) {
            if (!state.active || state.loading || System.currentTimeMillis() < state.expires) return;
            state.loading = true;
            revision = state.revision;
            navigation = new HashMap<>(state.navigation);
        }
        Thread worker = new Thread(() -> {
            try {
                Source source = source(ui);
                Map<String, List<Card>> result = build(enabled, source);
                PhoenixV51.Result phoenix = PhoenixV51.load(mode, enabled(ui), result, navigation,
                        source, PhoenixV51.installed(), pageSize, Boolean.TRUE.equals(
                                ui.getRelatedContext().get("MiDashboardStandalone")));
                synchronized (state) {
                    if (revision == state.revision) {
                        state.rows = phoenix.rows;
                        state.phoenix = phoenix;
                        state.error = "";
                        state.needsRefresh = true;
                        state.expires = System.currentTimeMillis()
                                + (phoenix.notice.isEmpty() && phoenix.errors.isEmpty() ? 60000 : 15000);
                    }
                }
                try {
                    tick(ui);
                    for (Map.Entry<String, Object> group : phoenix.groups.entrySet()) {
                        PhoenixV51.Count count;
                        synchronized (state) {
                            if (!state.active || revision != state.revision) break;
                            count = state.counts.get(group.getKey());
                        }
                        String badge;
                        try {
                            if (count == null || count.expires <= System.currentTimeMillis()) {
                                count = new PhoenixV51.Count(PhoenixV51.unwatched(source, group.getValue(), () -> {
                                    synchronized (state) { return state.active && revision == state.revision; }
                                }));
                                synchronized (state) {
                                    if (state.counts.size() >= 128)
                                        state.counts.remove(state.counts.keySet().iterator().next());
                                    state.counts.put(group.getKey(), count);
                                }
                            }
                            badge = Integer.toString(count.value);
                        } catch (java.util.concurrent.CancellationException cancelled) {
                            break;
                        } catch (Exception error) {
                            badge = "!";
                            System.out.println("Modern STV: watched count unavailable: " + error);
                        }
                        synchronized (state) {
                            if (!state.active || revision != state.revision) break;
                            Map<String, List<Card>> counted = new LinkedHashMap<>();
                            for (Map.Entry<String, List<Card>> row : state.rows.entrySet()) {
                                List<Card> cards = new ArrayList<>();
                                for (Card card : row.getValue())
                                    cards.add(card.key.equals(group.getKey())
                                            ? new Card(card.value, card.key, card.kind, card.title, card.subtitle,
                                                    card.score, card.artwork, card.poster, badge, card.frameText,
                                                    card.seriesInHeading) : card);
                                counted.put(row.getKey(), cards);
                            }
                            state.rows = counted;
                            state.needsRefresh = true;
                        }
                        tick(ui);
                    }
                } finally {
                    phoenix.groups.clear();
                }
            } catch (Exception error) {
                synchronized (state) {
                    if (revision != state.revision) return;
                    state.error = "Unable to refresh dashboard: " + error;
                    state.needsRefresh = true;
                    state.expires = System.currentTimeMillis() + 15000;
                }
                System.out.println("Modern STV: " + state.error);
            } finally {
                ZPseudoComp current;
                synchronized (state) {
                    state.loading = false;
                    state.needsRefresh = true;
                    current = state.active ? state.component.get() : null;
                }
                if (current != null) {
                    try {
                        tick(current);
                    } catch (Exception error) {
                        System.out.println("Modern STV: unable to refresh dashboard UI: " + error);
                    }
                }
            }
        }, "ModernDashboard");
        worker.setDaemon(true);
        worker.start();
    }

    private static void refresh(ZPseudoComp ui) throws Exception {
        Source source = source(ui);
        boolean focused = Boolean.TRUE.equals(source.get(
                "GetVariableFromContext(\"MiDashboardRows\",true,\"FocusedChild\")", null));
        Object card = source.get("GetVariableFromUIComponent(GetUIComponentForVariable(\"Focused\",true),"
                + "\"MiDashboardCardKey\")", null);
        Object shortcut = source.get("GetVariableFromUIComponent(GetUIComponentForVariable(\"Focused\",true),"
                + "\"MiDashboardShortcut\")", null);
        Object section = source.get("GetVariableFromUIComponent(GetUIComponentForVariable(\"Focused\",true),"
                + "\"MiDashboardSection\")", null);
        int shelfPosition = focused && section instanceof String
                && ((String) section).startsWith(PhoenixV51.PREFIX) && rows(ui).contains(section)
                ? shelfPosition(source, section) : -1;
        source.get("RefreshArea(\"Dashboard Rows\")", null);
        source.get("RefreshArea(\"Dashboard Phoenix Notice\")", null);
        if (shelfPosition >= 0) restoreShelfPosition(source, section, shelfPosition);
        State state = state(ui);
        Card navigationCard = null;
        synchronized (state) {
            if (!state.navigationFocus.isEmpty()) {
                List<Card> cards = state.rows.get(state.navigationFocus);
                if (cards != null && !cards.isEmpty()) {
                    navigationCard = navigationCard(cards, state.navigationFocusKey);
                }
                state.navigationFocus = "";
                state.navigationFocusKey = "";
            }
        }
        if (navigationCard != null && focusNavigation(source, navigationCard)) return;
        if (!focused) return;
        if (card != null && Boolean.TRUE.equals(source.get(
                "SetFocusForVariable(\"MiDashboardCardKey\",MiDashCandidate)", card))) return;
        if (shortcut != null && Boolean.TRUE.equals(source.get(
                "SetFocusForVariable(\"MiDashboardShortcut\",MiDashCandidate)", shortcut))) return;
        if (section != null && Boolean.TRUE.equals(source.get(
                "SetFocusForVariable(\"MiDashboardSection\",MiDashCandidate)", section))) return;
        if (!Boolean.TRUE.equals(source.get("SetFocusForVariable(\"MiDashboardConfigure\",true)", null)))
            System.out.println("Modern STV: unable to restore dashboard focus after data refresh");
    }

    static Card navigationCard(List<Card> cards, String key) {
        for (Card card : cards) if (card.key.equals(key)) return card;
        for (Card card : cards) if (!card.kind.startsWith("view")) return card;
        return cards.get(0);
    }

    static boolean focusNavigation(Source source, Card card) throws Exception {
        if (!Boolean.TRUE.equals(source.get(
                "EnsureVisibilityForVariable(\"MiDashboardCard\",MiDashCandidate,0)", card))) return false;
        return Boolean.TRUE.equals(source.get(
                "SetFocusForVariable(\"MiDashboardCardKey\",MiDashCandidate)", card.key));
    }

    static int shelfPosition(Source source, Object section) throws Exception {
        String component = "GetUIComponentForVariable(\"MiDashboardSection\",MiDashCandidate)";
        Object row = source.get("GetVariableFromUIComponent(" + component + ",\"TableRow\")", section);
        Object scroll = source.get("GetVariableFromUIComponent(" + component + ",\"VScrollIndex\")", section);
        if (!(row instanceof Number) || !(scroll instanceof Number))
            throw new IllegalStateException("Unable to resolve dashboard shelf position");
        int position = ((Number) row).intValue() - ((Number) scroll).intValue();
        if (position < 0)
            throw new IllegalStateException("Dashboard shelf is outside the visible page");
        return position;
    }

    static void restoreShelfPosition(Source source, Object section, int position) throws Exception {
        if (!Boolean.TRUE.equals(source.get(
                "EnsureVisibilityForVariable(\"MiDashboardSection\",MiDashCandidate," + position + ")", section)))
            throw new IllegalStateException("Unable to restore dashboard shelf position");
    }

    public static List<Card> cards(Object value, String section) {
        if (!(value instanceof ZPseudoComp)) return Collections.emptyList();
        State state = state((ZPseudoComp) value);
        synchronized (state) {
            List<Card> result = state.rows.get(section);
            return result == null ? Collections.emptyList() : new ArrayList<>(result);
        }
    }

    public static String status(Object value, String section) {
        if (!(value instanceof ZPseudoComp)) return "Initializing dashboard...";
        State state = state((ZPseudoComp) value);
        synchronized (state) {
            if (!state.error.isEmpty()) return state.error;
            if (state.phoenix.errors.containsKey(section)) return state.phoenix.errors.get(section);
            if (section.startsWith(PhoenixV51.PREFIX) && !state.phoenix.notice.isEmpty())
                return state.phoenix.notice;
            if (!cards(value, section).isEmpty()) return "";
            return state.loading ? "Loading..." : "No items to display";
        }
    }

    public static Object value(Card card) { return card == null ? null : card.value; }
    public static String key(Card card) { return card == null ? "" : card.key; }
    public static String kind(Card card) { return card == null ? "" : card.kind; }
    public static String title(Card card) {
        if (card == null) return "";
        if (card.poster || !("media".equals(card.kind) || "airing".equals(card.kind))) return card.title;
        sage.Show show = sage.PredefinedJEPFunction.getShowObj(card.value);
        if (show == null || show.isMovie()) return card.title;
        return episodeTitle(card.title, show.getEpisodeName(), show.getSeasonNumber(), show.getEpisodeNumber());
    }

    static String episodeTitle(String fallback, String episode, int season, int number) {
        String title = episode == null || episode.trim().isEmpty() ? fallback : episode.trim();
        String prefix = season > 0 ? String.format(Locale.ROOT, "S%02d", season) : "";
        if (number > 0) prefix += String.format(Locale.ROOT, "E%02d", number);
        return prefix.isEmpty() ? title : prefix + " " + title;
    }

    public static String seriesCaption(Card card) {
        if (card == null || card.poster || !("media".equals(card.kind) || "airing".equals(card.kind))) return "";
        if (card.value instanceof sage.MediaFile) {
            sage.MediaFile media = (sage.MediaFile) card.value;
            if (media.isMusic() || media.isPicture()) return "";
        }
        sage.Show show = sage.PredefinedJEPFunction.getShowObj(card.value);
        if (show == null || show.isMovie()) return "";
        return episodeSeries(show.getTitle(), show.getEpisodeName(), show.getEpisodeNumber(), card.seriesInHeading);
    }

    static String episodeSeries(String series, String episode, int number, boolean seriesInHeading) {
        if (seriesInHeading || series == null || series.trim().isEmpty()) return "";
        String title = series.trim();
        String name = episode == null ? "" : episode.trim();
        return number > 0 || (!name.isEmpty() && !name.equals(title)) ? title : "";
    }

    public static String subtitle(Card card) { return card == null ? "" : card.subtitle; }
    public static Object artwork(Card card) { return card == null ? null : card.artwork; }
    public static java.io.File existingThumbnail(Object value) {
        sage.MediaFile media = value instanceof sage.MediaFile ? (sage.MediaFile) value
                : value instanceof sage.Airing ? sage.Wizard.getInstance().getFileForAiring((sage.Airing) value)
                : null;
        if (media == null) return null;
        // GetThumbnail/HasSpecificThumbnail can trigger extraction. Only use files already on disk.
        for (java.io.File file : new java.io.File[] {
                media.getSpecificThumbnailFile(), media.getGeneratedThumbnailFileLocation()}) {
            if (file != null && file.isFile() && file.length() > 0) return file;
        }
        return null;
    }
    public static boolean poster(Card card) { return card != null && card.poster; }
    public static String badge(Card card) { return card == null ? "" : card.badge; }
    public static String frameText(Card card) { return card == null ? "" : card.frameText; }

    public static boolean posterRow(Object ui, String section) {
        for (Card card : cards(ui, section)) if (card.poster) return true;
        return false;
    }

    public static boolean twoLineRow(Object ui, String section) {
        return hasSecondLine(cards(ui, section), section);
    }

    static boolean hasSecondLine(List<Card> cards, String section) {
        for (Card card : cards) {
            if (!seriesCaption(card).isEmpty()
                    || (!"continue".equals(section) && card.subtitle != null && !card.subtitle.isEmpty()))
                return true;
        }
        return false;
    }

    static int parsePageSize(String text) {
        if (text == null || !text.matches("[0-9]+"))
            throw new IllegalArgumentException("Enter a positive whole number.");
        try {
            int value = Integer.parseInt(text);
            if (value > 0) return value;
        } catch (NumberFormatException invalid) {
            throw new IllegalArgumentException("The number is too large (maximum 2147483647).", invalid);
        }
        throw new IllegalArgumentException("Enter a number greater than zero.");
    }

    public static int pageSize(Object ui) throws Exception {
        return parsePageSize(property(ui, "items_per_batch", "12"));
    }

    public static String savePageSize(Object ui, String text) throws Exception {
        final int size;
        try { size = parsePageSize(text); }
        catch (IllegalArgumentException invalid) { return invalid.getMessage(); }
        property(ui, "items_per_batch", Collections.singletonList(Integer.toString(size)));
        State state = state(component(ui));
        synchronized (state) { state.navigation.clear(); }
        invalidate(ui);
        return "";
    }

    private static List<?> list(Object value) {
        if (value == null) return Collections.emptyList();
        if (value instanceof List<?>) return (List<?>) value;
        if (value instanceof Object[]) return Arrays.asList((Object[]) value);
        throw new IllegalStateException("Unexpected dashboard source: " + value.getClass());
    }

    private static long number(Object value) { return ((Number) value).longValue(); }

    static Map<String, List<Card>> build(List<String> enabled, Source source) throws Exception {
        Map<String, List<Card>> result = new LinkedHashMap<>();
        Map<String, List<?>> sources = new HashMap<>();
        for (String section : enabled) {
            if ("shortcuts".equals(section) || section.startsWith(PhoenixV51.PREFIX)) continue;
            String expression = "GetMediaFiles(\"T\")";
            if ("recording".equals(section)) expression = "GetCurrentlyRecordingMediaFiles()";
            if ("upcoming".equals(section)) expression = "GetScheduledRecordings()";
            if ("videos".equals(section)) expression = "GetMediaFiles(\"VDL\")";
            if ("music".equals(section)) expression = "GetAlbums()";
            if ("photos".equals(section)) expression = "GetMediaFiles(\"P\")";
            List<List<?>> batches = new ArrayList<>();
            batches.add(read(sources, source, expression));
            if ("continue".equals(section)) {
                batches.add(read(sources, source, "GetMediaFiles(\"VDL\")"));
            }
            final boolean ascending = "upcoming".equals(section);
            long now = ascending ? number(source.get("Time()", null)) : 0;
            Comparator<Card> order = Comparator.comparingLong((Card card) -> card.score)
                    .thenComparing(card -> card.key);
            if (ascending || "music".equals(section)) order = order.reversed();
            PriorityQueue<Card> best = new PriorityQueue<>(LIMIT, order);
            for (List<?> items : batches) {
            for (Object item : items) {
                if ("recent".equals(section) || "unwatched".equals(section)) {
                    if (!Boolean.TRUE.equals(source.get("IsCompleteRecording(MiDashCandidate)", item)))
                        continue;
                    if (Boolean.TRUE.equals(source.get("IsFileCurrentlyRecording(MiDashCandidate)", item)))
                        continue;
                }
                if ("unwatched".equals(section)
                        && Boolean.TRUE.equals(source.get("IsWatched(MiDashCandidate)", item))) continue;
                if ("continue".equals(section)
                        && (number(source.get("GetWatchedDuration(MiDashCandidate)", item)) <= 0
                        || Boolean.TRUE.equals(source.get("IsWatchedCompletely(MiDashCandidate)", item))))
                    continue;
                String kind = "music".equals(section) ? "album"
                        : ascending ? "airing" : "media";
                long score = "continue".equals(section)
                        ? number(source.get("GetRealWatchedEndTime(MiDashCandidate)", item))
                        : "album".equals(kind) ? 0
                        : number(source.get(ascending ? "GetScheduleStartTime(MiDashCandidate)"
                                : "GetFileStartTime(MiDashCandidate)", item));
                if (ascending && score < now) continue;
                String key = kind + ":" + String.valueOf(source.get("album".equals(kind)
                        ? "GetAlbumArtist(MiDashCandidate) + \" / \" + GetAlbumName(MiDashCandidate)"
                        : ascending ? "GetAiringID(MiDashCandidate)"
                        : "GetMediaFileID(MiDashCandidate)", item));
                Card candidate = new Card(item, key, kind, "", "", score);
                boolean duplicate = false;
                for (Card selected : best) duplicate |= selected.key.equals(key);
                if (duplicate) continue;
                if (best.size() < LIMIT) best.add(candidate);
                else if (order.compare(candidate, best.peek()) > 0) {
                    best.remove();
                    best.add(candidate);
                }
            }
            }
            List<Card> selected = new ArrayList<>(best);
            selected.sort(order.reversed());
            List<Card> cards = new ArrayList<>();
            for (Card selectedCard : selected) {
                Object item = selectedCard.value;
                String title = String.valueOf(source.get("album".equals(selectedCard.kind)
                        ? "GetAlbumName(MiDashCandidate)" : ascending
                        ? "GetAiringTitle(MiDashCandidate)" : "GetMediaTitle(MiDashCandidate)", item));
                String subtitle = String.valueOf(source.get("album".equals(selectedCard.kind)
                        ? "GetAlbumArtist(MiDashCandidate)"
                        : "PrintDateShort(GetAiringStartTime(MiDashCandidate)) + \" \" + "
                          + "PrintTimeShort(GetAiringStartTime(MiDashCandidate))", item));
                String badge = "media".equals(selectedCard.kind) && !"photos".equals(section)
                        && Boolean.TRUE.equals(source.get("IsWatched(MiDashCandidate)", item))
                        ? "watched" : "";
                cards.add(new Card(item, selectedCard.key, selectedCard.kind, title, subtitle,
                        selectedCard.score, null, false, badge, ""));
            }
            result.put(section, Collections.unmodifiableList(cards));
        }
        return Collections.unmodifiableMap(result);
    }

    private static List<?> read(Map<String, List<?>> cache, Source source, String expression) throws Exception {
        if (!cache.containsKey(expression)) cache.put(expression, list(source.get(expression, null)));
        return cache.get(expression);
    }

    static void move(List<String> values, String key, int delta) {
        int index = values.indexOf(key);
        if (index < 0) throw new IllegalArgumentException("Dashboard selection is missing: " + key);
        int target = index + delta;
        if (target >= 0 && target < values.size()) Collections.swap(values, index, target);
    }

    public static List<String> choices(Object model) {
        if (model instanceof Shortcuts) return new ArrayList<>(((Shortcuts) model).choices());
        List<String> result = new ArrayList<>();
        if (model != null) {
            collect((MenuModel) model, "Root", result);
            result.add("Theme");
        }
        return result;
    }

    public static List<String> nodes(MenuModel model, String level) {
        List<String> result = SidebarV15.nodes(model, level);
        result.remove("Sidebar Options");
        int appearance = result.indexOf("Appearance");
        if (appearance >= 0) result.set(appearance, "Theme");
        if (model != null && model.parent("Appearance").equals(level))
            result.add("Dashboard settings");
        return result;
    }

    public static boolean group(MenuModel model, String key) {
        return !"Theme".equals(key) && !"Dashboard settings".equals(key) && SidebarV15.group(model, key);
    }

    public static String text(MenuModel model, String key) {
        if ("Theme".equals(key)) return "Theme...";
        return "Dashboard settings".equals(key) ? key : SidebarV15.text(model, key);
    }

    public static String image(String key) {
        if ("Theme".equals(key)) return "palette";
        return "Dashboard settings".equals(key) ? "layout-dashboard" : SidebarV15.image(key);
    }

    public static String sidebarParent(MenuModel model, String key) {
        return "Theme".equals(key) ? "Sidebar settings" : SidebarV15.parent(model, key);
    }

    public static String target(MenuModel model, String section) {
        if (model == null || section == null) return "";
        String symbol = "OPUS4A-174097";
        if ("recording".equals(section)) symbol = "OPUS4A-177219";
        if ("upcoming".equals(section)) symbol = "OPUS4A-174242";
        if ("videos".equals(section)) symbol = "OPUS4A-174428";
        if ("music".equals(section)) symbol = "OPUS4A-174485";
        if ("photos".equals(section)) symbol = "OPUS4A-125791";
        for (String key : choices(model))
            if (key.endsWith("/" + symbol)) return key;
        return "";
    }

    private static void collect(MenuModel model, String parent, List<String> result) {
        for (String key : model.items(parent)) {
            if (!key.startsWith("Root/") || key.startsWith("Root/OPUS4A-125548")
                    || key.startsWith("Root/OPUS4A-125546")
                    || key.endsWith("/OPUS4A-125866") || key.endsWith("/OPUS4A-217900")
                    || key.endsWith("/OPUS4A-125762")) continue;
            result.add(key);
            if (model.isGroup(key)) collect(model, key, result);
        }
    }

    public static String shortcutText(Object source, String key) {
        if (source == null || key == null) return "";
        if (source instanceof Shortcuts) {
            Shortcuts provided = (Shortcuts) source;
            return provided.choices().contains(key) ? provided.label(key) : "Unavailable shortcut";
        }
        MenuModel model = (MenuModel) source;
        if ("Theme".equals(key)) return "Theme...";
        if (!choices(model).contains(key)) return "Unavailable shortcut";
        if (key.endsWith("/OPUS4A-174097")) return "Recordings";
        if (key.endsWith("/OPUS4A-125739")) return "Live TV";
        if (key.endsWith("/OPUS4A-125736")) return "Guide";
        if (key.endsWith("/OPUS4A-174242")) return "Schedule";
        if (key.endsWith("/OPUS4A-174428")) return "Videos";
        return model.label(key);
    }

    public static List<String> shortcuts(Object ui, Object model) throws Exception {
        List<String> choices = choices(model);
        String saved = property(ui, "shortcuts", UNSET);
        if (!UNSET.equals(saved)) {
            List<String> result = Arrays.asList(saved.isEmpty() ? new String[0] : saved.split("\n"));
            if (result.size() > 8) throw new IllegalArgumentException("Too many saved dashboard shortcuts");
            return new ArrayList<>(result);
        }
        if (model instanceof Shortcuts) return new ArrayList<>(((Shortcuts) model).defaults());
        List<String> result = new ArrayList<>();
        for (String symbol : new String[] {"OPUS4A-174097", "OPUS4A-125739", "OPUS4A-125736",
                "OPUS4A-174242", "OPUS4A-174428", "OPUS4A-125545"})
            for (String key : choices)
                if (key.endsWith("/" + symbol)) result.add(key);
        if (model != null) result.add("Theme");
        return result;
    }

    public static List<String> settings(Object ui, String page, Object model) throws Exception {
        if ("presentation".equals(page)) return Arrays.asList("standard", "fanart", "views");
        if ("views".equals(page)) {
            State state = state(component(ui));
            synchronized (state) {
                List<String> result = new ArrayList<>();
                for (String id : state.phoenix.catalog.keySet()) result.add(PhoenixV51.PREFIX + id);
                if (result.isEmpty()) result.add("view-status");
                return result;
            }
        }
        if ("sections".equals(page)) {
            List<String> result = sections(ui);
            if (Boolean.TRUE.equals(component(ui).getRelatedContext().get("MiDashboardStandalone"))
                    && !(model instanceof Shortcuts))
                result.remove("shortcuts");
            if (!"views".equals(mode(ui))) result.removeIf(key -> key.startsWith(PhoenixV51.PREFIX));
            else {
                State state = state(component(ui));
                synchronized (state) {
                    result.removeIf(key -> key.startsWith(PhoenixV51.PREFIX)
                            && !state.phoenix.catalog.containsKey(key.substring(PhoenixV51.PREFIX.length())));
                }
            }
            return result;
        }
        if ("add".equals(page)) return choices(model);
        if ("shortcuts".equals(page)) {
            List<String> result = shortcuts(ui, model);
            result.add("add");
            return result;
        }
        if ("reset".equals(page)) return Arrays.asList("cancel", "confirm");
        List<String> result = new ArrayList<>(Arrays.asList("presentation", "sections", "shortcuts"));
        if (Boolean.TRUE.equals(component(ui).getRelatedContext().get("MiDashboardStandalone"))
                && !(model instanceof Shortcuts))
            result.remove("shortcuts");
        if ("views".equals(mode(ui))) result.add("views");
        result.addAll(Arrays.asList("batch", "refresh", "reset"));
        return result;
    }

    public static String settingText(Object ui, String page, String key, Object model) throws Exception {
        if (key == null) return "";
        boolean gemstone = ui instanceof ZPseudoComp && Boolean.TRUE.equals(
                component(ui).getRelatedContext().get("MiDashboardStandalone"));
        if ("batch".equals(key) && "Main".equals(page)) return "Phoenix items per batch: " + pageSize(ui);
        if ("presentation".equals(page))
            return (mode(ui).equals(key) ? "[ON] " : "") + ("standard".equals(key) ? "SageTV Dashboard"
                    : "fanart".equals(key) ? "SageTV Fanart Dashboard"
                    : gemstone ? "Phoenix Views and Gemstone Flows" : "Phoenix Views Dashboard");
        if ("views".equals(page)) {
            if ("view-status".equals(key)) return "No Phoenix views loaded - close settings to refresh";
            return (selectedViews(ui).contains(key) ? "[ON] " : "[OFF] ") + heading(ui, key);
        }
        if ("sections".equals(page))
            return (enabled(ui).contains(key) ? "[ON] " : "[OFF] ") + heading(ui, key);
        if ("shortcuts".equals(page) && "add".equals(key)) return "Add shortcut (maximum 8)";
        if ("shortcuts".equals(page) || "add".equals(page)) {
            if (!choices(model).contains(key)) return "Unavailable shortcut - OK to remove";
            if (model instanceof Shortcuts)
                return ((Shortcuts) model).listLabel(key)
                        + ("add".equals(page) && shortcuts(ui, model).contains(key) ? " [selected]" : "");
            if ("Theme".equals(key))
                return "Theme..." + ("add".equals(page) && shortcuts(ui, model).contains(key) ? " [selected]" : "");
            MenuModel menu = (MenuModel) model;
            String parent = menu.parent(key);
            return ("Root".equals(parent) ? "" : menu.label(parent) + " > ") + menu.label(key)
                    + ("add".equals(page) && shortcuts(ui, model).contains(key) ? " [selected]" : "");
        }
        if (gemstone && "views".equals(key)) return "Phoenix views and Gemstone flows: selection";
        for (String[] label : new String[][] {{"sections", "Sections: visibility and order"},
                {"presentation", "Dashboard style"}, {"views", "Phoenix views: selection"},
                {"shortcuts", "Shortcuts: selection and order"}, {"refresh", "Refresh dashboard"},
                {"reset", "Restore dashboard defaults"}, {"close", "Close"}, {"cancel", "Cancel"},
                {"confirm", "Restore defaults"}})
            if (label[0].equals(key)) return label[1];
        throw new IllegalArgumentException("Unknown dashboard setting: " + key);
    }

    public static String help(Object ui, String page) {
        if ("batch".equals(page))
            return "Enter any positive whole number. Large batches use more memory and take longer to load. Navigation cards are additional.";
        if ("sections".equals(page)) return "OK: toggle. Left/Right: move up/down.";
        if ("shortcuts".equals(page)) return "OK: remove. Left/Right: reorder.";
        if ("add".equals(page)) return "Select a native view to add.";
        if ("reset".equals(page)) return "Restore dashboard style, sections, views and shortcuts?";
        if ("views".equals(page)) {
            State state = state(component(ui));
            synchronized (state) {
                boolean gemstone = Boolean.TRUE.equals(component(ui).getRelatedContext().get("MiDashboardStandalone"));
                return state.phoenix.catalog.size() + (gemstone ? " visible views and flows" : " visible views")
                        + ", alphabetically sorted. "
                        + "OK: select. Sections: hide/reorder. Close to load.";
            }
        }
        State state = state(component(ui));
        synchronized (state) {
            return (state.phoenix.available ? "Phoenix fanart is available. " : "Phoenix fanart is unavailable or disabled. ")
                    + ("presentation".equals(page) ? "Select a style, then close settings to load it."
                    : "Choose dashboard style, sections and shortcuts.");
        }
    }

    public static String change(Object ui, String page, String key, Object model, int direction)
            throws Exception {
        if ("sections".equals(page)) {
            if (!sections(ui).contains(key)) throw new IllegalArgumentException("Unknown dashboard section: " + key);
            if (direction == 0) {
                boolean view = key.startsWith(PhoenixV51.PREFIX);
                List<String> enabled = view
                        ? parse(property(ui, "view_enabled", String.join("\n", selectedViews(ui))),
                                selectedViews(ui), Integer.MAX_VALUE)
                        : parse(property(ui, "enabled", DEFAULT_ENABLED), SECTIONS, 9);
                if (!enabled.remove(key)) enabled.add(key);
                property(ui, view ? "view_enabled" : "enabled", enabled);
            } else {
                List<String> order = sections(ui);
                move(order, key, direction);
                property(ui, "v24_order", order);
                order.retainAll(SECTIONS);
                property(ui, "order", order);
            }
        } else if ("presentation".equals(page)) {
            if (!Arrays.asList("standard", "fanart", "views").contains(key))
                throw new IllegalArgumentException("Unknown dashboard style: " + key);
            State state = state(component(ui));
            synchronized (state) {
                if (!"standard".equals(key) && !state.phoenix.available)
                    return "Phoenix must be installed with fanart enabled. Close settings to check again.";
                state.navigation.clear();
            }
            property(ui, "presentation", Collections.singletonList(key));
            invalidate(ui);
            return "Dashboard style saved. Close settings to load artwork and views.";
        } else if ("views".equals(page)) {
            if ("view-status".equals(key)) return "Close settings to load Phoenix views, then reopen this page.";
            List<String> selected = selectedViews(ui);
            List<String> order = sections(ui);
            List<String> enabled = enabled(ui);
            if (selected.remove(key)) {
                order.remove(key);
                enabled.remove(key);
            } else {
                if (!settings(ui, page, model).contains(key))
                    throw new IllegalArgumentException("Unavailable Phoenix view: " + key);
                selected.add(key);
                order.add(key);
                enabled.add(key);
            }
            property(ui, "views", selected);
            property(ui, "v24_order", order);
            enabled.removeAll(SECTIONS);
            property(ui, "view_enabled", enabled);
            State state = state(component(ui));
            synchronized (state) { state.navigation.remove(key.substring(PhoenixV51.PREFIX.length())); }
        } else if ("shortcuts".equals(page)) {
            List<String> selected = shortcuts(ui, model);
            if (direction == 0) selected.remove(key);
            else move(selected, key, direction);
            property(ui, "shortcuts", selected);
        } else if ("add".equals(page)) {
            List<String> selected = shortcuts(ui, model);
            if (selected.contains(key)) return "This shortcut is already selected.";
            if (selected.size() == 8) return "Eight shortcuts are selected. Remove one before adding another.";
            if (!choices(model).contains(key)) throw new IllegalArgumentException("Unavailable shortcut: " + key);
            selected.add(key);
            property(ui, "shortcuts", selected);
        } else throw new IllegalArgumentException("Unknown dashboard configuration page: " + page);
        invalidate(ui);
        return "";
    }

    public static void reset(Object ui) throws Exception {
        property(ui, "order", SECTIONS);
        property(ui, "enabled", Arrays.asList(DEFAULT_ENABLED.split("\n")));
        property(ui, "shortcuts", Collections.singletonList(UNSET));
        property(ui, "presentation", Collections.singletonList("standard"));
        property(ui, "views", Collections.emptyList());
        property(ui, "view_enabled", Collections.emptyList());
        property(ui, "v24_order", SECTIONS);
        property(ui, "items_per_batch", Collections.singletonList("12"));
        State state = state(component(ui));
        synchronized (state) { state.navigation.clear(); }
        invalidate(ui);
    }
}
