package com.lunarrs.glide.gui;

import net.minecraft.client.gui.DrawContext;

/** Carbon drawing primitives built from DrawContext fills: no textures, and
 *  the corner curves are computed once instead of every frame. */
public final class CarbonTheme {
    // Jett restyle + glass pass: matte black, see-through panels, teal accent.
    public static final int PANEL = 0x9E0A0B0D;
    public static final int RAIL = 0xC008090B;
    public static final int CARD = 0xB013151A;
    public static final int CARD_HOV = 0xB81B1F27;
    public static final int HAIR = 0x26FFFFFF;
    public static final int TEXT = 0xFFE8ECF2;
    public static final int MUTED = 0xFF8A93A1;
    public static final int FAINT = 0xFF5E6675;
    public static final int ACCENT = 0xFF3EE6C4;
    public static final int ACCENT_HOV = 0xFF5CFFDD;
    public static final int ACCENT_INK = 0xFF062019;
    public static final int TRACK_OFF = 0xFF22262E;

    private static final int MAX_R = 16;
    /** INSET[r][row] = pixels cut from each end of that corner row. */
    private static final int[][] INSET = new int[MAX_R + 1][];
    static {
        for (int r = 0; r <= MAX_R; r++) {
            INSET[r] = new int[r];
            for (int i = 0; i < r; i++) {
                double dy = r - i - 0.5;
                INSET[r][i] = r - (int) Math.round(Math.sqrt(r * r - dy * dy));
            }
        }
    }

    private CarbonTheme() {}

    private static int radius(int w, int h, int r) {
        return 0; // Jett restyle: everything square
    }

    public static void roundRect(DrawContext ctx, int x, int y, int w, int h, int r, int color) {
        r = radius(w, h, r);
        ctx.fill(x, y + r, x + w, y + h - r, color);
        int[] inset = INSET[r];
        for (int i = 0; i < r; ) {
            // rows with the same inset share one fill
            int j = i + 1;
            while (j < r && inset[j] == inset[i]) j++;
            ctx.fill(x + inset[i], y + i, x + w - inset[i], y + j, color);
            ctx.fill(x + inset[i], y + h - j, x + w - inset[i], y + h - i, color);
            i = j;
        }
    }

    /** 1px rounded outline. */
    public static void roundBorder(DrawContext ctx, int x, int y, int w, int h, int r, int color) {
        r = radius(w, h, r);
        if (r == 0) {
            ctx.fill(x, y, x + w, y + 1, color);
            ctx.fill(x, y + h - 1, x + w, y + h, color);
            ctx.fill(x, y + 1, x + 1, y + h - 1, color);
            ctx.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
            return;
        }
        int[] inset = INSET[r];
        ctx.fill(x + inset[0], y, x + w - inset[0], y + 1, color);
        ctx.fill(x + inset[0], y + h - 1, x + w - inset[0], y + h, color);
        for (int i = 1; i < r; i++) {
            int from = inset[i], to = Math.max(from + 1, inset[i - 1]);
            ctx.fill(x + from, y + i, x + to, y + i + 1, color);
            ctx.fill(x + w - to, y + i, x + w - from, y + i + 1, color);
            ctx.fill(x + from, y + h - 1 - i, x + to, y + h - i, color);
            ctx.fill(x + w - to, y + h - 1 - i, x + w - from, y + h - i, color);
        }
        ctx.fill(x, y + r, x + 1, y + h - r, color);
        ctx.fill(x + w - 1, y + r, x + w, y + h - r, color);
    }

    /** Pill switch, 22x12. */
    public static void toggle(DrawContext ctx, int x, int y, boolean on) {
        roundRect(ctx, x, y, 22, 12, 6, on ? ACCENT : TRACK_OFF);
        roundRect(ctx, x + (on ? 12 : 2), y + 2, 8, 8, 4, on ? ACCENT_INK : 0xFF8B94A3);
    }

    /** Three little sliders, 9x9: the "settings" mark. */
    public static void slidersIcon(DrawContext ctx, int x, int y, int color) {
        for (int i = 0; i < 3; i++) {
            int ly = y + 1 + i * 3;
            ctx.fill(x, ly, x + 9, ly + 1, color);
            int k = x + (i == 1 ? 6 : 2);
            ctx.fill(k, ly - 1, k + 2, ly + 2, color);
        }
    }

    /** Pointy-top hexagon centred on (cx, cy). */
    public static void hex(DrawContext ctx, int cx, int cy, int r, int color) {
        int half = Math.round(r * 0.866f);
        for (int dy = -r; dy < r; dy++) {
            float a = Math.abs(dy + 0.5f);
            int w = a <= r / 2f ? half : Math.round(half * (r - a) / (r / 2f));
            if (w > 0) ctx.fill(cx - w, cy + dy, cx + w, cy + dy + 1, color);
        }
    }

    /** Pointy-top diamond centred on (cx, cy). */
    public static void diamond(DrawContext ctx, int cx, int cy, int r, int color) {
        for (int dy = -r; dy < r; dy++) {
            int w = Math.round(r - Math.abs(dy + 0.5f));
            if (w > 0) ctx.fill(cx - w, cy + dy, cx + w, cy + dy + 1, color);
        }
    }

    /** Hexagonal half-width at vertical offset ay for circumradius rr (pointy-top). */
    private static double hexHalf(double ay, double rr) {
        if (rr <= 0 || ay >= rr) return 0;
        double k = Math.sqrt(3.0) / 2.0;
        return ay <= rr / 2.0 ? k * rr : 2.0 * k * (rr - ay);
    }

    /** The Jett mark: hexagonal (carbon/benzene) ring with a diamond core at the center. Extent = r. */
    public static void logo(DrawContext ctx, int cx, int cy, int r, int color) {
        int t = Math.max(1, r / 4);
        double r2 = r - t;
        for (int dy = -r; dy < r; dy++) {
            double ay = Math.abs(dy + 0.5);
            double wo = hexHalf(ay, r);
            double wi = hexHalf(ay, r2);
            if (wo <= 0) continue;
            int x0l = (int) Math.ceil(cx - wo), x1l = (int) Math.floor(cx - wi);
            if (x1l >= x0l) ctx.fill(x0l, cy + dy, x1l + 1, cy + dy + 1, color);
            int x0r = (int) Math.ceil(cx + wi), x1r = (int) Math.floor(cx + wo);
            if (x1r >= x0r) ctx.fill(x0r, cy + dy, x1r + 1, cy + dy + 1, color);
        }
        diamond(ctx, cx, cy, Math.max(1, r / 3), color);  // diamond core
    }

    /** Legacy 4-arg mark: accent-colored logo (menu / loading / modules header). */
    public static void logo(DrawContext ctx, int cx, int cy, int r) {
        logo(ctx, cx, cy, r, ACCENT);
    }

    public static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
