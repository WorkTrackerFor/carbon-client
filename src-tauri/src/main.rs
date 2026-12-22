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
        .run(tauri::generate_context!())
        .expect("carbon client runtime error");
}
