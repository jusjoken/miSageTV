package mistv;

import java.io.File;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class DashboardLayoutV51Test {
    private static DashboardV51.Card card(boolean poster, String kind) {
        return new DashboardV51.Card(null, "", kind, "", "", 0, null, poster, "", "");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            verify(Class.forName("mistv.DashboardLayoutV51"));
            return;
        }
        try (URLClassLoader loader = new URLClassLoader(new URL[] {new File(args[0]).toURI().toURL()},
                DashboardV51.class.getClassLoader())) {
            Class<?> layout = Class.forName("mistv.DashboardLayoutV51", true, loader);
            check(layout.getClassLoader() != DashboardV51.class.getClassLoader(),
                    "The test must reproduce hot-loaded helper class-loader separation");
            verify(layout);
        }
    }

    private static void verify(Class<?> layout) throws Exception {
        DashboardV51.Card oneLine = new DashboardV51.Card(null, "one", "folder", "One", "", 0, null, true, "", "");
        DashboardV51.Card twoLine = new DashboardV51.Card(null, "two", "unsupported", "Two",
                "Not a native SageTV item", 0, null, true, "", "");
        check(!DashboardV51.hasSecondLine(Arrays.asList(oneLine), "videos")
                && DashboardV51.hasSecondLine(Arrays.asList(oneLine, twoLine), "videos")
                && !DashboardV51.hasSecondLine(Arrays.asList(twoLine), "continue"),
                "Only shelves with visible subtitles reserve a second line");
        Method columns = layout.getMethod("columns", List.class, boolean.class, int.class, int.class);
        Method width = layout.getMethod("width", DashboardV51.Card.class, boolean.class, int.class, int.class);
        Method gap = layout.getMethod("gap", int.class);
        Method pageCards = layout.getMethod("pageCards", List.class, boolean.class, int.class, int.class);
        Method pageTarget = layout.getMethod("pageTarget", List.class, boolean.class,
                int.class, int.class, int.class, boolean.class);
        List<DashboardV51.Card> posters = new ArrayList<>();
        for (int i = 0; i < 20; i++) posters.add(card(true, "folder"));
        posters.add(card(false, "viewnext"));
        check(width.invoke(null, posters.get(20), true, 1200, 720)
                .equals(width.invoke(null, posters.get(0), true, 1200, 720)), "Navigation matches its shelf");
        check(width.invoke(null, posters.get(0), true, 800, 720)
                .equals(width.invoke(null, posters.get(0), true, 1900, 720)), "Card size ignores row width");
        check((Integer) columns.invoke(null, posters, true, 1900, 720)
                > (Integer) columns.invoke(null, posters, true, 800, 720), "Wider rows show more cards");
        List<DashboardV51.Card> mixed = new ArrayList<>();
        for (int i = 0; i < 4; i++) mixed.add(card(true, "media"));
        for (int i = 0; i < 8; i++) mixed.add(card(false, "media"));
        check(columns.invoke(null, mixed, true, 964, 710).equals(7),
                "A later wide card must not limit the initial poster page");
        check(pageTarget.invoke(null, mixed, true, 964, 710, 1, true) == mixed.get(5),
                "Page right starts at the first card that did not fit");
        check(pageTarget.invoke(null, mixed, true, 964, 710, 6, false) == mixed.get(0),
                "Page left includes the preceding cards without skipping");
        List<DashboardV51.Card> many = new ArrayList<>();
        for (int i = 0; i < 30; i++) many.add(card(true, "media"));
        check(pageTarget.invoke(null, many, true, 4000, 100, 1, true) == many.get(20),
                "Page right respects the table's maximum rendered columns");
        for (int mask = 0; mask < 256; mask++) {
            List<DashboardV51.Card> cards = new ArrayList<>();
            for (int i = 0; i < 8; i++) cards.add(card((mask & (1 << i)) != 0, "media"));
            for (int available : new int[] {400, 800, 1400, 1900}) {
                for (int height : new int[] {450, 720, 1080}) {
                    int count = (Integer) columns.invoke(null, cards, mask != 0, available, height);
                    List<?> padded = (List<?>) pageCards.invoke(null, cards, mask != 0, available, height);
                    int lastStart = Math.max(0, padded.size() - count);
                    int occupied = Math.max(0, cards.size() - lastStart - 1) * (Integer) gap.invoke(null, height);
                    for (int i = lastStart; i < cards.size(); i++)
                        occupied += (Integer) width.invoke(null, cards.get(i), mask != 0, available, height);
                    check(occupied <= available, "Final page must show every remaining real card");
                    if (lastStart > 0) {
                        int previous = occupied + (Integer) gap.invoke(null, height)
                                + (Integer) width.invoke(null, cards.get(lastStart - 1), mask != 0, available, height);
                        check(previous > available, "Final page must not scroll past cards that fit");
                    }
                    for (int start = 0; start < cards.size(); start++) {
                        int end = start;
                        int pageWidth = 0;
                        while (end < cards.size()) {
                            int next = pageWidth + (end > start ? (Integer) gap.invoke(null, height) : 0)
                                    + (Integer) width.invoke(null, cards.get(end), mask != 0, available, height);
                            if (next > available) break;
                            pageWidth = next;
                            end++;
                        }
                        Object target = pageTarget.invoke(null, cards, mask != 0, available, height, start + 1, true);
                        check(target == (end == cards.size() ? null : cards.get(end)),
                                "Page right must not skip the first card outside the current page");
                    }
                    check(cards.size() == 8 && padded.size() >= cards.size(), "Paging must not mutate source cards");
                }
            }
        }
        check(columns.invoke(null, new ArrayList<>(), false, 0, 0).equals(1), "Unmeasured rows stay valid");
        Method artWidth = layout.getMethod("artWidth", DashboardV51.Card.class, boolean.class,
                int.class, int.class, int.class);
        Method artHeight = layout.getMethod("artHeight", DashboardV51.Card.class, boolean.class,
                int.class, int.class, int.class);
        check(artWidth.invoke(null, posters.get(0), true, 0, 0, 1000).equals(175)
                && artWidth.invoke(null, posters.get(0), true, 400, 600, 1000).equals(175),
                "Artwork keeps its preferred size");
        check((Integer) artHeight.invoke(null, posters.get(0), true, 400, 200, 1000) <= 160
                && (Integer) artWidth.invoke(null, posters.get(20), false, 100, 600, 1000) <= 97,
                "Artwork shrinks to a small card");
        System.out.println("PASS: fixed card sizes, responsive columns and 256 page patterns");
    }
}
