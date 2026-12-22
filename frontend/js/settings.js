// settings.js — memory, Java runtime, JVM preset, window resolution, MS Client ID.
import { S, $, toast } from "./state.js";
import { invoke } from "./api.js";
import { selected, renderHome } from "./home.js";

export function renderSettings() {
  const jv = $("home-java");
  if (!jv) return;
  jv.innerHTML = "";
  const auto = document.createElement("option");
  auto.value = "";
  auto.textContent = "Auto (best for MC version)";
  jv.appendChild(auto);
  (S.state?.java || []).forEach((j) => {
    const o = document.createElement("option");
    o.value = j.path;
    o.textContent = `Java ${j.major} — ${j.vendor.slice(0, 48)} [${j.source}]`;
    jv.appendChild(o);
  });
  const inst = selected();
  if (inst?.java_path) jv.value = inst.java_path;

  const mem = $("home-mem");
  mem.value = inst?.mem_mb || 0;
  updateMemLabel();

  $("home-shaders").checked = inst?.shaders_enabled ?? false;

  const s = S.state?.settings || {};
  $("home-preset").value = s.jvm_preset || "performance";
  $("set-width").value = s.width || 1280;
  $("set-height").value = s.height || 720;
  $("set-client-id").value = s.ms_client_id || "";
  $("set-auto-boost").checked = s.auto_fps_boost !== false;

  $("home-meta").textContent =
    `${S.state.ram_total_mb} MB total · ${S.state.ram_free_mb} MB free · Auto ${S.state.ram_auto_mb} MB · ${S.state.data_dir}`;
}

function updateMemLabel() {
  const v = +$("home-mem").value;
  $("mem-label").textContent = v === 0 ? `Auto (${S.state.ram_auto_mb} MB)` : `${v} MB`;
}

export function initSettings() {
  $("home-mem")?.addEventListener("input", updateMemLabel);

  $("home-java")?.addEventListener("change", async () => {
    if (!S.currentId) return;
    S.state.store = await invoke("set_java", { id: S.currentId, javaPath: $("home-java").value || null });
    toast("Updated Java runtime");
  });

  $("home-shaders")?.addEventListener("change", async () => {
    if (!S.currentId) return;
    S.state.store = await invoke("set_shaders", { id: S.currentId, enabled: $("home-shaders").checked });
  });

  $("open-data-btn")?.addEventListener("click", () => invoke("open_data_dir").catch((e) => toast(String(e))));

  // saved at once: the launch reads it from disk
  $("set-auto-boost")?.addEventListener("change", async () => {
    const s = S.state.settings;
    try {
      S.state.settings = await invoke("save_settings", {
        jvmPreset: s.jvm_preset,
        width: s.width,
        height: s.height,
        msClientId: s.ms_client_id,
        autoFpsBoost: $("set-auto-boost").checked,
      });
    } catch (e) {
      toast(String(e));
    }
  });

  $("ultra-options-btn")?.addEventListener("click", async () => {
    if (!S.currentId) return toast("Select a profile first");
    try {
      await invoke("apply_ultra_options", { id: S.currentId });
      toast("Ultra FPS video settings applied. Do this with the game closed.");
    } catch (e) {
      toast(String(e));
    }
  });

  $("settings-save")?.addEventListener("click", async () => {
    try {
      const mem = +$("home-mem").value || 0;
      if (S.currentId) {
        S.state.store = await invoke("set_mem", { id: S.currentId, memMb: mem });
      }
      S.state.settings = await invoke("save_settings", {
        jvmPreset: $("home-preset").value,
        width: +$("set-width").value || 1280,
        height: +$("set-height").value || 720,
        msClientId: $("set-client-id").value.trim(),
        autoFpsBoost: $("set-auto-boost").checked,
      });
      renderHome();
      toast("Settings saved");
    } catch (e) {
      toast(String(e));
    }
  });
}
