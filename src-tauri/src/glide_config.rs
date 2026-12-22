//! glide_config.rs — canonical glide/v2 config + per-version core jar dispatch.
//!
//! Rust owns this because it is pure data logic (schema, clamps, presets,
//! which jar belongs to which MC version) shared by the launcher UI and
//! written to `config/glide.json`. The in-game Java mod only renders/toggles;
//! it reads the same file, so 1.21.1 / 26.3 (Fabric) and 1.8.9 (Forge)
//! ports all consume one schema.

use serde_json::{json, Map, Value};

#[derive(Clone, Copy)]
pub struct ModuleDef {
    pub id: &'static str,
    pub label: &'static str,
    pub category: &'static str,
    pub default_on: bool,
}

/// Registry mirrored in the Java mod (`Glide.MODULES`). Keep ids in sync.
pub const MODULES: &[ModuleDef] = &[
    // HUD
    ModuleDef { id: "fps", label: "FPS", category: "HUD", default_on: true },
    ModuleDef { id: "ping", label: "Ping", category: "HUD", default_on: true },
    ModuleDef { id: "coords", label: "Coordinates", category: "HUD", default_on: true },
    ModuleDef { id: "clock", label: "Clock", category: "HUD", default_on: true },
    ModuleDef { id: "cps", label: "CPS", category: "HUD", default_on: true },
    ModuleDef { id: "keystrokes", label: "Keystrokes", category: "HUD", default_on: true },
    ModuleDef { id: "combo", label: "Combo", category: "HUD", default_on: false },
    ModuleDef { id: "reach", label: "Reach", category: "HUD", default_on: false },
    ModuleDef { id: "speed", label: "Speed", category: "HUD", default_on: false },
    ModuleDef { id: "memory", label: "Memory", category: "HUD", default_on: false },
    ModuleDef { id: "direction", label: "Direction", category: "HUD", default_on: false },
    ModuleDef { id: "armorStatus", label: "Armor status", category: "HUD", default_on: true },
    ModuleDef { id: "potionStatus", label: "Potion status", category: "HUD", default_on: true },
    ModuleDef { id: "playtime", label: "Playtime", category: "HUD", default_on: false },
    ModuleDef { id: "serverAddr", label: "Server address", category: "HUD", default_on: false },
    ModuleDef { id: "itemCount", label: "Held item", category: "HUD", default_on: false },
    // Render
    ModuleDef { id: "damageTint", label: "Damage tint", category: "Render", default_on: true },
    ModuleDef { id: "vignette", label: "Vignette", category: "Render", default_on: true },
    ModuleDef { id: "crosshair", label: "Custom crosshair", category: "Render", default_on: true },
    ModuleDef { id: "fullbright", label: "Fullbright", category: "Render", default_on: true },
    ModuleDef { id: "saturation", label: "Saturation", category: "Render", default_on: false },
    ModuleDef { id: "carbonLite", label: "CarbonLite Shader", category: "Render", default_on: true },
    ModuleDef { id: "oldAnimations", label: "Old animations (1.7)", category: "Render", default_on: false },
    ModuleDef { id: "hurtCam", label: "Hurt camera", category: "Render", default_on: true },
    // Player
    ModuleDef { id: "fovChanger", label: "FOV changer", category: "Player", default_on: false },
    ModuleDef { id: "zoom", label: "Zoom (hold C + scroll)", category: "Player", default_on: true },
    ModuleDef { id: "toggleSprint", label: "Toggle sprint", category: "Player", default_on: true },
    ModuleDef { id: "autoRespawn", label: "Auto respawn", category: "Player", default_on: true },
    // Performance
    ModuleDef { id: "fpsUnlock", label: "FPS unlock + no vsync", category: "Performance", default_on: true },
    ModuleDef { id: "entityCull", label: "Entity culling", category: "Performance", default_on: false },
    ModuleDef { id: "particleCull", label: "Particle limit", category: "Performance", default_on: false },
    ModuleDef { id: "disableFog", label: "No fog", category: "Performance", default_on: false },
    ModuleDef { id: "noClouds", label: "No clouds", category: "Performance", default_on: false },
    ModuleDef { id: "lowFire", label: "Low fire", category: "Performance", default_on: false },
    ModuleDef { id: "fpsLimitUnfocused", label: "Background FPS limit", category: "Performance", default_on: false },
    ModuleDef { id: "autoTune", label: "CarbonBoost Autotune", category: "Performance", default_on: true },
];

/// Numeric settings and their valid ranges: (module, key, min, max, default).
pub const SETTINGS: &[(&str, &str, f64, f64, f64)] = &[
    ("cps", "window", 0.5, 5.0, 1.0),
    ("damageTint", "threshold", 1.0, 20.0, 6.0),
    ("damageTint", "intensity", 0.0, 1.0, 0.6),
    ("saturation", "value", 0.0, 2.0, 1.2),
    ("carbonLite", "saturation", 0.5, 2.0, 1.12),
    ("carbonLite", "contrast", 0.5, 2.0, 1.06),
    ("carbonLite", "vignette", 0.0, 0.6, 0.14),
    ("fovChanger", "fov", 30.0, 110.0, 90.0),
    ("zoom", "zoomFov", 10.0, 60.0, 25.0),
    ("crosshair", "gap", 0.0, 20.0, 4.0),
    ("crosshair", "size", 2.0, 30.0, 8.0),
    ("crosshair", "thickness", 1.0, 5.0, 1.0),
    ("keystrokes", "showMouse", 0.0, 1.0, 1.0),
    ("hud", "background", 0.0, 1.0, 1.0),
    ("entityCull", "distance", 16.0, 128.0, 48.0),
    ("particleCull", "perTick", 0.0, 200.0, 40.0),
    ("fpsLimitUnfocused", "fps", 5.0, 60.0, 30.0),
    ("autoTune", "targetFps", 60.0, 2000.0, 240.0),
];

fn default_modules() -> Map<String, Value> {
    MODULES.iter().map(|m| (m.id.to_string(), json!(m.default_on))).collect()
}

/// GLFW_KEY_RIGHT_SHIFT
pub const DEFAULT_MENU_KEY: i64 = 344;

/// Preset module overrides on top of defaults. Unknown name = defaults.
pub fn preset_modules(name: &str) -> Map<String, Value> {
    let mut m = default_modules();
    let set = |m: &mut Map<String, Value>, on: &[&str]| {
        for id in on { m.insert(id.to_string(), json!(true)); }
    };
    let off = |m: &mut Map<String, Value>, ids: &[&str]| {
        for id in ids { m.insert(id.to_string(), json!(false)); }
    };
    match name {
        // PvP: everything informative on, old feel, no vignette wash.
        "pvp" => {
            set(&mut m, &["cps", "combo", "reach", "speed", "direction", "armorStatus",
                         "potionStatus", "damageTint", "oldAnimations"]);
            off(&mut m, &["vignette", "hurtCam", "clock"]);
        }
        // Clean: almost nothing on screen.
        "clean" => {
            off(&mut m, &["ping", "coords", "keystrokes", "crosshair", "fullbright"]);
        }
        // FPS: every frame-saving toggle on.
        "fps" => {
            set(&mut m, &["entityCull", "particleCull", "disableFog", "noClouds", "lowFire",
                         "fpsLimitUnfocused", "autoTune"]);
            off(&mut m, &["vignette", "saturation"]);
        }
        // Streamer/recording: readable basics, no damage flash flooding.
        "streamer" => {
            set(&mut m, &["cps", "clock", "playtime", "serverAddr"]);
            off(&mut m, &["damageTint", "reach", "combo"]);
        }
        _ => {}
    }
    m
}

pub fn preset_settings(name: &str) -> Value {
    match name {
        "pvp" => json!({ "saturation": { "value": 1.15 }, "damageTint": { "threshold": 6.0, "intensity": 0.6 } }),
        _ => json!({}),
    }
}

/// Clamp/merge caller settings onto defaults. Unknown keys are dropped so a
/// typo in the UI can never produce a config the mod misreads.
pub fn normalize_settings(input: &Value) -> Value {
    let mut out = Map::new();
    for (module, key, lo, hi, def) in SETTINGS {
        let v = input.get(module).and_then(|m| m.get(key)).and_then(|v| v.as_f64())
            .unwrap_or(*def).clamp(*lo, *hi);
        out.entry(module.to_string()).or_insert_with(|| json!({}))
            [key] = json!(v);
    }
    Value::Object(out)
}

/// Build the full glide/v2 document. `overrides` (module->bool) wins over the
/// preset, which wins over defaults. Legacy v1 callers still work: they pass
/// the five old booleans as overrides and get a v2 file back.
pub fn build_config(
    preset: &str,
    overrides: &Map<String, Value>,
    settings: &Value,
    refresh_ms: u64,
    instance: &str,
) -> Value {
    build_config_key(preset, overrides, settings, refresh_ms, instance, 0)
}

pub fn build_config_key(
    preset: &str,
    overrides: &Map<String, Value>,
    settings: &Value,
    refresh_ms: u64,
    instance: &str,
    menu_key: i64,
) -> Value {
    let mut modules = preset_modules(preset);
    for (k, v) in overrides {
        if MODULES.iter().any(|m| m.id == k) {
            modules.insert(k.clone(), json!(v.as_bool().unwrap_or(false)));
        }
    }
    // preset settings merge under caller settings
    let mut merged = preset_settings(preset);
    if let (Value::Object(base), Value::Object(extra)) = (&mut merged, settings) {
        for (k, v) in extra {
            match (base.get_mut(k), v) {
                (Some(Value::Object(b)), Value::Object(e)) => {
                    for (ik, iv) in e { b.insert(ik.clone(), iv.clone()); }
                }
                _ => { base.insert(k.clone(), v.clone()); }
            }
        }
    }
    json!({
        "$schema": "glide/v2",
        "enabled": true,
        "preset": if preset.is_empty() { "custom" } else { preset },
        "modules": Value::Object(modules),
        "settings": normalize_settings(&merged),
        "refreshMs": refresh_ms.max(50),
        "menuKey": if menu_key > 0 { menu_key } else { DEFAULT_MENU_KEY },
        // marks menuKey as a real GLFW code, so the mod leaves it alone
        "keysVersion": 2,
        "instance": instance,
    })
}

/// Which core jar (in mod-cache) belongs to a target. The deployed file is
/// always installed as `glide.jar`; only the cache source differs per port.
/// 1.8.9 = Forge (Java 8 runtime, separate loader), 26.x = Fabric on the
/// unobfuscated Mojang-names code (Java 25), 1.21.1 = current Fabric build.
pub fn glide_jar_for(mc_version: &str, loader: &str) -> Option<&'static str> {
    match (mc_version, loader) {
        ("1.8.9", "forge") => Some("glide-1.8.9-forge.jar"),
        (v, "fabric") if v.starts_with("26.") => Some("glide-26.3-fabric.jar"),
        ("1.21.1", "fabric") => Some("glide.jar"),
        _ => None,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn pvp_preset_turns_on_genuinely_important_modules() {
        let c = build_config("pvp", &Map::new(), &json!({}), 250, "son");
        assert_eq!(c["$schema"], "glide/v2");
        for id in ["cps", "keystrokes", "combo", "damageTint", "oldAnimations"] {
            assert_eq!(c["modules"][id], true, "{id}");
        }
        assert_eq!(c["modules"]["vignette"], false);
        assert_eq!(c["modules"]["hurtCam"], false);
    }

    #[test]
    fn menu_key_defaults_to_right_shift_and_fps_preset_culls() {
        let c = build_config("fps", &Map::new(), &json!({}), 250, "son");
        assert_eq!(c["menuKey"], 344);
        assert_eq!(c["keysVersion"], 2);
        assert_eq!(c["modules"]["entityCull"], true);
        assert_eq!(c["settings"]["entityCull"]["distance"], 48.0);
    }

    #[test]
    fn overrides_win_and_unknown_ids_drop() {
        let mut o = Map::new();
        o.insert("fps".into(), json!(false));
        o.insert("bogus".into(), json!(true));
        let c = build_config("pvp", &o, &json!({}), 250, "son");
        assert_eq!(c["modules"]["fps"], false);
        assert!(c["modules"].get("bogus").is_none());
    }

    #[test]
    fn settings_clamp_to_range() {
        let s = normalize_settings(&json!({
            "saturation": { "value": 99.0 },
            "fovChanger": { "fov": 1.0 },
            "evil": { "x": 1.0 }
        }));
        assert_eq!(s["saturation"]["value"], 2.0);
        assert_eq!(s["fovChanger"]["fov"], 30.0);
        assert!(s.get("evil").is_none());
        assert_eq!(s["cps"]["window"], 1.0); // default filled
    }

    #[test]
    fn jar_dispatch_covers_all_three_targets() {
        assert_eq!(glide_jar_for("1.8.9", "forge"), Some("glide-1.8.9-forge.jar"));
        assert_eq!(glide_jar_for("26.3", "fabric"), Some("glide-26.3-fabric.jar"));
        assert_eq!(glide_jar_for("26.4.1", "fabric"), Some("glide-26.3-fabric.jar"));
        assert_eq!(glide_jar_for("1.21.1", "fabric"), Some("glide.jar"));
        assert_eq!(glide_jar_for("1.20.1", "fabric"), None);
        assert_eq!(glide_jar_for("1.8.9", "fabric"), None);
    }
}
