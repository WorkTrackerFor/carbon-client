package com.lunarrs.carbon;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The Carbon module menu: category rail with presets, search box, two columns
 * of module cards with switches and a tuning strip with draggable sliders.
 * Java 8 compatible: shared by the 1.8.9 and 26.3 ports.
 */
public final class Menu {
    private static final String[] PRESETS = { "PvP", "FPS", "Clean", "Streamer" };
    private static final String[] PRESET_IDS = { "pvp", "fps", "clean", "streamer" };
    private static final int TOP = 30, CARD_H = 32, GAP = 5, FOOT = 58;

    /** One numeric setting shown as a slider in the tuning strip. */
    private static final class Tune {
        final String module, key, label;
        final double min, max, step, def;
        Tune(String module, String key, String label, double min, double max, double step, double def) {
            this.module = module;
            this.key = key;
            this.label = label;
            this.min = min;
            this.max = max;
            this.step = step;
            this.def = def;
        }
    }

    private static final Map<String, Tune[]> TUNE = new HashMap<String, Tune[]>();
    static {
        TUNE.put("cps", new Tune[] {
            new Tune("cps", "window", "Click window", 0.5, 5, 0.5, 1) });
        TUNE.put("damageTint", new Tune[] {
            new Tune("damageTint", "threshold", "HP threshold", 1, 20, 1, 6),
            new Tune("damageTint", "intensity", "Intensity", 0, 1, 0.05, 0.6) });
        TUNE.put("saturation", new Tune[] {
            new Tune("saturation", "value", "Saturation", 0, 2, 0.05, 1.2) });
        TUNE.put("carbonLite", new Tune[] {
            new Tune("carbonLite", "saturation", "Saturation", 0.5, 2, 0.01, 1.12),
            new Tune("carbonLite", "contrast", "Contrast", 0.5, 2, 0.01, 1.06),
            new Tune("carbonLite", "vignette", "Vignette", 0, 0.6, 0.01, 0.14) });
        TUNE.put("fovChanger", new Tune[] {
            new Tune("fovChanger", "fov", "Field of view", 30, 110, 1, 90) });
        TUNE.put("zoom", new Tune[] {
            new Tune("zoom", "zoomFov", "Zoom FOV", 10, 60, 1, 25) });
        TUNE.put("crosshair", new Tune[] {
            new Tune("crosshair", "gap", "Gap", 0, 20, 1, 4),
            new Tune("crosshair", "size", "Size", 2, 30, 1, 8),
            new Tune("crosshair", "thickness", "Thickness", 1, 5, 1, 1) });
        TUNE.put("keystrokes", new Tune[] {
            new Tune("keystrokes", "showMouse", "Mouse keys", 0, 1, 1, 1) });
        TUNE.put("entityCull", new Tune[] {
            new Tune("entityCull", "distance", "Draw distance", 16, 128, 4, 48) });
        TUNE.put("particleCull", new Tune[] {
            new Tune("particleCull", "perTick", "Particles per tick", 0, 200, 5, 40) });
        TUNE.put("fpsUnlock", new Tune[] {
            new Tune("fpsUnlock", "limit", "Frame cap", 60, 1000, 10, 260) });
        TUNE.put("fpsLimitUnfocused", new Tune[] {
            new Tune("fpsLimitUnfocused", "fps", "Background FPS", 5, 60, 5, 30) });
        TUNE.put("autoTune", new Tune[] {
            new Tune("autoTune", "targetFps", "Target FPS", 60, 2000, 10, 240) });
        // shown when no module is selected
        TUNE.put("hud", new Tune[] {
            new Tune("hud", "background", "HUD backdrop", 0, 1, 0.05, 1) });
    }

    private final boolean legacy;
    private final String version;
    private String category = "All";
    private String search = "";
    private boolean searchFocused;
    private String selectedId;
    private int scroll;
    private int width, height;

    private Tune dragging;
    private int dragCell = -1, dragCells = 1, dragW;
    private boolean dirty;

    public Menu(boolean legacy, String version) {
        this.legacy = legacy;
        this.version = version;
    }

    // ---------- geometry ----------

    private int railW() { return panelW() >= 400 ? 92 : 86; }
    private int panelW() { return Math.min(560, width - 8); }
    private int panelH() { return Math.min(340, height - 8); }
    private int px() { return (width - panelW()) / 2; }
    private int py() { return (height - panelH()) / 2; }
    private int listX() { return px() + railW() + 8; }
    private int listW() { return panelW() - railW() - 16; }
    private int listY() { return py() + TOP + 6; }
    private int footerY() { return py() + panelH() - FOOT; }
    private int listBottom() { return footerY() - 4; }
    private int cols() { return listW() >= 250 ? 2 : 1; }
    private int cardW() { int c = cols(); return (listW() - 6 - GAP * (c - 1)) / c; }
    private int visibleRows() { return Math.max(1, (listBottom() - listY() + GAP) / (CARD_H + GAP)); }
    private int searchX() { return px() + 112; }
    private int searchW() { return Math.max(60, panelW() - 112 - 10); }
    private int presetY() { return listY() + 16 + Modules.CATEGORIES.length * 18 + 10; }

    private void drawRailRow(Painter p, String name, int cy, boolean selected, int mx, int my) {
        int x = px(), rail = railW();
        if (selected || inside(mx, my, x + 6, cy, rail - 12, 16))
            p.fill(x + 6, cy, x + rail - 6, cy + 16, selected ? Theme.CARD_HOV : Theme.CARD);
        if (selected) p.fill(x + 6, cy + 3, x + 8, cy + 13, Theme.ACCENT);
        p.text(name, x + 12, cy + 4, selected ? Theme.TEXT : Theme.MUTED);
    }

    private static boolean inside(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    // ---------- filtering ----------

    private List<Modules.Module> shown() {
        List<Modules.Module> out = new ArrayList<Modules.Module>();
        String q = search.trim().toLowerCase(Locale.ROOT);
        for (Modules.Module m : Modules.ALL) {
            if (!m.onPort(legacy)) continue;
            if (!category.equals("All") && !m.category.equals(category)) continue;
            if (!q.isEmpty()) {
                String hay = (m.id + " " + m.label + " " + m.category + " " + m.description)
                        .toLowerCase(Locale.ROOT);
                if (!hay.contains(q)) continue;
            }
            out.add(m);
        }
        return out;
    }

    private int maxScroll() {
        return Math.max(0, (shown().size() + cols() - 1) / cols() - visibleRows());
    }

    /** Card index under the mouse, or -1. */
    private int cardAt(int mx, int my) {
        int c = cols(), size = shown().size();
        int first = scroll * c, last = Math.min(size, (scroll + visibleRows()) * c);
        for (int i = first; i < last; i++) {
            if (inside(mx, my, cardX(i), cardY(i), cardW(), CARD_H)) return i;
        }
        return -1;
    }

    private int cardX(int i) { return listX() + (i % cols()) * (cardW() + GAP); }
    private int cardY(int i) { return listY() + (i / cols() - scroll) * (CARD_H + GAP); }

    private Tune[] currentTunes() {
        return selectedId == null ? TUNE.get("hud") : TUNE.get(selectedId);
    }

    private int tuneCellW(int n) { return (listW() - 6 - (n - 1) * 8) / n; }
    private int tuneTrackY() { return footerY() + 42; }

    private int toggleX(int cx, int cw) { return cx + cw - 28; }
    private int toggleY(int cy) { return cy + 10; }

    private static String fit(Painter p, String s, int max) {
        if (p.width(s) <= max) return s;
        while (s.length() > 1 && p.width(s + "..") > max) s = s.substring(0, s.length() - 1);
        return s + "..";
    }

    private static String formatValue(Tune t, double v) {
        if (t.min == 0 && t.max == 1 && t.step >= 1) return v >= 0.5 ? "On" : "Off";
        if (t.step >= 1) return Long.toString(Math.round(v));
        if (t.step >= 0.1) return String.format(Locale.ROOT, "%.1f", v);
        return String.format(Locale.ROOT, "%.2f", v);
    }

    // ---------- drawing ----------

    public void draw(Painter p, int screenW, int screenH, int mx, int my) {
        width = screenW;
        height = screenH;
        scroll = Math.min(scroll, maxScroll());
        Config cfg = Config.CURRENT;
        int x = px(), y = py(), w = panelW(), h = panelH(), rail = railW();

        p.fill(0, 0, width, height, Theme.DIM);
        p.fill(x, y, x + w, y + h, Theme.PANEL);
        p.fill(x, y, x + w, y + 1, Theme.ACCENT);
        p.fill(x, y + TOP, x + w, y + TOP + 1, Theme.HAIR);
        p.fill(x + rail, y + TOP, x + rail + 1, y + h, Theme.HAIR);

        // header: brand, version, search
        diamond(p, x + 15, y + 15, 6);
        p.text("CARBON", x + 27, y + 11, Theme.TEXT);
        p.text(version, x + 27 + p.width("CARBON") + 6, y + 11, Theme.MUTED);
        int sx = searchX(), sw = searchW();
        p.fill(sx, y + 6, sx + sw, y + 24, searchFocused ? Theme.CARD_HOV : Theme.CARD);
        if (searchFocused) p.fill(sx, y + 23, sx + sw, y + 24, Theme.ACCENT);
        int clearW = search.isEmpty() ? 0 : 14;
        if (search.isEmpty() && !searchFocused)
            p.text("Search modules", sx + 6, y + 11, Theme.FAINT);
        else {
            String caret = searchFocused ? "_" : "";
            String text = fit(p, search + caret, sw - 12 - clearW);
            p.text(text, sx + 6, y + 11, Theme.TEXT);
        }
        if (!search.isEmpty()) p.text("x", sx + sw - 12, y + 11, inside(mx, my, sx + sw - 14, y + 6, 14, 18)
                ? Theme.TEXT : Theme.MUTED);

        // rail: "All" then the categories
        drawRailRow(p, "All", listY(), category.equals("All"), mx, my);
        int catTop = listY() + 16;
        for (int i = 0; i < Modules.CATEGORIES.length; i++) {
            String name = Modules.CATEGORIES[i];
            drawRailRow(p, name, catTop + i * 18, name.equals(category), mx, my);
        }

        // rail: presets
        String activePreset = cfg.preset();
        p.text("PRESETS", x + 12, presetY(), Theme.FAINT);
        for (int i = 0; i < PRESETS.length; i++) {
            int py2 = presetY() + 13 + i * 18;
            boolean active = PRESET_IDS[i].equals(activePreset);
            boolean hov = inside(mx, my, x + 6, py2, rail - 12, 16);
            if (active || hov) p.fill(x + 6, py2, x + rail - 6, py2 + 16, active ? Theme.ACCENT_INK : Theme.CARD);
            p.text(PRESETS[i], x + 12, py2 + 4, active ? Theme.ACCENT : (hov ? Theme.TEXT : Theme.MUTED));
        }

        // module cards
        List<Modules.Module> list = shown();
        int c = cols();
        int hovered = cardAt(mx, my);
        int first = scroll * c, last = Math.min(list.size(), (scroll + visibleRows()) * c);
        for (int i = first; i < last; i++) {
            Modules.Module m = list.get(i);
            boolean on = cfg.on(m.id);
            int cx = cardX(i), cy = cardY(i), cw = cardW();
            boolean selected = m.id.equals(selectedId);
            p.fill(cx, cy, cx + cw, cy + CARD_H, (i == hovered || selected) ? Theme.CARD_HOV : Theme.CARD);
            if (on) p.fill(cx, cy, cx + 2, cy + CARD_H, Theme.ACCENT);
            if (selected) p.fill(cx + 2, cy + CARD_H - 1, cx + cw, cy + CARD_H, Theme.ACCENT);
            p.text(fit(p, m.label, cw - 42), cx + 8, cy + 7, on ? Theme.TEXT : Theme.MUTED);
            p.text(fit(p, m.description, cw - 42), cx + 8, cy + 19, Theme.FAINT);
            int tx = toggleX(cx, cw), ty = toggleY(cy);
            p.fill(tx, ty, tx + 22, ty + 12, on ? Theme.ACCENT : Theme.TRACK_OFF);
            int knob = tx + (on ? 12 : 2);
            p.fill(knob, ty + 2, knob + 8, ty + 10, on ? Theme.ACCENT_INK : Theme.MUTED);
        }
        if (list.isEmpty()) {
            p.text("No modules match your filter.", listX() + 2, listY() + 6, Theme.FAINT);
        }
        if (maxScroll() > 0) {
            int view = listBottom() - listY();
            int rows = visibleRows() + maxScroll();
            int thumb = Math.max(12, view * visibleRows() / rows);
            int ty = listY() + (view - thumb) * scroll / maxScroll();
            p.fill(x + w - 5, ty, x + w - 3, ty + thumb, Theme.MUTED);
        }

        drawTune(p, cfg, mx, my);
    }

    private void drawTune(Painter p, Config cfg, int mx, int my) {
        int x = listX(), w = listW() - 6, fy = footerY();
        p.fill(px() + railW(), fy, px() + panelW(), fy + 1, Theme.HAIR);
        Modules.Module sel = Modules.byId(selectedId);
        Tune[] tunes = currentTunes();
        int n = tunes == null ? 0 : tunes.length;
        String title = sel == null ? "HUD backdrop" : sel.label;
        p.text(title, x, fy + 7, Theme.TEXT);
        String hint = sel == null ? "click a module to tune it" : sel.description;
        hint = fit(p, hint, Math.max(0, w - p.width(title) - 10));
        int hintW = p.width(hint);
        if (!hint.isEmpty() && p.width(title) + 8 + hintW <= w)
            p.text(hint, x + w - hintW, fy + 7, Theme.FAINT);
        if (n == 0) return;
        int cellW = tuneCellW(n);
        int trackY = tuneTrackY();
        for (int i = 0; i < n; i++) {
            Tune t = tunes[i];
            int cx = x + i * (cellW + 8);
            int tw = cellW - 8;
            double v = cfg.setting(t.module, t.key, t.def);
            double frac = (v - t.min) / (t.max - t.min);
            frac = Math.max(0, Math.min(1, frac));
            p.text(fit(p, t.label, tw - 34), cx, fy + 24, Theme.MUTED);
            String val = formatValue(t, v);
            p.text(val, cx + tw - p.width(val), fy + 24, Theme.TEXT);
            p.fill(cx, trackY, cx + tw, trackY + 4, Theme.TRACK_OFF);
            int fillW = (int) Math.round(tw * frac);
            if (fillW > 0) p.fill(cx, trackY, cx + fillW, trackY + 4, Theme.ACCENT);
            int kx = cx + Math.max(0, Math.min(tw - 2, fillW));
            boolean hot = dragging == t || inside(mx, my, cx, trackY - 7, tw, 18);
            p.fill(kx, trackY - 3, kx + 2, trackY + 7, hot ? Theme.TEXT : Theme.ACCENT);
        }
    }

    private static void diamond(Painter p, int cx, int cy, int r) {
        for (int dy = -r; dy <= r; dy++) {
            int half = r - Math.abs(dy);
            p.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, Theme.ACCENT);
        }
    }

    // ---------- input ----------

    public void click(int mx, int my) {
        int x = px(), y = py(), w = panelW(), h = panelH(), rail = railW();
        // search box
        if (inside(mx, my, searchX(), y + 6, searchW(), 18)) {
            if (!search.isEmpty() && inside(mx, my, searchX() + searchW() - 14, y + 6, 14, 18)) {
                search = "";
                scroll = 0;
            }
            searchFocused = true;
            return;
        }
        searchFocused = false;
        if (!inside(mx, my, x, y, w, h)) return;

        // rail: All + categories
        if (inside(mx, my, x + 6, listY(), rail - 12, 16)) {
            category = "All";
            scroll = 0;
            return;
        }
        int catTop = listY() + 16;
        for (int i = 0; i < Modules.CATEGORIES.length; i++) {
            if (inside(mx, my, x + 6, catTop + i * 18, rail - 12, 16)) {
                category = Modules.CATEGORIES[i];
                scroll = 0;
                return;
            }
        }
        // rail: presets
        for (int i = 0; i < PRESET_IDS.length; i++) {
            int py2 = presetY() + 13 + i * 18;
            if (inside(mx, my, x + 6, py2, rail - 12, 16)) {
                Config.CURRENT.applyPreset(PRESET_IDS[i]);
                scroll = 0;
                return;
            }
        }
        // tuning strip
        if (inside(mx, my, listX(), footerY() + 1, listW(), FOOT - 1)) {
            Tune[] tunes = currentTunes();
            int n = tunes == null ? 0 : tunes.length, cellW = n == 0 ? 0 : tuneCellW(n);
            for (int i = 0; i < n; i++) {
                int cx = listX() + i * (cellW + 8);
                if (inside(mx, my, cx, footerY() + 20, cellW, 34)) {
                    dragging = tunes[i];
                    dragCell = i;
                    dragCells = n;
                    dragW = cellW - 8;
                    drag(mx, my);
                    return;
                }
            }
            return;
        }
        // cards
        int card = cardAt(mx, my);
        if (card < 0) return;
        Modules.Module m = shown().get(card);
        int cx = cardX(card), cy = cardY(card), cw = cardW();
        boolean onToggle = inside(mx, my, toggleX(cx, cw) - 4, toggleY(cy) - 4, 30, 20);
        if (onToggle || !TUNE.containsKey(m.id)) {
            Config.CURRENT.toggle(m.id);
            if (TUNE.containsKey(m.id)) selectedId = m.id;
        } else {
            selectedId = m.id.equals(selectedId) ? null : m.id;
        }
    }

    /** Mouse moved while the button is held (slider drag). */
    public void drag(int mx, int my) {
        if (dragging == null) return;
        int cx = listX() + dragCell * (tuneCellW(dragCells) + 8);
        double frac = (mx - cx) / (double) dragW;
        frac = Math.max(0, Math.min(1, frac));
        double raw = dragging.min + frac * (dragging.max - dragging.min);
        double v = dragging.min + Math.round((raw - dragging.min) / dragging.step) * dragging.step;
        v = Math.max(dragging.min, Math.min(dragging.max, v));
        if (dragging.step >= 1) v = Math.round(v);
        else v = Math.round(v * 10000.0) / 10000.0;
        Config.CURRENT.set(dragging.module, dragging.key, v);
        dirty = true;
    }

    /** Mouse released: commit the config once. */
    public void release() {
        dragging = null;
        dragCell = -1;
        if (dirty) {
            Config.CURRENT.save();
            dirty = false;
        }
    }

    /** Positive = wheel up. */
    public void scroll(double amount) {
        if (amount == 0) return;
        scroll = Math.max(0, Math.min(maxScroll(), scroll + (amount > 0 ? -1 : 1)));
    }

    /** Typing in the search box. Returns true when the character was used. */
    public boolean charTyped(char ch) {
        if (!searchFocused) return false;
        if (ch < 32 || ch > 126) return false;
        if (search.length() >= 24) return true;
        search += ch;
        scroll = 0;
        return true;
    }

    /** Backspace in the search box. */
    public boolean backspace() {
        if (!searchFocused || search.isEmpty()) return false;
        search = search.substring(0, search.length() - 1);
        scroll = 0;
        return true;
    }

    /**
     * Escape: clears the search first (returns true = consumed), otherwise
     * returns false so the screen closes.
     */
    public boolean escape() {
        if (!search.isEmpty() || searchFocused) {
            search = "";
            searchFocused = false;
            scroll = 0;
            return true;
        }
        return false;
    }
}
