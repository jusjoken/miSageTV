package mistv;

import java.util.List;

public final class DashboardLayoutV50 {
    private static final float POSTER_WIDTH = 0.116f;
    private static final float LANDSCAPE_WIDTH = 0.31f;
    private static final float GAP = 0.008f;

    private DashboardLayoutV50() {}

    public static boolean portrait(DashboardV50.Card card, boolean posterRow) {
        String kind = DashboardV50.kind(card);
        return DashboardV50.poster(card) || posterRow && ("viewparent".equals(kind)
                || "viewprevious".equals(kind) || "viewnext".equals(kind));
    }

    public static float width(DashboardV50.Card card, boolean posterRow) {
        return portrait(card, posterRow) ? POSTER_WIDTH : LANDSCAPE_WIDTH;
    }

    public static int columns(List<DashboardV50.Card> cards) {
        boolean posters = false;
        for (DashboardV50.Card card : cards) posters |= DashboardV50.poster(card);
        int columns = 8;
        int left = 0;
        double occupied = 0;
        // Native end-page clamping counts items, not pixels. Every full logical
        // page must fit, including a final page starting inside a mixed row.
        for (int right = 0; right < cards.size(); right++) {
            occupied += width(cards.get(right), posters) + (right > left ? GAP : 0);
            while (occupied > 1.000001) {
                columns = Math.min(columns, right - left);
                occupied -= width(cards.get(left++), posters) + GAP;
            }
        }
        return columns;
    }
}
