# Carbon client research + architecture

Research pull (Dec 2026): Lunar Client mod list, SoarClient docs/modules,
FastClient (GitHub) module directory, Fuse/OptimumFuse, OneClient/OneConfig,
plus Fabric/Mojang toolchain changes for 26.x. Conclusions baked into the
codebase below; this file is the map, not marketing.

## What the rivals actually ship (the genuinely important modules)

Lunar (50+ mods): FPS, Ping, Keystrokes, CPS, Coordinates, Clock, Saturation
(food saturation HUD), Color Saturation, Damage Tint, Crosshair, FOV Changer,
Zoom, Freelook, Toggle Sprint, Armor Status, Potion Effects, Scoreboard,
Boss Bar, Direction, Memory, Combo Counter, Reach Display, Hitbox, Hit Color,
Hurt Cam, 1.7 Visuals / Old Animations, Motion Blur, Item Physics, Fog/Time/
Weather changers, Waypoints, Nick Hider, Screenshot, Pack Organizer.

Soar (Material/Skia UI): HUD modules with drag placement + wheel scaling,
categories All/Player/Render/Interface/World/Hypixel/Other, profiles,
FPS boost + limiter + entity culling, capes, Discord status.

FastClient (Fabric, Skia UI): FPS, Coords, Combo, Reach, Keystrokes, Ping,
Speedometer, Health, Memory, Boss Bar; Render: Particles/Blood, Projectile
Trail, Custom Hand, Fullbright, Old Animations; Player: Snap Tap, Zoom,
Freelook, Time/Weather, Hit Delay Fix; Misc: Discord RPC, Auto GG.

Fuse (OptimumFuse, DonutSMP utility): 100+ server-specific modules —
skipped deliberately: server-specific/RPC/music/browser baggage is bloat
for a clean client. OneClient's lesson kept instead: everything (our mod,
packs, shaders) toggled in one in-game UI.

## What Carbon ships (glide.json glide/v2, one file everywhere)

| Module | 1.21.1 Fabric | 26.3 Fabric | 1.8.9 Forge | Notes |
|---|---|---|---|---|
| fps, ping, coords, clock | yes | yes | yes | |
| cps (L+R, raw events) | yes | yes | poll | 1.8.9 edge-polls Mouse per tick |
| keystrokes (+mouse) | yes | text | text | grid on 1.21.1 |
| combo, reach, speed, memory, direction | yes | — | — | port-able, not yet |
| armorStatus, potionStatus, playtime, serverAddr, itemCount | yes | — | — | |
| damageTint (threshold+intensity) | yes | yes | yes | red edge bands |
| vignette toggle | yes | — | — | cancels vanilla vignette; 1.8.9 Forge has no VIGNETTE overlay event |
| crosshair custom | yes | — | yes | gap/size/thickness (1.21.1) |
| fullbright (gamma) | yes | yes | yes | gamma 15 |
| saturation (post shader) | yes | — | — | custom MC 1.21.1 post pass; 26.x post chain changed |
| oldAnimations (1.7) | yes | partial (hurt tilt stub) | native | equip-dip + swing + hurt tilt on modern |
| hurtCam toggle | yes | — | — | |
| fovChanger, zoom (C) | yes | yes | yes | |
| toggleSprint | yes | yes | yes | |
| click GUI + presets + HUD editor | yes | toggle list | toggle list | full card GUI on 1.21.1 |
| custom title + loading screens | yes | — | — | Full Carbon menu on 1.21.1 |

Saturation note: Lunar's "Saturation" module shows the food
saturation value in HUD; Carbon ships color Saturation (post shader).
Food saturation readout can ride along in a later HUD pass.

## Rust boundary (what "rewrite in Rust" can and cannot mean)

Minecraft Java Edition is a Java game: the client jar, protocol, physics and
renderer are JVM bytecode. Rewriting "core game files in Rust" would mean a
from-scratch engine that is no longer the same game (different protocol,
anticheat fingerprints, server compatibility). What Rust legitimately owns
in Carbon — and does, with zero hot-path cost in-game:

- the launcher (Tauri/Rust): downloads, SHA-less repair, asset verify,
  JVM flag presets scaled to free RAM, process priority, jar warmup;
- version/loader dispatch (`glide_config::glide_jar_for`): 1.8.9 Forge /
  26.x Fabric / 1.21.1 Fabric jars from one cache;
- the glide/v2 schema (`glide_config.rs`): module catalog, presets
  (pvp/clean/streamer), settings clamps — pure Rust, unit-tested;
- Java picking per version line (8 / 17 / 21 / 25), legacy
  `minecraftArguments` handling for 1.8.9;
- optional native helpers can slot in later via JNI (e.g. off-heap CPS
  counting) but the in-game render must stay in the Java mod — that is
  where the frames are drawn.

## Versions 1.8.9 -> 26.3

- Catalog: every Mojang version (releases + snapshots toggle) installs
  vanilla; Fabric profiles via meta.fabricmc.net; NeoForge via installer;
  Forge 1.8.9 via the official 11.15.1.2318 installer (headless, Java 8).
- Launches are clean: only `glide.jar` for the exact target is deployed.
  Sodium/Lithium/FerriteCore/Iris exist only behind the opt-in
  "GLIDE preset" button.
- 26.x realities (verified against the 26.3 jar): unobfuscated Mojang
  names, Java 25, Loom 1.15+ (`net.fabricmc.fabric-loom`, plain
  `implementation`), rendering via `GuiGraphicsExtractor` +
  `extractRenderState`, SDL input (scancodes mapped from the shared
  GLFW menu-key config: RShift 342 -> SDL 229 etc.), current screen
  lives in `Gui` (accessor mixin).
- 1.8.9 realities: ForgeGradle 2.1 + Gradle 2.14 + JDK 8 + MCP stable_22;
  LWJGL2 input; `RenderGameOverlayEvent` replaces HUD mixins.

## Build matrix

| Target | Dir | JDK | Build | Cache jar |
|---|---|---|---|---|
| 1.21.1 Fabric | src-tauri/hud-mod | 21 | build-hud.ps1 | glide.jar |
| 26.3 Fabric | ports/26.3-fabric | 25 | gradle build | glide-26.3-fabric.jar |
| 1.8.9 Forge | ports/1.8.9-forge | 8 + Gradle 2.14 | setupDecompWorkspace build | glide-1.8.9-forge.jar |

## UI direction (Carbon, not a clone)

Launcher: dark neutral ramp (hue ~215), accent #41B768 for on/primary only,
rounded cards (14px), pill nav chips, welcome card, changelog chips,
quick-pick version chips (1.8.9 Forge / 1.21.1 / 26.3 / latest).
In-game: rounded dark panels, card rows with descriptions, pill switches,
inline sliders, HUD editor with snapping + wheel scaling + R reset,
custom Carbon title screen and world-loading screen. No music, no
Discord banner, no gradients-everywhere.
