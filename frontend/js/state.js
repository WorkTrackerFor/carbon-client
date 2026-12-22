// state.js — shared app state + tiny DOM helpers. No deps.
export const S = {
  state: null,       // UiState from get_state
  currentId: null,   // selected instance id
  modsKind: "mods",
  catalog: [],       // [{id, kind, url, release_time}] newest first
  hangarOffset: 0,
  moduleCat: "All",
  moduleSearch: "",
  moduleCatalog: [],
  moduleValues: {},
  settingValues: {},
};

export const $ = (id) => document.getElementById(id);

export const esc = (s) =>
  String(s ?? "").replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[c]));

export const RELEASES = () => S.catalog.filter((v) => v.kind === "release");

let toastTimer = null;
export function toast(msg) {
  const el = $("toast");
  if (!el) return;
  el.textContent = msg;
  el.classList.remove("hidden");
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.classList.add("hidden"), 2800);
}
