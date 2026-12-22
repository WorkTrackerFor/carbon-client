package com.lunarrs.glide189;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.util.LinkedHashMap;
import java.util.Map;

/** glide/v2 config shared with the 1.21.1 / 26.3 ports (same file format). */
public class State189 {
    public boolean enabled = true;
    public int menuKey = 344; // GLFW code (shared schema), mapped in Glide189
    public final Map<String, Boolean> modules = new LinkedHashMap<>();
    public final Map<String, Map<String, Double>> settings = new LinkedHashMap<>();
    public static State189 CURRENT = new State189();
    public static File CONFIG_FILE;

    // PVP-max defaults: everything a Lunar/Feather 1.8.9 player wants, on.
    static final String[][] MODULES = {
        { "fps", "true" }, { "ping", "true" }, { "coords", "true" }, { "clock", "true" },
        { "cps", "true" }, { "keystrokes", "true" }, { "damageTint", "true" },
        { "vignette", "true" }, { "crosshair", "true" }, { "fullbright", "true" },
        { "fovChanger", "false" }, { "zoom", "true" }, { "toggleSprint", "true" },
        { "carbonLite", "true" },
        { "autoRespawn", "true" }, { "fpsUnlock", "true" },
        { "armorStatus", "true" }, { "potionStatus", "true" },
    };

    /** Seed values persisted into glide.json so the shared schema stays complete. */
    static final String[][] SETTINGS_DEFAULTS = {
        { "carbonLite", "saturation", "1.12" },
        { "carbonLite", "contrast", "1.06" },
        { "carbonLite", "vignette", "0.14" },
    };

    public boolean on(String id) {
        Boolean b = modules.get(id);
        return b == null || b;
    }

    public double setting(String m, String k, double def) {
        Map<String, Double> x = settings.get(m);
        if (x == null) return def;
        Double v = x.get(k);
        return v == null ? def : v;
    }

    public static void load(File configDir) {
        CONFIG_FILE = new File(configDir, "glide.json");
        State189 s = new State189();
        for (String[] d : MODULES) s.modules.put(d[0], Boolean.parseBoolean(d[1]));
        if (CONFIG_FILE.exists()) {
            try (FileReader r = new FileReader(CONFIG_FILE)) {
                JsonObject root = new JsonParser().parse(r).getAsJsonObject();
                if (root.has("enabled")) s.enabled = root.get("enabled").getAsBoolean();
                if (root.has("menuKey")) s.menuKey = root.get("menuKey").getAsInt();
                if (root.has("modules") && root.get("modules").isJsonObject()) {
                    JsonObject m = root.getAsJsonObject("modules");
                    for (String[] d : MODULES)
                        if (m.has(d[0])) s.modules.put(d[0], m.get(d[0]).getAsBoolean());
                }
                if (root.has("settings") && root.get("settings").isJsonObject()) {
                    JsonObject st = root.getAsJsonObject("settings");
                    for (Map.Entry<String, com.google.gson.JsonElement> e : st.entrySet()) {
                        if (!e.getValue().isJsonObject()) continue;
                        Map<String, Double> kv = new LinkedHashMap<>();
                        for (Map.Entry<String, com.google.gson.JsonElement> in
                                : e.getValue().getAsJsonObject().entrySet())
                            if (in.getValue().isJsonPrimitive())
                                kv.put(in.getKey(), in.getValue().getAsDouble());
                        s.settings.put(e.getKey(), kv);
                    }
                }
            } catch (Throwable t) {
                System.err.println("[glide189] bad config: " + t);
            }
        }
        for (String[] d : SETTINGS_DEFAULTS) {
            Map<String, Double> kv = s.settings.get(d[0]);
            if (kv == null) {
                kv = new LinkedHashMap<String, Double>();
                s.settings.put(d[0], kv);
            }
            if (!kv.containsKey(d[1])) kv.put(d[1], Double.valueOf(Double.parseDouble(d[2])));
        }
        CURRENT = s;
    }

    public static void save(State189 s) {
        if (CONFIG_FILE == null) return;
        try {
            JsonObject root = new JsonObject();
            root.addProperty("$schema", "glide/v2");
            root.addProperty("enabled", s.enabled);
            root.addProperty("menuKey", s.menuKey);
            JsonObject m = new JsonObject();
            for (Map.Entry<String, Boolean> e : s.modules.entrySet())
                m.addProperty(e.getKey(), e.getValue());
            root.add("modules", m);
            JsonObject st = new JsonObject();
            for (Map.Entry<String, Map<String, Double>> e : s.settings.entrySet()) {
                JsonObject o = new JsonObject();
                for (Map.Entry<String, Double> kv : e.getValue().entrySet())
                    o.addProperty(kv.getKey(), kv.getValue());
                st.add(e.getKey(), o);
            }
            root.add("settings", st);
            CONFIG_FILE.getParentFile().mkdirs();
            try (FileWriter w = new FileWriter(CONFIG_FILE)) {
                w.write(root.toString());
            }
        } catch (Throwable t) {
            System.err.println("[glide189] save failed: " + t);
        }
    }
}
