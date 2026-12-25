package mistv;

import java.io.File;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class DashboardLayoutV32Test {
    private static DashboardV24.Card card(boolean poster, String kind) {
        return new DashboardV24.Card(null, "", kind, "", "", 0, null, poster, "", "");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        try (URLClassLoader loader = new URLClassLoader(new URL[] {new File(args[0]).toURI().toURL()},
                DashboardV24.class.getClassLoader())) {
            Class<?> layout = Class.forName("mistv.DashboardLayoutV32", true, loader);
            check(layout.getClassLoader() != DashboardV24.class.getClassLoader(),
                    "The test must reproduce hot-loaded helper class-loader separation");
            Method columns = layout.getMethod("columns", List.class);
            Method width = layout.getMethod("width", DashboardV24.Card.class, boolean.class);
            List<DashboardV24.Card> posters = new ArrayList<>();
            for (int i = 0; i < 12; i++) posters.add(card(true, "folder"));
            posters.add(card(false, "viewnext"));
            check(columns.invoke(null, posters).equals(8), "More card preserves eight-poster paging");
            check(width.invoke(null, posters.get(12), true).equals(width.invoke(null, posters.get(0), true)),
                    "Navigation matches its shelf");
            List<DashboardV24.Card> mixed = Arrays.asList(card(false, "media"), card(true, "media"),
                    card(false, "media"), card(false, "media"));
            check(columns.invoke(null, mixed).equals(3), "Mixed trailing cards must remain reachable");
            for (int mask = 0; mask < 256; mask++) {
                List<DashboardV24.Card> cards = new ArrayList<>();
                for (int i = 0; i < 8; i++) cards.add(card((mask & (1 << i)) != 0, "media"));
                int count = (Integer) columns.invoke(null, cards);
                for (int start = 0; start + count <= cards.size(); start++) {
                    double occupied = (count - 1) * 0.008;
                    for (int i = start; i < start + count; i++)
                        occupied += (Float) width.invoke(null, cards.get(i), true);
                    check(occupied <= 1.000001, "Complete pages must fit, including final clamps");
                }
            }
            check(columns.invoke(null, new ArrayList<>()).equals(8), "Empty loading rows remain valid");
            System.out.println("PASS: isolated loader, poster/navigation, mixed and 256 page patterns");
        }
    }
}
