package com.lunarrs.glide.gui;

import com.lunarrs.glide.Glide;
import com.lunarrs.glide.Glide.State;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Carbon click GUI: category rail and presets on the left, search and tools
 * on top, two columns of module cards. Click a card to toggle it; right-click
 * it (or click the slider mark) for its settings. Every change is saved.
 */
public class GlideScreen extends Screen {
    private static final String[] CATS = { "All", "HUD", "Render", "Player", "Performance" };
    private static final String[][] PRESETS = {
        { "pvp", "PvP" }, { "fps", "FPS" }, { "clean", "Clean" }, { "streamer", "Stream" }
    };
    /** not a module: the backgrounds switch for all HUD widgets */
    private static final String BACKGROUNDS = "hudBackground";
    private static final Map<String, String> DESCS = new LinkedHashMap<>();
    static {
        DESCS.put("fps", "Frames per second");
        DESCS.put("ping", "Server latency");
        DESCS.put("coords", "XYZ position");
        DESCS.put("clock", "Local time");
        DESCS.put("cps", "Clicks per second");
        DESCS.put("keystrokes", "WASD, space, mouse");
        DESCS.put("combo", "Hits in a row");
        DESCS.put("reach", "Distance to target");
        DESCS.put("speed", "Horizontal speed");
        DESCS.put("memory", "Java memory used");
        DESCS.put("direction", "Compass heading");
        DESCS.put("armorStatus", "Armor and durability");
        DESCS.put("potionStatus", "Effects and timers");
        DESCS.put("playtime", "Session timer");
        DESCS.put("serverAddr", "Current server");
        DESCS.put("itemCount", "Item in your hand");
        DESCS.put(BACKGROUNDS, "Panels behind HUD text");
        DESCS.put("damageTint", "Red edges at low HP");
        DESCS.put("vignette", "Dark screen corners");
        DESCS.put("crosshair", "Your own crosshair");
        DESCS.put("fullbright", "See in the dark");
        DESCS.put("saturation", "Stronger colours");
        DESCS.put("oldAnimations", "1.7 equip and swing");
        DESCS.put("hurtCam", "Camera tilt when hurt");
        DESCS.put("fovChanger", "Set your field of view");
        DESCS.put("zoom", "Hold C to zoom");
        DESCS.put("toggleSprint", "Always sprint forward");
        DESCS.put("entityCull", "Skip far mobs and items");
        DESCS.put("particleCull", "Fewer particles");
        DESCS.put("disableFog", "No distance fog");
        DESCS.put("noClouds", "Don't draw clouds");
        DESCS.put("lowFire", "Smaller fire overlay");
        DESCS.put("fpsLimitUnfocused", "Cap FPS when tabbed out");
    }

    private static final int TOP = 30, RAIL = 82, CARD_H = 32, SLIDER_H = 18, GAP = 5;

    private String cat = "All";
    private String search = "";
    private String expanded = null;
    private boolean capturing = false;
    private int scroll = 0, maxScroll = 0;
    private Object[] drag;
    private int dragX, dragW;

    public GlideScreen() { super(Text.literal("Carbon")); }

    @Override public boolean shouldPause() { return false; }

    private int panelW() { return Math.min(600, width - 12); }
    private int panelH() { return Math.min(360, height - 12); }
    private int px() { return (width - panelW()) / 2; }
    private int py() { return (height - panelH()) / 2; }
    private int listX() { return px() + RAIL + 8; }
    private int listW() { return panelW() - RAIL - 18; }
    private int listY() { return py() + TOP + 6; }
    private int listBottom() { return py() + panelH() - 6; }

    private record Box(int x, int y, int w, int h) {
        boolean has(double mx, double my) { return CarbonTheme.inside(mx, my, x, y, w, h); }
    }

    private record Card(String id, String label, Box box, List<Object[]> settings) {}

    /** Top bar controls, laid out right to left. */
    private Box closeBox() { return new Box(px() + panelW() - 22, py() + 7, 16, 16); }

    private Box editBox() {
        int w = textRenderer.getWidth("Edit HUD") + 14;
        return new Box(closeBox().x() - w - 5, py() + 7, w, 16);
    }

    private String keyText() {
        return capturing ? "Press any key..." : Glide.menuKeyLabel(State.CURRENT.menuKey);
    }

    private Box keyBox() {
        int w = textRenderer.getWidth(keyText()) + 14;
        return new Box(editBox().x() - w - 5, py() + 7, w, 16);
    }

    private static boolean isOn(String id) {
        return id.equals(BACKGROUNDS)
                ? State.CURRENT.setting("hud", "background", 1) > 0.5
                : State.CURRENT.on(id);
    }

    private static void flip(String id) {
        State cfg = State.CURRENT;
        if (id.equals(BACKGROUNDS))
            cfg.settings.computeIfAbsent("hud", k -> new LinkedHashMap<>())
                    .put("background", isOn(id) ? 0.0 : 1.0);
        else cfg.modules.put(id, !cfg.on(id));
        State.save(cfg);
    }

    private List<String[]> filtered() {
        List<String[]> out = new ArrayList<>();
        String q = search.toLowerCase(Locale.ROOT);
        for (String[] def : Glide.MODULES) {
            // a search looks everywhere, not just the open category
            boolean hit = q.isEmpty()
                    ? cat.equals("All") || def[2].equals(cat)
                    : (def[1] + " " + DESCS.getOrDefault(def[0], "") + " " + def[2])
                            .toLowerCase(Locale.ROOT).contains(q);
            if (hit) out.add(def);
        }
        if (q.isEmpty() ? cat.equals("HUD") : "backgrounds".contains(q))
            out.add(0, new String[] { BACKGROUNDS, "HUD backgrounds", "HUD" });
        return out;
    }

    /** Card rectangles for the current filter and scroll position. */
    private List<Card> layout() {
        List<String[]> defs = filtered();
        int cols = listW() >= 240 ? 2 : 1;
        int cw = (listW() - (cols - 1) * GAP) / cols;
        List<Card> cards = new ArrayList<>();
        int y = 0;
        for (int i = 0; i < defs.size(); i += cols) {
            int rowH = 0;
            for (int c = 0; c < cols && i + c < defs.size(); c++) {
                String id = defs.get(i + c)[0];
                List<Object[]> settings = id.equals(expanded) ? State.settingsOf(id) : List.of();
                int h = CARD_H + settings.size() * SLIDER_H + (settings.isEmpty() ? 0 : 3);
                cards.add(new Card(id, defs.get(i + c)[1],
                        new Box(listX() + c * (cw + GAP), y, cw, h), settings));
                rowH = Math.max(rowH, h);
            }
            y += rowH + GAP;
        }
        maxScroll = Math.max(0, y - GAP - (listBottom() - listY()));
        scroll = Math.max(0, Math.min(scroll, maxScroll));
        // shift from list space to screen space
        cards.replaceAll(c -> new Card(c.id(), c.label(),
                new Box(c.box().x(), listY() + c.box().y() - scroll, c.box().w(), c.box().h()),
                c.settings()));
        return cards;
    }

    private Box catBox(int i) { return new Box(px() + 6, py() + TOP + 6 + i * 17, RAIL - 12, 15); }

    private Box presetBox(int i) {
        int y = catBox(CATS.length - 1).y() + 30;
        int w = (RAIL - 15) / 2;
        return new Box(px() + 6 + (i % 2) * (w + 3), y + (i / 2) * 17, w, 14);
    }

    // ---------- drawing ----------

    private void label(DrawContext ctx, String s, int x, int y, int color) {
        ctx.drawTextWithShadow(textRenderer, s, x, y, color);
    }

    private void button(DrawContext ctx, Box b, String s, int mx, int my, int bg, int hover, int fg) {
        CarbonTheme.roundRect(ctx, b.x(), b.y(), b.w(), b.h(), 5, b.has(mx, my) ? hover : bg);
        label(ctx, s, b.x() + (b.w() - textRenderer.getWidth(s) + 1) / 2, b.y() + (b.h() - 7) / 2, fg);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, width, height, 0x80000000);
        int x = px(), y = py(), w = panelW(), h = panelH();
        CarbonTheme.roundRect(ctx, x, y, w, h, 10, CarbonTheme.PANEL);
        CarbonTheme.roundBorder(ctx, x, y, w, h, 10, CarbonTheme.HAIR);
        ctx.fill(x + 1, y + TOP, x + w - 1, y + TOP + 1, CarbonTheme.HAIR);
        ctx.fill(x + RAIL, y + TOP, x + RAIL + 1, y + h - 1, CarbonTheme.HAIR);

        CarbonTheme.logo(ctx, x + 15, y + 15, 8);
        label(ctx, "CARBON", x + 27, y + 11, CarbonTheme.TEXT);

        // search fills whatever the right-hand controls leave
        int sx = x + RAIL + 8, right = keyBox().x() - 6;
        String count = enabledCount() + " on";
        if (right - sx > 150) {
            right -= textRenderer.getWidth(count) + 8;
            label(ctx, count, right + 6, y + 11, CarbonTheme.MUTED);
        }
        int sw = right - sx;
        if (sw > 30) {
            CarbonTheme.roundRect(ctx, sx, y + 7, sw, 16, 5, CarbonTheme.RAIL);
            CarbonTheme.roundBorder(ctx, sx, y + 7, sw, 16, 5,
                    search.isEmpty() ? CarbonTheme.HAIR : CarbonTheme.ACCENT);
            String shown = search.isEmpty() ? "Type to search"
                    : textRenderer.trimToWidth(search, sw - 16) + "_";
            label(ctx, textRenderer.trimToWidth(shown, sw - 10), sx + 6, y + 11,
                    search.isEmpty() ? CarbonTheme.FAINT : CarbonTheme.TEXT);
        }
        button(ctx, keyBox(), keyText(), mouseX, mouseY, CarbonTheme.CARD, CarbonTheme.CARD_HOV,
                capturing ? CarbonTheme.ACCENT : CarbonTheme.MUTED);
        button(ctx, editBox(), "Edit HUD", mouseX, mouseY,
                CarbonTheme.ACCENT, CarbonTheme.ACCENT_HOV, CarbonTheme.ACCENT_INK);
        button(ctx, closeBox(), "x", mouseX, mouseY, CarbonTheme.CARD, 0xFF7A2E2E, CarbonTheme.TEXT);

        for (int i = 0; i < CATS.length; i++) {
            Box b = catBox(i);
            boolean sel = search.isEmpty() && CATS[i].equals(cat);
            if (sel || b.has(mouseX, mouseY))
                CarbonTheme.roundRect(ctx, b.x(), b.y(), b.w(), b.h(), 4,
                        sel ? CarbonTheme.CARD_HOV : CarbonTheme.CARD);
            if (sel) ctx.fill(b.x() + 2, b.y() + 4, b.x() + 4, b.y() + b.h() - 4, CarbonTheme.ACCENT);
            label(ctx, CATS[i].equals("Performance") ? "Perf" : CATS[i], b.x() + 9, b.y() + 4,
                    sel ? CarbonTheme.TEXT : CarbonTheme.MUTED);
        }
        label(ctx, "Presets", x + 9, presetBox(0).y() - 11, CarbonTheme.FAINT);
        for (int i = 0; i < PRESETS.length; i++) {
            boolean sel = PRESETS[i][0].equals(State.CURRENT.preset);
            button(ctx, presetBox(i), PRESETS[i][1], mouseX, mouseY, CarbonTheme.CARD,
                    CarbonTheme.CARD_HOV, sel ? CarbonTheme.ACCENT : CarbonTheme.MUTED);
        }

        renderCards(ctx, mouseX, mouseY);
    }

    private int enabledCount() {
        int n = 0;
        for (String[] def : Glide.MODULES) if (State.CURRENT.on(def[0])) n++;
        return n;
    }

    private void renderCards(DrawContext ctx, int mouseX, int mouseY) {
        List<Card> cards = layout();
        int top = listY(), bottom = listBottom();
        boolean inList = mouseY >= top && mouseY < bottom;
        ctx.enableScissor(listX(), top, listX() + listW(), bottom);
        for (Card card : cards) {
            Box b = card.box();
            if (b.y() + b.h() < top || b.y() > bottom) continue;
            boolean on = isOn(card.id());
            CarbonTheme.roundRect(ctx, b.x(), b.y(), b.w(), b.h(), 6,
                    inList && b.has(mouseX, mouseY) ? CarbonTheme.CARD_HOV : CarbonTheme.CARD);
            if (on) CarbonTheme.roundBorder(ctx, b.x(), b.y(), b.w(), b.h(), 6, 0x663EE6C4);
            boolean hasSettings = !State.settingsOf(card.id()).isEmpty();
            int textW = b.w() - 40 - (hasSettings ? 14 : 0);
            label(ctx, textRenderer.trimToWidth(card.label(), textW), b.x() + 8, b.y() + 6,
                    on ? CarbonTheme.TEXT : CarbonTheme.MUTED);
            label(ctx, textRenderer.trimToWidth(DESCS.getOrDefault(card.id(), ""), textW),
                    b.x() + 8, b.y() + 18, CarbonTheme.FAINT);
            if (hasSettings)
                CarbonTheme.slidersIcon(ctx, b.x() + b.w() - 43, b.y() + 11,
                        card.id().equals(expanded) ? CarbonTheme.ACCENT : CarbonTheme.MUTED);
            CarbonTheme.toggle(ctx, b.x() + b.w() - 29, b.y() + 10, on);
            int sy = b.y() + CARD_H;
            for (Object[] sd : card.settings()) {
                renderSlider(ctx, sd, b.x() + 8, sy, b.w() - 16);
                sy += SLIDER_H;
            }
        }
        ctx.disableScissor();
        if (cards.isEmpty())
            label(ctx, "No modules match", listX() + 4, top + 4, CarbonTheme.MUTED);
        if (maxScroll > 0) {
            int view = bottom - top;
            int thumb = Math.max(16, view * view / (view + maxScroll));
            int ty = top + (view - thumb) * scroll / maxScroll;
            ctx.fill(px() + panelW() - 7, ty, px() + panelW() - 4, ty + thumb, 0x66E8ECF2);
        }
    }

    private void renderSlider(DrawContext ctx, Object[] sd, int x, int y, int w) {
        double min = (Double) sd[3], max = (Double) sd[4], step = (Double) sd[5];
        double val = State.CURRENT.setting((String) sd[0], (String) sd[1], (Double) sd[6]);
        String shown = step >= 1 ? Long.toString(Math.round(val)) : String.format("%.2f", val);
        label(ctx, textRenderer.trimToWidth((String) sd[2], w - 30), x, y, CarbonTheme.MUTED);
        label(ctx, shown, x + w - textRenderer.getWidth(shown), y, CarbonTheme.TEXT);
        int knob = x + (int) ((val - min) / (max - min) * w);
        ctx.fill(x, y + 11, x + w, y + 13, CarbonTheme.TRACK_OFF);
        ctx.fill(x, y + 11, knob, y + 13, CarbonTheme.ACCENT);
        CarbonTheme.roundRect(ctx, knob - 3, y + 9, 6, 6, 3, CarbonTheme.TEXT);
    }

    // ---------- input ----------

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (capturing) {
            capturing = false;
            return true;
        }
        if (button != 0 && button != 1) return super.mouseClicked(mx, my, button);
        if (closeBox().has(mx, my)) { close(); return true; }
        if (editBox().has(mx, my)) { client.setScreen(new HudEditorScreen()); return true; }
        if (keyBox().has(mx, my)) { capturing = true; return true; }
        for (int i = 0; i < CATS.length; i++) {
            if (catBox(i).has(mx, my)) {
                cat = CATS[i];
                search = "";
                scroll = 0;
                return true;
            }
        }
        for (int i = 0; i < PRESETS.length; i++) {
            if (presetBox(i).has(mx, my)) {
                State.CURRENT.applyPreset(PRESETS[i][0]);
                State.save(State.CURRENT);
                return true;
            }
        }
        if (my < listY() || my >= listBottom()) return false;
        for (Card card : layout()) {
            Box b = card.box();
            if (!b.has(mx, my)) continue;
            if (my < b.y() + CARD_H) {
                boolean hasSettings = !State.settingsOf(card.id()).isEmpty();
                boolean onIcon = mx >= b.x() + b.w() - 47 && mx < b.x() + b.w() - 31;
                if (hasSettings && (button == 1 || onIcon))
                    expanded = card.id().equals(expanded) ? null : card.id();
                else if (button == 0) flip(card.id());
                return true;
            }
            int sy = b.y() + CARD_H;
            for (Object[] sd : card.settings()) {
                if (button == 0 && my >= sy && my < sy + SLIDER_H) {
                    drag = sd;
                    dragX = b.x() + 8;
                    dragW = b.w() - 16;
                    applySlider(mx);
                    return true;
                }
                sy += SLIDER_H;
            }
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    private void applySlider(double mx) {
        double min = (Double) drag[3], max = (Double) drag[4], step = (Double) drag[5];
        double frac = Math.max(0, Math.min(1, (mx - dragX) / (double) dragW));
        double v = Math.round((min + frac * (max - min)) / step) * step;
        State.CURRENT.settings.computeIfAbsent((String) drag[0], k -> new LinkedHashMap<>())
                .put((String) drag[1], Math.max(min, Math.min(max, v)));
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (drag != null && button == 0) {
            applySlider(mx);
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (drag != null) {
            drag = null;
            State.save(State.CURRENT);
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horiz, double vert) {
        scroll = Math.max(0, Math.min(maxScroll, scroll - (int) (vert * 24)));
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (capturing) {
            // Esc (256) cancels; unknown keys (-1) can't be polled
            if (keyCode != 256 && keyCode >= 0) {
                State.CURRENT.menuKey = keyCode;
                State.save(State.CURRENT);
            }
            capturing = false;
            return true;
        }
        if (keyCode == 256) { // Esc: clear the search first
            if (search.isEmpty()) close();
            else search = "";
            return true;
        }
        if (keyCode == State.CURRENT.menuKey) {
            close();
            return true;
        }
        if (keyCode == 259 && !search.isEmpty()) { // Backspace
            search = hasControlDown() ? "" : search.substring(0, search.length() - 1);
            scroll = 0;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (capturing || chr < ' ' || search.length() >= 30 || (search.isEmpty() && chr == ' '))
            return false;
        search += chr;
        scroll = 0;
        return true;
    }

    @Override
    public void close() {
        State.save(State.CURRENT);
        client.setScreen(null);
    }
}
