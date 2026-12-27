//! launcher.rs — Java detection, version/library resolution & verification,
//! JVM flag presets, child-process spawn with log streaming.
use anyhow::{Context, Result};
use serde::{Deserialize, Serialize};
use std::collections::HashMap;
use std::fs;
use std::io::{BufRead, BufReader};
use std::path::{Path, PathBuf};
use std::process::{Command, Stdio};
use std::sync::mpsc::Receiver;
use tauri::Emitter;

use crate::instance::{Engine, Instance, SessionInfo};

// ---------------- Java runtime detection ----------------

#[derive(Debug, Clone, Serialize)]
pub struct JavaRuntime {
    pub path: String,   // path to java.exe
    pub major: u32,     // parsed from -version output
    pub vendor: String,
    pub source: String, // JAVA_HOME | PATH | scan | registry-ish
}

/// CREATE_NO_WINDOW: a GUI-subsystem launcher must not let children
/// (java probes, installers, the game) pop a console tab of their own.
#[cfg(windows)]
pub fn hide_console(mut cmd: std::process::Command) -> std::process::Command {
    use std::os::windows::process::CommandExt;
    cmd.creation_flags(0x0800_0000); // CREATE_NO_WINDOW
    cmd
}
#[cfg(not(windows))]
pub fn hide_console(cmd: std::process::Command) -> std::process::Command {
    cmd
}

pub fn detect_java() -> Vec<JavaRuntime> {
    let mut found: Vec<JavaRuntime> = Vec::new();
    let mut roots: Vec<(PathBuf, &str)> = Vec::new();
    if let Ok(jh) = std::env::var("JAVA_HOME") {
        roots.push((PathBuf::from(jh), "JAVA_HOME"));
    }
    let pf = PathBuf::from(std::env::var("ProgramFiles").unwrap_or_else(|_| r"C:\Program Files".into()));
    let pf86 = PathBuf::from(std::env::var("ProgramFiles(x86)").unwrap_or_default());
    for base in [&pf, &pf86] {
        for vendor in ["Java", "Eclipse Adoptium", "Microsoft", "Zulu",
                       "Amazon Corretto", "BellSoft", "AdoptOpenJDK"] {
            roots.push((base.join(vendor), "scan"));
        }
    }
    // known bundled runtimes (BlueJ ships a full JDK; MC launcher keeps one too)
    roots.push((pf.join("BlueJ").join("jdk"), "scan"));
    roots.push((pf86.join("Minecraft Launcher").join("runtime"), "scan"));
    if let Some(local) = dirs::data_local_dir() {
        roots.push((local.join("Programs").join("Java"), "scan"));
        roots.push((local.join(".pcl").join("java"), "scan"));
        roots.push((dirs::data_dir().unwrap_or_default().join("prism").join("java"), "scan"));
    }
    // registry: HKLM JavaSoft JDK/JRE + Adoptium entries carry ExecutablePath
    for key in [
        r"HKLM\SOFTWARE\JavaSoft\JDK",
        r"HKLM\SOFTWARE\JavaSoft\JRE",
        r"HKLM\SOFTWARE\Eclipse Adoptium",
        r"HKLM\SOFTWARE\AdoptOpenJDK",
    ] {
        if let Ok(out) = hide_console(Command::new("reg"))
            .args(["query", key, "/s"])
            .output()
        {
            let text = String::from_utf8_lossy(&out.stdout);
            for line in text.lines() {
                if !line.contains("ExecutablePath") {
                    continue;
                }
                if let Some(pos) = line.find("REG_SZ") {
                    let p = line[pos + 5..].trim().to_string();
                    if Path::new(&p).is_file() {
                        push_runtime(&mut found, PathBuf::from(p), "registry".into());
                    }
                }
            }
        }
    }
    for (root, source) in roots {
        if !root.exists() {
            continue;
        }
        for exe in find_javaw(&root) {
            push_runtime(&mut found, exe, source.to_string());
        }
    }
    // PATH
    if let Ok(out) = hide_console(Command::new("where")).args(["java.exe"]).output() {
        if out.status.success() {
            for line in String::from_utf8_lossy(&out.stdout).lines() {
                push_runtime(&mut found, PathBuf::from(line.trim()), "PATH".to_string());
            }
        }
    }
    found.dedup_by(|a, b| a.path == b.path);
    // newest first
    found.sort_by(|a, b| b.major.cmp(&a.major));
    found
}

fn find_javaw(root: &Path) -> Vec<PathBuf> {
    let mut out = Vec::new();
    if let Ok(rd) = fs::read_dir(root) {
        for e in rd.flatten() {
            let p = e.path();
            let exe = p.join("bin").join("java.exe");
            if exe.is_file() {
                out.push(exe);
            }
        }
    }
    out
}

fn push_runtime(list: &mut Vec<JavaRuntime>, exe: PathBuf, source: String) {
    let out = hide_console(Command::new(&exe)).arg("-version").output();
    let (major, vendor) = match out {
        Ok(o) => {
            let s = format!(
                "{} {}",
                String::from_utf8_lossy(&o.stdout),
                String::from_utf8_lossy(&o.stderr)
            );
            // e.g. openjdk version "21.0.3" / "1.8.0_412"
            let major = extract_version(&s).map(|(a, _)| a).unwrap_or(0);
            let vendor = s.lines().next().unwrap_or("unknown").to_string();
            (major, vendor)
        }
        Err(_) => (0, "unreachable".into()),
    };
    if major == 0 {
        return;
    }
    list.push(JavaRuntime {
        path: exe.to_string_lossy().to_string(),
        major,
        vendor,
        source,
    });
}

fn extract_version(s: &str) -> Option<(u32, Option<u32>)> {
    let q = s.split('"').nth(1)?;
    let nums: Vec<u32> = q
        .split(['.', '_', '-', '+'])
        .filter_map(|p| p.parse().ok())
        .collect();
    if nums.is_empty() {
        return None;
    }
    Some((nums[0], nums.get(1).copied()))
}

// ---------------- JVM flag presets (intentionally small, no cargo-cult) ----------------

#[derive(Clone, Copy)]
pub enum FlagPreset {
    Safe,
    Performance,
}

impl FlagPreset {
    pub fn from_str(s: &str) -> FlagPreset {
        if s.eq_ignore_ascii_case("performance") {
            FlagPreset::Performance
        } else {
            FlagPreset::Safe
        }
    }
    fn flags(&self, mem_mb: u32, free_mb: u64) -> Vec<String> {
        match self {
            // Safe: G1 + pause target + ref proc. Defaults already good elsewhere.
            FlagPreset::Safe => vec![
                "-XX:+UseG1GC".into(),
                "-XX:MaxGCPauseMillis=50".into(),
                "-XX:+ParallelRefProcEnabled".into(),
                "-Dlog4j2.formatMsgNoLookups=true".into(),
            ],
            // GLIDE: heap-scaled Aikar-style G1 tuning (same recipe FastClient/CM-class
            // clients converge on) — bigger young gen, earlier concurrent marking,
            // aggressive tenuring, region size scaled to heap. Java 21 validated.
            FlagPreset::Performance => {
                let region = if mem_mb >= 10_240 {
                    "16M"
                } else if mem_mb >= 6_144 {
                    "12M"
                } else {
                    "8M"
                };
                let mut flags: Vec<String> = vec![
                    "-XX:+UseG1GC".into(),
                    "-XX:MaxGCPauseMillis=35".into(),
                    "-XX:+DisableExplicitGC".into(),
                    "-Dorg.lwjgl.util.NoChecks=true".into(),
                    "-XX:+ParallelRefProcEnabled".into(),
                    "-XX:+UnlockExperimentalVMOptions".into(),
                    "-XX:G1NewSizePercent=30".into(),
                    "-XX:G1MaxNewSizePercent=40".into(),
                    format!("-XX:G1HeapRegionSize={region}"),
                    "-XX:G1ReservePercent=20".into(),
                    "-XX:G1HeapWastePercent=5".into(),
                    "-XX:G1MixedGCCountTarget=4".into(),
                    "-XX:InitiatingHeapOccupancyPercent=15".into(),
                    "-XX:G1MixedGCLiveThresholdPercent=90".into(),
                    "-XX:G1RSetUpdatingPauseTimePercent=5".into(),
                    "-XX:SurvivorRatio=32".into(),
                    "-XX:+PerfDisableSharedMem".into(),
                    "-XX:MaxTenuringThreshold=1".into(),
                    "-XX:MaxMetaspaceSize=512m".into(),
                    "-XX:+UseStringDeduplication".into(),
                    "-Dlog4j2.formatMsgNoLookups=true".into(),
                ];
                // Touching the whole heap up front pushes a busy machine into swap.
                if free_mb >= u64::from(mem_mb) + 2048 {
                    flags.push("-XX:+AlwaysPreTouch".into());
                }
                flags
            }
        }
    }
}

#[allow(dead_code)]
pub fn physical_ram_mb() -> u64 {
    mem_info().0
}

/// (total MB, free MB) — one PowerShell query, cached for the process lifetime.
/// Free RAM matters: a 32 GB machine with 3 GB free must NOT get an 8 GB heap.
pub fn mem_info() -> (u64, u64) {
    static CACHE: std::sync::OnceLock<(u64, u64)> = std::sync::OnceLock::new();
    *CACHE.get_or_init(|| {
        let out = hide_console(Command::new("powershell"))
            .args(["-NoProfile", "-Command",
                   "(Get-CimInstance Win32_ComputerSystem).TotalPhysicalMemory; (Get-CimInstance Win32_OperatingSystem).FreePhysicalMemory*1024"])
            .output();
        match out {
            Ok(o) => {
                let nums: Vec<u64> = String::from_utf8_lossy(&o.stdout)
                    .lines()
                    .filter_map(|l| l.trim().parse().ok())
                    .collect();
                if nums.len() >= 2 {
                    (nums[0] / (1024 * 1024), nums[1] / (1024 * 1024))
                } else {
                    (8192, 4096)
                }
            }
            Err(_) => (8192, 4096),
        }
    })
}

pub fn resolve_mem_mb(requested: u32) -> u32 {
    let (total, free) = mem_info();
    // heap = min(50% of total, 75% of free) — never swap-thrash on busy machines
    let auto = (((total as f64) * 0.5).min((free as f64) * 0.75)) as u32;
    if requested == 0 {
        auto.clamp(2048, 8192)
    } else {
        requested.min(total as u32)
    }
}

// ---------------- Version JSON / libraries ----------------

#[derive(Debug, Deserialize)]
struct VersionJson {
    #[serde(rename = "mainClass")]
    main_class: String,
    #[serde(rename = "assetIndex")]
    asset_index: Option<AssetIndex>,
    #[serde(default)]
    libraries: Vec<Lib>,
    #[serde(default)]
    arguments: Option<GameArgs>,
    /// Pre-1.13 shape: single string of game args (1.8.9 etc.).
    #[serde(default, rename = "minecraftArguments")]
    minecraft_arguments: Option<String>,
    #[serde(default)]
    #[allow(dead_code)]
    inherits_from: Option<String>,
}

#[derive(Debug, Deserialize)]
struct AssetIndex {
    id: String,
}

#[derive(Debug, Deserialize)]
struct Lib {
    name: String, // maven coords group:artifact:version[@classifier]
    #[serde(default)]
    downloads: Option<LibDownloads>,
    /// maven repo base url — fabric meta profiles ship libs without `downloads`
    #[serde(default)]
    url: Option<String>,
    #[serde(default)]
    rules: Vec<Rule>,
    #[serde(default)]
    natives: Option<HashMap<String, String>>, // "windows" -> jar path key
}

#[derive(Debug, Deserialize)]
struct LibDownloads {
    artifact: Option<RemoteFile>,
    #[serde(rename = "classifiers")]
    classifiers: Option<HashMap<String, RemoteFile>>,
}

#[derive(Debug, Deserialize)]
struct RemoteFile {
    path: String, // relative to repo root (libraries/)
    url: Option<String>,
}

#[derive(Debug, Deserialize)]
struct Rule {
    // library rules: {"action":"allow"|"disallow"} (string, some entries omit os)
    #[serde(default)]
    action: Option<RuleAction>,
    // argument rules: {"value":true|false}
    #[serde(default)]
    value: Option<bool>,
    #[serde(default)]
    os: Option<RuleOs>,
    #[serde(default)]
    features: Option<HashMap<String, bool>>,
}

#[derive(Debug, Deserialize)]
#[serde(untagged)]
enum RuleAction {
    Str(String),
    Bool(bool),
}

impl RuleAction {
    fn allows(&self) -> bool {
        match self {
            RuleAction::Bool(b) => *b,
            RuleAction::Str(s) => s == "allow",
        }
    }
}

#[derive(Debug, Deserialize)]
struct RuleOs {
    name: Option<String>,
    #[serde(default)]
    arch: Option<String>,
}

#[derive(Debug, Deserialize)]
struct GameArgs {
    #[serde(default)]
    game: Vec<ArgToken>,
    #[serde(default)]
    jvm: Vec<ArgToken>,
}

#[derive(Debug, Deserialize)]
#[serde(untagged)]
enum ArgToken {
    Simple(String),
    Rules { rules: Vec<Rule>, value: ArgValue },
}

#[derive(Debug, Deserialize)]
#[serde(untagged)]
enum ArgValue {
    Str(String),
    List(Vec<String>),
}

#[derive(Debug, Deserialize)]
#[allow(dead_code)]
struct Manifest {
    #[serde(default)]
    libraries: Vec<ManifestLib>,
}

#[derive(Debug, Deserialize)]
#[allow(dead_code)]
struct ManifestLib {
    path: String,
    #[serde(default)]
    downloads: Option<HashMap<String, RemoteFile>>, // key = classifier name, "no-classifier" possible
}

/// Evaluate a version-json rule list (library rules and argument-token rules).
///
/// Each rule carries an optional condition (`os.name`, `os.arch`, `features`)
/// and a decision (`action` allow/disallow, or bool `value`). Vanilla semantics:
/// - condition matches -> this rule decides (last matching rule wins)
/// - condition does NOT match -> the decision is INVERTED, i.e.
///   `{"action":"allow","os":{"name":"osx"}}` means "allowed on osx only",
///   which is what keeps `-XstartOnFirstThread` out of Windows JVM args.
/// - no rules at all -> allow.
fn rule_passes(rules: &[Rule]) -> bool {
    let mut allow = true;
    for r in rules {
        let decided = if let Some(a) = &r.action {
            a.allows()
        } else if let Some(v) = r.value {
            v
        } else {
            true
        };
        allow = if rule_condition_matches(r) { decided } else { !decided };
    }
    allow
}

/// Does this rule's os/features condition apply to the current platform?
fn rule_condition_matches(r: &Rule) -> bool {
    if let Some(os) = &r.os {
        if let Some(name) = os.name.as_deref() {
            if !name.eq_ignore_ascii_case(&current_os_name()) {
                return false;
            }
        }
        if let Some(arch) = os.arch.as_deref() {
            if norm_arch(arch) != norm_arch(std::env::consts::ARCH) {
                return false;
            }
        }
    }
    if let Some(feats) = &r.features {
        for (name, want) in feats {
            if feature_enabled(name) != *want {
                return false;
            }
        }
    }
    true
}

/// Version jsons spell macOS "osx"; std uses "macos".
fn current_os_name() -> String {
    match std::env::consts::OS {
        "macos" => "osx".to_string(),
        other => other.to_string(),
    }
}

/// java `os.arch` spells x86_64 "amd64".
fn norm_arch(a: &str) -> String {
    let l = a.to_ascii_lowercase();
    if l == "amd64" {
        "x86_64".to_string()
    } else {
        l
    }
}

/// Feature flags Carbon sets: the launcher always passes an explicit
/// resolution (has_custom_resolution); no demo account and no quick-play
/// launches, so everything else is false.
fn feature_enabled(name: &str) -> bool {
    name == "has_custom_resolution"
}

pub(crate) fn maven_to_relpath(name: &str) -> String {
    // group:artifact:version[@classifier] -> group/artifact/version/artifact-version[-classifier].jar
    let parts: Vec<&str> = name.split(':').collect();
    if parts.len() < 3 {
        return name.replace(':', "/") + ".jar";
    }
    let (group, artifact, version) = (parts[0], parts[1], parts[2]);
    // Mojang uses both `@classifier` and legacy `group:artifact:version:classifier`.
    let classifier = name
        .split('@')
        .nth(1)
        .or_else(|| (parts.len() >= 4).then(|| parts[3]));
    let file = match classifier {
        Some(c) => format!("{artifact}-{version}-{c}.jar"),
        None => format!("{artifact}-{version}.jar"),
    };
    format!("{}/{}/{}/{}", group.replace('.', "/"), artifact, version, file)
}

/// Ensure all required libraries exist under mc_dir/libraries; download missing.
/// Returns classpath entries. Also extracts natives-windows jars into natives_dir.
fn resolve_libraries(engine: &Engine, version: &VersionJson, natives_dir: &Path) -> Result<(Vec<String>, Vec<String>)> {
    let client = reqwest::blocking::Client::builder()
        .user_agent("CarbonClient/0.1.0")
        .build()?;
    let lib_root = engine.mc_dir.join("libraries");
    fs::create_dir_all(natives_dir)?;

    let mut classpath: Vec<String> = Vec::new();
    let mut natives: Vec<String> = Vec::new();

    for lib in &version.libraries {
        if !lib.rules.is_empty() && !rule_passes(&lib.rules) {
            continue;
        }
        // native library?
        if let Some(natives_map) = &lib.natives {
            if let Some(rel_raw) = natives_map.get("windows") {
                // 1.8.x twitch libs ship "natives-windows-${arch}": the vanilla
                // launcher interpolates ${arch} (64/32) before the classifier
                // lookup. Without this the dest file never downloads and
                // extract_zip dies on "The system cannot find the file
                // specified. (os error 2)".
                let arch = if cfg!(target_pointer_width = "64") { "64" } else { "32" };
                let rel = rel_raw.replace("${arch}", arch);
                let dest = natives_dir.join(rel.replace('/', "\\"));
                if !dest.exists() {
                    if let Some(d) = lib.downloads.as_ref()
                        .and_then(|d| d.classifiers.as_ref())
                        .and_then(|c| c.get(rel.as_str())
                            .or_else(|| c.get("natives-windows"))
                            .or_else(|| c.get("natives")))
                    {
                        download_to(&client, &lib_root, d, &dest)?;
                    }
                }
                // fail-soft: a natives jar we could neither find nor fetch
                // must not block the launch (the game copes without it).
                if dest.exists() {
                    extract_zip(&dest)?;
                    natives.push(dest.to_string_lossy().to_string());
                    classpath.push(dest.to_string_lossy().to_string());
                }
                continue;
            }
        }
        let rel = lib.downloads.as_ref().and_then(|d| d.artifact.as_ref().map(|a| a.path.clone()))
            .unwrap_or_else(|| maven_to_relpath(&lib.name));
        let dest = lib_root.join(&rel);
        if !dest.exists() {
            if let Some(art) = lib.downloads.as_ref().and_then(|d| d.artifact.as_ref()) {
                download_to(&client, &lib_root, art, &dest)?;
            } else if let Some(repo) = lib.url.as_deref() {
                // maven-only library (fabric meta profiles): synthesize artifact URL
                let synth = RemoteFile {
                    path: rel.clone(),
                    url: Some(format!("{}/{}", repo.trim_end_matches('/'), rel)),
                };
                download_to(&client, &lib_root, &synth, &dest)?;
            }
        }
        if dest.exists() {
            classpath.push(dest.to_string_lossy().to_string());
        }
    }
    Ok((classpath, natives))
}

fn download_to(client: &reqwest::blocking::Client, _root: &Path, file: &RemoteFile, dest: &Path) -> Result<()> {
    let url = file.url.clone().unwrap_or_else(|| {
        format!("https://libraries.minecraft.net/{}", file.path)
    });
    let bytes = client.get(&url).send()?.error_for_status()?.bytes()?;
    if let Some(parent) = dest.parent() {
        fs::create_dir_all(parent)?;
    }
    fs::write(dest, bytes)?;
    Ok(())
}

fn extract_zip(jar: &Path) -> Result<()> {
    let f = fs::File::open(jar)?;
    let mut zip = zip::ZipArchive::new(f)?;
    let out = jar.parent().unwrap();
    for i in 0..zip.len() {
        let mut entry = zip.by_index(i)?;
        let name = entry.name().to_string();
        if !name.ends_with(".dll") {
            continue;
        }
        let dest = out.join(&name);
        if let Some(p) = dest.parent() {
            fs::create_dir_all(p)?;
        }
        let mut buf = Vec::new();
        std::io::copy(&mut entry, &mut buf)?;
        fs::write(dest, buf)?;
    }
    Ok(())
}

/// Load the version json for this instance's loader, walking `inheritsFrom`
/// chains (fabric/neoforge profiles inherit vanilla). Child wins on
/// mainClass/logging; libraries are unioned (child first-wins by name);
/// arguments merge by appending the child's non-empty lists to the parent's
/// (Fabric ships empty lists; modern Forge/NeoForge append --launchTarget);
/// assetIndex stays with the parent. Also returns the client jar
/// paths for the classpath.
fn load_version_chain(
    engine: &Engine,
    mc_version: &str,
    loader: &str,
) -> Result<(VersionJson, Vec<String>)> {
    let path = crate::versions::version_json_path(engine, mc_version, loader);
    let raw = fs::read_to_string(&path).with_context(|| {
        format!(
            "version json missing: {} — install {mc_version} ({loader}) from Home first",
            path.display()
        )
    })?;
    let mut child: serde_json::Value = serde_json::from_str(&raw)?;

    let mut jar_ids: Vec<String> = Vec::new();
    while let Some(parent_id) = child
        .get("inheritsFrom")
        .and_then(|v| v.as_str())
        .map(|s| s.to_string())
    {
        jar_ids.push(parent_id.clone());
        let ppath = engine
            .mc_dir
            .join("versions")
            .join(&parent_id)
            .join(format!("{parent_id}.json"));
        let praw = fs::read_to_string(&ppath)
            .with_context(|| format!("parent version json missing: {}", ppath.display()))?;
        let parent: serde_json::Value = serde_json::from_str(&praw)?;
        child = merge_over(&parent, &child);
    }

    let version: VersionJson = serde_json::from_value(child)?;
    // client jars: vanilla chain ids (+ the loader id itself if a jar exists)
    jar_ids.push(mc_version.to_string());
    let suffix = crate::versions::loader_suffix(loader);
    if !suffix.is_empty() {
        jar_ids.push(format!("{mc_version}{suffix}"));
    }
    let mut jars: Vec<String> = Vec::new();
    for id in &jar_ids {
        let j = engine
            .mc_dir
            .join("versions")
            .join(id)
            .join(format!("{id}.jar"));
        if j.is_file() {
            jars.push(j.to_string_lossy().to_string());
        }
    }
    if jars.is_empty() {
        anyhow::bail!("no client jar found for {mc_version} — reinstall the version");
    }
    Ok((version, jars))
}

fn merge_over(parent: &serde_json::Value, child: &serde_json::Value) -> serde_json::Value {
    let mut merged = parent.clone();
    let mut libs = parent
        .get("libraries")
        .and_then(|l| l.as_array())
        .cloned()
        .unwrap_or_default();
    let child_libs = child
        .get("libraries")
        .and_then(|l| l.as_array())
        .cloned()
        .unwrap_or_default();
    for cl in &child_libs {
        let cname = cl.get("name").and_then(|n| n.as_str()).unwrap_or("");
        if !libs
            .iter()
            .any(|l| l.get("name").and_then(|n| n.as_str()) == Some(cname))
        {
            libs.push(cl.clone());
        }
    }
    merged["libraries"] = serde_json::json!(libs);
    for key in ["mainClass", "minecraftVersion", "logging", "minecraftArguments"] {
        if let Some(v) = child.get(key) {
            merged[key] = v.clone();
        }
    }
    // arguments: append the child's non-empty lists to the parent's. Fabric
    // ships arguments.game = [] (nothing appended); modern Forge/NeoForge ship
    // a short list (--launchTarget ...) that must NOT replace vanilla's
    // --username/--assetIndex/... args.
    if let (Some(ca), Some(pa)) = (child.get("arguments"), merged.get("arguments")) {
        let mut out = pa.clone();
        for sub in ["game", "jvm"] {
            let child_list = ca.get(sub).and_then(|v| v.as_array());
            if let Some(list) = child_list {
                if !list.is_empty() {
                    let mut combined = out
                        .get(sub)
                        .and_then(|v| v.as_array())
                        .cloned()
                        .unwrap_or_default();
                    combined.extend(list.iter().cloned());
                    out[sub] = serde_json::json!(combined);
                }
            }
        }
        merged["arguments"] = out;
    }
    merged
}

// ---------------- Launch ----------------

pub struct LaunchPlan {
    pub java: String,
    pub args: Vec<String>,
    pub game_dir: PathBuf,
    /// classpath jars — read in parallel after spawn to warm the OS file cache
    pub warm_jars: Vec<String>,
}

/// Nudge the game process above normal (Lunar/CM-class clients do the same;
/// Windows then schedules Minecraft ahead of background apps). Deliberately
/// NOT HIGH_PRIORITY_CLASS: on hybrid-graphics laptops that starves the desktop
/// compositor and GPU driver threads and shows up as constant FPS stutter.
#[cfg(windows)]
fn set_priority_above_normal(pid: u32) {
    use windows_sys::Win32::System::Threading::{
        OpenProcess, SetPriorityClass, ABOVE_NORMAL_PRIORITY_CLASS, PROCESS_SET_INFORMATION,
    };
    unsafe {
        let h = OpenProcess(PROCESS_SET_INFORMATION, 0, pid);
        if !h.is_null() {
            SetPriorityClass(h, ABOVE_NORMAL_PRIORITY_CLASS);
        }
    }
}
#[cfg(not(windows))]
fn set_priority_above_normal(_pid: u32) {}

/// Warm the OS file cache: read every classpath jar in parallel so the game's
/// first world join doesn't stall on disk reads.
fn warm_jars(jars: &[String]) {
    std::thread::scope(|s| {
        let chunk = (jars.len() / 4 + 1).max(1);
        for part in jars.chunks(chunk) {
            s.spawn(move || {
                for j in part {
                    let _ = fs::read(j);
                }
            });
        }
    });
}

/// Minimum/preferred JVM major per Minecraft version line.
pub fn required_java(mc_version: &str) -> u32 {
    let p: Vec<&str> = mc_version.split('.').collect();
    match p.first().copied() {
        Some("26") => 25,
        Some("1") => {
            let minor: u32 = p.get(1).and_then(|s| s.parse().ok()).unwrap_or(0);
            let patch: u32 = p.get(2).and_then(|s| s.parse().ok()).unwrap_or(0);
            match minor {
                0..=16 => 8,
                17..=19 => 17,
                20 if patch < 5 => 17,
                _ => 21,
            }
        }
        _ => 8,
    }
}

/// Pick the best detected JVM: exact preferred major, else lowest >= required.
pub fn pick_java_for(mc_version: &str) -> Option<String> {
    let want = required_java(mc_version);
    let javas = detect_java();
    javas.iter().find(|j| j.major == want).map(|j| j.path.clone())
        .or_else(|| javas.iter().filter(|j| j.major >= want)
            .min_by_key(|j| j.major).map(|j| j.path.clone()))
        .or_else(|| javas.first().map(|j| j.path.clone()))
}

pub fn build_plan(
    engine: &Engine,
    inst: &Instance,
    session: &SessionInfo,
    mem_mb: u32,
    preset: FlagPreset,
    width: u32,
    height: u32,
    java_override: Option<&str>,
) -> Result<LaunchPlan> {
    let java = java_override
        .filter(|s| Path::new(s).is_file())
        .map(|s| s.to_string())
        .or(inst.java_path.clone())
        .or_else(|| pick_java_for(&inst.mc_version))
        .context("no Java runtime found for this Minecraft version")?;

    let (version, mut cp) = load_version_chain(engine, &inst.mc_version, &inst.loader)?;
    let game_dir = engine.game_dir(&inst.id);
    let natives_dir = game_dir.join("natives");
    fs::create_dir_all(&game_dir)?;

    let (lib_cp, _natives) = resolve_libraries(engine, &version, &natives_dir)?;
    cp.extend(lib_cp);
    // Fabric Loader is on the classpath via the version profile; instance mods
    // are loaded by fabric/neoforge themselves. Append natives dirs for library.path:
    let native_arg = format!("-Djava.library.path={}", natives_dir.to_string_lossy());

    // 1.8.9 needs little heap; a big one only makes GC pauses longer.
    let mem = match (mem_mb, inst.mc_version.as_str()) {
        (0, "1.8.9") => resolve_mem_mb(0).min(3072),
        _ => resolve_mem_mb(mem_mb),
    };
    let mut jvm: Vec<String> = vec![
        format!("-Xmx{mem}M"),
        format!("-Xms{}M", (mem / 2).max(512)),
        native_arg,
    ];
    jvm.extend(preset.flags(mem, mem_info().1));
    // Java 25 (26.x): smaller object headers, so less heap and GC work.
    if required_java(&inst.mc_version) >= 25 {
        jvm.push("-XX:+UseCompactObjectHeaders".into());
    }

    let mc_dir = engine.mc_dir.to_string_lossy().to_string();
    let assets = engine.mc_dir.join("assets").to_string_lossy().to_string();
    // Guard: ensure offline/cracked servers get proper args and no unresolved placeholders
    let mut vars: HashMap<String, String> = HashMap::new();
    vars.insert("auth_player_name".into(), session.name.clone());
    vars.insert("uuid".into(), session.uuid.clone());
    vars.insert("auth_uuid".into(), session.uuid.clone());
    vars.insert("auth_access_token".into(), session.token.clone());
    vars.insert("auth_session".into(), session.token.clone());
    vars.insert("auth_xuid".into(), session.xuid.clone());
    vars.insert("user_type".into(), session.account_type.clone());
    vars.insert("clientid".into(), "0".into());
    vars.insert("launcher_name".into(), "CarbonClient".into());
    vars.insert("launcher_version".into(), "0.4.0".into());
    vars.insert("natives_directory".into(), natives_dir.to_string_lossy().to_string());
    vars.insert("classpath_separator".into(), ";".into());
    vars.insert("version_name".into(), inst.mc_version.clone());
    vars.insert("version_type".into(), "Carbon".into());
    vars.insert("game_directory".into(), game_dir.to_string_lossy().to_string());
    vars.insert("assets_root".into(), assets);
    vars.insert("assets_index_name".into(), version.asset_index.as_ref().map(|a| a.id.clone()).unwrap_or_default());
    vars.insert("user_properties".into(), "{}".into());
    vars.insert("library_directory".into(), mc_dir + "\\libraries");
    vars.insert("resolution_width".into(), width.to_string());
    vars.insert("resolution_height".into(), height.to_string());
    vars.insert("classpath".into(), cp.join(";"));

    let mut game: Vec<String> = Vec::new();
    game.push(version.main_class.clone());
    if let Some(args) = &version.arguments {
        for tok in &args.game {
            match tok {
                ArgToken::Simple(s) => game.push(interpolate(s, &vars)),
                ArgToken::Rules { rules, value } => {
                    if rule_passes(rules) {
                        match value {
                            ArgValue::Str(s) => game.push(interpolate(s, &vars)),
                            ArgValue::List(l) => game.extend(l.iter().map(|s| interpolate(s, &vars))),
                        }
                    }
                }
            }
        }
    }
    if let Some(args) = &version.arguments {
        for tok in &args.jvm {
            match tok {
                ArgToken::Simple(s) => jvm.push(interpolate(s, &vars)),
                ArgToken::Rules { rules, value } => {
                    if rule_passes(rules) {
                        match value {
                            ArgValue::Str(s) => jvm.push(interpolate(s, &vars)),
                            ArgValue::List(l) => jvm.extend(l.iter().map(|s| interpolate(s, &vars))),
                        }
                    }
                }
            }
        }
    }


    // legacy (1.8.9 and older): minecraftArguments string, no arguments object
    if version.arguments.is_none() {
        if let Some(s) = &version.minecraft_arguments {
            for tok in s.split_whitespace() {
                let t = interpolate(tok, &vars);
                if !t.is_empty() { game.push(t); }
            }
        }
    }

    let mut all: Vec<String> = jvm;
    all.push("-cp".into());
    all.push(cp.join(";"));
    all.extend(game);

    let warm_jars = cp.clone();
    Ok(LaunchPlan { java, args: all, game_dir, warm_jars })
}

fn interpolate(s: &str, vars: &HashMap<String, String>) -> String {
    let mut out = s.to_string();
    for (k, v) in vars {
        out = out.replace(&format!("${{{k}}}"), v);
    }
    out
}

/// Spawn the game; returns (pid, rx of log lines).
pub fn spawn(plan: &LaunchPlan) -> Result<(u32, Receiver<String>)> {
    let mut cmd = hide_console(Command::new(&plan.java));
    cmd.args(&plan.args)
        .current_dir(&plan.game_dir)
        .stdout(Stdio::piped())
        .stderr(Stdio::piped());
    let child = cmd
        .spawn()
        .with_context(|| format!("failed to start java: {}", plan.java))?;
    let pid = child.id();
    set_priority_above_normal(pid);
    let warm = plan.warm_jars.clone();
    std::thread::spawn(move || warm_jars(&warm));
    let (tx, rx) = std::sync::mpsc::channel();
    let streams: Vec<Box<dyn std::io::Read + Send>> = vec![
        Box::new(child.stdout.expect("stdout piped")),
        Box::new(child.stderr.expect("stderr piped")),
    ];
    for s in streams {
        let tx = tx.clone();
        std::thread::spawn(move || {
            for line in BufReader::new(s).lines().map_while(|l| l.ok()) {
                if tx.send(line).is_err() {
                    break;
                }
            }
        });
    }
    Ok((pid, rx))
}

/// Emit log lines to the frontend until the receiver closes.
pub fn stream_logs(app: tauri::AppHandle, rx: Receiver<String>, pid: u32) {
    std::thread::spawn(move || {
        for line in rx {
            let _ = app.emit("log-line", serde_json::json!({ "pid": pid, "line": line }));
        }
        let _ = app.emit("log-line", serde_json::json!({ "pid": pid, "line": format!("[launcher] process {pid} exited") }));
    });
}

#[cfg(test)]
mod tests {
    use super::*;

    fn rule(json: &str) -> Rule {
        serde_json::from_str(json).unwrap()
    }

    #[test]
    fn rule_formats_both_ways() {
        // library style: string action + os filter
        assert!(rule_passes(&[rule(r#"{"action":"allow","os":{"name":"windows"}}"#)]));
        assert!(!rule_passes(&[rule(r#"{"action":"disallow","os":{"name":"windows"}}"#)]));
        // non-matching os INVERTS the decision: disallow-osx -> allowed on windows
        assert!(rule_passes(&[rule(r#"{"action":"disallow","os":{"name":"osx"}}"#)]));
        // argument style: bool value
        assert!(rule_passes(&[rule(r#"{"value":true}"#)]));
        assert!(!rule_passes(&[rule(r#"{"value":false}"#)]));
        // no rules at all -> allow
        assert!(rule_passes(&[]));
        // last rule wins
        assert!(!rule_passes(&[rule(r#"{"action":"allow"}"#), rule(r#"{"action":"disallow"}"#)]));
    }

    #[test]
    fn rule_condition_inversion_windows_x64() {
        // allow-osx -> NOT allowed on windows (this is -XstartOnFirstThread)
        assert!(!rule_passes(&[rule(r#"{"action":"allow","os":{"name":"osx"}}"#)]));
        // allow-windows -> allowed
        assert!(rule_passes(&[rule(r#"{"action":"allow","os":{"name":"windows"}}"#)]));
        // 32-bit-only arch rule -> not allowed on x86_64
        assert!(!rule_passes(&[rule(r#"{"action":"allow","os":{"arch":"x86"}}"#)]));
        // demo-only feature -> not allowed (non-demo session)
        assert!(!rule_passes(&[rule(r#"{"action":"allow","features":{"is_demo_user":true}}"#)]));
        // custom resolution is always on for Carbon
        assert!(rule_passes(&[rule(r#"{"action":"allow","features":{"has_custom_resolution":true}}"#)]));
    }

    #[test]
    fn maven_paths() {
        assert_eq!(
            maven_to_relpath("com.google.guava:guava:32.1.2-jre"),
            "com/google/guava/guava/32.1.2-jre/guava-32.1.2-jre.jar"
        );
        assert_eq!(
            maven_to_relpath("org.lwjgl:lwjgl:3.3.2:natives-windows"),
            "org/lwjgl/lwjgl/3.3.2/lwjgl-3.3.2-natives-windows.jar"
        );
        assert_eq!(maven_to_relpath("weird:name"), "weird/name.jar");
    }

    #[test]
    fn interpolation() {
        let mut vars = HashMap::new();
        vars.insert("auth_xbl".to_string(), "TOKEN".to_string());
        vars.insert("natives_root".to_string(), r"C:\natives".to_string());
        assert_eq!(interpolate("${auth_xbl}", &vars), "TOKEN");
        assert_eq!(interpolate("--uuid ${auth_player}", &vars), "--uuid ${auth_player}");
        assert_eq!(interpolate("${natives_root}/x", &vars), r"C:\natives/x");
    }

    #[test]
    fn merge_child_wins_libraries_union() {
        let parent = serde_json::json!({
            "mainClass": "net.minecraft.client.main.Main",
            "arguments": { "game": ["parent-only"] },
            "libraries": [{ "name": "com.parent:lib:1.0" }]
        });
        let child = serde_json::json!({
            "mainClass": "net.fabricmc.loader.impl.launch.knot.KnotClient",
            "libraries": [
                { "name": "com.parent:lib:1.0" },
                { "name": "net.fabricmc:fabric-loader:0.16.9" }
            ]
        });
        let merged = merge_over(&parent, &child);
        assert_eq!(merged["mainClass"], "net.fabricmc.loader.impl.launch.knot.KnotClient");
        let libs: Vec<String> = merged["libraries"]
            .as_array().unwrap()
            .iter().map(|l| l["name"].as_str().unwrap().to_string()).collect();
        assert_eq!(libs, vec!["com.parent:lib:1.0", "net.fabricmc:fabric-loader:0.16.9"]);
        // parent keys survive when child omits them
        assert!(merged["arguments"]["game"][0] == "parent-only");

        // modern Forge: child ships a short game list; it must be APPENDED to
        // vanilla's args, never replace them
        let parent2 = serde_json::json!({
            "mainClass": "net.minecraft.client.main.Main",
            "arguments": { "game": ["--username", "${auth_player_name}", "--version", "${version_name}"] }
        });
        let child2 = serde_json::json!({
            "mainClass": "net.minecraftforge.bootstrap.ForgeBootstrap",
            "arguments": { "game": ["--launchTarget", "forge_client"] }
        });
        let merged2 = merge_over(&parent2, &child2);
        let game2: Vec<String> = merged2["arguments"]["game"]
            .as_array()
            .unwrap()
            .iter()
            .map(|v| v.as_str().unwrap().to_string())
            .collect();
        assert_eq!(
            game2,
            vec![
                "--username", "${auth_player_name}", "--version", "${version_name}",
                "--launchTarget", "forge_client"
            ]
        );
    }
}

#[cfg(test)]
mod dbg_args_tests {
    use super::*;
    use crate::instance::{Engine, Instance, SessionInfo};

    #[test]
    fn print_username_args() {
        let engine = Engine::new().unwrap();
        // CI runners have no installed game version; the argument assembly
        // checks below only make sense where the version json exists.
        if !crate::versions::version_json_path(&engine, "1.21.1", "fabric").is_file() {
            eprintln!("skipping print_username_args: 1.21.1 fabric is not installed");
            return;
        }
        let inst = Instance {
            id: "dbg".into(),
            name: "Dbg".into(),
            mc_version: "1.21.1".into(),
            loader: "fabric".into(),
            mem_mb: 4096,
            java_path: None,
            shaders_enabled: false,
            carbon: false,
        };
        let plan = build_plan(&engine, &inst, &SessionInfo::offline("goku"), 4096, FlagPreset::Performance, 1280, 720, None).unwrap();
        let joined = plan.args.join(" ");
        assert!(joined.contains("--username goku"), "username arg missing: {joined}");
        assert!(joined.contains("--assetIndex 17"), "assetIndex arg missing");
        assert!(joined.contains("--assetsDir"), "assetsDir arg missing");
        assert!(joined.contains("--gameDir"), "gameDir arg missing");
        // osx-only JVM flag must NOT leak into Windows JVM args (regression)
        assert!(!joined.contains("XstartOnFirstThread"), "osx-only JVM flag leaked");
        // windows-ruled JVM flag should be present
        assert!(joined.contains("HeapDumpPath"), "HeapDumpPath missing");
        // feature rules: no --demo (non-demo session), resolution always passed
        assert!(!joined.contains("--demo"), "--demo leaked");
        assert!(joined.contains("--width 1280") && joined.contains("--height 720"), "resolution args missing");
    }

    #[test]
    fn carbon_189_plan_resolves_arch_natives() {
        let engine = Engine::new().unwrap();
        // CI runners have no installed game version; the natives/planning
        // checks below only make sense where the version json exists.
        if !crate::versions::version_json_path(&engine, "1.8.9", "forge").is_file() {
            eprintln!("skipping carbon_189_plan_resolves_arch_natives: 1.8.9 forge is not installed");
            return;
        }
        let inst = Instance {
            id: "carbon-189".into(),
            name: "Carbon 1.8.9".into(),
            mc_version: "1.8.9".into(),
            loader: "forge".into(),
            mem_mb: 0,
            java_path: None,
            shaders_enabled: false,
            carbon: true,
        };
        // Regression: twitch-platform natives-windows-${arch} used to die on
        // a bare "The system cannot find the file specified. (os error 2)"
        // inside extract_zip (no ${arch} interpolation -> no classifier hit).
        let plan = build_plan(&engine, &inst, &SessionInfo::offline("son"), 0, FlagPreset::Performance, 1280, 720, None)
            .expect("carbon-189 plan must build");
        let joined = plan.args.join(" ");
        assert!(joined.contains("net.minecraft.launchwrapper.Launch"), "launchwrapper main class missing");
        assert!(joined.contains("FMLTweaker"), "forge 1.8.9 FMLTweaker tweakClass missing: {joined}");
        let natives = engine.game_dir("carbon-189").join("natives");
        assert!(natives.join("natives-windows-64").exists(), "twitch natives-windows-64 jar missing");
    }
}