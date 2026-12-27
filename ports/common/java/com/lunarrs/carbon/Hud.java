package com.lunarrs.carbon;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * HUD shared by every port. Text is rebuilt ten times a second and cached,
 * so most frames only draw. Call draw exactly once per frame.
 */
public final class Hud {
    /** Game values a port supplies when the text is rebuilt. */
    public static final class Stats {
        public int ping = -1;
        public double x, y, z;
        public float yaw, health;
        public String server;
        /** Current hit streak from Combat.combo(now). */
        public int combo;
        /** Eye-to-target distance, NaN when nothing is targeted. */
        public double reach = Double.NaN;
        /** Name of the held item, null when the hand is empty. */
        public String heldItem;
        public int heldCount;
    }

    public interface Source { void read(Stats stats); }

    private static final String[] HEADINGS = { "S", "SW", "W", "NW", "N", "NE", "E", "SE" };
    private final SimpleDateFormat clock = new SimpleDateFormat("HH:mm");
    private final Stats stats = new Stats();
    private final List<String> lines = new ArrayList<String>();
    private final long startedAt = System.nanoTime();

    private long builtAt, fpsStart, speedAt;
    private boolean built;
    private int frames, fps;
    private double lastX, lastZ, speed;

    /** Scales the alpha channel of a colour by factor (0..1). */
    public static int fade(int argb, double factor) {
        double f = Math.max(0, Math.min(1, factor));
        int a = (int) Math.round(((argb >>> 24) & 0xFF) * f);
        return (a << 24) | (argb & 0x00FFFFFF);
    }

    private void rebuild(long now, Source source) {
        source.read(stats);
        Config cfg = Config.CURRENT;
        if (built) {
            double dt = (now - speedAt) / 1e9;
            if (dt > 0) speed = Math.hypot(stats.x - lastX, stats.z - lastZ) / dt;
        }
        lastX = stats.x;
        lastZ = stats.z;
        speedAt = now;

        lines.clear();
        if (cfg.on("fps")) lines.add(fps + " FPS");
        if (cfg.on("ping")) lines.add((stats.ping < 0 ? "--" : Integer.toString(stats.ping)) + " ms");
        if (cfg.on("coords")) lines.add("XYZ " + (int) Math.floor(stats.x) + " "
                + (int) Math.floor(stats.y) + " " + (int) Math.floor(stats.z));
        if (cfg.on("direction"))
            lines.add("Facing " + HEADINGS[Math.round(((stats.yaw % 360 + 360) % 360) / 45f) % 8]);
        if (cfg.on("speed")) lines.add(Math.round(speed * 10) / 10.0 + " b/s");
        if (cfg.on("cps") && !cfg.on("keystrokes")) {
            double window = cfg.setting("cps", "window", 1);
            lines.add(Clicks.LEFT.perSecond(now, window) + " | " + Clicks.RIGHT.perSecond(now, window) + " CPS");
        }
        if (cfg.on("combo") && stats.combo > 0) lines.add(stats.combo + " combo");
        if (cfg.on("reach")) {
            String value = Double.isNaN(stats.reach) ? "--" : String.format(Locale.ROOT, "%.2f", stats.reach);
            lines.add(value + " m");
        }
        if (cfg.on("clock")) lines.add(clock.format(new Date()));
        if (cfg.on("playtime")) {
            long s = Math.max(0, now - startedAt) / 1_000_000_000L;
            lines.add(String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60));
        }
        if (cfg.on("memory")) {
            Runtime rt = Runtime.getRuntime();
            lines.add("Mem " + ((rt.totalMemory() - rt.freeMemory()) >> 20) + " MB");
        }
        if (cfg.on("serverAddr") && stats.server != null) lines.add(stats.server);
        if (cfg.on("itemCount") && stats.heldItem != null)
            lines.add(stats.heldItem + (stats.heldCount > 1 ? " x" + stats.heldCount : ""));
    }

    /** keys: forward, left, back, right, jump, attack, use. */
    public void draw(Painter p, int width, int height, long now, Source source, boolean[] keys) {
        frames++;
        if (fpsStart == 0) fpsStart = now;
        if (now - fpsStart >= 500_000_000L) {
            fps = (int) Math.round(frames * 1e9 / (now - fpsStart));
            frames = 0;
            fpsStart = now;
        }
        if (!built || now - builtAt >= 100_000_000L) {
            rebuild(now, source);
            built = true;
            builtAt = now;
        }

        Config cfg = Config.CURRENT;
        if (cfg.on("damageTint")) tint(p, width, height, cfg);
        int bg = fade(Theme.HUD_BG, cfg.setting("hud", "background", 1));
        int y = 4;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            p.fill(4, y, 10 + p.width(line), y + 12, bg);
            p.text(line, 7, y + 2, Theme.TEXT);
            y += 13;
        }
        if (cfg.on("keystrokes")) keystrokes(p, 4, y + 3, now, keys, cfg.on("cps"), bg,
                cfg.setting("keystrokes", "showMouse", 1) > 0.5, cfg.setting("cps", "window", 1));
    }

    /** Custom crosshair; gap/size/thickness come from carbon.json settings. */
    public void crosshair(Painter p, int width, int height, Config cfg) {
        int cx = width / 2, cy = height / 2;
        int gap = (int) cfg.setting("crosshair", "gap", 4);
        int size = (int) cfg.setting("crosshair", "size", 8);
        int t = Math.max(1, (int) cfg.setting("crosshair", "thickness", 1));
        int col = Theme.TEXT;
        int half = t / 2;
        p.fill(cx - gap - size, cy - half, cx - gap, cy - half + t, col);
        p.fill(cx + gap, cy - half, cx + gap + size, cy - half + t, col);
        p.fill(cx - half, cy - gap - size, cx - half + t, cy - gap, col);
        p.fill(cx - half, cy + gap, cx - half + t, cy + gap + size, col);
    }

    private void key(Painter p, int x, int y, int w, String label, boolean down, int bg) {
        p.fill(x, y, x + w, y + 18, down ? Theme.ACCENT : bg);
        p.text(label, x + (w - p.width(label) + 1) / 2, y + 5, down ? Theme.ACCENT_INK : Theme.TEXT);
    }

    private void keystrokes(Painter p, int x, int y, long now, boolean[] keys, boolean cps, int bg,
                            boolean showMouse, double cpsWindow) {
        key(p, x + 19, y, 18, "W", keys[0], bg);
        key(p, x, y + 19, 18, "A", keys[1], bg);
        key(p, x + 19, y + 19, 18, "S", keys[2], bg);
        key(p, x + 38, y + 19, 18, "D", keys[3], bg);
        int spaceY = showMouse ? y + 57 : y + 38;
        if (showMouse) {
            key(p, x, y + 38, 27, cps ? Clicks.LEFT.perSecond(now, cpsWindow) + " L" : "LMB", keys[5], bg);
            key(p, x + 29, y + 38, 27, cps ? "R " + Clicks.RIGHT.perSecond(now, cpsWindow) : "RMB", keys[6], bg);
        }
        p.fill(x, spaceY, x + 56, spaceY + 10, keys[4] ? Theme.ACCENT : bg);
        p.fill(x + 16, spaceY + 4, x + 40, spaceY + 6, keys[4] ? Theme.ACCENT_INK : Theme.TEXT);
    }

    private void tint(Painter p, int w, int h, Config cfg) {
        float threshold = (float) cfg.setting("damageTint", "threshold", 6);
        if (stats.health >= threshold) return;
        double a = (1 - stats.health / threshold) * cfg.setting("damageTint", "intensity", 0.6);
        int color = ((int) (a * 110) << 24) | 0xC81E14;
        int band = 22;
        p.fill(0, 0, w, band, color);
        p.fill(0, h - band, w, h, color);
        p.fill(0, band, band, h - band, color);
        p.fill(w - band, band, w, h - band, color);
    }
}
