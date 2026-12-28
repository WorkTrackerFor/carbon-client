package com.lunarrs.ui;

/** HUD widgets. Sizes are in points; k converts points to screen pixels. */
public final class Hud {
    private Hud() {}

    public static final int ROW = 26, PAD = 10, KEYS_W = 122, ICON = 34;
    private static final float VALUE = 14, LABEL = 11.5f;

    private static int p(float v, float k) { return Math.round(v * k); }

    /** Width in points of one "value label" line. */
    public static int lineWidth(String value, String label) {
        // measured at 2x so the result barely depends on the final scale
        int w = Draw.width(value, VALUE * 2, true);
        if (!label.isEmpty()) w += (value.isEmpty() ? 0 : 10) + Draw.width(label, LABEL * 2, false);
        return (w + 1) / 2;
    }

    public static void panel(Canvas c, int x, int y, int w, int h, float k, int color) {
        Draw.round(c, x, y, p(w, k), p(h, k), p(8, k), color);
    }

    /** One line of text, vertically centred on midY (pixels). */
    public static void line(Canvas c, int x, int midY, float k, String value, String label, int color) {
        int w = Draw.text(c, value, x, midY, VALUE * k, true, color);
        if (!label.isEmpty())
            Draw.text(c, label.trim(), x + w + (value.isEmpty() ? 0 : p(5, k)), midY, LABEL * k, false, Theme.MUTED);
    }

    /** Stacked "value label" cards from (x, y) down. Returns the next free y. */
    public static int stack(Canvas c, int x, int y, float k, java.util.List<String[]> lines) {
        for (String[] l : lines) {
            panel(c, x, y, lineWidth(l[0], l[1]) + PAD * 2, ROW, k, Theme.HUD);
            line(c, x + p(PAD, k), y + p(ROW / 2f, k), k, l[0], l[1], Theme.TEXT);
            y += p(ROW + 4, k);
        }
        return y;
    }

    public static int keysHeight(boolean mouse) { return mouse ? 148 : 104; }

    /** down: W, A, S, D, space, left mouse, right mouse. */
    public static void keystrokes(Canvas c, int x, int y, float k, boolean[] down,
                                  int leftCps, int rightCps, boolean mouse) {
        key(c, x + p(42, k), y, p(38, k), p(38, k), k, "W", down[0]);
        key(c, x, y + p(42, k), p(38, k), p(38, k), k, "A", down[1]);
        key(c, x + p(42, k), y + p(42, k), p(38, k), p(38, k), k, "S", down[2]);
        key(c, x + p(84, k), y + p(42, k), p(38, k), p(38, k), k, "D", down[3]);
        int sy = y + p(84, k);
        if (mouse) {
            button(c, x, sy, k, "LMB", leftCps, down[5]);
            button(c, x + p(63, k), sy, k, "RMB", rightCps, down[6]);
            sy += p(44, k);
        }
        Draw.round(c, x, sy, p(122, k), p(20, k), p(6, k), down[4] ? Theme.ACCENT : Theme.HUD);
        Draw.round(c, x + p(41, k), sy + p(9, k), p(40, k), Math.max(1, p(3, k)), 1,
                down[4] ? Theme.INK : Theme.TEXT);
    }

    private static void key(Canvas c, int x, int y, int w, int h, float k, String name, boolean down) {
        Draw.round(c, x, y, w, h, p(8, k), down ? Theme.ACCENT : Theme.HUD);
        Draw.centered(c, name, x + w / 2, y + h / 2, 15 * k, true, down ? Theme.INK : Theme.TEXT, 0);
    }

    private static void button(Canvas c, int x, int y, float k, String name, int cps, boolean down) {
        int w = p(59, k);
        Draw.round(c, x, y, w, p(40, k), p(8, k), down ? Theme.ACCENT : Theme.HUD);
        Draw.centered(c, name, x + w / 2, y + p(14, k), 12.5f * k, true, down ? Theme.INK : Theme.TEXT, 0);
        Draw.centered(c, cps + " CPS", x + w / 2, y + p(29, k), 10 * k, false, down ? Theme.INK : Theme.MUTED, 0);
    }
}
