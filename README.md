# Carbon Client

A Minecraft Java launcher and in-game client for Windows, built with Rust and Tauri,
focused on PvP on **1.8.9** and **26.3**.

## Download

Get `Carbon-Client-setup.exe` from the
[latest release](https://github.com/WorkTrackerFor/carbon-client/releases).
The installer is unsigned, so Windows may show a warning.

## What you get

- Two ready-made profiles, **1.8.9 PvP** (Forge) and **26.3 PvP** (Fabric). The launcher
  downloads both versions on first start.
- `carbon.jar` built into the launcher and written into both profiles on every launch.
- One Carbon menu and HUD on both versions. Press **Right Shift** in game.

| Feature | 1.8.9 | 26.3 |
|---|---|---|
| FPS, ping, coordinates, direction, speed, clock, memory, server | yes | yes |
| Combo, reach, playtime, held item HUD | yes | yes |
| Keystrokes and CPS (tunable click window) | yes | yes |
| Zoom (hold C), FOV changer, toggle sprint, fullbright | yes | yes |
| Damage tint, Saturation and CarbonLite colour shader | yes | yes |
| Armor and potion status, custom crosshair | yes (icons) | yes (text rows) |
| Vignette, hurt camera, auto respawn | partial | yes |
| Anti-lag modules: entity culling, particle limit, no fog, no clouds, low fire | via mods | yes |
| Background FPS cap, CarbonBoost Autotune | via mods | yes |
| Scroll to adjust zoom while zooming | yes | yes |

Both ports share one in-game menu (**Right Shift**): live search, category rail,
module cards, four presets (PvP, FPS, Clean, Streamer) and draggable sliders for
every numeric setting. The launcher's Modules tab edits the same `carbon.json`.

## Performance

- **26.3:** Sodium, Lithium, FerriteCore, Fabric API, ImmediatelyFast, Entity Culling,
  BadOptimizations, Krypton, More Culling (+ Cloth Config) and Sodium Extra, downloaded
  from Modrinth when a build is available. Iris is only installed when a shader pack is
  actually present in the profile's `shaderpacks` folder (Sodium Extra sits out then);
  a profile with shaders ticked but no pack keeps Iris off. Carbon's own 26.3 modules
  add entity/particle culling, no fog, no clouds, low fire, a tunable FPS cap (default
  260, 60–1000 slider; vsync is turned off once and then your own video setting is
  respected), background FPS cap and CarbonBoost Autotune.
- **Frame pacing / NVIDIA laptops:** the game runs at above-normal process priority
  (not High, which can starve the desktop and GPU driver threads). Sodium's log lines
  about `NVIDIA_THREADED_OPTIMIZATIONS_BROKEN` and `GL_DEBUG_OUTPUT_SYNCHRONOUS` are
  Sodium's standard NVIDIA workaround, not a Carbon error. Fullbright is applied in
  the lightmap instead of writing an out-of-range Brightness value.
- **1.8.9:** faster video settings (VBOs, fast graphics, no smooth lighting or clouds),
  a 3 GB cap on automatic memory, and a small Forge stack from Modrinth: FoamFix,
  FPS Reducer and AI Improvements. Carbon's 1.8.9 modules cover zoom, fullbright,
  custom crosshair, saturation/CarbonLite and the full HUD. OptiFine is not included.
- **JVM:** G1 tuning presets, plus compact object headers on Java 25.

## Requirements

- Windows 10 or 11
- **Java 8** (for 1.8.9) and **Java 25** (for 26.3), installed separately
- Internet access on first start

## Build the installer

You need Rust, JDK 8, JDK 25, Gradle 9.4 or newer on `PATH`, and Gradle 2.14 in
`%USERPROFILE%\jdks\gradle-2.14`.

```powershell
.\build-setup.ps1
```

This builds both `carbon.jar` files from `ports/`, then writes the installer to
`dist\Carbon-setup.exe`. To build only the jars, run `.\build-hud.ps1`.

GitHub does the same on every push to the `carbon-client` branch
(`.github/workflows/release.yml`) and publishes the installer as the latest release.
The jars in `src-tauri/resources` are an earlier build; both routes replace them.

## Layout

| Path | Contents |
|---|---|
| `src-tauri/` | Launcher (Rust): profiles, downloads, accounts, launch |
| `frontend/` | Launcher interface (HTML, CSS, JavaScript) |
| `ports/common/` | Menu, HUD and settings shared by both versions |
| `ports/1.8.9-forge/` | Carbon for 1.8.9 |
| `ports/26.3-fabric/` | Carbon for 26.3 |
| `src-tauri/hud-mod/` | Earlier 1.21.1 mod, no longer shipped |

User data lives in `%APPDATA%\CarbonClient` (`%APPDATA%\LunarRs` if it already exists).
In-game settings are saved to each profile's `config\carbon.json`.
