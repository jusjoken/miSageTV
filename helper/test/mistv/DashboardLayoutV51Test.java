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
        Method columns = layout.getMethod("columns", List.class, boolean.class, int.class, int.class);
        Method width = layout.getMethod("width", DashboardV51.Card.class, boolean.class, int.class, int.class);
        Method gap = layout.getMethod("gap", int.class);
        List<DashboardV51.Card> posters = new ArrayList<>();
        for (int i = 0; i < 20; i++) posters.add(card(true, "folder"));
        posters.add(card(false, "viewnext"));
        check(width.invoke(null, posters.get(20), true, 1200, 720)
                .equals(width.invoke(null, posters.get(0), true, 1200, 720)), "Navigation matches its shelf");
        check(width.invoke(null, posters.get(0), true, 800, 720)
                .equals(width.invoke(null, posters.get(0), true, 1900, 720)), "Card size ignores row width");
        check((Integer) columns.invoke(null, posters, true, 1900, 720)
                > (Integer) columns.invoke(null, posters, true, 800, 720), "Wider rows show more cards");
        List<DashboardV51.Card> mixed = new ArrayList<>(Arrays.asList(card(false, "media")));
        for (int i = 0; i < 7; i++) mixed.add(card(true, "media"));
        check(columns.invoke(null, mixed, true, 800, 1080).equals(3), "Mixed pages fit their widest window");
        for (int mask = 0; mask < 256; mask++) {
            List<DashboardV51.Card> cards = new ArrayList<>();
            for (int i = 0; i < 8; i++) cards.add(card((mask & (1 << i)) != 0, "media"));
            for (int available : new int[] {400, 800, 1400, 1900}) {
                for (int height : new int[] {450, 720, 1080}) {
                    int count = (Integer) columns.invoke(null, cards, mask != 0, available, height);
                    for (int start = 0; start + count <= cards.size(); start++) {
                        int occupied = (count - 1) * (Integer) gap.invoke(null, height);
                        for (int i = start; i < start + count; i++)
                            occupied += (Integer) width.invoke(null, cards.get(i), mask != 0, available, height);
                        check(count == 1 || occupied <= available, "Complete pages must fit, including final clamps");
                    }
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
