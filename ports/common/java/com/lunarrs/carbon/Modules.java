package com.lunarrs.carbon;

/** Module catalog shared by every port. Ids match the launcher (carbon_config.rs). */
public final class Modules {
    public static final class Module {
        public final String id, label, category, description;
        public final boolean defaultOn;
        /** true = only the 1.8.9 build implements it */
        public final boolean legacyOnly;

        Module(String id, String label, String category, String description,
               boolean defaultOn, boolean legacyOnly) {
            this.id = id;
            this.label = label;
            this.category = category;
            this.description = description;
            this.defaultOn = defaultOn;
            this.legacyOnly = legacyOnly;
        }
    }

    private static Module m(String id, String label, String cat, String desc, boolean on) {
        return new Module(id, label, cat, desc, on, false);
    }

    private static Module legacy(String id, String label, String cat, String desc, boolean on) {
        return new Module(id, label, cat, desc, on, true);
    }

    public static final Module[] ALL = {
        m("fps", "FPS", "HUD", "Frames per second", true),
        m("ping", "Ping", "HUD", "Server latency", true),
        m("coords", "Coordinates", "HUD", "XYZ position", true),
        m("direction", "Direction", "HUD", "Compass heading", false),
        m("speed", "Speed", "HUD", "Blocks per second", false),
        m("cps", "CPS", "HUD", "Clicks per second", true),
        m("keystrokes", "Keystrokes", "HUD", "WASD, space, mouse", true),
        m("clock", "Clock", "HUD", "Local time", false),
        m("memory", "Memory", "HUD", "Java memory used", false),
        m("serverAddr", "Server address", "HUD", "Current server", false),
        legacy("armorStatus", "Armor status", "HUD", "Armor and durability", true),
        legacy("potionStatus", "Potion status", "HUD", "Effects and timers", true),
        m("damageTint", "Damage tint", "Visual", "Red edges at low HP", true),
        m("fullbright", "Fullbright", "Visual", "See in the dark", true),
        legacy("crosshair", "Crosshair", "Visual", "Your own crosshair", false),
        m("carbonLite", "CarbonLite", "Visual", "Colour shader, costs FPS", false),
        m("zoom", "Zoom", "Player", "Hold C to zoom", true),
        m("fovChanger", "FOV changer", "Player", "Fixed field of view", false),
        m("toggleSprint", "Toggle sprint", "Player", "Always sprint forward", true),
        legacy("autoRespawn", "Auto respawn", "Player", "Skip the death screen", false),
        legacy("fpsUnlock", "FPS unlock", "Player", "No frame cap or vsync", true),
    };

    public static boolean defaultOn(String id) {
        for (Module module : ALL) if (module.id.equals(id)) return module.defaultOn;
        return false;
    }

    private Modules() {}
}
