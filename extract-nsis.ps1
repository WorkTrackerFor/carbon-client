$ErrorActionPreference = "Stop"
$tools = Join-Path $env:LOCALAPPDATA "tauri"
$zip = Join-Path $tools "nsis-3.13.zip"
$dest = Join-Path $tools "NSIS-3.13"
if (-not (Test-Path $dest)) {
    Write-Host "Extracting $zip -> $tools"
    Expand-Archive -Force $zip $tools
}
Write-Host "NSIS-3.13 dir contents:"
Get-ChildItem $dest | Select-Object -First 8 Name