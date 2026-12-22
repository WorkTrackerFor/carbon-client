// versions.js — version catalog, quick picks, install pipeline UI.
import { S, $, RELEASES, toast } from "./state.js";
import { invoke, onInstallProgress } from "./api.js";

export async function loadCatalog() {
  S.catalog = await invoke("list_versions", { snapshots: $("ver-snapshots").checked });
  const label = (v) => `${v.id}${v.kind !== "release" ? " (" + v.kind + ")" : ""}`;
  fillSelect($("ver-select"), S.catalog, label);
  fillSelect($("ni-mcver"), RELEASES(), (v) => v.id);
  fillSelect($("srv-ver"), RELEASES(), (v) => v.id);
  const prefer = ["1.21.1", "1.21.4", RELEASES()[0]?.id].filter(Boolean);
  for (const sel of [$("ver-select"), $("ni-mcver"), $("srv-ver")]) {
    for (const p of prefer) if ([...sel.options].some((o) => o.value === p)) { sel.value = p; break; }
  }
  renderQuickPicks();
}

function fillSelect(sel, items, label) {
  sel.innerHTML = "";
  items.forEach((v) => {
    const o = document.createElement("option");
    o.value = v.id;
    o.textContent = label(v);
    sel.appendChild(o);
  });
}

const PICKS = [
  ["1.8.9", "forge", "1.8.9 Forge"],
  ["1.21.1", "fabric", "1.21.1 Fabric"],
  ["26.3", "fabric", "26.3 Fabric"],
  ["1.21.1", "vanilla", "1.21.1 Vanilla"],
  ["1.20.1", "fabric", "1.20.1 Fabric"],
  ["", "", "Latest"],
];

function renderQuickPicks() {
  const box = $("quick-picks");
  box.innerHTML = "";
  PICKS.forEach(([mc, loader, label]) => {
    const chip = document.createElement("button");
    chip.textContent = label;
    chip.onclick = () => {
      if (mc) $("ver-select").value = mc;
      else if (RELEASES()[0]) $("ver-select").value = RELEASES()[0].id;
      if (loader) $("ver-loader").value = loader;
      doInstall();
    };
    box.appendChild(chip);
  });
}

export async function doInstall() {
  const mc = $("ver-select").value;
  const loader = $("ver-loader").value;
  if (!mc) return;
  const btn = $("ver-install");
  btn.disabled = true;
  $("ver-status").textContent = `Installing ${mc} (${loader})...`;
  $("ver-bar").style.width = "4%";
  try {
    const msg = await invoke("install_version", { mcVersion: mc, loader });
    $("ver-status").textContent = msg;
    $("ver-bar").style.width = "100%";
    toast(msg);
  } catch (e) {
    $("ver-status").textContent = String(e);
    toast(String(e));
  } finally {
    btn.disabled = false;
  }
}

export function initVersions() {
  $("ver-install").onclick = doInstall;
  $("ver-snapshots").onchange = () => loadCatalog().catch(() => {});
  onInstallProgress((p) => {
    const server = p.stage === "server";
    const bar = $(server ? "srv-bar" : "ver-bar");
    const st = $(server ? "srv-status" : "ver-status");
    if (p.text) st.textContent = p.text;
    bar.style.width = p.total ? Math.max(4, Math.round((p.done / p.total) * 100)) + "%" : "30%";
  });
}
