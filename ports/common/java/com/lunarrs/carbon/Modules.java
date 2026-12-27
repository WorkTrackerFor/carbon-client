package com.lunarrs.carbon;

/** Module catalog shared by every port. Ids match the launcher (carbon_config.rs). */
public final class Modules {
    /** Bit flags for the ports that implement a module. */
    public static final int OLD = 1, NEW = 2, BOTH = OLD | NEW;

    public static final class Module {
        public final String id, label, category, description;
        public final boolean defaultOn;
        /** Bit mask of the ports that actually implement this module. */
        public final int ports;

        Module(String id, String label, String category, String description,
               boolean defaultOn, int ports) {
            this.id = id;
            this.label = label;
            this.category = category;
            this.description = description;
            this.defaultOn = defaultOn;
            this.ports = ports;
        }

        public boolean onPort(boolean legacy) {
            return (ports & (legacy ? OLD : NEW)) != 0;
        }
    }

    private static Module m(String id, String label, String cat, String desc, boolean on) {
        return new Module(id, label, cat, desc, on, BOTH);
    }

    private static Module old(String id, String label, String cat, String desc, boolean on) {
        return new Module(id, label, cat, desc, on, OLD);
    }

    private static Module modern(String id, String label, String cat, String desc, boolean on) {
        return new Module(id, label, cat, desc, on, NEW);
    }

    /** Rail order in the in-game menu. */
    public static final String[] CATEGORIES = { "HUD", "Render", "Player", "Performance" };

    public static final Module[] ALL = {
        // ---- HUD ----
        m("fps", "FPS", "HUD", "Frames per second", true),
        m("ping", "Ping", "HUD", "Server latency", true),
        m("coords", "Coordinates", "HUD", "XYZ position", true),
        m("clock", "Clock", "HUD", "Local time", true),
        m("cps", "CPS", "HUD", "Clicks per second", true),
        m("keystrokes", "Keystrokes", "HUD", "WASD, space, mouse", true),
        m("combo", "Combo", "HUD", "Consecutive hits landed", false),
        m("reach", "Reach", "HUD", "Distance to targeted entity", false),
        m("speed", "Speed", "HUD", "Blocks per second", false),
        m("memory", "Memory", "HUD", "Java memory used", false),
        m("direction", "Direction", "HUD", "Compass heading", false),
        m("armorStatus", "Armor status", "HUD", "Armor and durability", true),
        m("potionStatus", "Potion status", "HUD", "Effects and timers", true),
        m("playtime", "Playtime", "HUD", "Session timer", false),
        m("serverAddr", "Server address", "HUD", "Current server", false),
        m("itemCount", "Held item", "HUD", "Held item and count", false),
        // ---- Render ----
        m("damageTint", "Damage tint", "Render", "Red edges at low HP", true),
        m("vignette", "Vignette", "Render", "Vanilla screen vignette", true),
        m("crosshair", "Crosshair", "Render", "Custom size and gap crosshair", true),
        m("fullbright", "Fullbright", "Render", "See in the dark", true),
        m("saturation", "Saturation", "Render", "Colour saturation grade", false),
        m("carbonLite", "CarbonLite", "Render", "Colour shader, costs FPS", false),
        // not implemented by either port: hidden from the in-game list
        new Module("oldAnimations", "Old animations", "Render", "1.7-style feel", false, 0),
        modern("hurtCam", "Hurt camera", "Render", "Camera tilt when hurt", true),
        // ---- Player ----
        m("fovChanger", "FOV changer", "Player", "Fixed field of view", false),
        m("zoom", "Zoom", "Player", "Hold C to zoom", true),
        m("toggleSprint", "Toggle sprint", "Player", "Always sprint forward", true),
        m("autoRespawn", "Auto respawn", "Player", "Skip the death screen", true),
        // ---- Performance ----
        m("fpsUnlock", "FPS cap", "Performance", "Stable frame cap (default 260), vsync off once", true),
        modern("entityCull", "Entity culling", "Performance", "Skip far mobs and items", false),
        modern("particleCull", "Particle limit", "Performance", "Cap new particles per tick", false),
        modern("disableFog", "No fog", "Performance", "Removes distance fog", false),
        modern("noClouds", "No clouds", "Performance", "Stops drawing clouds", false),
        modern("lowFire", "Low fire", "Performance", "Lowers the on-fire overlay", false),
        modern("fpsLimitUnfocused", "Background FPS", "Performance", "Caps FPS while tabbed out", false),
        modern("autoTune", "CarbonBoost Autotune", "Performance", "Trims effects to hold target FPS", true),
    };

    public static boolean defaultOn(String id) {
        for (Module module : ALL) if (module.id.equals(id)) return module.defaultOn;
        return false;
    }

    public static Module byId(String id) {
        if (id == null) return null;
        for (Module module : ALL) if (module.id.equals(id)) return module;
        return null;
    }

    private Modules() {}
}
