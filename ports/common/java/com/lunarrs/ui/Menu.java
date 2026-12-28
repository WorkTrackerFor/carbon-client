package com.lunarrs.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The module menu: category sidebar, search, a grid of module cards and a
 * settings page per module. Laid out in a 920x560 point panel.
 */
public final class Menu {
    public static final class Item {
        final String id, name, category;
        public Item(String id, String name, String category) {
            this.id = id;
            this.name = name;
            // older module lists use other names for two of the categories
            this.category = category.equals("Render") ? "Visual"
                    : category.equals("Performance") ? "Boost" : category;
        }
    }

    public static final class Slider {
        final String module, key, label;
        final double min, max, step, value;
        public Slider(String module, String key, String label, double min, double max, double step, double value) {
            this.module = module;
            this.key = key;
            this.label = label;
            this.min = min;
            this.max = max;
            this.step = step;
            this.value = value;
        }
    }

    public static final class Action {
        final String label;
        final boolean active;
        public Action(String label, boolean active) {
            this.label = label;
            this.active = active;
        }
    }

    public interface Host {
        /** Up to five sidebar buttons: four in a 2x2 block, then a wide one. */
        List<Action> actions();
        void action(int index);
        List<Item> items();
        boolean isOn(String id);
        void toggle(String id);
        List<Slider> sliders(String id);
        void set(String module, String key, double value);
        void save();
        /** false hides the layout button. */
        boolean canEditHud();
        void editHud();
    }

    private static final String[] CATS = { "All mods", "HUD", "Visual", "Player", "Boost" };
    private static final int W = 920, H = 560, SIDE = 200, COLS = 4, ROWS = 3;

    private final Host host;
    private int cat, scroll;
    private String search = "", open;
    private Slider drag;
    private float k;
    private int ox, oy;

    public Menu(Host host) { this.host = host; }

    private int p(float v) { return Math.round(v * k); }
    private int x(float v) { return ox + p(v); }
    private int y(float v) { return oy + p(v); }

    private boolean in(int mx, int my, float x, float y, float w, float h) {
        return mx >= x(x) && mx < x(x + w) && my >= y(y) && my < y(y + h);
    }

    private static float[] actionBox(int i) {
        return i < 4 ? new float[] { 14 + (i % 2) * 89, 310 + (i / 2) * 40, 83 } : new float[] { 14, 454, 172 };
    }

    private List<Item> shown() {
        List<Item> out = new ArrayList<Item>();
        String q = search.toLowerCase(Locale.ROOT);
        for (Item i : host.items()) {
            // a search looks in every category
            boolean hit = q.isEmpty()
                    ? cat == 0 || i.category.equals(CATS[cat])
                    : (i.name + " " + i.category).toLowerCase(Locale.ROOT).contains(q);
            if (hit) out.add(i);
        }
        return out;
    }

    private int maxScroll() { return Math.max(0, (shown().size() + COLS - 1) / COLS - ROWS); }

    private static float cardX(int slot) { return 218 + (slot % COLS) * 174; }
    private static float cardY(int slot) { return 68 + (slot / COLS) * 157; }

    public void draw(Canvas c, int screenW, int screenH, int mx, int my) {
        k = Math.min(screenW * 0.74f / W, screenH * 0.82f / H);
        ox = (screenW - p(W)) / 2;
        oy = (screenH - p(H)) / 2;
        scroll = Math.max(0, Math.min(scroll, maxScroll()));

        c.fill(0, 0, screenW, screenH, Theme.DIM);
        Draw.round(c, ox, oy, p(W), p(H), p(16), Theme.PANEL);
        Draw.round(c, ox, oy, p(SIDE), p(H), p(16), Theme.SIDE);
        c.fill(x(SIDE - 16), oy, x(SIDE), y(H), Theme.SIDE);

        Draw.text(c, "CARBON", x(22), y(33), 20 * k, true, Theme.ACCENT, p(3));
        for (int i = 0; i < CATS.length; i++) {
            float ry = 71 + i * 43;
            boolean sel = i == cat && search.isEmpty();
            if (sel) Draw.round(c, x(14), y(ry), p(172), p(37), p(8), Theme.ACCENT_SOFT);
            boolean hover = in(mx, my, 14, ry, 172, 37);
            Draw.text(c, CATS[i], x(26), y(ry + 18.5f), 14 * k, sel,
                    sel ? Theme.ACCENT : hover ? Theme.TEXT : Theme.MUTED);
        }
        List<Action> actions = host.actions();
        for (int i = 0; i < actions.size() && i < 5; i++) {
            Action a = actions.get(i);
            float[] b = actionBox(i);
            boolean hover = in(mx, my, b[0], b[1], b[2], 32);
            Draw.round(c, x(b[0]), y(b[1]), p(b[2]), p(32), p(7),
                    a.active ? Theme.ACCENT_SOFT : hover ? Theme.CARD_HOVER : Theme.CARD);
            Draw.centered(c, a.label, x(b[0] + b[2] / 2), y(b[1] + 16), 12 * k, a.active,
                    a.active ? Theme.ACCENT : Theme.MUTED, 0);
        }
        if (host.canEditHud()) {
            Draw.round(c, x(14), y(500), p(172), p(38), p(8), Theme.ACCENT);
            Draw.round(c, x(14) + 1, y(500) + 1, p(172) - 2, p(38) - 2, p(8) - 1,
                    in(mx, my, 14, 500, 172, 38) ? Theme.ACCENT_SOFT : Theme.SIDE);
            Draw.centered(c, "Edit HUD layout", x(100), y(519), 13.5f * k, false, Theme.ACCENT, 0);
        }

        Draw.round(c, x(218), y(18), p(684), p(36), p(8), Theme.CARD);
        Draw.text(c, search.isEmpty() ? "Search mods..." : search + "_", x(232), y(36), 13.5f * k, false,
                search.isEmpty() ? Theme.FAINT : Theme.TEXT);

        if (open != null) drawSettings(c, mx, my);
        else drawGrid(c, mx, my);
    }

    private void drawGrid(Canvas c, int mx, int my) {
        List<Item> list = shown();
        int first = scroll * COLS;
        for (int slot = 0; slot < COLS * ROWS && first + slot < list.size(); slot++) {
            Item item = list.get(first + slot);
            float cx = cardX(slot), cy = cardY(slot);
            boolean on = host.isOn(item.id), hover = in(mx, my, cx, cy, 162, 145);
            Draw.round(c, x(cx), y(cy), p(162), p(145), p(12), hover ? Theme.CARD_HOVER : Theme.CARD);
            Draw.round(c, x(cx + 60), y(cy + 14), p(42), p(42), p(10), Theme.ICON);
            Draw.centered(c, item.name.substring(0, 1).toUpperCase(Locale.ROOT), x(cx + 81), y(cy + 35),
                    20 * k, true, Theme.TEXT, 0);
            Draw.centered(c, item.name, x(cx + 81), y(cy + 72), 13 * k, true, Theme.TEXT, 0);
            Draw.centered(c, item.category, x(cx + 81), y(cy + 90), 11 * k, false, Theme.FAINT, 0);
            Draw.round(c, x(cx), y(cy + 115), p(162), y(cy + 145) - y(cy + 115), p(12),
                    on ? Theme.ACCENT : Theme.OFF, false, true);
            Draw.centered(c, on ? "ENABLED" : "DISABLED", x(cx + 81), y(cy + 130), 11 * k, true,
                    on ? Theme.INK : Theme.MUTED, p(1));
            if (!host.sliders(item.id).isEmpty()) {
                // three dots: this module has settings
                int dot = Math.max(2, p(4));
                for (int d = 0; d < 3; d++)
                    Draw.round(c, x(cx + 136) + d * (dot + 2), y(cy + 12), dot, dot, dot / 2,
                            in(mx, my, cx + 126, cy, 36, 28) ? Theme.ACCENT : Theme.FAINT);
            }
        }
        if (list.isEmpty())
            Draw.text(c, "No mods match", x(222), y(84), 13.5f * k, false, Theme.MUTED);
        if (maxScroll() > 0) {
            float track = 459, thumb = track * ROWS / (ROWS + maxScroll());
            Draw.round(c, x(909), y(68 + (track - thumb) * scroll / maxScroll()), Math.max(2, p(4)), p(thumb),
                    p(2), Theme.OFF);
        }
    }

    private void drawSettings(Canvas c, int mx, int my) {
        Draw.round(c, x(218), y(68), p(80), p(32), p(8),
                in(mx, my, 218, 68, 80, 32) ? Theme.CARD_HOVER : Theme.CARD);
        Draw.centered(c, "Back", x(258), y(84), 13 * k, true, Theme.TEXT, 0);
        for (Item i : host.items())
            if (i.id.equals(open)) Draw.text(c, i.name, x(314), y(84), 18 * k, true, Theme.TEXT);
        List<Slider> list = host.sliders(open);
        for (int n = 0; n < list.size() && n < 6; n++) {
            Slider s = list.get(n);
            float top = 116 + n * 68;
            Draw.round(c, x(218), y(top), p(684), p(58), p(10), Theme.CARD);
            Draw.text(c, s.label, x(234), y(top + 19), 13 * k, false, Theme.MUTED);
            String val = s.step >= 1 ? Long.toString(Math.round(s.value)) : String.format(Locale.ROOT, "%.2f", s.value);
            Draw.text(c, val, x(886) - Draw.width(val, 13 * k, true), y(top + 19), 13 * k, true, Theme.TEXT);
            float frac = (float) Math.max(0, Math.min(1, (s.value - s.min) / (s.max - s.min)));
            int h = Math.max(2, p(6));
            Draw.round(c, x(234), y(top + 38), p(652), h, h / 2, Theme.OFF);
            Draw.round(c, x(234), y(top + 38), p(652 * frac), h, h / 2, Theme.ACCENT);
            int knob = p(14);
            Draw.round(c, x(234 + 652 * frac) - knob / 2, y(top + 38) + h / 2 - knob / 2, knob, knob, knob / 2,
                    Theme.TEXT);
        }
    }

    public void click(int mx, int my, int button) {
        for (int i = 0; i < CATS.length; i++) {
            if (in(mx, my, 14, 71 + i * 43, 172, 37)) {
                cat = i;
                search = "";
                open = null;
                scroll = 0;
                return;
            }
        }
        for (int i = 0; i < host.actions().size() && i < 5; i++) {
            float[] b = actionBox(i);
            if (in(mx, my, b[0], b[1], b[2], 32)) {
                host.action(i);
                return;
            }
        }
        if (host.canEditHud() && in(mx, my, 14, 500, 172, 38)) {
            host.editHud();
            return;
        }
        if (open != null) {
            if (in(mx, my, 218, 68, 80, 32)) {
                open = null;
                return;
            }
            List<Slider> list = host.sliders(open);
            for (int n = 0; n < list.size() && n < 6; n++) {
                if (button == 0 && in(mx, my, 218, 116 + n * 68, 684, 58)) {
                    drag = list.get(n);
                    drag(mx);
                    return;
                }
            }
            return;
        }
        List<Item> list = shown();
        int first = scroll * COLS;
        for (int slot = 0; slot < COLS * ROWS && first + slot < list.size(); slot++) {
            float cx = cardX(slot), cy = cardY(slot);
            if (!in(mx, my, cx, cy, 162, 145)) continue;
            String id = list.get(first + slot).id;
            boolean dots = in(mx, my, cx + 126, cy, 36, 28);
            if (!host.sliders(id).isEmpty() && (button == 1 || dots)) open = id;
            else if (button == 0) {
                host.toggle(id);
                host.save();
            }
            return;
        }
    }

    public void drag(int mx) {
        if (drag == null) return;
        double frac = Math.max(0, Math.min(1, (mx - x(234)) / (double) p(652)));
        double v = drag.min + Math.round(frac * (drag.max - drag.min) / drag.step) * drag.step;
        host.set(drag.module, drag.key, Math.max(drag.min, Math.min(drag.max, v)));
    }

    public void release() {
        if (drag != null) host.save();
        drag = null;
    }

    public void scroll(double wheelUp) {
        if (wheelUp != 0) scroll = Math.max(0, Math.min(maxScroll(), scroll + (wheelUp > 0 ? -1 : 1)));
    }

    public void type(char ch) {
        if (ch < ' ' || ch > '~' || search.length() >= 30 || (search.isEmpty() && ch == ' ')) return;
        search += ch;
        open = null;
        scroll = 0;
    }

    public void backspace() {
        if (!search.isEmpty()) search = search.substring(0, search.length() - 1);
        scroll = 0;
    }

    /** true if Esc was used up (cleared the search or left settings). */
    public boolean escape() {
        if (open != null) open = null;
        else if (!search.isEmpty()) search = "";
        else return false;
        return true;
    }
}
