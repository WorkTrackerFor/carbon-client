//! commands.rs — Tauri command surface (UI <-> engine bridge).
use serde::Serialize;
use serde_json::json;
use std::fs;
use std::path::PathBuf;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::Arc;
use tauri::{Emitter, State};

use crate::instance::{AccountRecord, Engine, InstanceStore, LauncherSettings, Loader, PublicAccount};
use crate::launcher::{self, FlagPreset};
use crate::mods::{self, Kind};
use crate::versions::{self, CatalogVersion, HangarProject};

pub struct AppState {
    pub engine: Engine,
    pub auth_cancel: Arc<AtomicBool>,
}

fn engine<'s>(state: &'s State<'_, AppState>) -> &'s Engine {
    &state.engine
}

#[derive(Serialize)]
pub struct UiState {
    pub data_dir: String,
    pub mc_dir: String,
    pub store: InstanceStore,
    pub java: Vec<launcher::JavaRuntime>,
    pub accounts: Vec<PublicAccount>,
    pub active_account: Option<PublicAccount>,
    pub settings: LauncherSettings,
    pub ram_total_mb: u64,
    pub ram_free_mb: u64,
    pub ram_auto_mb: u32,
}

#[tauri::command]
pub fn get_state(state: State<AppState>) -> UiState {
    let e = engine(&state);
    let acct_store = e.load_accounts();
    let active_id = acct_store.active().map(|a| a.id.as_str());
    let active_account = acct_store.active().map(|a| a.to_public(active_id));
    let (total, free) = launcher::mem_info();
    UiState {
        data_dir: e.data_dir.to_string_lossy().to_string(),
        mc_dir: e.mc_dir.to_string_lossy().to_string(),
        store: e.load_store(),
        java: launcher::detect_java(),
        accounts: acct_store.to_public(),
        active_account,
        settings: e.load_settings(),
        ram_total_mb: total,
        ram_free_mb: free,
        ram_auto_mb: launcher::resolve_mem_mb(0),
    }
}

#[tauri::command]
pub fn create_instance(
    state: State<AppState>,
    id: String,
    name: String,
    mc_version: String,
    loader: String,
    carbon: bool,
) -> Result<InstanceStore, String> {
    let e = engine(&state);
    e.create_instance(&id, &name, &mc_version, Loader::from_str(&loader), carbon)
        .map_err(|e| e.to_string())?;
    Ok(e.load_store())
}

#[tauri::command]
pub fn delete_instance(state: State<AppState>, id: String) -> Result<InstanceStore, String> {
    let e = engine(&state);
    e.delete_instance(&id).map_err(|e| e.to_string())?;
    Ok(e.load_store())
}

#[tauri::command]
pub fn select_instance(state: State<AppState>, id: String) -> Result<InstanceStore, String> {
    let e = engine(&state);
    let mut store = e.load_store();
    store.selected = Some(id);
    e.save_store(&store).map_err(|e| e.to_string())?;
    Ok(store)
}

#[tauri::command]
pub fn set_mem(state: State<AppState>, id: String, mem_mb: u32) -> Result<InstanceStore, String> {
    let e = engine(&state);
    let mut store = e.load_store();
    if let Some(i) = store.instances.iter_mut().find(|i| i.id == id) {
        i.mem_mb = mem_mb;
    }
    e.save_store(&store).map_err(|e| e.to_string())?;
    Ok(store)
}

#[tauri::command]
pub fn set_java(
    state: State<AppState>,
    id: String,
    java_path: Option<String>,
) -> Result<InstanceStore, String> {
    let e = engine(&state);
    let mut store = e.load_store();
    if let Some(i) = store.instances.iter_mut().find(|i| i.id == id) {
        i.java_path = java_path;
    }
    e.save_store(&store).map_err(|e| e.to_string())?;
    Ok(store)
}

#[tauri::command]
pub fn set_shaders(
    state: State<AppState>,
    id: String,
    enabled: bool,
) -> Result<InstanceStore, String> {
    let e = engine(&state);
    let mut store = e.load_store();
    if let Some(i) = store.instances.iter_mut().find(|i| i.id == id) {
        i.shaders_enabled = enabled;
    }
    e.save_store(&store).map_err(|e| e.to_string())?;
    Ok(store)
}

#[tauri::command]
pub fn save_settings(
    state: State<AppState>,
    jvm_preset: String,
    width: u32,
    height: u32,
    ms_client_id: String,
    auto_fps_boost: bool,
) -> Result<LauncherSettings, String> {
    let e = engine(&state);
    let s = LauncherSettings {
        jvm_preset,
        width: width.clamp(640, 3840),
        height: height.clamp(480, 2160),
        ms_client_id: ms_client_id.trim().to_string(),
        auto_fps_boost,
    };
    e.save_settings(&s).map_err(|e| e.to_string())?;
    Ok(s)
}

// ---------------- accounts ----------------

#[tauri::command]
pub fn add_offline_account(
    state: State<AppState>,
    username: String,
) -> Result<Vec<PublicAccount>, String> {
    let e = engine(&state);
    let valid = crate::instance::validate_username(&username).map_err(|e| e.to_string())?;
    let mut store = e.load_accounts();
    store.upsert(AccountRecord::offline(&valid), true);
    e.save_accounts(&store).map_err(|e| e.to_string())?;
    Ok(store.to_public())
}

#[tauri::command]
pub fn select_account(state: State<AppState>, id: String) -> Result<Vec<PublicAccount>, String> {
    let e = engine(&state);
    let mut store = e.load_accounts();
    if !store.accounts.iter().any(|a| a.id == id) {
        return Err("Account not found".into());
    }
    store.active_id = Some(id);
    e.save_accounts(&store).map_err(|e| e.to_string())?;
    Ok(store.to_public())
}

#[tauri::command]
pub fn remove_account(state: State<AppState>, id: String) -> Result<Vec<PublicAccount>, String> {
    let e = engine(&state);
    let mut store = e.load_accounts();
    store.remove(&id);
    e.save_accounts(&store).map_err(|e| e.to_string())?;
    Ok(store.to_public())
}

/// Microsoft device-code login (runs on background thread inside async command).
#[tauri::command]
pub async fn login_microsoft(
    app: tauri::AppHandle,
    state: State<'_, AppState>,
    client_id: Option<String>,
) -> Result<PublicAccount, String> {
    let cancel = state.auth_cancel.clone();
    cancel.store(false, Ordering::Relaxed);
    let data_dir = state.engine.data_dir.clone();
    let mc_dir = state.engine.mc_dir.clone();

    if let Some(cid) = client_id.as_deref().map(str::trim).filter(|s| !s.is_empty()) {
        let mut s = state.engine.load_settings();
        s.ms_client_id = cid.to_string();
        let _ = state.engine.save_settings(&s);
    }

    let rec = tauri::async_runtime::spawn_blocking(move || {
        let temp_engine = Engine { data_dir, mc_dir };
        crate::auth::login_microsoft(&app, &temp_engine, cancel, client_id.as_deref())
    })
    .await
    .map_err(|e| e.to_string())?
    .map_err(|e| e.to_string())?;

    let id = rec.id.clone();
    Ok(rec.to_public(Some(&id)))
}

#[tauri::command]
pub fn cancel_microsoft_login(state: State<AppState>) {
    state.auth_cancel.store(true, Ordering::Relaxed);
}

#[tauri::command]
pub fn save_session(
    state: State<AppState>,
    name: String,
    uuid: String,
    token: String,
) -> Result<crate::instance::SessionInfo, String> {
    let e = engine(&state);
    let s = crate::instance::SessionInfo {
        name,
        uuid,
        token,
        account_type: "legacy".into(),
        xuid: "0".into(),
    };
    e.save_session(&s).map_err(|e| e.to_string())?;
    Ok(s)
}

// ---------------- mods / files ----------------

#[tauri::command]
pub fn list_mods(
    state: State<AppState>,
    id: String,
    kind: String,
) -> Result<Vec<mods::ModEntry>, String> {
    let e = engine(&state);
    mods::list_files(&mods::sub_dir(&e.game_dir(&id), Kind::from_str(&kind)))
        .map_err(|e| e.to_string())
}

#[tauri::command]
pub fn toggle_mod(
    state: State<AppState>,
    id: String,
    kind: String,
    file: String,
) -> Result<Vec<mods::ModEntry>, String> {
    let e = engine(&state);
    let dir = mods::sub_dir(&e.game_dir(&id), Kind::from_str(&kind));
    mods::toggle(&dir, &file).map_err(|e| e.to_string())?;
    mods::list_files(&dir).map_err(|e| e.to_string())
}

/// Carbon Boost: install the performance mod stack now.
/// Runs off the UI thread because it downloads.
#[tauri::command]
pub async fn install_preset(
    state: State<'_, AppState>,
    id: String,
    shaders: bool,
    carbon: bool,
) -> Result<Vec<mods::ModEntry>, String> {
    let data_dir = state.engine.data_dir.clone();
    let mc_dir = state.engine.mc_dir.clone();
    tauri::async_runtime::spawn_blocking(move || {
        let e = Engine { data_dir, mc_dir };
        let inst = e.instance(&id).ok_or("no such instance")?;
        let game_dir = e.game_dir(&id);
        // Iris only pays off when there is a pack to load.
        let shaders = shaders && mods::has_shaderpack(&game_dir);
        mods::install_preset(
            &game_dir,
            &e.data_dir.join("mod-cache"),
            &inst.mc_version,
            &inst.loader,
            shaders,
            carbon || inst.carbon,
        )
        .map_err(|e| e.to_string())
    })
    .await
    .map_err(|e| e.to_string())?
}

/// Rewrite the profile's options.txt with the Ultra FPS video settings.
#[tauri::command]
pub fn apply_ultra_options(state: State<AppState>, id: String) -> Result<(), String> {
    let e = engine(&state);
    e.instance(&id).ok_or("no such instance")?;
    let inst = e.instance(&id).ok_or("no such instance")?;
    mods::apply_ultra_options(&e.game_dir(&id), &inst.mc_version).map_err(|e| e.to_string())
}

#[tauri::command]
pub async fn launch(
    state: State<'_, AppState>,
    app: tauri::AppHandle,
    id: String,
    mem_mb: u32,
    preset: String,
    shaders: bool,
    offline: bool,
    username: Option<String>,
) -> Result<u32, String> {
    let data_dir = state.engine.data_dir.clone();
    let mc_dir = state.engine.mc_dir.clone();
    tauri::async_runtime::spawn_blocking(move || {
        let e = Engine { data_dir, mc_dir };
        launch_blocking(&e, app, id, mem_mb, preset, shaders, offline, username)
    })
    .await
    .map_err(|e| e.to_string())?
}

#[allow(clippy::too_many_arguments)]
fn launch_blocking(
    e: &Engine,
    app: tauri::AppHandle,
    id: String,
    mem_mb: u32,
    preset: String,
    shaders: bool,
    offline: bool,
    username: Option<String>,
) -> Result<u32, String> {
    let inst = e.instance(&id).ok_or("no such instance")?;
    let settings = e.load_settings();

    let session = if offline {
        if let Some(raw) = username.as_deref().map(str::trim).filter(|s| !s.is_empty()) {
            let valid = crate::instance::validate_username(raw).map_err(|e| e.to_string())?;
            let mut store = e.load_accounts();
            store.upsert(AccountRecord::offline(&valid), true);
            let _ = e.save_accounts(&store);
            crate::instance::SessionInfo::offline(&valid)
        } else {
            let store = e.load_accounts();
            if let Some(a) = store.active().filter(|a| a.kind == "offline") {
                a.to_session()
            } else {
                crate::instance::SessionInfo::offline("Player")
            }
        }
    } else {
        let store = e.load_accounts();
        if let Some(active) = store.active() {
            if active.kind == "microsoft" {
                let refreshed =
                    crate::auth::refresh_if_needed(e, active).map_err(|err| err.to_string())?;
                refreshed.to_session()
            } else {
                active.to_session()
            }
        } else if let Some(raw) = username.as_deref().map(str::trim).filter(|s| !s.is_empty()) {
            let valid = crate::instance::validate_username(raw).map_err(|e| e.to_string())?;
            let mut store = e.load_accounts();
            store.upsert(AccountRecord::offline(&valid), true);
            let _ = e.save_accounts(&store);
            crate::instance::SessionInfo::offline(&valid)
        } else {
            return Err("Add an offline username or sign in with Microsoft first.".into());
        }
    };

    // Default video: frame cap raised + vsync off, applied once per profile
        // (first launch; after that the user's own tweaks are preserved).
        let gd = e.game_dir(&id);
        if !gd.join("options.txt.before-ultra").exists() {
            if let Err(err) = mods::apply_ultra_options(&gd, &inst.mc_version) {
                eprintln!("[carbon] default video settings skipped: {err}");
            }
        }

        let plan = {
            if let Err(err) = mods::ensure_core(
            &e.game_dir(&id),
            &inst.mc_version,
            &inst.loader,
        ) {
            eprintln!("[carbon] core deploy failed: {err}");
        }
        if let Err(err) = crate::versions::repair_assets(&app, e, &inst.mc_version) {
            eprintln!("[carbon] asset repair failed: {err}");
        }
        // A failed boost never blocks the launch; it is retried next time.
        if settings.auto_fps_boost || inst.carbon {
            let log = |line: String| {
                let _ = app.emit("log-line", json!({ "pid": 0, "line": line }));
            };
            log("[launcher] checking Carbon Boost mods...".into());
            // Shaders toggle on but no pack installed: skip Iris, use Sodium Extra.
            let effective_shaders = shaders && mods::has_shaderpack(&gd);
            if shaders && !effective_shaders {
                log("[launcher] no shader pack found; Iris stays off".into());
            }
            if let Err(err) = mods::install_preset(
                &gd,
                &e.data_dir.join("mod-cache"),
                &inst.mc_version,
                &inst.loader,
                effective_shaders,
                inst.carbon,
            ) {
                log(format!("[launcher] Carbon Boost skipped: {err}"));
            }
        }
        launcher::build_plan(
            e,
            &inst,
            &session,
            mem_mb,
            FlagPreset::from_str(&preset),
            settings.width,
            settings.height,
            None,
        )
        .map_err(|e| e.to_string())?
    };

    let mut store = e.load_store();
    if let Some(i) = store.instances.iter_mut().find(|i| i.id == id) {
        i.shaders_enabled = shaders;
        i.mem_mb = mem_mb;
    }
    let _ = e.save_store(&store);

    let (pid, rx) = launcher::spawn(&plan).map_err(|e| e.to_string())?;
    launcher::stream_logs(app.clone(), rx, pid);
    Ok(pid)
}

#[tauri::command]
pub fn open_data_dir(state: State<AppState>) -> Result<(), String> {
    let dir = &engine(&state).data_dir;
    std::process::Command::new("explorer")
        .arg(dir)
        .spawn()
        .map_err(|e| e.to_string())?;
    Ok(())
}

// ---------------- versions / servers / hangar ----------------

#[tauri::command]
pub fn list_versions(
    app: tauri::AppHandle,
    state: State<AppState>,
    snapshots: bool,
) -> Result<Vec<CatalogVersion>, String> {
    versions::load_catalog(&app, engine(&state), snapshots).map_err(|e| e.to_string())
}

#[tauri::command]
pub fn install_version(
    app: tauri::AppHandle,
    state: State<AppState>,
    mc_version: String,
    loader: String,
) -> Result<String, String> {
    versions::install_version(&app, engine(&state), &mc_version, &loader)
        .map_err(|e| e.to_string())
}

#[tauri::command]
pub fn is_version_installed(
    state: State<AppState>,
    mc_version: String,
    loader: String,
) -> bool {
    versions::is_installed(engine(&state), &mc_version, &loader)
}

#[tauri::command]
pub fn install_server(
    app: tauri::AppHandle,
    state: State<AppState>,
    mc_version: String,
    kind: String,
) -> Result<String, String> {
    versions::install_server(&app, engine(&state), &mc_version, &kind)
        .map_err(|e| e.to_string())
}

#[tauri::command]
pub fn hangar_browse(_state: State<AppState>, offset: u32) -> Result<Vec<HangarProject>, String> {
    versions::hangar_browse(offset).map_err(|e| e.to_string())
}

#[tauri::command]
pub fn hangar_install(
    state: State<AppState>,
    owner: String,
    slug: String,
    mc_version: String,
    kind: String,
) -> Result<String, String> {
    versions::hangar_install(engine(&state), &owner, &slug, &mc_version, &kind)
        .map_err(|e| e.to_string())
}

/// Drag & drop: copy dropped files into the selected instance folder.
#[tauri::command]
pub fn drop_files(
    state: State<AppState>,
    id: String,
    kind: String,
    paths: Vec<String>,
) -> Result<String, String> {
    let e = engine(&state);
    let dir = mods::sub_dir(&e.game_dir(&id), Kind::from_str(&kind));
    fs::create_dir_all(&dir).map_err(|e| e.to_string())?;
    let mut n = 0;
    for p in &paths {
        let src = PathBuf::from(p);
        if !src.is_file() {
            continue;
        }
        let ext = src
            .extension()
            .map(|x| x.to_string_lossy().to_ascii_lowercase())
            .unwrap_or_default();
        let ok = matches!(ext.as_str(), "jar" | "zip" | "mrpack" | "png" | "json" | "txt");
        if !ok {
            continue;
        }
        if let Some(fname) = src.file_name() {
            fs::copy(&src, dir.join(fname)).map_err(|e| e.to_string())?;
            n += 1;
        }
    }
    Ok(format!("Dropped {n} file(s) into {}", dir.display()))
}

/// HUD configurator: write config/carbon.json (carbon/v2) for the Carbon mod.
#[tauri::command]
pub fn export_hud_config(
    state: State<AppState>,
    id: String,
    show_fps: bool,
    show_ping: bool,
    show_keystrokes: bool,
    show_coords: bool,
    show_clock: bool,
    refresh_ms: u64,
    preset: Option<String>,
    modules_json: Option<String>,
    settings_json: Option<String>,
    menu_key: Option<i64>,
) -> Result<String, String> {
    let e = engine(&state);
    let cfg_dir = e.game_dir(&id).join("config");
    fs::create_dir_all(&cfg_dir).map_err(|e| e.to_string())?;
    adopt_old_config(&cfg_dir);
    let path: PathBuf = cfg_dir.join("carbon.json");

    let parse_obj = |s: &Option<String>| -> serde_json::Map<String, serde_json::Value> {
        s.as_deref()
            .and_then(|t| serde_json::from_str::<serde_json::Value>(t).ok())
            .and_then(|v| {
                if let serde_json::Value::Object(m) = v {
                    Some(m)
                } else {
                    None
                }
            })
            .unwrap_or_default()
    };
    let mut overrides = parse_obj(&modules_json);
    let legacy = [
        ("fps", show_fps),
        ("ping", show_ping),
        ("keystrokes", show_keystrokes),
        ("coords", show_coords),
        ("clock", show_clock),
    ];
    for (k, v) in legacy {
        overrides.entry(k.to_string()).or_insert_with(|| json!(v));
    }
    // Keep what only the in-game editor sets: HUD layout and other settings.
    let previous: serde_json::Value = fs::read_to_string(&path)
        .ok()
        .and_then(|s| serde_json::from_str(&s).ok())
        .unwrap_or_default();
    let mut merged = previous["settings"].as_object().cloned().unwrap_or_default();
    merged.extend(parse_obj(&settings_json));
    let settings = serde_json::Value::Object(merged);
    let mut doc = crate::carbon_config::build_config_key(
        preset.as_deref().unwrap_or(""),
        &overrides,
        &settings,
        refresh_ms,
        &id,
        menu_key.unwrap_or(0),
    );
    for key in ["positions", "scales"] {
        if let Some(v) = previous.get(key) {
            doc[key] = v.clone();
        }
    }
    fs::write(&path, serde_json::to_string_pretty(&doc).unwrap()).map_err(|e| e.to_string())?;
    Ok(path.to_string_lossy().to_string())
}

/// Full module catalog for the launcher configurator UI.
#[tauri::command]
pub fn carbon_modules() -> Vec<serde_json::Value> {
    crate::carbon_config::MODULES
        .iter()
        .map(|m| {
            json!({
                "id": m.id, "label": m.label, "category": m.category, "defaultOn": m.default_on
            })
        })
        .collect()
}

/// Read current instance config/carbon.json so the Modules tab reflects saved state.
#[tauri::command]
pub fn load_hud_config(state: State<AppState>, id: String) -> Option<serde_json::Value> {
    let cfg_dir = engine(&state).game_dir(&id).join("config");
    adopt_old_config(&cfg_dir);
    let path = cfg_dir.join("carbon.json");
    let raw = fs::read_to_string(path).ok()?;
    serde_json::from_str(&raw).ok()
}

/// Keep settings saved before the rename from glide.json to carbon.json.
fn adopt_old_config(cfg_dir: &std::path::Path) {
    let (old, new) = (cfg_dir.join("glide.json"), cfg_dir.join("carbon.json"));
    if old.is_file() && !new.exists() {
        let _ = fs::rename(old, new);
    }
}
