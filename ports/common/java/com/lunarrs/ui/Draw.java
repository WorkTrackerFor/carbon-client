package com.lunarrs.ui;

/** Rounded rectangles and Inter text on top of {@link Canvas}. */
public final class Draw {
    private Draw() {}

    public static void round(Canvas c, int x, int y, int w, int h, int r, int color) {
        round(c, x, y, w, h, r, color, true, true);
    }

    public static void round(Canvas c, int x, int y, int w, int h, int r, int color,
                             boolean top, boolean bottom) {
        r = Math.min(Math.min(r, Atlas.MAXR), Math.min(w, h) / 2);
        if (r <= 0) {
            c.fill(x, y, x + w, y + h, color);
            return;
        }
        int rt = top ? r : 0, rb = bottom ? r : 0;
        c.fill(x, y + rt, x + w, y + h - rb, color);
        int u = Atlas.CORNERS[r - 1][0], v = Atlas.CORNERS[r - 1][1];
        if (top) {
            c.fill(x + r, y, x + w - r, y + r, color);
            c.image(x, y, u, v, r, r, color);
            c.image(x + w - r, y, u + r, v, r, r, color);
        }
        if (bottom) {
            c.fill(x + r, y + h - r, x + w - r, y + h, color);
            c.image(x, y + h - r, u, v + r, r, r, color);
            c.image(x + w - r, y + h - r, u + r, v + r, r, r, color);
        }
    }

    /** Index of the pre-rendered size closest to px. */
    private static int size(float px) {
        int best = 0;
        for (int i = 1; i < Atlas.SIZES.length; i++)
            if (Math.abs(Atlas.SIZES[i] - px) < Math.abs(Atlas.SIZES[best] - px)) best = i;
        return best;
    }

    public static int height(float px) { return Atlas.HEIGHTS[size(px)]; }

    public static int width(String s, float px, boolean bold, int spacing) {
        int face = (bold ? Atlas.SIZES.length : 0) + size(px), w = 0;
        for (int i = 0; i < s.length(); i++) w += Atlas.glyph(face, index(s.charAt(i)))[3] + spacing;
        return s.isEmpty() ? 0 : w - spacing;
    }

    public static int width(String s, float px, boolean bold) { return width(s, px, bold, 0); }

    private static int index(char ch) { return ch >= 32 && ch < 127 ? ch - 32 : '?' - 32; }

    /** Text whose line box is centred on midY. Returns the width drawn. */
    public static int text(Canvas c, String s, int x, int midY, float px, boolean bold, int color, int spacing) {
        int size = size(px), face = (bold ? Atlas.SIZES.length : 0) + size, h = Atlas.HEIGHTS[size];
        int pen = x, y = midY - h / 2;
        for (int i = 0; i < s.length(); i++) {
            int[] g = Atlas.glyph(face, index(s.charAt(i)));
            if (s.charAt(i) != ' ') c.image(pen - 1, y, g[0], g[1], g[2], h, color);
            pen += g[3] + spacing;
        }
        return s.isEmpty() ? 0 : pen - x - spacing;
    }

    public static int text(Canvas c, String s, int x, int midY, float px, boolean bold, int color) {
        return text(c, s, x, midY, px, bold, color, 0);
    }

    public static void centered(Canvas c, String s, int cx, int midY, float px, boolean bold, int color, int spacing) {
        text(c, s, cx - width(s, px, bold, spacing) / 2, midY, px, bold, color, spacing);
    }
}
