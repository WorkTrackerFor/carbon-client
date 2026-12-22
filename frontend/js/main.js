// main.js — bootstrap: wire every view module, then load state.
import { S, $ } from "./state.js";
import { invoke } from "./api.js";
import { initNav } from "./nav.js";
import { initAccounts, renderAccountUI, setAccountListener } from "./accounts.js";
import { renderHome, initHome } from "./home.js";
import { loadCatalog, initVersions } from "./versions.js";
import { renderInstances, initInstances, setRefresh } from "./instances.js";
import { renderMods, loadModuleState, initMods } from "./mods.js";
import { initServers } from "./servers.js";
import { renderSettings, initSettings } from "./settings.js";
import { initLogs } from "./logs.js";

async function refresh() {
  S.state = await invoke("get_state");
  renderAccountUI();
  renderHome();
  renderInstances();
  renderSettings();
  await renderMods();
  await loadModuleState();
  loadCatalog().catch((e) => {
    const el = $("ver-status");
    if (el) el.textContent = "catalog: " + e;
  });
}

setRefresh(refresh);
setAccountListener(() => {
  renderHome();
});

initNav();
initAccounts();
initHome();
initVersions();
initInstances();
initMods();
initServers();
initSettings();
initLogs();
refresh();
