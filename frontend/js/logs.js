// logs.js — streamed game log view.
import { $ } from "./state.js";
import { onLogLine } from "./api.js";

export function initLogs() {
  const logView = $("log-view");
  onLogLine(({ pid, line }) => {
    if (pid) $("log-pid").textContent = `pid ${pid}`;
    logView.textContent += line + "\n";
    if ($("log-autoscroll").checked) logView.scrollTop = logView.scrollHeight;
  });
  $("log-clear").onclick = () => (logView.textContent = "");
}
