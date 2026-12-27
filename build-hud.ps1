# build-hud.ps1 - build carbon.jar for 1.8.9 and 26.3 into src-tauri\resources.
# The launcher embeds those two files, so run this before build-setup.ps1.
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$res  = Join-Path $root 'src-tauri\resources'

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
    if (-not $env:JAVA_HOME) { throw "no JDK matching $jdkFilter for $proj" }
    Write-Host "  JAVA_HOME=$env:JAVA_HOME"
    & $gradlePath build --no-daemon --console=plain
    if ($LASTEXITCODE -ne 0) { throw "BUILD FAILED: $proj" }
    $jar = Get-ChildItem 'build\libs' -Filter '*.jar' -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -notmatch 'sources|dev' } |
        Sort-Object LastWriteTime -Descending | Select-Object -First 1
    if (-not $jar) { throw "no jar produced: $proj" }
    Copy-Item $jar.FullName $dest -Force
    Write-Host ("  deployed " + $jar.Name + " -> " + $dest)
}

$gradleModern = Find-Gradle
if (-not $gradleModern) { Write-Host 'no gradle found'; exit 1 }

# 26.3 fabric (JDK 25)
Build-One 'ports\26.3-fabric' 'jdk-25*' $gradleModern (Join-Path $res 'carbon-26.3-fabric.jar')
# 1.8.9 forge (ForgeGradle 2.1 -> Gradle 2.14 + JDK 8)
$gradle214 = Join-Path $env:USERPROFILE 'jdks\gradle-2.14\bin\gradle.bat'
if (-not (Test-Path $gradle214)) { $gradle214 = $gradleModern }
Build-One 'ports\1.8.9-forge' 'jdk-8*' $gradle214 (Join-Path $res 'carbon-1.8.9-forge.jar')
Set-Location $root
Write-Host 'build-hud done'
