package mistv;

import java.util.List;

public final class DashboardLayoutV51 {
    // Fractions of the UI height, so cards keep their size and only the count per row changes.
    private static final float POSTER_WIDTH = 0.185f;
    private static final float LANDSCAPE_WIDTH = 0.34f;
    private static final float GAP = 0.01f;

    private DashboardLayoutV51() {}

    public static int gap(int height) {
        return Math.max(0, Math.round(GAP * height));
    }

    public static boolean portrait(DashboardV51.Card card, boolean posterRow) {
        String kind = DashboardV51.kind(card);
        return DashboardV51.poster(card) || posterRow && ("viewparent".equals(kind)
                || "viewprevious".equals(kind) || "viewnext".equals(kind));
    }

    public static int width(DashboardV51.Card card, boolean posterRow, int available, int height) {
        int preferred = Math.max(1, Math.round(
                (portrait(card, posterRow) ? POSTER_WIDTH : LANDSCAPE_WIDTH) * height));
        return Math.min(Math.max(1, available), preferred);
    }

    /** Artwork keeps its preferred size unless the measured card is too small for it. */
    public static int artWidth(DashboardV51.Card card, boolean posterRow, int cardWidth, int cardHeight,
            int height) {
        boolean portrait = portrait(card, posterRow);
        float preferred = (portrait ? 0.175f : 0.33f) * height;
        if (cardWidth > 0 && cardHeight > 0) {
            preferred = Math.min(preferred,
                    Math.min(0.97f * cardWidth, 0.80f * cardHeight * ratio(portrait)));
        }
        return Math.round(preferred);
    }

    public static int artHeight(DashboardV51.Card card, boolean posterRow, int cardWidth, int cardHeight,
            int height) {
        return Math.round(artWidth(card, posterRow, cardWidth, cardHeight, height)
                / ratio(portrait(card, posterRow)));
    }

    private static float ratio(boolean portrait) {
        return portrait ? 0.667f : 16f / 9f;
    }

    public static int columns(List<DashboardV51.Card> cards, boolean posterRow, int available, int height) {
        if (available <= 0 || height <= 0) return 1;
        int gap = gap(height);
        int minimum = Math.max(1, Math.round(POSTER_WIDTH * height));
        int columns = Math.max(1, Math.min(20, (available + gap) / (minimum + gap)));
        int left = 0;
        long occupied = 0;
        // Native end-page clamping counts items, not pixels. Every full logical
        // page must fit, including a final page starting inside a mixed row.
        for (int right = 0; right < cards.size(); right++) {
            occupied += width(cards.get(right), posterRow, available, height) + (right > left ? gap : 0);
            while (occupied > available) {
                columns = Math.min(columns, right - left);
                occupied -= width(cards.get(left++), posterRow, available, height) + gap;
            }
        }
        return Math.max(1, columns);
    }
}
