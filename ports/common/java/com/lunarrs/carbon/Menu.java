package com.lunarrs.carbon;

import java.util.ArrayList;
import java.util.List;

/** The Carbon module menu: category rail, two columns of cards with switches. */
public final class Menu {
    private static final String[] CATEGORIES = { "All", "HUD", "Visual", "Player" };
    private static final int TOP = 30, RAIL = 78, CARD_H = 32, GAP = 5;

    private final boolean legacy;
    private final String version;
    private String category = "All";
    private int scroll;
    private int width, height;

    public Menu(boolean legacy, String version) {
        this.legacy = legacy;
        this.version = version;
    }

    private int panelW() { return Math.min(460, width - 12); }
    private int panelH() { return Math.min(290, height - 12); }
    private int px() { return (width - panelW()) / 2; }
    private int py() { return (height - panelH()) / 2; }
    private int listX() { return px() + RAIL + 8; }
    private int listY() { return py() + TOP + 6; }
    private int cardW() { return (panelW() - RAIL - 16 - GAP) / 2; }
    private int visibleRows() { return Math.max(1, (panelH() - TOP - 12 + GAP) / (CARD_H + GAP)); }

    private List<Modules.Module> shown() {
        List<Modules.Module> out = new ArrayList<Modules.Module>();
        for (Modules.Module m : Modules.ALL) {
            if (m.legacyOnly && !legacy) continue;
            if (category.equals("All") || m.category.equals(category)) out.add(m);
        }
        return out;
    }

    private int maxScroll() {
        return Math.max(0, (shown().size() + 1) / 2 - visibleRows());
    }

    private static boolean inside(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    /** Card index under the mouse, or -1. */
    private int cardAt(int mx, int my) {
        int size = shown().size();
        for (int i = scroll * 2; i < Math.min(size, (scroll + visibleRows()) * 2); i++) {
            if (inside(mx, my, cardX(i), cardY(i), cardW(), CARD_H)) return i;
        }
        return -1;
    }

    private int cardX(int i) { return listX() + (i % 2) * (cardW() + GAP); }
    private int cardY(int i) { return listY() + (i / 2 - scroll) * (CARD_H + GAP); }

    private static String fit(Painter p, String s, int max) {
        if (p.width(s) <= max) return s;
        while (s.length() > 1 && p.width(s + "..") > max) s = s.substring(0, s.length() - 1);
        return s + "..";
    }

    public void draw(Painter p, int screenW, int screenH, int mx, int my) {
        width = screenW;
        height = screenH;
        scroll = Math.min(scroll, maxScroll());
        Config cfg = Config.CURRENT;
        int x = px(), y = py(), w = panelW(), h = panelH();

        p.fill(0, 0, width, height, Theme.DIM);
        p.fill(x, y, x + w, y + h, Theme.PANEL);
        p.fill(x, y, x + w, y + 1, Theme.ACCENT);
        p.fill(x, y + TOP, x + w, y + TOP + 1, Theme.HAIR);
        p.fill(x + RAIL, y + TOP, x + RAIL + 1, y + h, Theme.HAIR);

        diamond(p, x + 15, y + 15, 6);
        p.text("CARBON", x + 27, y + 11, Theme.TEXT);
        p.text(version, x + w - 10 - p.width(version), y + 11, Theme.MUTED);

        for (int i = 0; i < CATEGORIES.length; i++) {
            int cy = listY() + i * 18;
            boolean selected = CATEGORIES[i].equals(category);
            if (selected || inside(mx, my, x + 6, cy, RAIL - 12, 16))
                p.fill(x + 6, cy, x + RAIL - 6, cy + 16, selected ? Theme.CARD_HOV : Theme.CARD);
            if (selected) p.fill(x + 6, cy + 3, x + 8, cy + 13, Theme.ACCENT);
            p.text(CATEGORIES[i], x + 14, cy + 4, selected ? Theme.TEXT : Theme.MUTED);
        }

        List<Modules.Module> list = shown();
        int hovered = cardAt(mx, my);
        for (int i = scroll * 2; i < Math.min(list.size(), (scroll + visibleRows()) * 2); i++) {
            Modules.Module m = list.get(i);
            boolean on = cfg.on(m.id);
            int cx = cardX(i), cy = cardY(i), cw = cardW();
            p.fill(cx, cy, cx + cw, cy + CARD_H, i == hovered ? Theme.CARD_HOV : Theme.CARD);
            if (on) p.fill(cx, cy, cx + 2, cy + CARD_H, Theme.ACCENT);
            p.text(fit(p, m.label, cw - 42), cx + 8, cy + 7, on ? Theme.TEXT : Theme.MUTED);
            p.text(fit(p, m.description, cw - 42), cx + 8, cy + 19, Theme.FAINT);
            int tx = cx + cw - 28, ty = cy + 10;
            p.fill(tx, ty, tx + 22, ty + 12, on ? Theme.ACCENT : Theme.TRACK_OFF);
            int knob = tx + (on ? 12 : 2);
            p.fill(knob, ty + 2, knob + 8, ty + 10, on ? Theme.ACCENT_INK : Theme.MUTED);
        }
        if (maxScroll() > 0) {
            int view = panelH() - TOP - 12;
            int rows = visibleRows() + maxScroll();
            int thumb = view * visibleRows() / rows;
            int ty = listY() + (view - thumb) * scroll / maxScroll();
            p.fill(x + w - 4, ty, x + w - 2, ty + thumb, Theme.MUTED);
        }
    }

    private static void diamond(Painter p, int cx, int cy, int r) {
        for (int dy = -r; dy <= r; dy++) {
            int half = r - Math.abs(dy);
            p.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, Theme.ACCENT);
        }
    }

    public void click(int mx, int my) {
        for (int i = 0; i < CATEGORIES.length; i++) {
            if (inside(mx, my, px() + 6, listY() + i * 18, RAIL - 12, 16)) {
                category = CATEGORIES[i];
                scroll = 0;
                return;
            }
        }
        int card = cardAt(mx, my);
        if (card >= 0) Config.CURRENT.toggle(shown().get(card).id);
    }

    /** Positive = wheel up. */
    public void scroll(double amount) {
        if (amount == 0) return;
        scroll = Math.max(0, Math.min(maxScroll(), scroll + (amount > 0 ? -1 : 1)));
    }
}
