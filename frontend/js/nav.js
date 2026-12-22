// nav.js — view switching & frameless window controls.
import { $ } from "./state.js";

export function initNav() {
  document.querySelectorAll(".navbtn").forEach((b) =>
    b.addEventListener("click", () => {
      document.querySelectorAll(".navbtn").forEach((x) => x.classList.remove("active"));
      b.classList.add("active");
      document.querySelectorAll(".view").forEach((v) => v.classList.add("hidden"));
      const target = $("view-" + b.dataset.view);
      if (target) target.classList.remove("hidden");
    })
  );

  // Frameless window controls
  const win = window.__TAURI__?.window?.getCurrentWindow?.();
  if (win) {
    $("win-min")?.addEventListener("click", () => win.minimize());
    $("win-max")?.addEventListener("click", () => win.toggleMaximize());
    $("win-close")?.addEventListener("click", () => win.close());
  }
}

export function showView(name) {
  document.querySelector(`[data-view="${name}"]`)?.click();
}
