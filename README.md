# LunarRs — Lunar-style Minecraft Java client & launcher (Rust + Tauri)

Dark, minimal launcher that runs **real, isolated Fabric / NeoForge / Vanilla instances**
with mod / shaderpack / resourcepack management, a Performance Preset, JVM flag presets,
and HUD-config export for a companion Fabric HUD mod.

## Project tree

```
lunar-rs/
├── Cargo.toml                  # workspace (members: src-tauri)
├── build-setup.ps1             # -> dist\LunarRs-setup.exe (NSIS)
├── NEXT.md                     # handoff notes for next chat
├── src-tauri/
│   ├── Cargo.toml
│   ├── build.rs
│   ├── tauri.conf.json         # NSIS bundle, WebView2 bootstrapper
│   ├── capabilities/default.json
│   ├── icons/                  # icon.png / icon.ico
│   └── src/
│       ├── main.rs             # tauri::Builder + command registration
│       ├── instance.rs         # profiles, isolated gameDirs, secrets, session
│       ├── mods.rs             # .jar <-> .jar.disabled, Performance Preset, Modrinth downloads
│       ├── launcher.rs         # Java detection, lib/asset resolution, JVM presets, log streaming
│       └── commands.rs         # Tauri command surface
└── frontend/                   # zero-npm vanilla UI (withGlobalTauri)
    ├── index.html              # Home / Instances & Mods / Launch Logs views
    ├── styles.css              # dark Lunar-like theme
    └── app.js                  # frontend state + components
```

## State locations (nothing hardcoded)

| What | Where |
|---|---|
| Instances registry + per-instance gameDir | `%APPDATA%\LunarRs\instances.json`, `%APPDATA%\LunarRs\instances\<id>\` |
| Secrets (token/uuid/name) | `%APPDATA%\LunarRs\secrets\session.json` |
| Shared mod cache | `%APPDATA%\LunarRs\mod-cache\` |
| Vanilla libs/versions/assets | `%APPDATA%\.minecraft` (shared) |

## Verify (PowerShell, from repo root)

```powershell
cargo check --workspace          # compile engine + app
cargo test  --workspace          # (add unit tests; see NEXT.md)
cargo tauri dev                  # live dev window (needs WebView2 runtime)
.\build-setup.ps1                # build dist\LunarRs-setup.exe
```

First launch: create instance → set session (future UI; file-based for now):
```powershell
'{"name":"Steve","uuid":"...","token":"..."}' | Set-Content "$env:APPDATA\LunarRs\secrets\session.json"
```

## Notes

- JVM presets: **Safe** (G1, 50 ms pause target, parallel ref proc) vs **Performance**
  (extra G1 tuning). No cargo-culted flags. RAM slider, 0 = auto (50% of physical RAM).
- **Glide — FPS Boost** (the performance preset) installs Sodium + Lithium + FerriteCore
  (+ Iris when shaders on), Fabric loader for fabric profiles; user mods untouched.
- Cracked/offline play: toggle on Home, optional username; session UUID is the
  vanilla-compatible MD5 `OfflinePlayer:` hash, so cracked servers match.
- Logs stream from the real child process via `log-line` Tauri events.