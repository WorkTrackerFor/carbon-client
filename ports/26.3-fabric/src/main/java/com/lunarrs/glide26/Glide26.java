package com.lunarrs.glide26;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * GLIDE core for Minecraft 26.3 (Fabric, unobfuscated Mojang names, SDL input).
 * Reads the same config/glide.json (glide/v2) written by the Carbon launcher
 * and the 1.21.1 mod. Menu keys are stored in the config as GLFW codes
 * (shared schema); this port maps them to SDL scancodes at read time.
 */
public class Glide26 implements ClientModInitializer {
    public static Path CONFIG_PATH;

    /** {id,label,defaultOn} — the subset implemented in this port. */
    public static final String[][] MODULES = {
        { "fps", "FPS", "true" },
        { "ping", "Ping", "true" },
        { "coords", "Coordinates", "true" },
        { "clock", "Clock", "false" },
        { "cps", "CPS", "false" },
        { "keystrokes", "Keystrokes", "true" },
        { "damageTint", "Damage tint", "false" },
        { "fullbright", "Fullbright", "false" },
        { "fovChanger", "FOV changer", "false" },
        { "zoom", "Zoom", "false" },
        { "toggleSprint", "Toggle sprint", "false" },
        { "hurtCamFix", "No hurt tilt (old feel)", "false" },
        { "carbonLite", "CarbonLite Shader", "true" },
    };

    /** GLFW menu-key code -> SDL scancode (26.x input backend). */
    public static int toSdlKey(int glfw) {
        return switch (glfw) {
            case 342, 344 -> 229; // right shift (342: older configs)
            case 345 -> 228; // right ctrl
            case 347, 260 -> 73; // insert
            case 96 -> 53;   // backquote
            case 290, 298 -> 66; // F9
            case 320 -> 98;  // numpad 0
            default -> 229;
        };
    }

    public static final long[] leftClicks = new long[4096];
    public static final long[] rightClicks = new long[4096];
    public static int leftHead, rightHead;

    public static void recordClick(boolean left) {
        long now = System.nanoTime();
        if (left) { leftClicks[leftHead & 4095] = now; leftHead++; }
        else { rightClicks[rightHead & 4095] = now; rightHead++; }
    }

    public static int cps(boolean left) {
        long[] ring = left ? leftClicks : rightClicks;
        int head = left ? leftHead : rightHead;
        long cutoff = System.nanoTime() - 1_000_000_000L;
        int n = 0;
        for (int i = Math.max(0, head - 4096); i < head; i++)
            if (ring[i & 4095] >= cutoff) n++;
        return n;
    }

    @Override
    public void onInitializeClient() {
        CONFIG_PATH = FabricLoader.getInstance().getGameDir()
                .resolve("config").resolve("glide.json");
        State.load(CONFIG_PATH);
    }

    public static class State {
        public boolean enabled = true;
        public int menuKeyGlfw = 344;
        public final Map<String, Boolean> modules = new LinkedHashMap<>();
        public final Map<String, Map<String, Double>> settings = new LinkedHashMap<>();
        public static State CURRENT = new State();

        public boolean on(String id) { return modules.getOrDefault(id, Boolean.TRUE); }
        public int menuKeySdl() { return toSdlKey(menuKeyGlfw); }

        public double setting(String m, String k, double def) {
            Map<String, Double> x = settings.get(m);
            return x == null ? def : x.getOrDefault(k, def);
        }

        public static State defaults() {
            State s = new State();
            for (String[] d : MODULES) s.modules.put(d[0], Boolean.parseBoolean(d[2]));
            return s;
        }

        public static void load(Path path) {
            State s = defaults();
            if (Files.exists(path)) {
                try {
                    JsonObject root = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                    if (root.has("enabled")) s.enabled = root.get("enabled").getAsBoolean();
                    if (root.has("menuKey")) s.menuKeyGlfw = root.get("menuKey").getAsInt();
                    if (root.has("modules") && root.get("modules").isJsonObject()) {
                        JsonObject m = root.getAsJsonObject("modules");
                        for (String[] d : MODULES)
                            if (m.has(d[0])) s.modules.put(d[0], m.get(d[0]).getAsBoolean());
                    }
                    if (root.has("settings") && root.get("settings").isJsonObject()) {
                        JsonObject st = root.getAsJsonObject("settings");
                        for (var e : st.entrySet()) {
                            if (!e.getValue().isJsonObject()) continue;
                            Map<String, Double> kv = new LinkedHashMap<>();
                            for (var inner : e.getValue().getAsJsonObject().entrySet())
                                if (inner.getValue().isJsonPrimitive())
                                    kv.put(inner.getKey(), inner.getValue().getAsDouble());
                            s.settings.put(e.getKey(), kv);
                        }
                    }
                } catch (Throwable t) {
                    System.err.println("[glide26] bad config: " + t);
                }
            }
            CURRENT = s;
        }

        public static void save(State s) {
            try {
                JsonObject root = new JsonObject();
                root.addProperty("$schema", "glide/v2");
                root.addProperty("enabled", s.enabled);
                root.addProperty("menuKey", s.menuKeyGlfw);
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
                Files.createDirectories(CONFIG_PATH.getParent());
                Files.writeString(CONFIG_PATH, root.toString());
            } catch (Throwable t) {
                System.err.println("[glide26] save failed: " + t);
            }
        }
    }
}
