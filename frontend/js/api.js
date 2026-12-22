// api.js — thin wrappers over the Tauri bridge.
export const { invoke } = window.__TAURI__.core;
const { listen } = window.__TAURI__.event;

export const onInstallProgress = (cb) => listen("install-progress", (ev) => cb(ev.payload));
export const onLogLine = (cb) => listen("log-line", (ev) => cb(ev.payload));
export const onMsAuthCode = (cb) => listen("ms-auth-code", (ev) => cb(ev.payload));
