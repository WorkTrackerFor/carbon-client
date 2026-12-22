// instances.js — profile list, create drawer, selection.
import { S, $, esc, toast } from "./state.js";
import { invoke } from "./api.js";
import { playNow, renderHome } from "./home.js";
import { renderMods, loadModuleState } from "./mods.js";
import { renderSettings } from "./settings.js";

let _refresh = () => {};
export const setRefresh = (fn) => (_refresh = fn);

export function renderInstances() {
  const list = $("instance-list");
  list.innerHTML = "";
  const instances = S.state?.store?.instances || [];
  instances.forEach((i) => {
    const div = document.createElement("div");
    div.className = "item" + (i.id === S.currentId ? " selected" : "");
    div.innerHTML = `
      <div class="grow" style="min-width:0">
        <b>${esc(i.name)}</b>
        <div class="tags">
          <span class="tag">${esc(i.mc_version)}</span>
          <span class="tag">${esc(i.loader)}</span>
          <span class="tag">${i.mem_mb ? i.mem_mb + " MB" : "auto RAM"}</span>
          ${i.carbon ? `<span class="tag" style="color:var(--accent,#3EE6C4)">Carbon · locked</span>` : ""}
        </div>
      </div>`;
    const play = document.createElement("button");
    play.className = "toggle";
    play.textContent = "Play";
    play.onclick = (e) => { e.stopPropagation(); playNow(i.id); };
    const del = document.createElement("button");
    del.className = "toggle danger";
    del.textContent = "Delete";
    del.onclick = async (e) => {
      e.stopPropagation();
      if (!confirm(`Delete profile "${i.name}"?`)) return;
      S.state.store = await invoke("delete_instance", { id: i.id });
      if (S.currentId === i.id) S.currentId = null;
      await _refresh();
      toast(`Deleted ${i.name}`);
    };
    div.append(play, del);
    div.onclick = async () => {
      S.currentId = i.id;
      S.state.store = await invoke("select_instance", { id: i.id });
      renderInstances();
      renderHome();
      renderSettings();
      await renderMods();
      await loadModuleState();
    };
    list.appendChild(div);
  });
  if (!list.children.length) {
    list.innerHTML = `<div class="item muted">No profiles yet — click "+ New profile" above.</div>`;
  }
  $("mods-instance-label").textContent = S.currentId || "none";
}

export function initInstances() {
  $("new-inst-toggle")?.addEventListener("click", () => {
    $("new-inst-drawer")?.classList.toggle("hidden");
  });

  $("ni-create").onclick = async () => {
    const id = $("ni-id").value.trim().toLowerCase().replace(/[^a-z0-9-]/g, "");
    if (!id) return toast("Enter a valid folder ID (letters, numbers, hyphens)");
    const loader = $("ni-loader").value;
    const setup = $("ni-setup")?.value || "carbon";
    const carbon = setup === "carbon" && loader !== "vanilla";
    try {
      S.state.store = await invoke("create_instance", {
        id,
        name: $("ni-name").value.trim() || id,
        mcVersion: $("ni-mcver").value || "1.21.1",
        loader,
        carbon,
      });
      S.currentId = id;
      $("ni-id").value = "";
      $("ni-name").value = "";
      $("new-inst-drawer")?.classList.add("hidden");
      if (carbon) {
        toast(`Setting up Carbon Client on ${id}...`);
        try {
          await invoke("install_preset", { id, shaders: !!$("home-shaders")?.checked, carbon: true });
        } catch (e) {
          toast("Carbon Boost: " + e);
        }
      }
      await _refresh();
      toast(carbon ? `Carbon profile ${id} ready` : `Created profile ${id}`);
      playNow(id);
    } catch (e) {
      toast(String(e));
    }
  };
}
