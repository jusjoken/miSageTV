package mistv;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class DashboardLayoutV31Test {
    private static DashboardV24.Card card(boolean poster, String kind) {
        return new DashboardV24.Card(null, "", kind, "", "", 0, null, poster, "", "");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        List<DashboardV24.Card> posters = new ArrayList<>();
        for (int i = 0; i < 12; i++) posters.add(card(true, "folder"));
        posters.add(card(false, "viewnext"));
        check(DashboardLayoutV31.columns(posters) == 8,
                "A More navigation card must not turn a poster shelf into a landscape shelf");
        check(DashboardLayoutV31.width(posters.get(12), true)
                == DashboardLayoutV31.width(posters.get(0), true), "Navigation matches its shelf");
        check(DashboardLayoutV31.columns(Arrays.asList(card(false, "media"), card(false, "media"),
                card(false, "media"), card(false, "media"), card(false, "media"))) == 3,
                "Landscape cards need more width at the shared image height");
        List<DashboardV24.Card> mixed = Arrays.asList(card(false, "media"), card(true, "media"),
                card(false, "media"), card(false, "media"));
        check(DashboardLayoutV31.columns(mixed) == 3, "Mixed rows must have reachable trailing cards");
        check(DashboardLayoutV31.width(mixed.get(0), true)
                > 2.5 * DashboardLayoutV31.width(mixed.get(1), true), "Keep natural artwork shapes");
        for (int mask = 0; mask < 256; mask++) {
            List<DashboardV24.Card> cards = new ArrayList<>();
            for (int i = 0; i < 8; i++) cards.add(card((mask & (1 << i)) != 0, "media"));
            int columns = DashboardLayoutV31.columns(cards);
            for (int start = 0; start + columns <= cards.size(); start++) {
                double occupied = (columns - 1) * 0.008;
                for (int i = start; i < start + columns; i++)
                    occupied += DashboardLayoutV31.width(cards.get(i), true);
                check(occupied <= 1.000001, "A complete page must fit, including the final clamped page");
            }
        }
        check(DashboardLayoutV31.columns(new ArrayList<>()) == 8, "An empty loading row remains valid");
        System.out.println("PASS: poster/navigation, landscape, mixed and all 256 eight-card page patterns");
    }
}
