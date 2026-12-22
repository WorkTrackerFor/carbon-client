# CLAUDE_NEXT.md — Carbon Client Handoff (In-Game GUI Overhaul + Real FPS Boost)

> **Stop point:** The launcher rewrite, branding, account/username system, and Microsoft auth fix are **done and built** (`dist/Carbon-setup.exe`, 11/11 Rust tests green).
> **Next task (NOT started yet):** The user asked to **completely redesign the in-game Carbon module GUI** and **implement real FPS boosting** ("lunar gives 2000 fps u give 200").

---

## 1. Exact State Right Now

Repo: `C:\Users\bhavi\lunar-rs`  
Installed JDKs (all verified on disk):
- JDK 8: `C:\Program Files\Eclipse Adoptium\jdk-8.0.514.1-hotspot`
- JDK 21: `C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot`
- JDK 25: `C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot`

Cached Gradle: `%USERPROFILE%\.gradle\wrapper\dists\gradle-9.9.4-bin`  
Toolchain: `cargo`, `rustc`, `cargo-tauri` all on PATH.  
Runtime data dir: `%APPDATA%\LunarRs` (preserved seamlessly by `Engine::new()` in `src-tauri/src/instance.rs` if `%APPDATA%\CarbonClient` does not exist).  
Current test instance: `son` (`1.21.1` Fabric, `shaders_enabled: true`).

### Already Completed (do not redo)
- **Full launcher redesign** (`frontend/index.html`, `frontend/styles.css`, `frontend/js/{api,state,nav,accounts,home,instances,mods,versions,servers,settings,logs,main}.js`): frameless Carbon Client dark shell, sidebar nav, hero banner, Fast Client-style docked launch bar, quick offline username bar, dedicated **Modules** card-grid tab, **Profiles**, **Servers**, **Settings**, **Logs**, toasts. Fixed broken `refresh()` call in `instances.js`.
- **Accounts & Offline Username** (`src-tauri/src/instance.rs`, `src-tauri/src/commands.rs`, `frontend/js/accounts.js`): persistent `AccountStore` in `secrets/accounts.json` (syncs `session.json`), username validation (`3–16` `[A-Za-z0-9_]`), multiple saved offline & Microsoft accounts, 1-click switch/remove.
- **Microsoft Device-Code Auth Fix** (`src-tauri/src/auth.rs`): fixed `consumers/oauth2/v2.0/devicecode` → `/user/authenticate` → `/xsts/authorize` (with `XErr` decoding) → `login_with_xsts` → `/minecraft/profile`, async with `ms-auth-code` event, cancel flag, refresh token, optional custom Azure Client ID (`CARBON_MS_CLIENT_ID` or Settings).
- **Launch Placeholder Fix** (`src-tauri/src/launcher.rs`): added `user_type`, `auth_xuid`, `clientid`, `launcher_name`, `launcher_version`, `natives_directory`, `classpath_separator`.
- **Tauri Config & Branding** (`src-tauri/tauri.conf.json`, `src-tauri/capabilities/default.json`, `src-tauri/Cargo.toml`, `src-tauri/src/main.rs`): `Carbon Client`, `dev.carbonclient.launcher`, custom window drag/min/max/close permissions.
- **Verified:** `cargo test --manifest-path src-tauri\Cargo.toml --bin lunar-rs` → **11/11 passed**. Fresh installer built: `dist/Carbon-setup.exe` (`2.50 MiB`).

*(Minor leftover: 1 `dead_code` warning in release builds for unused `glide_config::build_config`.)*

---

## 2. Verified Root Causes of Low FPS & Bad In-Game UX

Every single item below was directly inspected and verified on disk / in logs:

1. **ZERO FPS mods are installed in `%APPDATA%\LunarRs\instances\son\mods`:**
   - Only `glide.jar` (`55633` B) and `fabric-loader.jar` (`1988880` B) exist there!
   - `commands.rs` `launch()` explicitly skipped installing Sodium/Lithium/etc. (`ensure_core()` only copies `glide.jar`).
   - Also `fabric-loader.jar` does NOT belong inside `mods/` (Fabric Loader runs via classpath/`KnotClient`). Remove stale `mods/fabric-loader.jar` in `ensure_core()` and stop copying it in `mods.rs`.

2. **Wrong GLFW Keycodes across Rust + Java + Frontend:**
   - Current default `menuKey` is **`342`** → that is **LEFT ALT**, NOT Right Shift!
   - Current `Insert` is **`347`** → that is **RIGHT SUPER**, NOT Insert!
   - Current `F9` is **`290`** → that is **F1**, NOT F9!
   - **Correct GLFW 3 codes to apply everywhere (`glide_config.rs`, `Glide.java`, `index.html`, `mods.js`, `ports/26.3-fabric`):**
     - `Right Shift` = **`344`**
     - `Right Ctrl` = **`345`**
     - `Insert` = **`260`**
     - `Backquote` = **`96`**
     - `F9` = **`298`**
     - `Numpad 0` = **`320`**

3. **Saturation shader bug (seen in `instances\son\logs\latest.log`):**
   - Log line: `[glide] saturation disabled (shader error): java.io.FileNotFoundException: glide:shaders/post/saturation`
   - Cause: `SaturationMixin.java:30` passes `Identifier.of("glide", "shaders/post/saturation")` instead of `"shaders/post/saturation.json"`.
   - Also: skip the fullscreen post-shader pass entirely when `saturation == 1.0` so it costs zero GPU fillrate when neutral!

4. **Per-frame CPU/GPU waste in `src-tauri/hud-mod/`:**
   - `CarbonTheme.java`: `roundRect()` calls `Math.sqrt()` inside a loop and emits `4 * r` separate `ctx.fill()` calls per card. `roundBorder()` draws a square with 4 diagonal corner pixels instead of real rounded borders. Precompute corner inset lookup tables and optimize fills.
   - `GlideHud.java`:
     - Allocates `DateTimeFormatter.ofPattern("HH:mm")`, `ArrayList`, `List.of(...)`, `String.format(...)`, and `Text.literal(...)` **every single frame**.
     - `keystrokes` calls `drawKeystrokesBox()` **before** computing `e.w`/`e.h`, ignores `scale` on `keystrokesWidth`/`keystrokesHeight`, doesn't center keycap labels, and renders `"␣"`/`"⇧"` glyphs.
     - `if (f[0] > 0.9) e.x -= e.w;` breaks dragging near the right edge.
   - `GlideScreen.java`: cramped `470×290` single-column box with ASCII `"^"`/`"v"` arrows, floating `"scroll"` text, no search bar, no 2-column card grid, no click-to-rebind key capture, no Performance/FPS tab.
   - `HudEditorScreen.java`: no alignment grid, no element outlines/drag handles, no `Done` / `Reset All` toolbar, and `hit()` ignores `keystrokes` scale.
   - `CarbonMenuScreen.java`: redraws 24 full-screen band fills + dot grid loops every frame; polish visuals and lower draw calls.

5. **Current `instances\son\options.txt` settings:**
   - `enableVsync:false`, `maxFps:260` (unlimited), `graphicsMode:0` (Fast), `renderDistance:12`, `simulationDistance:12`, `biomeBlendRadius:2`, `mipmapLevels:4`, `renderClouds:"true"`, `particles:0` (All), `ao:true`.

---

## 3. Verified Modrinth 1.21.1 Fabric FPS Stack & Dependencies

All project IDs and `required` deps were verified live against `api.modrinth.com/v2` on `2026-12-22`:

| Modrinth ID | Slug | Verified 1.21.1 Release | Required Deps |
|---|---|---|---|
| `P7dR8mSH` | `fabric-api` | `0.116.19+1.21.1` | none |
| `9s6osm5g` | `cloth-config` | `15.0.166+fabric` | none |
| `AANobbMI` | `sodium` | `mc1.21.1-0.8.15-fabric` | none |
| `gvQqBUqZ` | `lithium` | `mc1.21.1-0.15.4-fabric` | none |
| `uXXizFIs` | `ferrite-core` | `7.0.3-fabric` | none |
| `5ZwdcRci` | `immediatelyfast` | `1.6.15+1.21.1-fabric` | none |
| `NNAgCjsB` | `entityculling` | `1.12.3` | `P7dR8mSH` (fabric-api) |
| `nmDcB62a` | `modernfix` | `5.25.1+mc1.21.1` | none |
| `51shyZVL` | `moreculling` | `1.0.11` | `9s6osm5g` (cloth-config) |
| `g96Z4WVZ` | `badoptimizations` | `3.0.1` | none |
| `fQEb0iXm` | `krypton` | `0.2.8` | none |
| `PtjYWJkn` | `sodium-extra` | `mc1.21.1-0.9.7+fabric` | `AANobbMI` (sodium) |
| `YL57xq9U` | `iris` | `1.8.14-beta.1+1.21.1-fabric` | `AANobbMI` pinned to **`SMxNOGZ6`** (`sodium-fabric-0.8.13+mc1.21.1.jar`)! |

**⚠ Critical Iris ↔ Sodium pin:** `iris-fabric-1.8.14-beta.1` requires **`SMxNOGZ6` (`sodium 0.8.13`)**, NOT `0.8.15`. When `shaders` is enabled, either resolve Iris's pinned `AANobbMI` `version_id` from Modrinth or use Iris `1.8.8+1.21.1-fabric` (which has no strict `version_id` pin).

---

## 4. Verified Yarn 1.21.1 Method Signatures (via `javap`)

Cached merged jar:
`%USERPROFILE%\.gradle\caches\fabric-loom\minecraftMaven\net\minecraft\minecraft-merged\1.21.1-net.fabricmc.yarn.1_21_1.1.21.1+build.3-v2\minecraft-merged-1.21.1-net.fabricmc.yarn.1_21_1.1.21.1+build.3-v2.jar`

Verified signatures for new performance mixins:
- `EntityRenderDispatcher.shouldRender(E, net.minecraft.client.render.Frustum, double, double, double) -> boolean`
- `ParticleManager.addParticle(net.minecraft.particle.ParticleEffect, double, double, double, double, double, double) -> Particle`
- `ParticleManager.addParticle(net.minecraft.client.particle.Particle) -> void`
- `BackgroundRenderer.applyFog(Camera, BackgroundRenderer$FogType, float, boolean, float) -> void` (static)
- `WorldRenderer.renderClouds(MatrixStack, Matrix4f, Matrix4f, float, double, double, double) -> void`
- `MinecraftClient.isWindowFocused() -> boolean`
- `DrawContext.drawItem(ItemStack, int, int)` (for real armor icons in `armorStatus`!)
- `Screen.keyPressed(int, int, int) -> boolean`

*(Still check `WorldRenderer.renderWeather` / `InGameOverlayRenderer.renderFireOverlay` / `MinecraftClient.getFramerateLimit` in that jar before writing mixins if you add them — `renderWeather` and `renderFireOverlay` did not match those names in the `javap` snippet.)*

---

## 5. Exact Action Plan for Claude

### A. Real FPS Boosting (Launcher + Rust + Mod Stack)
1. **Update `src-tauri/src/mods.rs`:**
   - Replace `PRESET` with the verified Carbon Boost stack above (`fabric-api`, `cloth-config`, `sodium`, `lithium`, `ferrite-core`, `immediatelyfast`, `entityculling`, `modernfix`, `moreculling`, `badoptimizations`, `krypton`, `sodium-extra`, and `iris` when shaders on).
   - Resolve Iris's pinned `sodium` `version_id` when `with_shaders == true` so Fabric never shows an incompatibility error.
   - Stop copying `fabric-loader.jar` into `mods/`; remove any existing `mods/fabric-loader.jar` in `ensure_core()`.
   - Run `install_preset` automatically on Fabric launch in `commands.rs` when a new launcher setting `auto_fps_boost: bool` (default `true`) is enabled. Add toggle in Settings UI (`index.html` + `settings.js`).
   - Add an optional **Ultra FPS `options.txt` preset** button (`maxFps:260`, `enableVsync:false`, `graphicsMode:0`, `biomeBlendRadius:1`, `renderClouds:"false"`, `mipmapLevels:2`, `entityDistanceScaling:0.75`, `simulationDistance:6`, `particles:2`).
2. **Update `src-tauri/src/launcher.rs` JVM flags:**
   - Guard `-XX:+AlwaysPreTouch` so it is only added when `free_ram_mb >= mem_mb + 2048` (avoids swap-thrash).
   - Lower `-XX:MaxGCPauseMillis=20` (or `35`), add `-XX:+DisableExplicitGC` and `-Dorg.lwjgl.util.NoChecks=true`.
   - Avoid Java-21-only flags when running Java 8 (`1.8.9`).
3. **Fix GLFW keycodes everywhere:** `342 → 344` (Right Shift), `347 → 260` (Insert), `290 → 298` (F9) in `glide_config.rs`, `Glide.java`, `index.html`, `mods.js`, and `ports/26.3-fabric`.

### B. Complete In-Game Carbon Mod Rewrite (`src-tauri/hud-mod/`)
1. **Fix `SaturationMixin.java`:** use `Identifier.of("glide", "shaders/post/saturation.json")` and early-return when `saturation == 1.0`.
2. **Add real Carbon Performance modules + mixins** (mirror in `glide_config.rs` + `Glide.java` + `frontend/js/mods.js`):
   - Category **`Performance`**: `entityCull` (distance culling for non-player entities), `particleCull` (limit active particles), `disableFog`, `noClouds`, `lowFire`, `fpsLimitUnfocused`.
   - Always keep HUD rendering zero-allocation (cache `DateTimeFormatter`, strings, ping lookup, `Text` objects per `refreshMs`).
3. **Rewrite `CarbonTheme.java`:** precomputed corner inset lookup table (no `Math.sqrt` per frame), clean rounded borders, subtle hover/active surfaces, pill switches, geometric sliders/hex icon helpers.
4. **Rewrite `GlideScreen.java` (Lunar × Soar × Fast style):**
   - Spacious `~600×360` rounded dark panel with left category rail (`All`, `HUD`, `Render`, `Player`, `Perf`), presets (`PvP`, `FPS`, `Clean`, `Stream`), Carbon hex mark.
   - Top bar with live **search input**, active-module counter, **click-to-rebind** key capture ("Press any key..."), **Edit HUD** button, close button.
   - **2-column rounded module cards** with descriptions, pill switches, right-click or geometric settings button to expand inline sliders, proper scrollbar thumb.
5. **Rewrite `GlideHud.java`:**
   - Rounded pill/card widgets with subtle 1px border (toggleable background), clean bright-value / muted-label hierarchy.
   - Proper rounded **Keystrokes** (`W/A/S/D`, solid Space bar, split `LMB/RMB` with CPS, centered text, emerald pressed state, fixed scaling & hitboxes).
   - Real item icons (`ctx.drawItem`) + colored durability text for **`armorStatus`**.
   - Fix right-edge anchoring bug and compute `e.w`/`e.h` **before** drawing.
6. **Rewrite `HudEditorScreen.java`:** subtle alignment grid, emerald snap guidelines, outlines around all elements, hovered tooltip chip (`name · 1.2x`), bottom floating bar (`Done`, `Reset All`, key hints), scaled hit-testing for `keystrokes`.
7. **Polish `CarbonMenuScreen.java` & `LoadingMixin.java`:** draw clean Carbon hex logo, player name badge, crisp pill buttons, version/FPS-engine footer, fewer per-frame fills.
8. **Update `src-tauri/hud-mod/src/main/resources/fabric.mod.json`:** rebrand `name` to `Carbon` / `Carbon Core` and `authors` to `Carbon Client`.

### C. Build & Verify
```powershell
cd C:\Users\bhavi\lunar-rs
powershell -ExecutionPolicy Bypass -File build-hud.ps1
cargo test --manifest-path src-tauri\Cargo.toml --bin lunar-rs
powershell -ExecutionPolicy Bypass -File build-setup.ps1
```
Then launch profile **`son`** (`1.21.1` Fabric) once to verify:
- FPS mods download cleanly (zero incompatible-mod popup, Iris matches Sodium if shaders enabled).
- Right Shift (**344**) opens the new Carbon Click GUI.
- Edit HUD drags/scales `keystrokes` and every element cleanly.
- No `FileNotFoundException: glide:shaders/post/saturation` in `latest.log`.
- Confirm real FPS jump in-game.
