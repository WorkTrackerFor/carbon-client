package com.lunarrs.carbon;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.InputStreamReader;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.Charset;

/**
 * config/carbon.json, written by the launcher and the in-game menu.
 * The whole document is kept, so saving never drops keys this port ignores.
 * A pre-rename glide.json is picked up once. Java 8, Gson 2.2 compatible.
 */
public final class Config {
    private static final Charset UTF8 = Charset.forName("UTF-8");
    public static Config CURRENT = new Config(null, new JsonObject());

    private final File file;
    private final JsonObject root;

    private Config(File file, JsonObject root) {
        this.file = file;
        this.root = root;
    }

    public static void load(File configDir) {
        File file = new File(configDir, "carbon.json");
        File source = file.isFile() ? file : new File(configDir, "glide.json");
        JsonObject root = new JsonObject();
        if (source.isFile()) {
            try (Reader r = new InputStreamReader(new FileInputStream(source), UTF8)) {
                root = new JsonParser().parse(r).getAsJsonObject();
            } catch (Exception e) {
                System.err.println("[carbon] bad config: " + e);
            }
        }
        CURRENT = new Config(file, root);
    }

    public void save() {
        if (file == null) return;
        root.addProperty("$schema", "carbon/v2");
        try {
            file.getParentFile().mkdirs();
            try (Writer w = new OutputStreamWriter(new FileOutputStream(file), UTF8)) {
                w.write(root.toString());
            }
        } catch (Exception e) {
            System.err.println("[carbon] save failed: " + e);
        }
    }

    private static JsonObject child(JsonObject parent, String key) {
        JsonElement e = parent.get(key);
        if (e != null && e.isJsonObject()) return e.getAsJsonObject();
        JsonObject made = new JsonObject();
        parent.add(key, made);
        return made;
    }

    public boolean enabled() {
        JsonElement e = root.get("enabled");
        return e == null || !e.isJsonPrimitive() || e.getAsBoolean();
    }

    /** GLFW key code. */
    public int menuKey() {
        JsonElement e = root.get("menuKey");
        return e != null && e.isJsonPrimitive() ? e.getAsInt() : 344;
    }

    public boolean on(String id) {
        JsonElement e = child(root, "modules").get(id);
        return e != null && e.isJsonPrimitive() ? e.getAsBoolean() : Modules.defaultOn(id);
    }

    public void toggle(String id) {
        boolean next = !on(id);
        child(root, "modules").addProperty(id, next);
        // a hand-tuned module list is no longer the named preset
        root.addProperty("preset", "custom");
        save();
    }

    /** Name of the last applied preset, or "" / "custom". */
    public String preset() {
        JsonElement e = root.get("preset");
        return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
    }

    public double setting(String module, String key, double fallback) {
        JsonElement e = child(child(root, "settings"), module).get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsDouble() : fallback;
    }

    public void set(String module, String key, double value) {
        child(child(root, "settings"), module).addProperty(key, value);
    }

    /**
     * Built-in presets, kept identical to carbon_config.rs (preset_modules and
     * preset_settings). Resets every module to its default, applies the preset
     * overrides, then saves.
     */
    public void applyPreset(String preset) {
        JsonObject modules = new JsonObject();
        for (Modules.Module m : Modules.ALL) modules.addProperty(m.id, m.defaultOn);
        root.add("modules", modules);
        root.addProperty("preset", preset);
        if ("pvp".equals(preset)) {
            toggleAll(new String[] { "cps", "combo", "reach", "speed", "direction", "armorStatus",
                    "potionStatus", "damageTint", "oldAnimations" }, true);
            toggleAll(new String[] { "vignette", "hurtCam", "clock" }, false);
            set("saturation", "value", 1.15);
            set("damageTint", "threshold", 6.0);
            set("damageTint", "intensity", 0.6);
        } else if ("clean".equals(preset)) {
            toggleAll(new String[] { "ping", "coords", "keystrokes", "crosshair", "fullbright" }, false);
        } else if ("fps".equals(preset)) {
            toggleAll(new String[] { "entityCull", "particleCull", "disableFog", "noClouds", "lowFire",
                    "fpsLimitUnfocused", "autoTune" }, true);
            toggleAll(new String[] { "vignette", "saturation" }, false);
        } else if ("streamer".equals(preset)) {
            toggleAll(new String[] { "cps", "clock", "playtime", "serverAddr" }, true);
            toggleAll(new String[] { "damageTint", "reach", "combo" }, false);
        }
        save();
    }

    private void toggleAll(String[] ids, boolean on) {
        JsonObject modules = child(root, "modules");
        for (String id : ids) modules.addProperty(id, on);
    }
}
