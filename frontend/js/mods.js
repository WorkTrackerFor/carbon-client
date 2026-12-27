// mods.js — profile file manager + Fast/Soar-style Carbon Modules card grid.
import { S, $, esc, toast } from "./state.js";
import { invoke } from "./api.js";

const DESCS = {
  fps: "Frames per second readout",
  ping: "Server latency in ms",
  coords: "Current XYZ coordinates",
  clock: "Local system clock",
  cps: "Left and right clicks per second",
  keystrokes: "WASD, space, shift and mouse keys",
  combo: "Consecutive hits landed",
  reach: "Distance to targeted entity",
  speed: "Horizontal movement speed",
  memory: "JVM heap memory usage",
  direction: "Compass facing heading",
  armorStatus: "Equipped armor and durability",
  potionStatus: "Active effects and timers",
  playtime: "Current session timer",
  serverAddr: "Connected server address",
  itemCount: "Held item and stack count",
  damageTint: "Screen edge tint at low HP",
  vignette: "Toggle vanilla screen vignette",
  crosshair: "Custom size and gap crosshair",
  fullbright: "Maximum gamma brightness",
  saturation: "Color saturation post shader",
  oldAnimations: "1.7-style equip and swing feel",
  hurtCam: "Camera tilt when taking damage",
  fovChanger: "Override base field of view",
  zoom: "Hold C to zoom smoothly",
  toggleSprint: "Keep sprint active while moving",
  autoRespawn: "Skip the death screen when you die",
  fpsUnlock: "Custom frame cap (default 260). Vsync is switched off once, then your choice is respected",
  entityCull: "Skip far mobs and items. Players always show",
  particleCull: "Cap new particles per tick",
  disableFog: "Removes distance fog",
  noClouds: "Stops drawing clouds",
  lowFire: "Lowers the on-fire overlay",
  fpsLimitUnfocused: "Caps FPS while you are tabbed out",
  autoTune: "Self-tunes particles, weather and clouds to hold your target FPS",
  carbonLite: "One-pass color grade: saturation, contrast, soft vignette. Night-vision safe, PvP clean",
};

const SLIDERS = {
  cps: [["window", "Click window (s)", 0.5, 5, 0.5, 1]],
  saturation: [["value", "Saturation", 0, 2, 0.05, 1.2]],
  damageTint: [
    ["threshold", "HP threshold", 1, 20, 1, 6],
    ["intensity", "Intensity", 0, 1, 0.05, 0.6],
  ],
  fovChanger: [["fov", "FOV", 30, 110, 1, 90]],
  zoom: [["zoomFov", "Zoom FOV", 10, 60, 1, 25]],
  crosshair: [
    ["size", "Size", 2, 30, 1, 8],
    ["gap", "Gap", 0, 20, 1, 4],
    ["thickness", "Thickness", 1, 5, 1, 1],
  ],
  keystrokes: [["showMouse", "Mouse keys (1 on, 0 off)", 0, 1, 1, 1]],
  entityCull: [["distance", "Draw distance (blocks)", 16, 128, 4, 48]],
  particleCull: [["perTick", "Particles per tick", 0, 200, 5, 40]],
  fpsUnlock: [["limit", "Frame cap", 60, 1000, 10, 260]],
  fpsLimitUnfocused: [["fps", "Background FPS", 5, 60, 5, 30]],
  autoTune: [["targetFps", "Target FPS", 60, 2000, 10, 240]],
  carbonLite: [["saturation", "Saturation", 0.5, 2, 0.01, 1.12], ["contrast", "Contrast", 0.5, 2, 0.01, 1.06], ["vignette", "Vignette", 0, 0.6, 0.01, 0.14]],
};

export async function renderMods() {
  const list = $("mod-list");
  list.innerHTML = "";
  $("mods-instance-label").textContent = S.currentId || "none";
  if (!S.currentId) return;
  const entries = await invoke("list_mods", { id: S.currentId, kind: S.modsKind });
  entries.forEach((m) => {
    const div = document.createElement("div");
    div.className = "item" + (m.enabled ? "" : " disabled");
    div.innerHTML = `<div class="grow" style="min-width:0;overflow:hidden;text-overflow:ellipsis;white-space:nowrap">${esc(m.display)}</div>
      <span class="tag">${(m.size_bytes / 1024).toFixed(0)} KB</span>`;
    const sw = document.createElement("input");
    sw.type = "checkbox";
    sw.className = "switch";
    sw.checked = m.enabled;
    sw.onchange = async () => {
      await invoke("toggle_mod", { id: S.currentId, kind: S.modsKind, file: m.file });
      renderMods();
    };
    div.appendChild(sw);
    list.appendChild(div);
  });
  if (!entries.length) {
    list.innerHTML = `<div class="item muted">Empty folder — click "Performance preset" or drag .jar/.zip files here.</div>`;
  }
}

export async function loadModuleState() {
  if (!S.moduleCatalog.length) {
    try {
      S.moduleCatalog = await invoke("carbon_modules");
    } catch {
      S.moduleCatalog = [];
    }
  }
  const saved = S.currentId
    ? await invoke("load_hud_config", { id: S.currentId }).catch(() => null)
    : null;

  S.moduleValues = {};
  S.settingValues = {};
  for (const m of S.moduleCatalog) {
    S.moduleValues[m.id] = saved?.modules?.[m.id] ?? m.defaultOn;
  }
  for (const [mod, defs] of Object.entries(SLIDERS)) {
    S.settingValues[mod] = {};
    for (const [key, , , , , def] of defs) {
      S.settingValues[mod][key] = saved?.settings?.[mod]?.[key] ?? def;
    }
  }
  if (saved?.refreshMs && $("hud-refresh")) $("hud-refresh").value = saved.refreshMs;
  if (saved?.menuKey && $("hud-menukey")) {
    // configs without keysVersion stored wrong codes for these three keys
    const legacy = { 342: 344, 347: 260, 290: 298 };
    const code = saved.keysVersion ? saved.menuKey : legacy[saved.menuKey] ?? saved.menuKey;
    // a key bound in game may not be in the list: add it so saving keeps it
    const sel = $("hud-menukey");
    if (![...sel.options].some((o) => o.value === String(code))) {
      sel.add(new Option(`Menu: key ${code}`, String(code)));
    }
    sel.value = String(code);
  }
  if (saved?.preset && $("hud-preset")) {
    $("hud-preset").value = saved.preset === "custom" ? "" : saved.preset;
  }
  renderModuleGrid();
}

export function renderModuleGrid() {
  const grid = $("module-grid");
  if (!grid) return;
  const q = (S.moduleSearch || "").toLowerCase();
  const filtered = S.moduleCatalog.filter((m) => {
    const catOk = S.moduleCat === "All" || m.category === S.moduleCat;
    const text = `${m.label} ${m.category} ${DESCS[m.id] || ""}`.toLowerCase();
    return catOk && (!q || text.includes(q));
  });

  grid.innerHTML = "";
  for (const m of filtered) {
    const on = !!S.moduleValues[m.id];
    const card = document.createElement("div");
    card.className = "mod-card" + (on ? " on" : "");
    card.innerHTML = `
      <div class="mod-card-top">
        <div>
          <div class="mod-title">${esc(m.label)}</div>
          <div class="mod-cat">${esc(m.category)}</div>
        </div>
        <input type="checkbox" class="switch" data-mod-id="${m.id}" ${on ? "checked" : ""} />
      </div>
      <div class="mod-desc">${esc(DESCS[m.id] || "")}</div>`;

    const sw = card.querySelector("[data-mod-id]");
    sw.onchange = () => {
      S.moduleValues[m.id] = sw.checked;
      card.classList.toggle("on", sw.checked);
    };

    const sdefs = SLIDERS[m.id];
    if (sdefs) {
      const box = document.createElement("div");
      box.className = "mod-sliders";
      for (const [key, label, min, max, step, def] of sdefs) {
        const val = S.settingValues[m.id]?.[key] ?? def;
        const wrap = document.createElement("div");
        wrap.className = "slider-item";
        wrap.innerHTML = `
          <div class="row between"><span>${esc(label)}</span><span class="tag" data-val>${val}</span></div>
          <input type="range" min="${min}" max="${max}" step="${step}" value="${val}" />`;
        const range = wrap.querySelector("input");
        const valEl = wrap.querySelector("[data-val]");
        range.oninput = () => {
          const n = +range.value;
          S.settingValues[m.id] = S.settingValues[m.id] || {};
          S.settingValues[m.id][key] = n;
          valEl.textContent = n;
        };
        box.appendChild(wrap);
      }
      card.appendChild(box);
    }
    grid.appendChild(card);
  }
  if (!filtered.length) {
    grid.innerHTML = `<div class="muted">No modules match your filter.</div>`;
  }
}

export function initMods() {
  $("mods-kind").onchange = (e) => {
    S.modsKind = e.target.value;
    renderMods();
  };

  $("preset-btn").onclick = async () => {
    if (!S.currentId) return toast("Select a profile first");
    try {
      await invoke("install_preset", { id: S.currentId, shaders: !!$("home-shaders")?.checked, carbon: false });
      S.modsKind = "mods";
      $("mods-kind").value = "mods";
      renderMods();
      toast("Performance preset installed");
    } catch (e) {
      $("hud-out").textContent = "Preset failed: " + e;
      toast(String(e));
    }
  };

  $("mod-search")?.addEventListener("input", (e) => {
    S.moduleSearch = e.target.value;
    renderModuleGrid();
  });

  $("hud-preset")?.addEventListener("change", (e) => {
    const p = e.target.value;
    if (!p) return;
    // Mirror carbon_config.rs presets for instant visual feedback
    for (const m of S.moduleCatalog) S.moduleValues[m.id] = !!m.defaultOn;
    const set = (ids, v) => ids.forEach((id) => { if (id in S.moduleValues) S.moduleValues[id] = v; });
    if (p === "fps") {
      set(["entityCull", "particleCull", "disableFog", "noClouds", "lowFire", "fpsLimitUnfocused", "autoTune"], true);
      set(["vignette", "saturation"], false);
    } else if (p === "pvp") {
      set(["cps", "combo", "reach", "speed", "direction", "armorStatus", "potionStatus", "damageTint", "oldAnimations"], true);
      set(["vignette", "hurtCam", "clock"], false);
    } else if (p === "clean") {
      set(["ping", "coords", "keystrokes", "crosshair", "fullbright"], false);
    } else if (p === "streamer") {
      set(["cps", "clock", "playtime", "serverAddr"], true);
      set(["damageTint", "reach", "combo"], false);
    }
    renderModuleGrid();
    toast(`Applied ${p} preset — click Save config to write`);
  });

  document.querySelectorAll("#mod-cats .seg").forEach((b) =>
    b.addEventListener("click", () => {
      document.querySelectorAll("#mod-cats .seg").forEach((x) => x.classList.remove("active"));
      b.classList.add("active");
      S.moduleCat = b.dataset.cat;
      renderModuleGrid();
    })
  );

  $("hud-export")?.addEventListener("click", async () => {
    if (!S.currentId) return toast("Select a profile first");
    try {
      const path = await invoke("export_hud_config", {
        id: S.currentId,
        showFps: !!S.moduleValues.fps,
        showPing: !!S.moduleValues.ping,
        showKeystrokes: !!S.moduleValues.keystrokes,
        showCoords: !!S.moduleValues.coords,
        showClock: !!S.moduleValues.clock,
        refreshMs: +$("hud-refresh").value || 250,
        preset: $("hud-preset").value || "",
        modulesJson: JSON.stringify(S.moduleValues),
        settingsJson: JSON.stringify(S.settingValues),
        menuKey: +$("hud-menukey").value || 344,
      });
      $("mod-save-msg").textContent = "Saved to " + path;
      toast("Saved Carbon module config");
    } catch (e) {
      toast(String(e));
    }
  });

  // Drag & drop files into selected profile folder
  const win = window.__TAURI__?.window?.getCurrentWindow?.();
  const zone = $("mod-list");
  if (win && zone) {
    win.onDragDropEvent((ev) => {
      const t = ev.payload.type;
      if (t === "enter" || t === "over") zone.classList.add("dropzone");
      if (t === "leave") zone.classList.remove("dropzone");
      if (t === "drop") {
        zone.classList.remove("dropzone");
        const paths = ev.payload.paths || [];
        if (!S.currentId || !paths.length) return;
        invoke("drop_files", { id: S.currentId, kind: S.modsKind, paths })
          .then((msg) => { $("hud-out").textContent = msg; toast(msg); })
          .catch((e) => { $("hud-out").textContent = String(e); toast(String(e)); })
          .finally(() => renderMods());
      }
    });
  }
}
