package mistv;

import java.util.ArrayList;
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
        if ("pagepad".equals(DashboardV51.kind(card))) return 0;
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
        return Math.max(1, Math.min(20, (available + gap) / (minimum + gap)));
    }

    public static List<DashboardV51.Card> pageCards(List<DashboardV51.Card> cards, boolean posterRow,
            int available, int height) {
        if (cards.isEmpty() || available <= 0 || height <= 0) return cards;
        int columns = columns(cards, posterRow, available, height);
        int count = 0;
        long occupied = 0;
        for (int i = cards.size() - 1; i >= 0 && count < columns; i--) {
            long next = occupied + width(cards.get(i), posterRow, available, height) + (count > 0 ? gap(height) : 0);
            if (next > available) break;
            occupied = next;
            count++;
        }
        List<DashboardV51.Card> padded = new ArrayList<>(cards);
        // SageTV clamps the last scroll position by item count, not card width.
        for (int i = count; i < columns; i++)
            padded.add(new DashboardV51.Card(null, "pagepad:" + i, "pagepad", "", "", 0));
        return padded;
    }

    public static DashboardV51.Card pageTarget(List<DashboardV51.Card> cards, boolean posterRow,
            int available, int height, int scrollIndex, boolean forward) {
        if (cards.isEmpty() || available <= 0 || height <= 0) return null;
        int start = Math.max(0, Math.min(cards.size() - 1, scrollIndex - 1));
        int direction = forward ? 1 : -1;
        int index = forward ? start : start - 1;
        int count = 0;
        long occupied = 0;
        int columns = columns(cards, posterRow, available, height);
        while (index >= 0 && index < cards.size() && count < columns) {
            long next = occupied + width(cards.get(index), posterRow, available, height)
                    + (count > 0 ? gap(height) : 0);
            if (next > available) break;
            occupied = next;
            count++;
            index += direction;
        }
        if (forward) {
            if (index >= cards.size()) return null;
            return cards.get(index);
        }
        return count == 0 ? null : cards.get(index + 1);
    }
}
