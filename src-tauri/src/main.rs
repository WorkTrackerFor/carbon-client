// main.rs — Carbon Client entry point: Tauri builder + command registration.
#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

mod auth;
mod commands;
mod glide_config;
mod instance;
mod launcher;
mod mods;
mod versions;

use commands::AppState;
use instance::Engine;
use std::sync::atomic::AtomicBool;
use std::sync::Arc;
use tauri::Manager;

fn main() {
    let engine = Engine::new().expect("cannot create Carbon Client data directory");

    tauri::Builder::default()
        .manage(AppState {
            engine,
            auth_cancel: Arc::new(AtomicBool::new(false)),
        })
        .invoke_handler(tauri::generate_handler![
            commands::get_state,
            commands::create_instance,
            commands::delete_instance,
            commands::select_instance,
            commands::set_mem,
            commands::set_java,
            commands::set_shaders,
            commands::save_settings,
            commands::add_offline_account,
            commands::select_account,
            commands::remove_account,
            commands::login_microsoft,
            commands::cancel_microsoft_login,
            commands::save_session,
            commands::list_mods,
            commands::toggle_mod,
            commands::install_preset,
            commands::apply_ultra_options,
            commands::launch,
            commands::open_data_dir,
            commands::export_hud_config,
            commands::load_hud_config,
            commands::glide_modules,
            commands::list_versions,
            commands::install_version,
            commands::is_version_installed,
            commands::install_server,
            commands::hangar_browse,
            commands::hangar_install,
            commands::drop_files,
        ])
        .setup(|app| {
            // fresh installs: seed the GLIDE core jars bundled as Tauri
            // resources into mod-cache so ensure_core has something to deploy
            let state = app.state::<AppState>();
            let engine = state.engine.clone();
            // every install gets a playable 1.8.9 PVP target by default
            if !versions::is_installed(&engine, "1.8.9", "forge") {
                let e = engine.clone();
                let h = app.handle().clone();
                std::thread::spawn(move || {
                    let _ = versions::install_version(&h, &e, "1.8.9", "forge");
                });
            }
            let cache = engine.data_dir.join("mod-cache");
            if let Ok(res) = app.path().resource_dir() {
                for name in [
                    "glide.jar",
                    "glide-26.3-fabric.jar",
                    "glide-1.8.9-forge.jar",
                ] {
                    let src = res.join(name);
                    let dst = cache.join(name);
                    // always refresh, so a launcher update delivers its new mod jars
                    if src.is_file() {
                        let _ = std::fs::copy(&src, &dst);
                    }
                }
            }
            Ok(())
        })
        .run(tauri::generate_context!())
        .expect("carbon client runtime error");
}
