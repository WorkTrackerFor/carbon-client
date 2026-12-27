//! mods.rs — mod/shaderpack/resourcepack discovery, .jar <-> .jar.disabled toggling,
//! and Carbon Boost (the performance mod stack, installed from Modrinth).
use anyhow::{Context, Result};
use serde::{Deserialize, Serialize};
use std::fs;
use std::io::Read;
use std::path::{Path, PathBuf};

#[derive(Debug, Clone, Serialize)]
pub struct ModEntry {
    pub file: String,       // on-disk file name
    pub display: String,    // human name (.disabled stripped)
    pub enabled: bool,
    pub size_bytes: u64,
}

pub fn sub_dir(game_dir: &Path, kind: Kind) -> PathBuf {
    game_dir.join(kind.folder())
}

#[derive(Clone, Copy)]
pub enum Kind {
    Mods,
    ShaderPacks,
    ResourcePacks,
    Config,
}

impl Kind {
    pub fn folder(&self) -> &'static str {
        match self {
            Kind::Mods => "mods",
            Kind::ShaderPacks => "shaderpacks",
            Kind::ResourcePacks => "resourcepacks",
            Kind::Config => "config",
        }
    }
    pub fn from_str(s: &str) -> Kind {
        match s {
            "shaderpacks" => Kind::ShaderPacks,
            "resourcepacks" => Kind::ResourcePacks,
            "config" => Kind::Config,
            _ => Kind::Mods,
        }
    }
}

/// Scan a folder; a file is "enabled" when its name ends in .jar (not .jar.disabled).
pub fn list_files(dir: &Path) -> Result<Vec<ModEntry>> {
    let mut out = Vec::new();
    if !dir.exists() {
        fs::create_dir_all(dir)?;
        return Ok(out);
    }
    for entry in fs::read_dir(dir)? {
        let path = entry?.path();
        let name = path
            .file_name()
            .map(|n| n.to_string_lossy().to_string())
            .unwrap_or_default();
        let enabled = name.ends_with(".jar");
        let disabled = name.ends_with(".jar.disabled");
        if !(enabled || disabled) {
            continue;
        }
        let display = name.trim_end_matches(".disabled").to_string();
        let size = fs::metadata(&path).map(|m| m.len()).unwrap_or(0);
        out.push(ModEntry {
            file: name,
            display,
            enabled,
            size_bytes: size,
        });
    }
    out.sort_by(|a, b| a.display.to_lowercase().cmp(&b.display.to_lowercase()));
    Ok(out)
}

/// Toggle .jar <-> .jar.disabled in place.
pub fn toggle(dir: &Path, file: &str) -> Result<ModEntry> {
    let src = dir.join(file);
    let (new_name, enabled) = if file.ends_with(".disabled") {
        (file.trim_end_matches(".disabled").to_string(), true)
    } else {
        (format!("{file}.disabled"), false)
    };
    fs::rename(&src, dir.join(&new_name))
        .with_context(|| format!("rename {file} -> {new_name}"))?;
    let size = fs::metadata(dir.join(&new_name)).map(|m| m.len()).unwrap_or(0);
    let display = new_name.trim_end_matches(".disabled").to_string();
    Ok(ModEntry { file: new_name, display, enabled, size_bytes: size })
}

// ---------------- Carbon Boost ----------------

/// Bump when the stack below changes so existing instances get re-checked.
const STACK_VERSION: u32 = 4;
const MANIFEST: &str = "carbon-boost.json";
/// The version pins below were checked for this Minecraft version only.
const PINNED_MC: &str = "1.21.1";

const SODIUM: &str = "AANobbMI";
const IRIS: &str = "YL57xq9U";

#[derive(Clone, Copy)]
struct BoostMod {
    project: &'static str,
    mod_id: &'static str,
    pinned: &'static str,
    /// also installed on Minecraft versions other than PINNED_MC
    core: bool,
}

const fn boost(project: &'static str, mod_id: &'static str, pinned: &'static str, core: bool) -> BoostMod {
    BoostMod { project, mod_id, pinned, core }
}

/// Order matters: Iris comes before Sodium because it dictates the Sodium build.
const STACK: &[BoostMod] = &[
    boost(IRIS, "iris", "1.8.14-beta.1+1.21.1-fabric", true),
    boost(SODIUM, "sodium", "mc1.21.1-0.8.15-fabric", true),
    boost("P7dR8mSH", "fabric-api", "0.116.19+1.21.1", true),
    boost("gvQqBUqZ", "lithium", "mc1.21.1-0.15.4-fabric", true),
    boost("uXXizFIs", "ferritecore", "7.0.3-fabric", true),
    boost("5ZwdcRci", "immediatelyfast", "1.6.15+1.21.1-fabric", false),
    boost("NNAgCjsB", "entityculling", "1.12.3", false),
    boost("nmDcB62a", "modernfix", "5.25.1+mc1.21.1", false),
    boost("51shyZVL", "moreculling", "1.0.11", false),
    boost("g96Z4WVZ", "badoptimizations", "3.0.1", false),
    boost("fQEb0iXm", "krypton", "0.2.8", false),
    // v2 swap: cloth-config + sodium-extra (UI-only) out, pure perf in
    boost("iG6ZHsUV", "cull-less-leaves", "1.4.2+1.21-fabric", false),
    boost("hasdd01q", "noisium", "2.7.0+mc1.21-1.21.1", false),
    // 26.3 extras (v4): More Culling needs Cloth Config; Sodium Extra is
    // switched off while shaders are on like on 1.21.1.
    boost("9s6osm5g", "cloth-config", "26.3.172+fabric", false),
    boost("PtjYWJkn", "sodium-extra", "mc26.3-0.9.7+fabric", false),
    // 1.8.9 Forge extras (v4): classic lightweight frame-rate mods.
    boost("jupr7Bf5", "foamfix", "0.6.3a", false),
    boost("iZ10HXDj", "FpsReducer", "1.8.9-1.10.3", false),
    boost("DSVgwcji", "AI-Improvements", "0.0.1b20160401184840", false),
];

#[derive(Debug, Default, Serialize, Deserialize)]
struct Manifest {
    stack: u32,
    mc: String,
    shaders: bool,
    /// false when a download failed, so the next launch tries again
    complete: bool,
    files: Vec<String>,
    /// jars Carbon itself disabled for the current shader setting
    switched_off: Vec<String>,
}

struct Download {
    mod_id: &'static str,
    file_name: String,
    cached: PathBuf,
}

/// Sodium Extra's newest build expects a newer Sodium than Iris pins, so it
/// sits out while shaders are on. Iris sits out while they are off.
fn wanted(m: &BoostMod, mc_version: &str, loader: &str, shaders: bool) -> bool {
    // 26.3 (Fabric): core mods plus the extras that have a 26.3 build on
    // Modrinth and need at most Fabric API / Cloth Config.
    if mc_version == "26.3" && loader == "fabric" {
        return match m.mod_id {
            "iris" => shaders,
            "sodium-extra" => !shaders,
            // no 26.3 build on Modrinth
            "modernfix" | "noisium" | "cull-less-leaves" => false,
            "immediatelyfast" | "entityculling" | "badoptimizations" | "krypton"
            | "moreculling" | "cloth-config" => true,
            _ => m.core,
        };
    }
    // 1.8.9 (Forge): a small set of classic 1.8.9 Forge performance mods.
    // (The Modrinth "entityculling 1.5.0-forge-1.8.9" listing actually ships
    // a 1.17.1 jar, so it is deliberately not used here.)
    if mc_version == "1.8.9" && loader == "forge" {
        return matches!(m.mod_id, "foamfix" | "FpsReducer" | "AI-Improvements");
    }
    // Newer-version extras never leak into the 1.21.1 stack or other loaders.
    if matches!(m.mod_id, "cloth-config" | "sodium-extra" | "foamfix" | "FpsReducer"
                | "AI-Improvements") {
        return false;
    }
    if !m.core && (loader != "fabric" || mc_version != PINNED_MC) {
        return false;
    }
    if loader != "fabric" && m.mod_id == "fabric-api" {
        return false;
    }
    match m.mod_id {
        "iris" => shaders,
        "sodium-extra" => !shaders,
        _ => true,
    }
}

/// Whether the profile has a shader pack for Iris to actually load. Iris is a
/// pure overhead add-on when shaders are "enabled" but no pack is installed, so
/// launch treats that as shaders off (and picks Sodium Extra instead).
pub fn has_shaderpack(game_dir: &Path) -> bool {
    let Ok(entries) = fs::read_dir(game_dir.join("shaderpacks")) else {
        return false;
    };
    entries.flatten().any(|e| {
        let name = e.file_name().to_string_lossy().to_ascii_lowercase();
        let path = e.path();
        (path.is_file() && name.ends_with(".zip"))
            || (path.is_dir() && !name.ends_with(".disabled") && path.join("shaders").is_dir())
    })
}

/// Install the boost stack into `game_dir/mods`. A no-op without any network
/// traffic once the instance already matches. Files are downloaded to the
/// shared cache first; replaced jars are moved to `mods-replaced/`, never
/// deleted, and a jar the user disabled stays disabled.
pub fn install_preset(
    game_dir: &Path,
    cache_dir: &Path,
    mc_version: &str,
    loader: &str,
    with_shaders: bool,
    carbon: bool,
) -> Result<Vec<ModEntry>> {
    let mods = sub_dir(game_dir, Kind::Mods);
    fs::create_dir_all(&mods)?;
    ensure_core(game_dir, mc_version, loader)?;

    if !matches!(loader, "fabric" | "neoforge" | "forge") {
        anyhow::bail!("Carbon Boost needs a modded profile (Fabric, Forge or NeoForge)");
    }
    if is_current(game_dir, mc_version, with_shaders) {
        if carbon {
            // still enforce the closed ecosystem on the up-to-date path
            prune(game_dir, &read_manifest(game_dir))?;
        }
        return list_files(&mods);
    }

    let cache = cache_dir.join("boost");
    fs::create_dir_all(&cache)?;
    let client = reqwest::blocking::Client::builder()
        .user_agent("CarbonClient/0.1.0")
        .connect_timeout(std::time::Duration::from_secs(8))
        .timeout(std::time::Duration::from_secs(90))
        .build()?;

    let mut downloads = Vec::new();
    let mut failures = Vec::new();
    let mut sodium_pin: Option<String> = None;
    for m in STACK.iter().filter(|m| wanted(m, mc_version, loader, with_shaders)) {
        let pin = if m.project == SODIUM { sodium_pin.as_deref() } else { None };
        match fetch(&client, &cache, m, mc_version, loader, pin) {
            Ok(Some((download, version))) => {
                if m.project == IRIS {
                    sodium_pin = required_version(&version, SODIUM);
                }
                downloads.push(download);
            }
            // no build for this Minecraft version: nothing to retry later
            Ok(None) => eprintln!("[carbon boost] {}: no build for {mc_version}", m.mod_id),
            Err(e) => {
                eprintln!("[carbon boost] {}: {e:#}", m.mod_id);
                failures.push(format!("{}: {e}", m.mod_id));
                // offline: don't sit through a timeout for every mod
                let offline = e
                    .downcast_ref::<reqwest::Error>()
                    .is_some_and(|r| r.is_connect() || r.is_timeout());
                if offline {
                    break;
                }
                // Iris without its matching Sodium would not start
                if m.project == IRIS {
                    break;
                }
            }
        }
    }
    if downloads.is_empty() {
        if failures.is_empty() {
            // No Carbon Boost build exists for this version/loader pairing
            // (e.g. 1.8.9 Fabric): nothing to install, nothing worth retrying.
            // Record an empty manifest so later launches short-circuit.
            eprintln!("[carbon boost] no builds exist for {mc_version}: nothing to install");
            if carbon {
                // closed ecosystem: even with an empty stack, retire strays
                prune(game_dir, &Manifest::default())?;
            }
            write_manifest(game_dir, mc_version, with_shaders, true, Vec::new(), Vec::new())?;
            return list_files(&mods);
        }
        anyhow::bail!("Carbon Boost download failed ({})", failures.join("; "));
    }

    apply(game_dir, mc_version, with_shaders, failures.is_empty(), carbon, &downloads)?;
    list_files(&mods)
}

/// Resolve one project to a jar in the cache. Ok(None) = no matching build.
fn fetch(
    client: &reqwest::blocking::Client,
    cache: &Path,
    m: &BoostMod,
    mc_version: &str,
    loader: &str,
    exact_version_id: Option<&str>,
) -> Result<Option<(Download, serde_json::Value)>> {
    let version: serde_json::Value = match exact_version_id {
        Some(id) => client
            .get(format!("https://api.modrinth.com/v2/version/{id}"))
            .send()?
            .error_for_status()?
            .json()?,
        None => {
            let list: serde_json::Value = client
                .get(format!("https://api.modrinth.com/v2/project/{}/version", m.project))
                .query(&[
                    ("loaders", format!("[\"{loader}\"]")),
                    ("game_versions", format!("[\"{mc_version}\"]")),
                ])
                .send()?
                .error_for_status()?
                .json()?;
            match pick_version(&list, m.pinned) {
                Some(v) => v.clone(),
                None => return Ok(None),
            }
        }
    };

    let files = version["files"].as_array().context("version has no files")?;
    let file = files
        .iter()
        .find(|f| f["primary"].as_bool() == Some(true))
        .or_else(|| files.first())
        .context("version has no files")?;
    let url = file["url"].as_str().context("file has no url")?;
    let file_name = file["filename"].as_str().context("file has no name")?;
    // the name comes from the network and becomes a path
    if file_name.contains(['/', '\\']) || !file_name.ends_with(".jar") {
        anyhow::bail!("unexpected file name {file_name}");
    }
    let size = file["size"].as_u64().context("file has no size")?;

    let cached = cache.join(file_name);
    if fs::metadata(&cached).map(|d| d.len()).ok() != Some(size) {
        let bytes = client.get(url).send()?.error_for_status()?.bytes()?;
        if bytes.len() as u64 != size {
            anyhow::bail!("incomplete download of {file_name}");
        }
        let part = cache.join(format!("{file_name}.part"));
        fs::write(&part, &bytes)?;
        fs::rename(&part, &cached)?;
    }
    let download = Download { mod_id: m.mod_id, file_name: file_name.to_string(), cached };
    Ok(Some((download, version)))
}

/// The pinned version number if listed, else the newest release, else the newest.
fn pick_version<'a>(list: &'a serde_json::Value, pinned: &str) -> Option<&'a serde_json::Value> {
    let all = list.as_array()?;
    all.iter()
        .find(|v| v["version_number"].as_str() == Some(pinned))
        .or_else(|| all.iter().find(|v| v["version_type"].as_str() == Some("release")))
        .or_else(|| all.first())
}

fn required_version(version: &serde_json::Value, project: &str) -> Option<String> {
    version["dependencies"].as_array()?.iter().find_map(|d| {
        let hit = d["project_id"].as_str() == Some(project)
            && d["dependency_type"].as_str() == Some("required");
        hit.then(|| d["version_id"].as_str().map(str::to_string)).flatten()
    })
}

fn zip_text(zip: &mut zip::ZipArchive<fs::File>, name: &str) -> Option<String> {
    let mut raw = String::new();
    zip.by_name(name).ok()?.read_to_string(&mut raw).ok()?;
    // some mods ship raw newlines inside strings, which strict JSON rejects
    Some(raw.chars().map(|c| if c.is_control() { ' ' } else { c }).collect())
}

/// Mod id from inside a jar: Fabric (`fabric.mod.json`) or Forge 1.8.9-1.12
/// (`mcmod.info`, a JSON array with a `modid` field).
fn mod_id_of(jar: &Path) -> Option<String> {
    let mut zip = zip::ZipArchive::new(fs::File::open(jar).ok()?).ok()?;
    if let Some(clean) = zip_text(&mut zip, "fabric.mod.json") {
        let json: serde_json::Value = serde_json::from_str(&clean).ok()?;
        return json["id"].as_str().map(str::to_string);
    }
    let clean = zip_text(&mut zip, "mcmod.info")?;
    let json: serde_json::Value = serde_json::from_str(&clean).ok()?;
    let list = json.as_array().or_else(|| json["modList"].as_array())?;
    list.iter()
        .find_map(|m| m["modid"].as_str().or_else(|| m["modId"].as_str()))
        .map(str::to_string)
}

fn read_manifest(game_dir: &Path) -> Manifest {
    fs::read_to_string(game_dir.join(MANIFEST))
        .ok()
        .and_then(|s| serde_json::from_str(&s).ok())
        .unwrap_or_default()
}

fn is_current(game_dir: &Path, mc_version: &str, shaders: bool) -> bool {
    let m = read_manifest(game_dir);
    let mods = sub_dir(game_dir, Kind::Mods);
    m.complete
        && m.stack == STACK_VERSION
        && m.mc == mc_version
        && m.shaders == shaders
        && m.files
            .iter()
            .all(|f| mods.join(f).exists() || mods.join(format!("{f}.disabled")).exists())
}

fn write_manifest(
    game_dir: &Path,
    mc_version: &str,
    shaders: bool,
    complete: bool,
    files: Vec<String>,
    switched_off: Vec<String>,
) -> Result<()> {
    let manifest = Manifest {
        stack: STACK_VERSION,
        mc: mc_version.to_string(),
        shaders,
        complete,
        files,
        switched_off,
    };
    fs::write(game_dir.join(MANIFEST), serde_json::to_string_pretty(&manifest)?)?;
    Ok(())
}

fn apply(
    game_dir: &Path,
    mc_version: &str,
    shaders: bool,
    complete: bool,
    carbon: bool,
    downloads: &[Download],
) -> Result<()> {
    let mods = sub_dir(game_dir, Kind::Mods);
    let replaced = game_dir.join("mods-replaced");
    let previous = read_manifest(game_dir);

    let installed: Vec<(ModEntry, String)> = list_files(&mods)?
        .into_iter()
        .filter_map(|e| mod_id_of(&mods.join(&e.file)).map(|id| (e, id)))
        .collect();

    let retire = |name: &str| -> Result<()> {
        fs::create_dir_all(&replaced)?;
        fs::rename(mods.join(name), replaced.join(name))
            .with_context(|| format!("could not move {name} (is the game still running?)"))
    };

    let mut files = Vec::new();
    for d in downloads {
        let same: Vec<&ModEntry> = installed
            .iter()
            .filter(|(_, id)| id == d.mod_id)
            .map(|(e, _)| e)
            .collect();
        let user_disabled = same
            .iter()
            .any(|e| !e.enabled && !previous.switched_off.contains(&e.display));
        if user_disabled && !same.iter().any(|e| e.enabled) {
            continue;
        }
        for old in same.iter().filter(|e| e.file != d.file_name) {
            // a jar the user disabled is theirs; leave it where it is
            if old.enabled || previous.switched_off.contains(&old.display) {
                retire(&old.file)?;
            }
        }
        let target = mods.join(&d.file_name);
        if !target.exists() {
            fs::copy(&d.cached, &target)?;
        }
        files.push(d.file_name.clone());
    }

    // turn off whichever shader-only / no-shader mod must not load now
    let off_id = if shaders { "sodium-extra" } else { "iris" };
    let mut switched_off = Vec::new();
    for (e, id) in &installed {
        if id != off_id {
            continue;
        }
        if e.enabled {
            fs::rename(mods.join(&e.file), mods.join(format!("{}.disabled", e.file)))?;
            switched_off.push(e.display.clone());
        } else if previous.switched_off.contains(&e.display) {
            switched_off.push(e.display.clone());
        }
    }

    if carbon {
        let current = Manifest {
            files: files.clone(),
            switched_off: switched_off.clone(),
            ..Manifest::default()
        };
        prune(game_dir, &current)?;
    }
    write_manifest(game_dir, mc_version, shaders, complete, files, switched_off)?;
    Ok(())
}

/// Lunar-style closed ecosystem: in Carbon-managed profiles retire every jar
/// that is not part of the current manifest (carbon.jar is ours and
/// stays). User-added mods belong in their own Custom profile instead.
fn prune(game_dir: &Path, manifest: &Manifest) -> Result<()> {
    let mods = sub_dir(game_dir, Kind::Mods);
    let retired = game_dir.join("mods-retired");
    let allowed: std::collections::HashSet<String> = manifest
        .files
        .iter()
        .chain(manifest.switched_off.iter())
        .cloned()
        .collect();
    for e in list_files(&mods)? {
        if e.display == "carbon.jar" || allowed.contains(&e.display) {
            continue;
        }
        fs::create_dir_all(&retired)?;
        fs::rename(mods.join(&e.file), retired.join(&e.file))
            .with_context(|| format!("could not retire {} (is the game still running?)", e.file))?;
    }
    Ok(())
}

// ---------------- Ultra FPS video settings ----------------

const ULTRA_OPTIONS: &[(&str, &str)] = &[
    ("maxFps", "260"),
    ("enableVsync", "false"),
    ("graphicsMode", "0"),
    ("biomeBlendRadius", "1"),
    ("renderClouds", "\"false\""),
    ("mipmapLevels", "2"),
    ("entityDistanceScaling", "0.75"),
    ("simulationDistance", "6"),
    ("particles", "2"),
];

/// 1.8.9 uses different keys; VBOs are the big frame-rate win there.
const ULTRA_OPTIONS_189: &[(&str, &str)] = &[
    ("maxFps", "260"),
    ("enableVsync", "false"),
    ("useVbo", "true"),
    ("fboEnable", "true"),
    ("fancyGraphics", "false"),
    ("ao", "0"),
    ("renderClouds", "false"),
    ("particles", "2"),
    ("mipmapLevels", "2"),
];

fn ultra_options(text: &str, mc_version: &str) -> String {
    let set = if mc_version == "1.8.9" { ULTRA_OPTIONS_189 } else { ULTRA_OPTIONS };
    let mut lines: Vec<String> = text.lines().map(str::to_string).collect();
    for (key, value) in set {
        let prefix = format!("{key}:");
        let line = format!("{key}:{value}");
        match lines.iter_mut().find(|l| l.starts_with(&prefix)) {
            Some(existing) => *existing = line,
            None => lines.push(line),
        }
    }
    lines.join("\n") + "\n"
}

/// Rewrite options.txt for speed. The first run keeps a copy of the original.
/// 1.8.9 gets the file seeded so the very first launch is already tuned.
pub fn apply_ultra_options(game_dir: &Path, mc_version: &str) -> Result<()> {
    let path = game_dir.join("options.txt");
    let text = match fs::read_to_string(&path) {
        Ok(text) => text,
        Err(_) if mc_version == "1.8.9" => String::new(),
        Err(err) => {
            return Err(err).context("no options.txt yet: start this profile once, close the game, then try again")
        }
    };
    fs::create_dir_all(game_dir)?;
    let backup = game_dir.join("options.txt.before-ultra");
    if !backup.exists() {
        fs::write(&backup, &text)?;
    }
    fs::write(&path, ultra_options(&text, mc_version))?;
    Ok(())
}

// ---------------- Core module jar ----------------

/// Write the Carbon jar built into this launcher to the instance's mods folder
/// as carbon.jar, replacing any older copy. Embedding it means every install
/// has it, with no download or resource lookup. No-op for other targets.
pub fn ensure_core(game_dir: &Path, mc_version: &str, loader: &str) -> Result<()> {
    let mods = sub_dir(game_dir, Kind::Mods);
    fs::create_dir_all(&mods)?;
    let legacy = mods.join("lunarrs-hud.jar");
    if legacy.exists() {
        let _ = fs::rename(&legacy, mods.join("lunarrs-hud.jar.disabled"));
    }
    // Older launcher builds copied Fabric Loader into mods/; it belongs on the
    // classpath only (the version profile puts it there).
    let stray_loader = mods.join("fabric-loader.jar");
    if stray_loader.exists() {
        let _ = fs::remove_file(&stray_loader);
    }
    let Some(jar) = crate::carbon_config::carbon_jar_for(mc_version, loader) else {
        return Ok(());
    };
    // The pre-rename jar would load next to carbon.jar: set it aside.
    let old = mods.join("glide.jar");
    if old.exists() {
        let retired = game_dir.join("mods-retired");
        fs::create_dir_all(&retired)?;
        fs::rename(&old, retired.join("glide.jar"))
            .context("could not retire glide.jar (is the game still running?)")?;
    }
    let dst = mods.join("carbon.jar");
    if fs::read(&dst).map_or(true, |current| current != jar) {
        fs::write(&dst, jar).context("could not write carbon.jar (is the game still running?)")?;
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::io::Write;

    fn temp(name: &str) -> PathBuf {
        let dir = std::env::temp_dir().join(format!("carbon-mods-{name}-{}", std::process::id()));
        let _ = fs::remove_dir_all(&dir);
        fs::create_dir_all(dir.join("mods")).unwrap();
        dir
    }

    fn jar(path: &Path, id: &str) {
        let mut zip = zip::ZipWriter::new(fs::File::create(path).unwrap());
        zip.start_file("fabric.mod.json", zip::write::SimpleFileOptions::default()).unwrap();
        // raw newline inside a string, as some real mods have
        write!(zip, "{{\"id\":\"{id}\",\"description\":\"a\nb\"}}").unwrap();
        zip.finish().unwrap();
    }

    fn download(dir: &Path, id: &'static str, file: &str) -> Download {
        let cached = dir.join(format!("cache-{file}"));
        jar(&cached, id);
        Download { mod_id: id, file_name: file.to_string(), cached }
    }

    #[test]
    fn apply_replaces_old_jars_and_respects_disabled_ones() {
        let dir = temp("apply");
        let mods = dir.join("mods");
        jar(&mods.join("sodium.jar"), "sodium");
        jar(&mods.join("lithium.jar.disabled"), "lithium");
        jar(&mods.join("mymod.jar"), "mymod");
        let downloads = [
            download(&dir, "sodium", "sodium-new.jar"),
            download(&dir, "lithium", "lithium-new.jar"),
        ];
        apply(&dir, "1.21.1", false, true, false, &downloads).unwrap();
        assert!(mods.join("sodium-new.jar").exists());
        assert!(!mods.join("sodium.jar").exists());
        assert!(dir.join("mods-replaced/sodium.jar").exists());
        assert!(!mods.join("lithium-new.jar").exists());
        assert!(mods.join("lithium.jar.disabled").exists());
        assert!(mods.join("mymod.jar").exists());
        assert!(is_current(&dir, "1.21.1", false));
        assert!(!is_current(&dir, "1.21.1", true));
        fs::remove_dir_all(dir).unwrap();
    }

    #[test]
    fn shader_switch_turns_iris_off_and_back_on() {
        let dir = temp("shaders");
        let mods = dir.join("mods");
        let iris = [download(&dir, "iris", "iris-a.jar")];
        apply(&dir, "1.21.1", true, true, false, &iris).unwrap();
        apply(&dir, "1.21.1", false, true, false, &[download(&dir, "sodium", "s.jar")]).unwrap();
        assert!(mods.join("iris-a.jar.disabled").exists());
        apply(&dir, "1.21.1", true, true, false, &iris).unwrap();
        assert!(mods.join("iris-a.jar").exists());
        assert!(!mods.join("iris-a.jar.disabled").exists());
        fs::remove_dir_all(dir).unwrap();
    }

    #[test]
    fn version_picking_and_iris_pin() {
        let list = serde_json::json!([
            {"version_number": "2.0-beta", "version_type": "beta"},
            {"version_number": "1.9", "version_type": "release"},
            {"version_number": "1.8", "version_type": "release",
             "dependencies": [{"project_id": SODIUM, "version_id": "abc", "dependency_type": "required"}]}
        ]);
        assert_eq!(pick_version(&list, "1.8").unwrap()["version_number"], "1.8");
        assert_eq!(pick_version(&list, "nope").unwrap()["version_number"], "1.9");
        assert_eq!(required_version(&list[2], SODIUM).as_deref(), Some("abc"));
        assert_eq!(required_version(&list[1], SODIUM), None);
    }

    #[test]
    fn ultra_options_replaces_and_appends() {
        let out = ultra_options("version:3955\nmaxFps:60\nfov:0.0\n", "26.3");
        assert!(out.starts_with("version:3955\nmaxFps:260\nfov:0.0\n"));
        assert!(out.contains("\nrenderClouds:\"false\"\n"));
    }

    #[test]
    fn empty_manifest_counts_as_current() {
        let dir = temp("empty-manifest");
        write_manifest(&dir, "1.8.9", false, true, Vec::new(), Vec::new()).unwrap();
        assert!(is_current(&dir, "1.8.9", false));
        assert!(!is_current(&dir, "1.8.9", true));
        fs::remove_dir_all(dir).unwrap();
    }

    #[test]
    fn versions_without_boost_builds_are_a_clean_noop() {
        let dir = temp("noop-189");
        let entries = install_preset(&dir, &dir.join("mod-cache"), "1.8.9", "fabric", false, false).unwrap();
        assert!(entries.is_empty(), "1.8.9 has no stack builds: {entries:?}");
        assert!(dir.join(MANIFEST).is_file());
        assert!(is_current(&dir, "1.8.9", false));
        fs::remove_dir_all(dir).unwrap();
    }

    #[test]
    fn closed_ecosystem_retires_stray_jars() {
        let dir = temp("closed");
        let mods = dir.join("mods");
        jar(&mods.join("carbon.jar"), "carbon");
        jar(&mods.join("stray.jar"), "stray");
        // carbon profile, 1.8.9: empty stack -> every non-core jar gets retired
        install_preset(&dir, &dir.join("mod-cache"), "1.8.9", "fabric", false, true).unwrap();
        assert!(!mods.join("stray.jar").exists());
        assert!(dir.join("mods-retired/stray.jar").exists());
        assert!(mods.join("carbon.jar").exists(), "core jar must survive");
        // up-to-date-manifest path must still prune strays added later
        jar(&mods.join("stray2.jar"), "stray2");
        install_preset(&dir, &dir.join("mod-cache"), "1.8.9", "fabric", false, true).unwrap();
        assert!(!mods.join("stray2.jar").exists());
        fs::remove_dir_all(dir).unwrap();
    }

    #[test]
    fn carbon_jar_is_deployed_updated_and_replaces_glide() {
        let dir = temp("core");
        let mods = dir.join("mods");
        jar(&mods.join("glide.jar"), "glide");
        fs::write(mods.join("carbon.jar"), b"stale").unwrap();
        ensure_core(&dir, "1.8.9", "forge").unwrap();
        let want = crate::carbon_config::carbon_jar_for("1.8.9", "forge").unwrap();
        assert_eq!(fs::read(mods.join("carbon.jar")).unwrap(), want);
        assert!(!mods.join("glide.jar").exists());
        assert!(dir.join("mods-retired/glide.jar").exists());
        fs::remove_dir_all(dir).unwrap();
    }

    #[test]
    fn video_settings_are_seeded_for_189() {
        let dir = temp("video-189");
        apply_ultra_options(&dir, "1.8.9").unwrap();
        let text = fs::read_to_string(dir.join("options.txt")).unwrap();
        assert!(text.contains("useVbo:true\n"));
        assert!(apply_ultra_options(&dir.join("new"), "26.3").is_err());
        fs::remove_dir_all(dir).unwrap();
    }

    #[test]
    fn pvp_263_gets_the_extra_boost_mods() {
        let ids = |mc: &str, loader: &str, shaders: bool| -> Vec<&str> {
            STACK.iter().filter(|m| wanted(m, mc, loader, shaders)).map(|m| m.mod_id).collect()
        };
        let new = ids("26.3", "fabric", false);
        for id in ["sodium", "lithium", "ferritecore", "fabric-api", "immediatelyfast",
                   "entityculling", "badoptimizations", "krypton", "moreculling",
                   "cloth-config", "sodium-extra"] {
            assert!(new.contains(&id), "{id} missing");
        }
        assert!(!new.contains(&"modernfix") && !new.contains(&"noisium") && !new.contains(&"iris"));
        assert!(!new.contains(&"foamfix") && !new.contains(&"FpsReducer") && !new.contains(&"AI-Improvements"));
        // with shaders: Iris in, Sodium Extra out
        let shader = ids("26.3", "fabric", true);
        assert!(shader.contains(&"iris") && !shader.contains(&"sodium-extra"));
        // the 1.21.1 stack is unchanged: no 26.3-only or 1.8.9-only extras
        let old = ids("1.21.1", "fabric", false);
        for id in ["cloth-config", "sodium-extra", "foamfix", "FpsReducer", "AI-Improvements"] {
            assert!(!old.contains(&id), "{id} leaked into 1.21.1");
        }
    }

    #[test]
    fn legacy_forge_gets_its_boost_mods() {
        let ids = |mc: &str, loader: &str| -> Vec<&str> {
            STACK.iter().filter(|m| wanted(m, mc, loader, false)).map(|m| m.mod_id).collect()
        };
        let old = ids("1.8.9", "forge");
        assert_eq!(old, vec!["foamfix", "FpsReducer", "AI-Improvements"]);
        // 1.8.9 Fabric only asks for the generic Fabric core mods, none of
        // which publish 1.8.9 builds, so the install is a clean no-op.
        let fabric_189 = ids("1.8.9", "fabric");
        assert!(!fabric_189.contains(&"foamfix") && !fabric_189.contains(&"FpsReducer"));
        assert!(!ids("1.21.1", "forge").contains(&"foamfix"));
        assert!(!old.contains(&"entityculling"), "the Modrinth 1.8.9 EntityCulling listing is a 1.17 jar");
    }

    #[test]
    fn shaderpack_detection_ignores_empty_or_disabled_folders() {
        let dir = temp("shaderpack");
        assert!(!has_shaderpack(&dir));
        let packs = dir.join("shaderpacks");
        fs::create_dir_all(packs.join("off.zip.disabled")).unwrap();
        assert!(!has_shaderpack(&dir));
        fs::create_dir_all(packs.join("folder-pack/shaders")).unwrap();
        assert!(has_shaderpack(&dir));
        fs::remove_dir_all(packs.join("folder-pack")).unwrap();
        assert!(!has_shaderpack(&dir));
        fs::write(packs.join("pack.zip"), b"zip").unwrap();
        assert!(has_shaderpack(&dir));
        fs::remove_dir_all(dir).unwrap();
    }

    #[test]
    fn forge_mcmod_info_ids_are_read() {
        let dir = temp("forge-id");
        let path = dir.join("mods").join("old.jar");
        let mut zip = zip::ZipWriter::new(fs::File::create(&path).unwrap());
        zip.start_file("mcmod.info", zip::write::SimpleFileOptions::default()).unwrap();
        write!(zip, "[{{\"modid\":\"FpsReducer\",\"name\":\"FPS Reducer\"}}]").unwrap();
        zip.finish().unwrap();
        assert_eq!(mod_id_of(&path).as_deref(), Some("FpsReducer"));
        fs::remove_dir_all(dir).unwrap();
    }
}
