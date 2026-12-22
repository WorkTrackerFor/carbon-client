// accounts.js — Offline username & real Microsoft device-code account manager.
import { S, $, esc, toast } from "./state.js";
import { invoke, onMsAuthCode } from "./api.js";

let _onAccountChange = () => {};
export const setAccountListener = (fn) => (_onAccountChange = fn);

function avatarMarkup(name) {
  const initial = (name || "P").charAt(0).toUpperCase();
  const safe = esc(name || "Player");
  // Load player head if online; gracefully fall back to monogram letter.
  return `<span class="av-fallback">${esc(initial)}</span><img src="https://mc-heads.net/avatar/${encodeURIComponent(name)}/32" alt="${safe}" onerror="this.remove()" style="position:absolute;inset:0;width:100%;height:100%" />`;
}

export function activeAccount() {
  return S.state?.active_account || null;
}

export function renderAccountUI() {
  const acct = activeAccount();
  const av = $("acct-avatar");
  const nameEl = $("acct-name");
  const badgeEl = $("acct-badge");
  const heroBtn = $("hero-account-btn");
  const quickInput = $("quick-username");

  if (av) {
    av.style.position = "relative";
    av.innerHTML = acct ? avatarMarkup(acct.name) : "P";
  }

  if (acct) {
    if (nameEl) nameEl.textContent = acct.name;
    if (badgeEl) {
      const isMs = acct.kind === "microsoft";
      badgeEl.className = "acct-badge " + (isMs ? "msa" : "offline");
      badgeEl.innerHTML = `<span class="dot"></span> ${isMs ? "Microsoft" : "Offline"}`;
    }
    if (heroBtn) heroBtn.textContent = `${acct.name} (${acct.kind === "microsoft" ? "MS" : "Offline"})`;
    if (quickInput && document.activeElement !== quickInput && acct.kind === "offline") {
      quickInput.value = acct.name;
    }
  } else {
    if (nameEl) nameEl.textContent = "Set username";
    if (badgeEl) {
      badgeEl.className = "acct-badge offline";
      badgeEl.innerHTML = `<span class="dot"></span> No account`;
    }
    if (heroBtn) heroBtn.textContent = "Set username";
  }

  renderSavedAccounts();
}

function renderSavedAccounts() {
  const list = $("saved-accounts-list");
  if (!list) return;
  const accounts = S.state?.accounts || [];
  list.innerHTML = "";
  if (!accounts.length) {
    list.innerHTML = `<div class="muted hint" style="padding:4px 0">No accounts saved yet. Add an offline username or sign in with Microsoft below.</div>`;
    return;
  }
  for (const a of accounts) {
    const row = document.createElement("div");
    row.className = "acct-row" + (a.active ? " active" : "");
    row.innerHTML = `
      <div class="avatar" style="position:relative">${avatarMarkup(a.name)}</div>
      <div class="grow" style="min-width:0">
        <div class="acct-name">${esc(a.name)}</div>
        <div class="row" style="gap:6px;margin-top:2px">
          <span class="badge ${a.kind === "microsoft" ? "msa" : "offline"}">${a.kind === "microsoft" ? "Microsoft" : "Offline"}</span>
          ${a.active ? `<span class="muted" style="font-size:11px">Active</span>` : ""}
        </div>
      </div>`;
    const del = document.createElement("button");
    del.className = "toggle danger";
    del.textContent = "Remove";
    del.onclick = async (e) => {
      e.stopPropagation();
      try {
        await invoke("remove_account", { id: a.id });
        S.state = await invoke("get_state");
        renderAccountUI();
        _onAccountChange();
        toast(`Removed ${a.name}`);
      } catch (err) {
        toast(String(err));
      }
    };
    row.appendChild(del);
    row.onclick = async () => {
      if (a.active) return;
      try {
        await invoke("select_account", { id: a.id });
        S.state = await invoke("get_state");
        renderAccountUI();
        _onAccountChange();
        toast(`Switched to ${a.name}`);
      } catch (err) {
        toast(String(err));
      }
    };
    list.appendChild(row);
  }
}

export function openAccountsModal(tab = "offline") {
  $("accounts-modal")?.classList.remove("hidden");
  const cid = S.state?.settings?.ms_client_id || "";
  if ($("modal-client-id") && !$("modal-client-id").value) {
    $("modal-client-id").value = cid;
  }
  switchTab(tab);
  renderSavedAccounts();
  if (tab === "offline") {
    setTimeout(() => $("modal-offline-name")?.focus(), 40);
  }
}

export function closeAccountsModal() {
  $("accounts-modal")?.classList.add("hidden");
}

function switchTab(tab) {
  document.querySelectorAll(".mtab").forEach((b) =>
    b.classList.toggle("active", b.dataset.tab === tab)
  );
  $("acct-tab-offline")?.classList.toggle("hidden", tab !== "offline");
  $("acct-tab-microsoft")?.classList.toggle("hidden", tab !== "microsoft");
}

export async function addOfflineUsername(raw) {
  const name = (raw || "").trim();
  const errEl = $("offline-err");
  if (errEl) errEl.textContent = "";
  try {
    await invoke("add_offline_account", { username: name });
    S.state = await invoke("get_state");
    renderAccountUI();
    _onAccountChange();
    toast(`Active username: ${name}`);
    if ($("modal-offline-name")) $("modal-offline-name").value = "";
    return true;
  } catch (e) {
    const msg = String(e);
    if (errEl) errEl.textContent = msg;
    toast(msg);
    return false;
  }
}

export function initAccounts() {
  $("account-trigger")?.addEventListener("click", () => openAccountsModal("offline"));
  $("hero-account-btn")?.addEventListener("click", () => openAccountsModal("offline"));
  $("settings-accounts-btn")?.addEventListener("click", () => openAccountsModal("offline"));
  $("acct-modal-close")?.addEventListener("click", closeAccountsModal);
  $("accounts-modal")?.addEventListener("click", (e) => {
    if (e.target.id === "accounts-modal") closeAccountsModal();
  });

  document.querySelectorAll(".mtab").forEach((b) =>
    b.addEventListener("click", () => switchTab(b.dataset.tab))
  );

  // Offline add in modal
  $("modal-offline-add")?.addEventListener("click", () =>
    addOfflineUsername($("modal-offline-name").value)
  );
  $("modal-offline-name")?.addEventListener("keydown", (e) => {
    if (e.key === "Enter") addOfflineUsername(e.target.value);
  });

  // Device-code event from Rust auth.rs
  onMsAuthCode(({ user_code, verification_uri }) => {
    $("ms-device-box")?.classList.remove("hidden");
    if ($("ms-user-code")) $("ms-user-code").textContent = user_code;
    if ($("ms-uri")) {
      $("ms-uri").textContent = verification_uri;
      $("ms-uri").href = verification_uri;
    }
    if ($("ms-poll-status")) $("ms-poll-status").textContent = "Waiting for Microsoft approval in your browser...";
    $("ms-copy-code").onclick = () => {
      navigator.clipboard?.writeText(user_code).catch(() => {});
      toast(`Copied code ${user_code}`);
    };
  });

  // Real Microsoft login
  $("ms-login-btn")?.addEventListener("click", async () => {
    const btn = $("ms-login-btn");
    const cancelBtn = $("ms-cancel-btn");
    const errEl = $("ms-err");
    errEl.textContent = "";
    $("ms-device-box").classList.add("hidden");
    btn.disabled = true;
    btn.textContent = "Waiting...";
    cancelBtn.classList.remove("hidden");
    try {
      const clientId = $("modal-client-id").value.trim() || null;
      const acct = await invoke("login_microsoft", { clientId });
      S.state = await invoke("get_state");
      renderAccountUI();
      _onAccountChange();
      $("ms-device-box").classList.add("hidden");
      toast(`Signed in as ${acct.name}`);
    } catch (e) {
      errEl.textContent = String(e);
      $("ms-device-box").classList.add("hidden");
    } finally {
      btn.disabled = false;
      btn.textContent = "Sign in with Microsoft";
      cancelBtn.classList.add("hidden");
    }
  });

  $("ms-cancel-btn")?.addEventListener("click", async () => {
    await invoke("cancel_microsoft_login");
    $("ms-poll-status").textContent = "Cancelling...";
  });
}
