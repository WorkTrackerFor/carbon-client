# NEXT.md — handoff for the next chat

Project: **LunarRs** — Lunar-style Minecraft launcher (Tauri v2 + Rust, zero npm).
Location: `C:\Users\bhavi\lunar-rs` · Branch: none yet (no git init).

## Round 2026-12-22 ~13:20 — right-shift fix + Rust optimization pass

- **Right shift now works**: root cause was `fabric.mod.json` living at project root instead of `src/main/resources` → jar had NO fabric.mod.json → loader said "Found 1 non-fabric mod: glide.jar" → entrypoint/mixin never ran. Moved + jar rebuilt (verified inside jar).
- **Modrinth preset IDs were wrong**: P7dR8mSH = Fabric API (not Sodium). Correct: sodium **AANobbMI**, lithium **gvQqBUqZ**, ferritecore **uXXizFIs** (slug ferrite-core), iris YL57xq9U. `install_preset` is now per-item resilient (one 404 no longer kills the preset); fabric-loader resolved via meta.fabricmc.net (maven latest.json 404s).
- **Heap now scales to FREE RAM** (`mem_info()` cached, one PS query): auto = min(50% total, 75% free), clamp 2048–8192. User machine: 32 GB total / ~3 GB free → old code gave 8 GB heap + AlwaysPreTouch = swap-thrash = "laggy asf". Now ~2.3 GB.
- **GLIDE JVM flags +=** `-XX:MaxMetaspaceSize=512m`, `-XX:+UseStringDeduplication`; junk trailing args (`LunarRs`, mem) + duplicate `--version` removed from game args.
- **Child process priority HIGH** (windows-sys OpenProcess+SetPriorityClass) — Windows schedules MC ahead of background apps.
- **Jar warmup**: after spawn, launcher reads all classpath jars in parallel (4 threads) → OS file cache hot before world join.
- **Assets: 8-thread parallel verify+fetch** — existing non-empty objects skipped, zero-byte/partial re-downloaded (fixes "Missing sound" spam from interrupted downloads), live progress via monitor thread.
- 5/5 tests green; setup exe fresh (2.44 MiB); glide.jar deployed (with fabric.mod.json this time).

## Round 2026-12-22 ~07:15 — GLIDE central module

- **Companion mod promoted to the GLIDE central module** (`src-tauri/hud-mod/`, id `glide` v1.1.0):
  - One jar combines everything: module registry (fps, ping, coords, keystrokes, **clock**) + **in-game module menu**.
  - **Right shift opens the module menu** (GLFW 340 — not a GameOptions field in 1.21.1); number keys 1–5 toggle modules with accent tick + on/off state; toggles persist to `config/glide.json` (schema `glide/v1`), legacy `lunar-hud.json` honoured as fallback.
  - Package renamed `com.lunarrs.hud` → `com.lunarrs.glide`; `archivesName = 'glide'`; jar `glide-1.1.0.jar` deployed as `glide.jar` to mod-cache + all instances (legacy `lunarrs-hud.jar` retired).
- **Essentials auto-install on Play** (`commands.rs launch`): fabric instances now run `mods::install_preset` before every launch (cached; no-op when present) → fabric-loader + Sodium/Lithium/FerriteCore (+Iris w/ shaders) + **`mods::ensure_core`** drops `mod-cache/glide.jar` into the instance's mods and renames legacy hud jar to `.disabled`.
- **Launcher HUD configurator** now exports `config/glide.json` with the clock module (`show_clock` param, `hud-clock` checkbox); section renamed "GLIDE modules"; hint: right shift in game.
- Setup exe rebuilt fresh (`dist\LunarRs-setup.exe`), all 5 cargo tests green.

## Status (2026-12-22 ~00:30)

- ✅ **Frontend fully modularized** — `frontend/app.js` (432-line monolith) DELETED, replaced by ES modules under `frontend/js/`:
  - `state.js` — shared `S {state, currentId, modsKind, catalog, hangarOffset}`, `$`, `esc`, `RELEASES()`
  - `api.js` — Tauri bridge (`invoke`, `onInstallProgress`, `onLogLine`)
  - `nav.js` — view switching (`initNav`, `showView`)
  - `home.js` — play card: `selected()`, `renderSession()`, `renderHome()`, `playNow()`, `initHome()`
  - `versions.js` — catalog: `loadCatalog()`, `PICKS` chips, `doInstall()`, `initVersions()`
  - `instances.js` — list: `renderInstances()`, `initInstances()`, `setRefresh()` pattern
  - `mods.js` — mods list + GLIDE preset + drag-drop (`initMods`)
  - `servers.js` — server install + Hangar paging (`initServers`, `loadHangar`)
  - `logs.js` — log stream (`initLogs`)
  - `main.js` — bootstrap: `refresh()` → renderers + `loadCatalog`; wires all inits.
  - Cross-module: named fn imports (hoisted, ESM cycles OK), `setRefresh` injection from main, ctx-free `init()` pattern.
- ✅ **Deslop pass 2** — `styles.css` (257 lines) + `index.html` rewritten:
  - ONE tinted neutral ramp (`--bg:#0c0f15 … --hair-2`), accent `#41b768` restricted to Play button / online pill / selected-item tick / brand-dot / progress-fill.
  - Hairline borders 6–10%, 4px spacing grid, nested radii 8/4, weights 400/500 only, tabular-nums.
  - Sentence-case copy, no emoji icons, no all-caps eyebrows, no gradients/glows.
  - Signature: pixel-art "L" via `box-shadow` 8px grid in `.hero-mark::before` + accent `brand-dot` + accent left-tick on `.item.selected`.
- ✅ **MS login** (`auth.rs`) — device-code flow: devicecode → poll (authorization_pending/slow_down, 300s) → XBL (rpsti=XDRS, uhs from DisplayClaims.xui[0].uhs) → XSTS → `login_with_xsts` → `/player/profile` → `dash_uuid`. E0277 fixed (post_json → `serde_json::from_value`), `Token`→`token`, `DisplayClaims`→`display_claims` serde renames.
- ✅ **Drag-and-drop mods** — Tauri `getCurrentWindow().onDragDropEvent` → `drop_files` command → `renderMods`.
- ✅ **Warning cleanup** — all 13 warnings gone (underscore prefixes, `#[allow(dead_code)]`, serde renames).
- ✅ **Unit tests** in `launcher.rs` `#[cfg(test)]`:
  - `rule_formats_both_ways` — string `allow/disallow` + os filters, bool `value:true`, empty = allow, last-wins
  - `maven_paths` — guava → `com/google/guava/…jar`; `@classifier natives-windows`; weird-name fallback
  - `interpolation` — `${auth_xbl}` replaced, `${auth_player}` untouched, `${natives_root}/x`
  - `merge_child_wins_libraries_union` — KnotClient wins mainClass, libs `[com.parent:lib:1.0, net.fabricmc:fabric-loader:0.16.9]` deduped, parent arguments survive
  - Plus existing smoke `versions::tests::install_fabric_and_build_plan` (1.21.1 fabric real install).
- ✅ **Companion HUD mod** `src-tauri/hud-mod/` — `lunarrs-hud` v1.0.0 Fabric BUILT + deployed (mod-cache + all 3 instances). Loom bumped 1.7→**1.9** (Gradle 9.9.4 compat); `HudConfig.load` rewritten to locals (static-context fix); `GameOptions` key bindings renamed to 1.21.1 yarn (`forwardKey/leftKey/backKey/rightKey/jumpKey/sneakKey`). Built with cached gradle 9.9.4 dist (no winget package exists — `build-hud.ps1` now falls back to `~\.gradle\wrapper\dists\**\bin\gradle.bat` + auto-detects Temurin JAVA_HOME).
- ✅ **`dist\LunarRs-setup.exe` FRESH** — 2,549,835 bytes (00:24:56), rebuilt from this round's Rust + frontend.
- ✅ **All 5 tests green** — `maven_paths` fixed (LWJGL natives use `:` not `@` classifier → `maven_to_relpath` now handles both `name.split('@').nth(1).or_else(parts[3])`).
- ✅ **Dev-window smoke** — `cargo tauri dev` compiled clean, webview up, ES modules load (no 404/errors). Window closed after check.

## Key architecture facts

- State: `%APPDATA%\LunarRs` (instances.json, instances/<id>/, secrets/, mod-cache/). Shared vanilla cache `%APPDATA%\.minecraft`.
- Mod toggle = `.jar` <-> `.jar.disabled`. Perf preset Modrinth ids: Sodium `P7dR8mSH`, Lithium `gmjmRQ0A`, FerriteCore `kYu9RLKM`, Iris `YL57xq9U`.
- Offline/cracked: `SessionInfo::offline(name)` MD5 UUID. MS: device-code → `dash_uuid`.
- Fabric profile: NO client jar (vanilla rides classpath, KnotClient injects), NO assetIndex (parent provides). NeoForge prefix: MC 1.x → `maj.min`.
- GLIDE JVM preset = heap-scaled Aikar-style G1 flags (`FlagPreset::Performance`, region 8/12/16M by heap, AlwaysPreTouch, G1NewSizePercent=30, MaxNewSizePercent=40, ReservePercent=20, IHOP=15, MaxTenuringThreshold=1, SurvivorRatio=32, PerfDisableSharedMem, UnlockExperimentalVMOptions).

## Verify commands

```powershell
cd C:\Users\bhavi\lunar-rs
cargo test --bin lunar-rs            # 4 launcher unit tests + install_fabric smoke
cargo tauri dev                      # live window — ES modules must load (no 404)
.\build-setup.ps1                    # -> dist\LunarRs-setup.exe
.\src-tauri\hud-mod\build-hud.ps1   # build lunarrs-hud jar (needs gradle)
```

## Backlog

1. **Real-user playthrough** — create instance → Play (auto-install) → MC opens with GLIDE flags + HUD jar visible. MS login e2e. Drag-drop e2e. NeoForge e2e.
2. **SHA-512 verify** for libs/assets (`RemoteFile.sha512` unused).
3. **git init + commit**.
4. Optional: NeoForge UI parity with Fabric (currently both go through `install_version`).

## Gotchas

- tauri-build wants BMP-based ICO (`cargo tauri icon`). NSIS toolchain pre-extracted in `%LOCALAPPDATA%\tauri\`.
- No Node/npm — frontend is vanilla ES modules over tauri protocol (`withGlobalTauri:true`, `frontendDist:../frontend`).
- reqwest blocking needs `json` feature. Hangar API: `/api/v1/projects?offset&limit`, versions `/api/v1/projects/{owner}/{slug}/versions`.
- PowerShell via shell tool: `Select-String` context piping works; avoid interactive `for /d`.
- `cargo tauri dev` watcher shares target lock with `cargo test` — serialize long builds.
- `post_json` in auth.rs returns `serde_json::Value` — use `serde_json::from_value(...)`, NOT `.try_into()`.
- ESM circular imports OK (hoisted fn declarations) — `instances.js` imports `playNow` from `home.js`, fine.~13:45 HANDOFF.md added - full handoff doc (state locations, build cmds, gotchas, pending list, vision-off gaps, no-goyslop rules). Modrinth array-filter fix in, stale mc26.4 jars deleted, cargo test 5/5 green after fix. Next: launch son once to re-download 1.21.1 mods + rebuild setup.exe.

## Round 2026-12-22 ~14:30 � Carbon rebrand + GLIDE v2 (26 modules) + 26.3/1.8.9 ports

- **Rename LunarRs -> Carbon Client**: tauri productName/title, frontend brand, installer `dist\Carbon-setup.exe`. Data dir stays `%APPDATA%\LunarRs` (existing instances keep working); internal crate/ident unchanged.
- **Research**: see `RESEARCH.md` (Lunar/Soar/Fast/Fuse/OneClient module pull, Rust boundary, version matrix).
- **Rust (`src-tauri/src/glide_config.rs`, new)**: canonical glide/v2 schema � 26-module catalog, presets (pvp/clean/streamer), settings clamps, `glide_jar_for` dispatch (1.8.9-forge / 26.x-fabric / 1.21.1-fabric). `export_hud_config` extended (preset/modulesJson/settingsJson/menuKey); new `glide_modules` command feeds the launcher configurator. 9/9 cargo tests green.
- **Clean launches**: `launch()` no longer auto-installs Sodium/Lithium/FerriteCore/Iris � only the exact-target `glide.jar` is deployed. Perf preset is opt-in via the Mods tab button.
- **Any version**: legacy `minecraftArguments` (1.8.9) now parsed; Java auto-pick by version line (8/17/21/25, exact-major preferred); Forge 1.8.9 loader option wired (official installer, headless, Java 8 preferred).
- **GLIDE v2 mod (1.21.1, v1.3.0)**: 26 modules (CPS via Mouse.onMouseButton ring buffer, combo via attackEntity, reach/speed/memory/direction/armor/potion/playtime/server/item, damage tint, custom crosshair cancelling vanilla, saturation post shader with fail-soft disable, oldAnimations = no equip dip + flat 6-tick swing + no hurt tilt, FOV changer + zoom-C, fullbright gamma, toggle sprint, vignette toggle). Click GUI rebuilt as rounded cards w/ descriptions, pill switches, inline sliders, preset chips, rebindable menu-key chip (default RShift 342; Insert/Rctrl/Grave/F9/Numpad0). HUD editor: snap (edges/centre/quarters/other elements), wheel scale, R reset, labels. Custom Carbon title screen (replaces vanilla via TitleMixin) + custom world-loading screen (LevelLoadingScreen progress %). Runtime smoke: clean boot, no GL spam (fixed InputUtil mouse poll -> glfwGetMouseButton), saturation shader loads, all 11 mixins apply.
- **26.3 Fabric port (`ports/26.3-fabric`)**: builds green on JDK 25 + Loom 1.20.1 (Mojang names, GuiGraphicsExtractor, SDL scancodes mapped from GLFW menu keys, Gui screen accessor). Subset: fps/ping/coords/clock/cps/keystrokes/damageTint/fullbright/fov/zoom/sprint + toggle GUI. Deployed to mod-cache as glide-26.3-fabric.jar. Runtime smoke pending (see RESEARCH matrix).
- **1.8.9 Forge port (`ports/1.8.9-forge`)**: scaffold written (ForgeGradle 2.1, MCP stable_22, subset modules + toggle GUI, same glide.json). Needs JDK 8 + Gradle 2.14 to build � JDK 8 install in flight; build not yet verified.
- **Launcher UI**: Soar/Fast-flavoured home (welcome card w/ live username, changelog chips, quick picks incl. 1.8.9 Forge + 26.3, rounded-14 cards, pill nav), dynamic GLIDE module catalog + sliders + menu-key select in Mods tab. No music module anywhere.
- Pending: 26.3 runtime smoke result, 1.8.9 FG build, rebuild `dist\Carbon-setup.exe`, first git commit.
- Update ~14:55: 26.3 runtime smoke PASS (glide 1.3.0 loads, reaches title; only offline-auth/Realms noise). 1.8.9 Forge port BUILD GREEN (JDK 8 zip in ~/jdks + Gradle 2.14; sourceCompatibility 1.8 fix; vignette toggle dropped on 1.8.9 � no VIGNETTE overlay event in Forge 11.15). Jar deployed to mod-cache as glide-1.8.9-forge.jar. `dist\Carbon-setup.exe` rebuilt (2.45 MiB). 1.8.9 runClient smoke not run (asset download); reobf jar is standard FG artifact.
