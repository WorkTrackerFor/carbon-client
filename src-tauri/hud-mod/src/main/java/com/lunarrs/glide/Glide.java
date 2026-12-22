package com.lunarrs.glide;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.util.InputUtil;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * GLIDE — central client module (config/glide.json, schema glide/v2).
 * One registry drives the launcher configurator (Rust glide_config.rs),
 * the in-game click GUI (right shift) and the HUD renderer, so the
 * 1.21.1 / 26.3 Fabric ports and the 1.8.9 Forge port share one file.
 */
public class Glide implements ClientModInitializer {
    public static final String MOD_ID = "glide";
    public static Path CONFIG_PATH;

    /** {id, label, category, defaultOn} — mirror of Rust glide_config::MODULES. */
    public static final String[][] MODULES = {
        { "fps", "FPS", "HUD", "true" },
        { "ping", "Ping", "HUD", "true" },
        { "coords", "Coordinates", "HUD", "true" },
        { "clock", "Clock", "HUD", "false" },
        { "cps", "CPS", "HUD", "false" },
        { "keystrokes", "Keystrokes", "HUD", "true" },
        { "combo", "Combo", "HUD", "false" },
        { "reach", "Reach", "HUD", "false" },
        { "speed", "Speed", "HUD", "false" },
        { "memory", "Memory", "HUD", "false" },
        { "direction", "Direction", "HUD", "false" },
        { "armorStatus", "Armor status", "HUD", "false" },
        { "potionStatus", "Potion status", "HUD", "false" },
        { "playtime", "Playtime", "HUD", "false" },
        { "serverAddr", "Server address", "HUD", "false" },
        { "itemCount", "Held item", "HUD", "false" },
        { "damageTint", "Damage tint", "Render", "false" },
        { "vignette", "Vignette", "Render", "true" },
        { "crosshair", "Custom crosshair", "Render", "false" },
        { "fullbright", "Fullbright", "Render", "false" },
        { "saturation", "Saturation", "Render", "false" },
        { "carbonLite", "CarbonLite Shader", "Render", "true" },
        { "oldAnimations", "Old animations (1.7)", "Render", "false" },
        { "hurtCam", "Hurt camera", "Render", "true" },
        { "fovChanger", "FOV changer", "Player", "false" },
        { "zoom", "Zoom (hold C)", "Player", "false" },
        { "toggleSprint", "Toggle sprint", "Player", "false" },
        { "entityCull", "Entity culling", "Performance", "false" },
        { "particleCull", "Particle limit", "Performance", "false" },
        { "disableFog", "No fog", "Performance", "false" },
        { "noClouds", "No clouds", "Performance", "false" },
        { "lowFire", "Low fire", "Performance", "false" },
        { "fpsLimitUnfocused", "Background FPS limit", "Performance", "false" },
        { "autoTune", "CarbonBoost Autotune", "Performance", "true" },
    };

    /** {module, key, label, min, max, step, default} — slider rows in the GUI. */
    public static final Object[][] SETTINGS = {
        { "cps", "window", "Window (s)", 0.5, 5.0, 0.5, 1.0 },
        { "damageTint", "threshold", "Below HP", 1.0, 20.0, 1.0, 6.0 },
        { "damageTint", "intensity", "Intensity", 0.0, 1.0, 0.05, 0.6 },
        { "saturation", "value", "Saturation", 0.0, 2.0, 0.05, 1.2 },
        { "carbonLite", "saturation", "Saturation", 0.5, 2.0, 0.01, 1.12 },
        { "carbonLite", "contrast", "Contrast", 0.5, 2.0, 0.01, 1.06 },
        { "carbonLite", "vignette", "Vignette", 0.0, 0.6, 0.01, 0.14 },
        { "fovChanger", "fov", "FOV", 30.0, 110.0, 1.0, 90.0 },
        { "zoom", "zoomFov", "Zoom FOV", 10.0, 60.0, 1.0, 25.0 },
        { "crosshair", "gap", "Gap", 0.0, 20.0, 1.0, 4.0 },
        { "crosshair", "size", "Size", 2.0, 30.0, 1.0, 8.0 },
        { "crosshair", "thickness", "Thickness", 1.0, 5.0, 1.0, 1.0 },
        { "keystrokes", "showMouse", "Show mouse", 0.0, 1.0, 1.0, 1.0 },
        { "hud", "background", "Backgrounds", 0.0, 1.0, 1.0, 1.0 },
        { "entityCull", "distance", "Draw distance", 16.0, 128.0, 4.0, 48.0 },
        { "particleCull", "perTick", "Per tick", 0.0, 200.0, 5.0, 40.0 },
        { "fpsLimitUnfocused", "fps", "Background FPS", 5.0, 60.0, 5.0, 30.0 },
        { "autoTune", "targetFps", "Target FPS", 60.0, 2000.0, 10.0, 240.0 },
    };

    /** Default top-left anchors as fractions of the scaled screen. */
    private static final Map<String, double[]> DEFAULT_POS = new LinkedHashMap<>();
    static {
        DEFAULT_POS.put("fps", new double[] { 0.006, 0.006 });
        DEFAULT_POS.put("ping", new double[] { 0.006, 0.052 });
        DEFAULT_POS.put("coords", new double[] { 0.006, 0.098 });
        DEFAULT_POS.put("direction", new double[] { 0.006, 0.144 });
        DEFAULT_POS.put("speed", new double[] { 0.006, 0.190 });
        DEFAULT_POS.put("reach", new double[] { 0.006, 0.236 });
        DEFAULT_POS.put("combo", new double[] { 0.006, 0.282 });
        DEFAULT_POS.put("cps", new double[] { 0.006, 0.328 });
        DEFAULT_POS.put("memory", new double[] { 0.006, 0.374 });
        DEFAULT_POS.put("clock", new double[] { 0.994, 0.006 });
        DEFAULT_POS.put("serverAddr", new double[] { 0.994, 0.052 });
        DEFAULT_POS.put("playtime", new double[] { 0.994, 0.098 });
        DEFAULT_POS.put("armorStatus", new double[] { 0.994, 0.40 });
        DEFAULT_POS.put("potionStatus", new double[] { 0.994, 0.30 });
        DEFAULT_POS.put("itemCount", new double[] { 0.5, 0.93 });
        DEFAULT_POS.put("keystrokes", new double[] { 0.006, 0.80 });
    }

    /** GLFW_KEY_RIGHT_SHIFT; the default menu key. */
    public static final int DEFAULT_MENU_KEY = 344;

    public static String menuKeyLabel(int code) {
        return switch (code) {
            case 344 -> "Right Shift";
            case 345 -> "Right Ctrl";
            case 260 -> "Insert";
            case 298 -> "F9";
            default -> InputUtil.Type.KEYSYM.createFromCode(code).getLocalizedText().getString();
        };
    }

    /** Configs written before keysVersion 2 used wrong GLFW codes. */
    static int migrateMenuKey(int code) {
        return switch (code) {
            case 342 -> 344; // was Left Alt, meant Right Shift
            case 347 -> 260; // was Right Super, meant Insert
            case 290 -> 298; // was F1, meant F9
            default -> code;
        };
    }

    // ---- live statics filled by mixins (Mouse / attack) ----
    public static final long[] leftClicks = new long[4096];
    public static final long[] rightClicks = new long[4096];
    public static int leftHead, rightHead;
    public static volatile int comboCount = 0;
    public static volatile long lastHitNanos = 0;
    public static final long SESSION_START = System.nanoTime();

    public static void recordClick(boolean left) {
        long now = System.nanoTime();
        if (left) { leftClicks[leftHead & 4095] = now; leftHead++; }
        else { rightClicks[rightHead & 4095] = now; rightHead++; }
    }

    public static int cps(boolean left) {
        long[] ring = left ? leftClicks : rightClicks;
        int head = left ? leftHead : rightHead;
        double windowSec = State.CURRENT.setting("cps", "window", 1.0);
        long cutoff = System.nanoTime() - (long) (windowSec * 1e9);
        int n = 0;
        // newest first, so only the clicks inside the window are visited
        for (int i = head - 1; i >= Math.max(0, head - 4096) && ring[i & 4095] >= cutoff; i--) n++;
        return (int) Math.round(n / windowSec);
    }

    public static void recordHit() {
        comboCount++;
        lastHitNanos = System.nanoTime();
    }

    @Override
    public void onInitializeClient() {
        CONFIG_PATH = FabricLoader.getInstance().getGameDir()
                .resolve("config").resolve("glide.json");
        State.load(CONFIG_PATH);
    }

    public static class State {
        public boolean enabled = true;
        public int menuKey = DEFAULT_MENU_KEY; // GLFW code; rebindable in the GUI
        public long refreshMs = 250;
        public String preset = "";
        public final Map<String, Boolean> modules = new LinkedHashMap<>();
        public final Map<String, Map<String, Double>> settings = new LinkedHashMap<>();
        public final Map<String, double[]> positions = new LinkedHashMap<>();
        public final Map<String, Double> scales = new LinkedHashMap<>();

        public static State CURRENT = new State();

        public boolean on(String id) { return modules.getOrDefault(id, Boolean.TRUE); }

        public double setting(String module, String key, double def) {
            Map<String, Double> m = settings.get(module);
            return m == null ? def : m.getOrDefault(key, def);
        }

        public double[] pos(String id) {
            double[] p = positions.get(id);
            if (p != null) return p;
            double[] d = DEFAULT_POS.get(id);
            return d != null ? d : new double[] { 0.006, 0.006 };
        }

        public double scale(String id) { return scales.getOrDefault(id, 1.0); }

        public static State defaults() {
            State s = new State();
            for (String[] def : MODULES) s.modules.put(def[0], Boolean.parseBoolean(def[3]));
            for (Object[] sd : SETTINGS) {
                s.settings.computeIfAbsent((String) sd[0], k -> new LinkedHashMap<>())
                        .put((String) sd[1], (Double) sd[6]);
            }
            return s;
        }

        /** Apply a named preset exactly as the Rust launcher side does. */
        public void applyPreset(String name) {
            State d = defaults();
            modules.clear(); modules.putAll(d.modules);
            settings.clear();
            d.settings.forEach((k, v) -> settings.put(k, new LinkedHashMap<>(v)));
            preset = name;
            switch (name) {
                case "fps" -> {
                    for (String id : new String[] { "entityCull", "particleCull", "disableFog",
                            "noClouds", "lowFire", "fpsLimitUnfocused" })
                        modules.put(id, true);
                    modules.put("vignette", false);
                    modules.put("saturation", false);
                }
                case "pvp" -> {
                    for (String id : new String[] { "cps", "combo", "reach", "speed", "direction",
                            "armorStatus", "potionStatus", "damageTint", "oldAnimations" })
                        modules.put(id, true);
                    modules.put("vignette", false);
                    modules.put("hurtCam", false);
                    modules.put("clock", false);
                    settings.get("saturation").put("value", 1.15);
                }
                case "clean" -> {
                    for (String id : new String[] { "ping", "coords", "keystrokes", "crosshair", "fullbright" })
                        modules.put(id, false);
                }
                case "streamer" -> {
                    for (String id : new String[] { "cps", "clock", "playtime", "serverAddr" })
                        modules.put(id, true);
                    for (String id : new String[] { "damageTint", "reach", "combo" })
                        modules.put(id, false);
                }
                default -> { }
            }
        }

        public static void load(Path path) {
            State s = defaults();
            Path legacy = path.getParent() == null ? null
                    : path.getParent().resolve("lunar-hud.json");
            for (Path p : new Path[] { path, legacy }) {
                if (p == null || !Files.exists(p)) continue;
                try {
                    JsonObject root = JsonParser.parseString(Files.readString(p)).getAsJsonObject();
                    if (root.has("enabled")) s.enabled = root.get("enabled").getAsBoolean();
                    if (root.has("menuKey")) {
                        int key = root.get("menuKey").getAsInt();
                        s.menuKey = root.has("keysVersion") ? key : migrateMenuKey(key);
                    }
                    if (root.has("refreshMs")) s.refreshMs = Math.max(50, root.get("refreshMs").getAsLong());
                    if (root.has("preset")) s.preset = root.get("preset").getAsString();
                    if (root.has("modules") && root.get("modules").isJsonObject()) {
                        JsonObject m = root.getAsJsonObject("modules");
                        for (String[] def : MODULES)
                            if (m.has(def[0])) s.modules.put(def[0], m.get(def[0]).getAsBoolean());
                    }
                    if (root.has("settings") && root.get("settings").isJsonObject()) {
                        JsonObject st = root.getAsJsonObject("settings");
                        for (Object[] sd : SETTINGS) {
                            String mod = (String) sd[0], key = (String) sd[1];
                            if (st.has(mod) && st.get(mod).isJsonObject()
                                    && st.getAsJsonObject(mod).has(key)) {
                                double lo = (Double) sd[3], hi = (Double) sd[4];
                                double v = st.getAsJsonObject(mod).get(key).getAsDouble();
                                s.settings.computeIfAbsent(mod, k -> new LinkedHashMap<>())
                                        .put(key, Math.max(lo, Math.min(hi, v)));
                            }
                        }
                    }
                    if (root.has("positions") && root.get("positions").isJsonObject()) {
                        JsonObject ps = root.getAsJsonObject("positions");
                        for (Map.Entry<String, JsonElement> e : ps.entrySet()) {
                            JsonArray a = e.getValue().getAsJsonArray();
                            if (a.size() == 2)
                                s.positions.put(e.getKey(), new double[] { a.get(0).getAsDouble(), a.get(1).getAsDouble() });
                        }
                    }
                    if (root.has("scales") && root.get("scales").isJsonObject()) {
                        JsonObject sc = root.getAsJsonObject("scales");
                        for (Map.Entry<String, JsonElement> e : sc.entrySet())
                            s.scales.put(e.getKey(), Math.max(0.5, Math.min(2.5, e.getValue().getAsDouble())));
                    }
                    break; // first existing file wins
                } catch (Throwable t) {
                    System.err.println("[glide] bad config " + p + ": " + t);
                }
            }
            CURRENT = s;
        }

        public static void save(State s) {
            try {
                JsonObject root = new JsonObject();
                root.addProperty("$schema", "glide/v2");
                root.addProperty("enabled", s.enabled);
                root.addProperty("menuKey", s.menuKey);
                root.addProperty("keysVersion", 2);
                root.addProperty("preset", s.preset);
                root.addProperty("refreshMs", s.refreshMs);
                JsonObject m = new JsonObject();
                s.modules.forEach(m::addProperty);
                root.add("modules", m);
                JsonObject st = new JsonObject();
                s.settings.forEach((mod, kv) -> {
                    JsonObject o = new JsonObject();
                    kv.forEach(o::addProperty);
                    st.add(mod, o);
                });
                root.add("settings", st);
                JsonObject ps = new JsonObject();
                s.positions.forEach((id, xy) -> {
                    JsonArray a = new JsonArray();
                    a.add(xy[0]); a.add(xy[1]);
                    ps.add(id, a);
                });
                root.add("positions", ps);
                JsonObject sc = new JsonObject();
                s.scales.forEach(sc::addProperty);
                root.add("scales", sc);
                Files.createDirectories(CONFIG_PATH.getParent());
                Files.writeString(CONFIG_PATH, root.toString());
            } catch (Throwable t) {
                System.err.println("[glide] save failed: " + t);
            }
        }

        public static List<Object[]> settingsOf(String module) {
            List<Object[]> out = new ArrayList<>();
            for (Object[] sd : SETTINGS) if (sd[0].equals(module)) out.add(sd);
            return out;
        }

        public static List<String[]> modulesOf(String category) {
            List<String[]> out = new ArrayList<>();
            for (String[] def : MODULES)
                if (category.equals("All") || def[2].equals(category)) out.add(def);
            return out;
        }

        @Override public String toString() { return Arrays.toString(MODULES); }
    }
}
