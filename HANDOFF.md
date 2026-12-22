# LunarRs / GLIDE — Handoff Doc

> For the next AI/dev continuing this project. Read this FIRST, then `NEXT.md`.
> Budget target: this file < 20k tokens. Don't bloat it.

---

## 1. What this is

A **Minecraft Java Edition client + launcher** for Windows:

- **Brand:** GLIDE (FPS-boost, renamed from "soar"). Launcher binary/branding: `LunarRs`.
- **Style targets:** Lunar Client UI (clean, dark, minimal), OneClient features (mod/shader/pack management, instances), FastClient (module menu), SK Launcher (version dropdown), CM client (FPS boost preset), Hangar (mod/plugin browsing).
- **Cracked/offline play** works (offline session = MD5 of username). MS login also implemented (`auth.rs`).
- **Standing user instruction:** "whatever u can make out of rust/c++ to reduce memory + CPU usage by max", keep building without stopping to ask, compact context at ~50k tokens, **no AI goyslop** (see §7).

## 2. Where the shit lives

### Repo
```
C:\Users\bhavi\lunar-rs\
├── src-tauri\
│   ├── src\
│   │   ├── main.rs        # Tauri entry
│   │   ├── commands.rs    # all #[tauri::command] fns (launch, export_hud_config, mod install, drag-drop…)
│   │   ├── instance.rs    # Engine, Instance {id,name,mc_version,loader:String,mem_mb,java_path,shaders_enabled}
│   │   ├── launcher.rs    # LaunchPlan, JVM args (GLIDE preset), mem sizing, priority, jar warmup
│   │   ├── versions.rs    # Mojang version manifest, piston assets (8-thread verify/repair), Fabric/NeoForge install
│   │   ├── mods.rs        # Modrinth API, preset essentials, fabric-loader resolution, ensure_core()
│   │   └── auth.rs        # MS login
│   ├── hud-mod\           # GLIDE Fabric mod (Java, Gradle 9 + Loom 1.9-SNAPSHOT)
│   │   ├── build.gradle   # archivesName 'glide', version 1.1.0
│   │   ├── gradle.properties  # mc 1.21.1, yarn 1.21.1+build.3, loader 0.16.9
│   │   └── src\main\
│   │       ├── java\com\lunarrs\glide\Glide.java            # central module, config/glide.json
│   │       ├── java\com\lunarrs\glide\mixin\GlideMixin.java # InGameHud render TAIL, right-shift menu
│   │       └── resources\{fabric.mod.json, glide.mixins.json}   # ⚠ MUST be in resources, not root
│   ├── Cargo.toml         # includes windows-sys 0.59 (thread priority)
│   └── tauri.conf.json
├── frontend\              # vanilla ES modules, ZERO npm. index.html + styles.css + js\{api,home,instances,mods,servers,versions,state,nav,logs,main}.js
├── build-hud.ps1          # gradle build + deploy glide.jar to mod-cache + every instance
├── build-setup.ps1        # release build + NSIS bundle → dist\LunarRs-setup.exe
├── NEXT.md                # rolling round log + status (append, don't rewrite)
└── dist\LunarRs-setup.exe # shipped installer (2.44 MiB)
```

### Runtime state (user machine)
```
%APPDATA%\LunarRs\
├── instances.json          # instance list; 'son' (1.21.1 fabric, selected), '2' (name 'hi', 1.20 fabric), 'smoke' = test-only
├── instances\<id>\{mods,shaderpacks,resourcepacks,config,logs,saves}
├── secrets\session.json    # MS token
└── mod-cache\              # downloaded jars (glide.jar, fabric-loader-*.jar, Modrinth project jars)
%APPDATA%\minecraft\        # shared vanilla cache (versions/assets/libraries)
%USERPROFILE%\.gradle\wrapper\dists\  # cached Gradle 9.9.4 (no winget Gradle!)
```

## 3. How to build & run

```powershell
cd C:\Users\bhavi\lunar-rs

# Rust tests (5 expected, all green):
cargo test --manifest-path src-tauri\Cargo.toml --bin lunar-rs

# Dev run:
npx tauri dev   # only tool for this; tauri CLI already installed

# GLIDE mod:
powershell -ExecutionPolicy Bypass -File build-hud.ps1
#  - bootstraps gradle from cached wrapper dist if missing
#  - sets JAVA_HOME to Temurin 21 inline
#  - copies jar as glide.jar to mod-cache + all instance mods dirs, retires lunarrs-hud.jar*

# Installer:
powershell -ExecutionPolicy Bypass -File build-setup.ps1
# → dist\LunarRs-setup.exe (NSIS). Release compile ≈ 1m48s.
```

## 4. Critical gotchas (learned the hard way)

- **Modrinth API v2 query params must be ARRAYS:** `?loaders=["fabric"]&game_versions=["1.21.1"]` as `format!("[\"{loader}\"]")`. Sending objects made the API ignore filters → latest-MC jars → "Incompatible mods found!" (Sodium mc26.4 etc.). **Fixed in mods.rs; stale jars deleted 12-22; needs a launch to re-download.**
- Modrinth ids: sodium `AANobbMI`, lithium `gvQqBUqZ`, ferritecore `uXXizFIs`, iris `YL57xq9U`, Fabric API `P7dR8mSH`.
- Fabric loader: `meta.fabricmc.net/v2/versions/loader/{mc}` → `maven.fabricmc.net/net/fabricmc/fabric-loader/{ver}/fabric-loader-{ver}.jar`. `latest.json` 404s.
- `fabric.mod.json` MUST be in `hud-mod/src/main/resources/`, not project root — else "Found 1 non-fabric mod" and mixin silently never applies (this was the "right shift does nothing" bug).
- Right shoulder = GLFW code **340**, hardcoded (not a GameOptions field in 1.21.1). Number keys = GLFW 49..53 with edge detection.
- `Instance.loader` is `String`, not the enum — compare strings.
- Machine: 32 GB RAM, often only ~2.9 GB free → heap = min(50% total, 75% free) via cached `mem_info()`. GLIDE JVM preset: Aikar-style G1 (AlwaysPreTouch, G1NewSizePercent=30, MaxNewSizePercent=40, IHOP=15, MaxTenuringThreshold=1, SurvivorRatio=32, MaxMetaspaceSize=512m, UseStringDeduplication). Game process set HIGH priority via windows-sys; jars warmed on 4 threads post-spawn.
- PowerShell on this box: `wmic` is gone (use `Get-CimInstance`), one-level quoting only, curl `%{http_code}` leaks.

## 5. What GLIDE (the mod) does

- `config/glide.json` schema `glide/v1` (legacy `lunar-hud.json` honoured). Modules: `fps, ping, coords, keystrokes, clock` — registry `Glide.MODULES`.
- In-game: **right shift** toggles centered module menu (176px panel, accent ticks, on/off), number keys 1–5 toggle modules, persisted via `State.save()`.
- Launcher side: `export_hud_config` writes glide.json from UI checkboxes; `launch()` runs `mods::install_preset` for fabric instances (Sodium/Lithium/FerriteCore +Iris when shaders on) then `ensure_core()` deploys `mod-cache/glide.jar`. Preset install is fail-soft per item, logs `[glide preset]` via eprintln.

## 6. PENDING (do these in order)

1. **Launch 'son' once** to verify: Modrinth array-filter fix downloads correct 1.21.1 Sodium/Lithium/FerriteCore, no "Incompatible mods", right-shift menu opens, 1–5 toggle, glide.json persists. (Stale wrong-version jars were deleted; re-download is pending.)
2. `cargo test` after mods.rs edit — **not yet run since the fix**.
3. Rebuild `dist\LunarRs-setup.exe` so shipped exe has the filter fix.
4. Append round entry to `NEXT.md` (Modrinth-array fix + this handoff doc).
5. Real-user e2e: fresh create instance → Play → MC opens with essentials + GLIDE.
6. SHA-512 verify for libs/assets (`RemoteFile.sha512` parsed but unused).
7. `git init` + first commit (still NOT in git).
8. Optional: NeoForge UI parity; further Rust memory/CPU cuts.

## 7. Things NOT done because vision/screenshot was OFF

The previous agent session had the **vision encoder disabled** → could not *see* anything:

- **UI:** never visually verified the frontend against Lunar/OneClient screenshots. Layout was written blind from CSS/HTML + one deslop pass. The UI may still look "generic web app" rather than Lunar. If you have vision: screenshot the running app (Tauri window) and compare to Lunar — check spacing rhythm (4px grid), hairline borders at 6–10% white, single tinted neutral ramp, accent `#41b768` used rarely, nested radii 8/4, pixel-art 'L' logo via box-shadow.
- **In-game:** never saw the actual GLIDE HUD/menu render. All HUD work is code-verified only. Check: menu legibility vs in-world backgrounds, FPS/ping text size/position, keystroke widget placement.
- **Installer:** NSIS pages unverified.
- What Lunar should look like: dark neutral panels, thin dividers, no big saturated buttons, settings/modals as compact centered dialogs, module toggles as small tick rows, minimal animation. No gradients-everywhere, no emoji, no rounded-bubble slop.

## 8. No-AI-goyslop rules (user's explicit style demands)

- ONE tinted neutral ramp (hue ~215). Accent green `#41b768` only for active/on states.
- Hairline borders `rgba(232,236,242,0.06–0.10)`, 4px spacing grid, radii 8 outer / 4 inner.
- Text colors: `#E8ECF2` primary, `#7F8896` muted. Panel `#0E1117` at ~94% alpha.
- No emoji in UI. No "✨/🚀" anywhere. No gradient hero text. No glassmorphism blobs.
- Copy like Lunar: short labels, no exclamation marks, no marketing tone.
- In Rust: no `unwrap()` in hot paths, fail-soft with `eprintln!` diagnostics, comments only where non-obvious.

## 9. Quick command cheat-sheet

```powershell
# inspect instance state
Get-Content "$env:APPDATA\LunarRs\instances.json"
Get-ChildItem "$env:APPDATA\LunarRs\instances\son\mods"
# game log
Get-Content "$env:APPDATA\LunarRs\instances\son\logs\latest.log" -Tail 60
# verify mod version targets inside a jar
jar tf "$env:APPDATA\LunarRs\mod-cache\glide.jar"
# modrinth sanity check (1.21.1 + fabric only)
Invoke-RestMethod -Headers @{'User-Agent'='LunarRs/0.1.0'} 'https://api.modrinth.com/v2/project/AANobbMI/version?loaders=["fabric"]&game_versions=["1.21.1"]'
```