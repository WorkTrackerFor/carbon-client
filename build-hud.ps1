# build-hud.ps1 — build ALL GLIDE targets and deploy to mod-cache + instances.
#   src-tauri\hud-mod  (1.21.1 fabric, JDK 21) -> mod-cache\glide.jar
#   ports\26.3-fabric  (26.3 fabric,   JDK 25) -> mod-cache\glide-26.3-fabric.jar
#   ports\1.8.9-forge  (1.8.9 forge,   JDK 8)  -> mod-cache\glide-1.8.9-forge.jar
# Per-instance deploy mirrors Rust ensure_core/glide_jar_for via instances.json.
$ErrorActionPreference = 'Stop'
$root  = Split-Path -Parent $MyInvocation.MyCommand.Path
$cache = Join-Path $env:APPDATA 'LunarRs\mod-cache'
New-Item -ItemType Directory -Force $cache | Out-Null

function Find-Jdk([string]$filter) {
    foreach ($dir in @('C:\Program Files\Eclipse Adoptium', 'C:\Program Files\Java')) {
        $d = Get-ChildItem $dir -Directory -Filter $filter -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($d) { return $d.FullName }
    }
    return $null
}
function Find-Gradle {
    $g = Get-Command gradle -ErrorAction SilentlyContinue
    if ($g) { return $g.Source }
    $cached = Get-ChildItem (Join-Path $env:USERPROFILE '.gradle\wrapper\dists') -Recurse -Filter 'gradle.bat' -ErrorAction SilentlyContinue |
        Where-Object { $_.FullName -match '\\bin\\gradle\.bat$' } |
        Sort-Object FullName -Descending | Select-Object -First 1
    if ($cached) { return $cached.FullName }
    return $null
}
function Build-One([string]$proj, [string]$jdkFilter, [string]$gradlePath, [string]$dest) {
    Write-Host "== $proj =="
    Set-Location (Join-Path $root $proj)
    $env:JAVA_HOME = Find-Jdk $jdkFilter
    if (-not $env:JAVA_HOME) { Write-Host "  no JDK matching $jdkFilter - skipping"; return }
    Write-Host "  JAVA_HOME=$env:JAVA_HOME"
    & $gradlePath build --no-daemon --console=plain
    if ($LASTEXITCODE -ne 0) { Write-Host '  BUILD FAILED'; return }
    $jar = Get-ChildItem 'build\libs' -Filter '*.jar' -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -notmatch 'sources|dev' } |
        Sort-Object LastWriteTime -Descending | Select-Object -First 1
    if (-not $jar) { Write-Host '  no jar produced'; return }
    Copy-Item $jar.FullName $dest -Force
    Write-Host ("  deployed " + $jar.Name + " -> " + $dest)
}

$gradleModern = Find-Gradle
if (-not $gradleModern) { Write-Host 'no gradle found'; exit 1 }

# 1.21.1 fabric core
Build-One 'src-tauri\hud-mod' 'jdk-21*' $gradleModern (Join-Path $cache 'glide.jar')
# 26.x fabric core
Build-One 'ports\26.3-fabric' 'jdk-25*' $gradleModern (Join-Path $cache 'glide-26.3-fabric.jar')
# 1.8.9 forge core (ForgeGradle 2.1 -> Gradle 2.14 + JDK 8)
$gradle214 = 'C:\Users\bhavi\jdks\gradle-2.14\bin\gradle.bat'
if (-not (Test-Path $gradle214)) { $gradle214 = $gradleModern }
Build-One 'ports\1.8.9-forge' 'jdk-8*' $gradle214 (Join-Path $cache 'glide-1.8.9-forge.jar')

# Per-instance deploy (same mapping as Rust glide_jar_for).
function CoreJarFor([string]$mc, [string]$loader) {
    if ($mc -eq '1.21.1' -and $loader -eq 'fabric') { return 'glide.jar' }
    if ($mc.StartsWith('26.') -and $loader -eq 'fabric') { return 'glide-26.3-fabric.jar' }
    if ($mc -eq '1.8.9' -and $loader -eq 'forge') { return 'glide-1.8.9-forge.jar' }
    return $null
}
$instFile = Join-Path $env:APPDATA 'LunarRs\instances.json'
if (Test-Path $instFile) {
    $store = Get-Content $instFile -Raw | ConvertFrom-Json
    foreach ($inst in $store.instances) {
        $modDir = Join-Path $env:APPDATA ('LunarRs\instances\' + $inst.id + '\mods')
        New-Item -ItemType Directory -Force $modDir | Out-Null
        $name = CoreJarFor $inst.mc_version $inst.loader
        if ($name -and (Test-Path (Join-Path $cache $name))) {
            Copy-Item (Join-Path $cache $name) (Join-Path $modDir 'glide.jar') -Force
            Write-Host ('instance ' + $inst.id + ' (' + $inst.mc_version + '/' + $inst.loader + ') <- ' + $name)
        } elseif ($inst.mc_version -ne '1.21.1') {
            # unsupported target: retire stale jar so it cannot load
            $stale = Join-Path $modDir 'glide.jar'
            if (Test-Path $stale) { Move-Item $stale (Join-Path $modDir 'glide.jar.disabled') -Force }
            Write-Host ('instance ' + $inst.id + ' (' + $inst.mc_version + '/' + $inst.loader + '): no core jar')
        }
        Get-ChildItem $modDir -Filter 'lunarrs-hud.jar*' -ErrorAction SilentlyContinue | Remove-Item -Force
        Get-ChildItem $modDir -Filter 'carbonperf.jar*' -ErrorAction SilentlyContinue | Remove-Item -Force
    }
}
Write-Host 'build-hud done'
