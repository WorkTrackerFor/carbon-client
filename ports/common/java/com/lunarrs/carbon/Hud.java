package com.lunarrs.carbon;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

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
    }

    public interface Source { void read(Stats stats); }

    private static final String[] HEADINGS = { "S", "SW", "W", "NW", "N", "NE", "E", "SE" };
    private final SimpleDateFormat clock = new SimpleDateFormat("HH:mm");
    private final Stats stats = new Stats();
    private final List<String> lines = new ArrayList<String>();

    private long builtAt, fpsStart, speedAt;
    private boolean built;
    private int frames, fps;
    private double lastX, lastZ, speed;

    private void rebuild(long now, Source source) {
        source.read(stats);
        Config cfg = Config.CURRENT;
        if (built) {
            double dt = (now - speedAt) / 1e9;
            speed = Math.hypot(stats.x - lastX, stats.z - lastZ) / dt;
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
        if (cfg.on("cps") && !cfg.on("keystrokes"))
            lines.add(Clicks.LEFT.perSecond(now) + " | " + Clicks.RIGHT.perSecond(now) + " CPS");
        if (cfg.on("clock")) lines.add(clock.format(new Date()));
        if (cfg.on("memory")) {
            Runtime rt = Runtime.getRuntime();
            lines.add("Mem " + ((rt.totalMemory() - rt.freeMemory()) >> 20) + " MB");
        }
        if (cfg.on("serverAddr") && stats.server != null) lines.add(stats.server);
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
        int y = 4;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            p.fill(4, y, 10 + p.width(line), y + 12, Theme.HUD_BG);
            p.text(line, 7, y + 2, Theme.TEXT);
            y += 13;
        }
        if (cfg.on("keystrokes")) keystrokes(p, 4, y + 3, now, keys, cfg.on("cps"));
    }

    private void key(Painter p, int x, int y, int w, String label, boolean down) {
        p.fill(x, y, x + w, y + 18, down ? Theme.ACCENT : Theme.HUD_BG);
        p.text(label, x + (w - p.width(label) + 1) / 2, y + 5, down ? Theme.ACCENT_INK : Theme.TEXT);
    }

    private void keystrokes(Painter p, int x, int y, long now, boolean[] keys, boolean cps) {
        key(p, x + 19, y, 18, "W", keys[0]);
        key(p, x, y + 19, 18, "A", keys[1]);
        key(p, x + 19, y + 19, 18, "S", keys[2]);
        key(p, x + 38, y + 19, 18, "D", keys[3]);
        key(p, x, y + 38, 27, cps ? Clicks.LEFT.perSecond(now) + " L" : "LMB", keys[5]);
        key(p, x + 29, y + 38, 27, cps ? "R " + Clicks.RIGHT.perSecond(now) : "RMB", keys[6]);
        p.fill(x, y + 57, x + 56, y + 67, keys[4] ? Theme.ACCENT : Theme.HUD_BG);
        p.fill(x + 16, y + 61, x + 40, y + 63, keys[4] ? Theme.ACCENT_INK : Theme.TEXT);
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
