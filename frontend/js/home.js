// home.js — Play view, docked launch bar, quick offline username set, launch flow.
import { S, $, toast } from "./state.js";
import { invoke } from "./api.js";
import { showView } from "./nav.js";
import { renderInstances } from "./instances.js";
import { renderMods, loadModuleState } from "./mods.js";
import { renderSettings } from "./settings.js";
import { activeAccount, addOfflineUsername, openAccountsModal } from "./accounts.js";

export function selected() {
  return S.state?.store.instances.find((i) => i.id === S.currentId) || null;
}

export function renderHome() {
  const st = S.state.store;
  const sel = $("home-instance");
  sel.innerHTML = "";
  if (!st.instances.length) {
    const o = document.createElement("option");
    o.value = "";
    o.textContent = "No profiles yet";
    sel.appendChild(o);
  }
  st.instances.forEach((i) => {
    const o = document.createElement("option");
    o.value = i.id;
    o.textContent = `${i.name} · ${i.mc_version} (${i.loader})`;
    sel.appendChild(o);
  });
  sel.value = st.selected || st.instances[0]?.id || "";
  S.currentId = sel.value || null;

  const inst = selected();
  if ($("hero-profile")) {
    $("hero-profile").textContent = inst
      ? `${inst.name} (${inst.mc_version} ${inst.loader})`
      : "None — create one";
  }
  if ($("modules-inst-name")) {
    $("modules-inst-name").textContent = inst ? inst.name : "selected profile";
  }

  const memVal = inst?.mem_mb || 0;
  const memLabel = memVal === 0 ? `Auto (${S.state.ram_auto_mb} MB)` : `${memVal} MB`;
  if ($("hero-mem")) $("hero-mem").textContent = memLabel;

  const pill = $("java-status");
  if (S.state.java.length) {
    const best = S.state.java.reduce((a, b) => (b.major > a.major ? b : a));
    pill.textContent = `Java ${best.major}`;
    pill.classList.add("online");
  } else {
    pill.textContent = "No Java";
    pill.classList.remove("online");
  }
  if ($("ram-status")) {
    $("ram-status").textContent = `${Math.round(S.state.ram_total_mb / 1024)} GB`;
  }

  sel.onchange = async () => {
    S.currentId = sel.value;
    S.state.store = await invoke("select_instance", { id: sel.value });
    renderInstances();
    renderHome();
    renderSettings();
    await renderMods();
    await loadModuleState();
  };
}

export async function playNow(idOverride) {
  const id = idOverride || $("home-instance").value;
  const inst = S.state?.store.instances.find((i) => i.id === id);
  if (!id || !inst) {
    showView("instances");
    toast("Create a profile first");
    return;
  }

  // Ensure an account or quick username exists before launch
  let acct = activeAccount();
  const typed = $("quick-username")?.value?.trim() || "";
  if (typed && (!acct || (acct.kind === "offline" && acct.name !== typed))) {
    const ok = await addOfflineUsername(typed);
    if (!ok) return;
    acct = activeAccount();
  }
  if (!acct) {
    openAccountsModal("offline");
    toast("Set a username or sign in with Microsoft first");
    return;
  }

  const btn = $("play-btn");
  const label = $("play-btn-label");
  btn.disabled = true;
  try {
    const installed = await invoke("is_version_installed", {
      mcVersion: inst.mc_version,
      loader: inst.loader,
    });
    if (!installed) {
      label.textContent = "Installing...";
      $("play-status").textContent = `Installing ${inst.mc_version} (${inst.loader})...`;
      await invoke("install_version", { mcVersion: inst.mc_version, loader: inst.loader });
    }
    label.textContent = "Launching...";
    $("play-status").textContent = `Launching as ${acct.name}...`;
    const pid = await invoke("launch", {
      id,
      memMb: +($("home-mem")?.value || 0),
      preset: $("home-preset")?.value || "performance",
      shaders: !!$("home-shaders")?.checked,
      offline: acct.kind === "offline",
      username: acct.kind === "offline" ? acct.name : null,
    });
    $("log-pid").textContent = `pid ${pid}`;
    $("play-status").textContent = `Running as ${acct.name}`;
    showView("logs");
  } catch (e) {
    $("play-status").textContent = String(e);
    toast(String(e));
  } finally {
    btn.disabled = false;
    label.textContent = "Play";
  }
}

export function initHome() {
  $("play-btn").onclick = () => playNow();
  $("quick-username-save")?.addEventListener("click", () => {
    addOfflineUsername($("quick-username").value);
  });
  $("quick-username")?.addEventListener("keydown", (e) => {
    if (e.key === "Enter") addOfflineUsername(e.target.value);
  });
}
