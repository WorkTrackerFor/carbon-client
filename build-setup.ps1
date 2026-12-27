# build-setup.ps1 — produce the Windows setup .exe
# Usage:  powershell -ExecutionPolicy Bypass -File build-setup.ps1
$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot

# 0) build carbon.jar from ports/ so the launcher never embeds a stale one
& "$PSScriptRoot\build-hud.ps1"

# 1) install tauri CLI once (idempotent)
if (-not (Get-Command cargo-tauri -ErrorAction SilentlyContinue)) {
    cargo install tauri-cli --locked
}

# 2) release build + NSIS bundle
cargo tauri build

# NSIS bundles land in the *workspace* target dir (src-tauri\target is a symlink-ish alias)
$exe = Get-ChildItem "target\release\bundle\nsis\*setup.exe", "src-tauri\target\release\bundle\nsis\*setup.exe" -ErrorAction SilentlyContinue |
    Sort-Object LastWriteTime -Descending | Select-Object -First 1
if ($exe) {
    New-Item -ItemType Directory -Force dist | Out-Null
    Copy-Item $exe.FullName "dist\Carbon-setup.exe" -Force
    Write-Host "`nSETUP EXE: $PSScriptRoot\dist\Carbon-setup.exe"
} else {
    Write-Host "`nNo setup exe found under target\release\bundle\nsis"
}