// servers.js — server jar installs + Hangar plugin browser.
import { S, $, esc, toast } from "./state.js";
import { invoke } from "./api.js";

export function initServers() {
  $("srv-install").onclick = async () => {
    const mc = $("srv-ver").value;
    const kind = $("srv-kind").value;
    if (!mc) return;
    const btn = $("srv-install");
    btn.disabled = true;
    $("srv-status").textContent = `Downloading ${kind} ${mc}...`;
    try {
      const msg = await invoke("install_server", { mcVersion: mc, kind });
      $("srv-status").textContent = msg;
      $("srv-bar").style.width = "100%";
      toast(msg);
    } catch (e) {
      $("srv-status").textContent = String(e);
    } finally {
      btn.disabled = false;
    }
  };

  $("hangar-refresh").onclick = () => loadHangar(0).catch((e) => ($("srv-status").textContent = String(e)));
  $("hangar-more").onclick = () => loadHangar(S.hangarOffset + 30).catch((e) => ($("srv-status").textContent = String(e)));
}

export async function loadHangar(offset) {
  const list = $("hangar-list");
  if (!offset) list.innerHTML = "";
  const items = await invoke("hangar_browse", { offset });
  S.hangarOffset = offset;
  items.forEach((p) => {
    const div = document.createElement("div");
    div.className = "item";
    div.innerHTML = `
      <div class="grow" style="min-width:0">
        <b>${esc(p.name)}</b>
        <div class="tags">
          <span class="tag">${esc(p.owner)}/${esc(p.slug)}</span>
          <span class="tag">${(p.downloads / 1000).toFixed(1)}k dl</span>
        </div>
        <div class="muted" style="font-size:11.5px;margin-top:3px">${esc((p.description || "").slice(0, 90))}</div>
      </div>`;
    const btn = document.createElement("button");
    btn.className = "toggle";
    btn.textContent = "Install";
    btn.onclick = async () => {
      btn.textContent = "...";
      try {
        const msg = await invoke("hangar_install", {
          owner: p.owner,
          slug: p.slug,
          mcVersion: $("srv-ver").value,
          kind: $("srv-kind").value,
        });
        btn.textContent = "Done";
        $("srv-status").textContent = msg;
        toast(msg);
      } catch (e) {
        btn.textContent = "Retry";
        $("srv-status").textContent = String(e);
      }
    };
    div.appendChild(btn);
    list.appendChild(div);
  });
  if (!items.length && !offset) list.innerHTML = `<div class="item muted">No plugins returned.</div>`;
}
