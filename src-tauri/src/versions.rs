//! versions.rs — version catalog (Mojang manifest), install pipeline for
//! vanilla / Fabric / NeoForge (json + client jar + assets + loader profile),
//! server jars (vanilla/paper/purpur/folia) and Hangar plugin browse/install.
use anyhow::{Context, Result};
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};
use std::fs;
use std::path::PathBuf;
use tauri::Emitter;

use crate::instance::Engine;

const MOJANG_MANIFEST: &str = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
const NEOFORGE_MAVEN: &str = "https://maven.neoforged.net/releases/net/neoforged/neoforge";
const FABRIC_META: &str = "https://meta.fabricmc.net/v2/versions/loader";
const FORGE_MAVEN: &str = "https://maven.minecraftforge.net/net/minecraftforge/forge";

// ---------------- catalog ----------------

#[derive(Debug, Clone, Serialize)]
pub struct CatalogVersion {
    pub id: String,
    pub kind: String, // release | snapshot | old_beta | old_alpha
    pub url: String,
    pub release_time: String,
}

#[derive(Deserialize, Serialize)]
struct MojangManifest {
    versions: Vec<MojangVersion>,
}

#[derive(Deserialize, Serialize)]
struct MojangVersion {
    id: String,
    #[serde(rename = "type")]
    kind: String,
    url: String,
    #[serde(rename = "releaseTime", default)]
    release_time: String,
}

fn client() -> reqwest::blocking::Client {
    reqwest::blocking::Client::builder()
        .user_agent("CarbonClient/0.1.0")
        .build()
        .expect("http client")
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::instance::{Engine, Instance, SessionInfo};

    /// Full pipeline smoke test: install 1.21.1 fabric (json + jar + assets +
    /// loader profile), then build the launch plan and assert client jars +
    /// fabric loader land on the classpath.
    #[test]
    fn install_fabric_and_build_plan() {
        let engine = Engine::new().unwrap();
        let app = tauri::test::mock_app();
        install_version(app.handle(), &engine, "1.21.1", "fabric").unwrap();

        let inst = Instance {
            id: "smoke".into(),
            name: "Smoke".into(),
            mc_version: "1.21.1".into(),
            loader: "fabric".into(),
            mem_mb: 4096,
            java_path: None,
            shaders_enabled: false,
            carbon: false,
        };
        let session = SessionInfo::offline("Dev");
        let plan = crate::launcher::build_plan(
            &engine, &inst, &session, 4096,
            crate::launcher::FlagPreset::Performance, 1280, 720, None,
        )
        .unwrap();

        let cp = plan.args.join(" ");
        assert!(cp.contains("1.21.1.jar") || cp.contains("1.21.1\\1.21.1.jar"), "vanilla client jar missing from classpath");
        assert!(cp.contains("fabric-loader"), "fabric loader missing from classpath");
        assert!(cp.contains("log4j"), "libraries missing from classpath");
        assert!(cp.contains("KnotClient"), "fabric mainClass missing from args");
    }

    #[test]
    fn forge_candidates_latest_stable_per_line() {
        let xml = "<metadata><versioning><versions>
<version>1.21.1-52.1.21</version>
<version>1.21.1-52.1.22</version>
<version>1.21.1-52.1.22-beta</version>
<version>1.21.10-60.0.0</version>
<version>1.21-51.0.1</version>
<version>1.12.2-14.23.5.2863</version>
<version>1.12.2-14.23.5.2864</version>
<version>1.20.1-47.4.32</version>
</versions></versioning></metadata>";
        let mut c = forge_candidates(xml, "1.21.1");
        assert!(c.iter().all(|v| !v.contains("beta")), "beta leaked: {c:?}");
        assert!(c.iter().all(|v| !v.starts_with("1.21.10")), "cross-line leak: {c:?}");
        c.sort_by(|a, b| forge_build_key(b).cmp(&forge_build_key(a)));
        assert_eq!(c, vec!["1.21.1-52.1.22".to_string(), "1.21.1-52.1.21".to_string()]);
        let mut c2 = forge_candidates(xml, "1.12.2");
        c2.sort_by(|a, b| forge_build_key(b).cmp(&forge_build_key(a)));
        assert_eq!(c2, vec!["1.12.2-14.23.5.2864".to_string(), "1.12.2-14.23.5.2863".to_string()]);
    }
}

fn emit<R: tauri::Runtime>(app: &tauri::AppHandle<R>, stage: &str, text: &str, done: u64, total: u64) {
    let _ = app.emit(
        "install-progress",
        json!({ "stage": stage, "text": text, "done": done, "total": total }),
    );
}

/// Full Mojang catalog (cached 6h in data_dir). snapshots=false filters releases.
pub fn load_catalog<R: tauri::Runtime>(
    app: &tauri::AppHandle<R>,
    engine: &Engine,
    snapshots: bool,
) -> Result<Vec<CatalogVersion>> {
    let cache = engine.data_dir.join("version-cache.json");
    let fresh = fs::metadata(&cache)
        .ok()
        .and_then(|m| m.modified().ok())
        .and_then(|t| t.elapsed().ok())
        .map(|e| e.as_secs() < 6 * 3600)
        .unwrap_or(false);
    let manifest: MojangManifest = if !fresh {
        emit(app, "catalog", "fetching version catalog…", 0, 0);
        let m = client()
            .get(MOJANG_MANIFEST)
            .send()?
            .error_for_status()?
            .json()?;
        if let Ok(s) = serde_json::to_string(&m) {
            let _ = fs::write(&cache, s);
        }
        m
    } else {
        serde_json::from_str(&fs::read_to_string(&cache)?)?
    };
    let mut out: Vec<CatalogVersion> = manifest
        .versions
        .into_iter()
        .filter(|v| snapshots || v.kind == "release")
        .map(|v| CatalogVersion {
            id: v.id,
            kind: v.kind,
            url: v.url,
            release_time: v.release_time,
        })
        .collect();
    out.sort_by(|a, b| b.release_time.cmp(&a.release_time));
    Ok(out)
}

// ---------------- install paths ----------------

pub fn loader_suffix(loader: &str) -> &'static str {
    match loader {
        "fabric" => "-fabric",
        "neoforge" => "-neoforge",
        "forge" => "-forge",
        _ => "",
    }
}

pub fn version_json_path(engine: &Engine, mc_version: &str, loader: &str) -> PathBuf {
    let suffix = loader_suffix(loader);
    engine
        .mc_dir
        .join("versions")
        .join(format!("{mc_version}{suffix}"))
        .join(format!("{mc_version}{suffix}.json"))
}

pub fn is_installed(engine: &Engine, mc_version: &str, loader: &str) -> bool {
    version_json_path(engine, mc_version, loader).is_file()
}

// ---------------- install pipeline ----------------

pub fn install_version<R: tauri::Runtime>(
    app: &tauri::AppHandle<R>,
    engine: &Engine,
    mc_version: &str,
    loader: &str,
) -> Result<String> {
    let c = client();
    let catalog = load_catalog(app, engine, true)?;
    let entry = catalog
        .iter()
        .find(|v| v.id == mc_version)
        .with_context(|| format!("{mc_version} not found in Mojang catalog"))?;

    // 1. version json + client jar
    let vdir = engine.mc_dir.join("versions").join(mc_version);
    fs::create_dir_all(&vdir)?;
    let vjson = vdir.join(format!("{mc_version}.json"));
    if !vjson.is_file() {
        emit(app, "version-json", &format!("downloading {mc_version}.json"), 0, 0);
        let vj: Value = c
            .get(&entry.url)
            .send()?
            .error_for_status()?
            .json()?;
        fs::write(&vjson, serde_json::to_string_pretty(&vj)?)?;
    }
    let vj: Value = serde_json::from_str(&fs::read_to_string(&vjson)?)?;
    let jar = vdir.join(format!("{mc_version}.jar"));
    if !jar.is_file() {
        let url = vj["downloads"]["client"]["url"]
            .as_str()
            .context("no client jar url")?;
        emit(app, "client-jar", &format!("downloading {mc_version}.jar"), 0, 0);
        let bytes = c.get(url).send()?.error_for_status()?.bytes()?;
        fs::write(&jar, bytes)?;
    }

    // 2. assets (indexed objects, skip existing)
    ensure_assets(app, engine, &vj)?;

    // 3. loader profile
    match loader {
        "fabric" => install_fabric(app, engine, mc_version)?,
        "neoforge" => install_neoforge(app, engine, mc_version)?,
        "forge" => install_forge(app, engine, mc_version)?,
        _ => {}
    }
    emit(app, "done", &format!("{mc_version} · {loader} ready"), 1, 1);
    Ok(format!("installed {mc_version} ({loader})"))
}

/// Repair for versions installed without their asset index (no sound).
pub fn repair_assets<R: tauri::Runtime>(app: &tauri::AppHandle<R>, engine: &Engine, mc_version: &str) -> Result<()> {
    let vjson = engine.mc_dir.join("versions").join(mc_version).join(format!("{mc_version}.json"));
    let vj: Value = serde_json::from_str(&fs::read_to_string(vjson)?)?;
    let Some(id) = vj["assetIndex"]["id"].as_str() else {
        return Ok(());
    };
    if engine.mc_dir.join("assets").join("indexes").join(format!("{id}.json")).is_file() {
        return Ok(());
    }
    ensure_assets(app, engine, &vj)
}

fn ensure_assets<R: tauri::Runtime>(app: &tauri::AppHandle<R>, engine: &Engine, vj: &Value) -> Result<()> {
    let Some(index) = vj.get("assetIndex") else {
        return Ok(());
    };
    let index_url = index["url"].as_str().context("assetIndex.url missing")?;
    let c = client();
    emit(app, "assets", "downloading asset index…", 0, 0);
    let index_bytes = c
        .get(index_url)
        .send()?
        .error_for_status()?
        .bytes()?;
    let index_json: Value = serde_json::from_slice(&index_bytes)?;
    // the game looks sounds and languages up in this file; without it it's silent
    let id = index["id"].as_str().context("assetIndex.id missing")?;
    let indexes = engine.mc_dir.join("assets").join("indexes");
    fs::create_dir_all(&indexes)?;
    fs::write(indexes.join(format!("{id}.json")), &index_bytes)?;
    let objects = index_json["objects"]
        .as_object()
        .context("asset index has no objects")?;
    let jobs: Vec<String> = objects
        .values()
        .filter_map(|o| o["hash"].as_str().map(String::from))
        .filter(|h| h.len() >= 2)
        .collect();
    let total = jobs.len() as u64;
    let root = engine.mc_dir.join("assets").join("objects");
    fs::create_dir_all(&root)?;
    emit(
        app,
        "assets",
        &format!("verifying/fetching {total} asset objects (8 threads)"),
        0,
        total,
    );

    // 8 parallel workers: existing non-empty objects are skipped (repair pass
    // for partial/zero-byte downloads), missing ones fetched. This is what
    // fixes "Missing sound" spam from interrupted earlier downloads.
    let done = std::sync::Arc::new(std::sync::atomic::AtomicU64::new(0));
    let app2 = app.clone();
    let done2 = done.clone();
    let monitor = std::thread::spawn(move || {
        loop {
            std::thread::sleep(std::time::Duration::from_millis(700));
            let d = done2.load(std::sync::atomic::Ordering::Relaxed);
            let _ = app2.emit(
                "install-progress",
                json!({ "stage": "assets", "text": format!("assets {d}/{total}"), "done": d, "total": total }),
            );
            if d >= total {
                break;
            }
        }
    });

    std::thread::scope(|s| {
        let chunk = (jobs.len() / 8 + 1).max(1);
        for part in jobs.chunks(chunk) {
            let (root, done) = (&root, &done);
            s.spawn(move || {
                let c = client();
                for hash in part {
                    let dest = root.join(&hash[0..2]).join(hash.as_str());
                    let ok = fs::metadata(&dest).map(|m| m.len() > 0).unwrap_or(false);
                    if !ok {
                        let url = format!(
                            "https://resources.download.minecraft.net/{}/{}",
                            &hash[0..2],
                            hash
                        );
                        if let Ok(bytes) = c
                            .get(&url)
                            .send()
                            .and_then(|r| r.error_for_status())
                            .and_then(|r| r.bytes())
                        {
                            let _ = fs::create_dir_all(dest.parent().unwrap());
                            let _ = fs::write(&dest, bytes);
                        }
                    }
                    done.fetch_add(1, std::sync::atomic::Ordering::Relaxed);
                }
            });
        }
    });
    let _ = monitor.join();
    emit(app, "assets", &format!("assets {total}/{total}"), total, total);
    Ok(())
}

fn install_fabric<R: tauri::Runtime>(app: &tauri::AppHandle<R>, engine: &Engine, mc_version: &str) -> Result<()> {
    let c = client();
    emit(app, "fabric", "resolving Fabric loader…", 0, 0);
    let resp = c.get(format!("{FABRIC_META}/{mc_version}")).send()?;
    let status = resp.status();
    // Unknown versions come back 400 with a `[]` body (e.g. /loader/1.8.9) —
    // parse first, let the empty-list check below attach the friendly error.
    let meta: Value = if status.is_success() { resp.json()? } else { serde_json::json!([]) };
    let loader_ver = meta
        .as_array()
        .and_then(|a| a.first())
        .and_then(|e| e["loader"]["version"].as_str())
        .map(str::to_string)
        .with_context(|| {
            format!(
                "Fabric loader has no release for {mc_version} - Fabric starts at 1.14; \
                 pick Forge for 1.8.9 or Vanilla"
            )
        })?;
    let profile: Value = c
        .get(format!("{FABRIC_META}/{mc_version}/{loader_ver}/profile/json"))
        .send()?
        .error_for_status()?
        .json()?;
    let dir = engine
        .mc_dir
        .join("versions")
        .join(format!("{mc_version}-fabric"));
    fs::create_dir_all(&dir)?;
    let path = dir.join(format!("{mc_version}-fabric.json"));
    fs::write(&path, serde_json::to_string_pretty(&profile)?)?;
    // note: fabric profile has inheritsFrom=<mc> and NO client jar of its own —
    // the vanilla jar rides the classpath and KnotClient injects at runtime.
    emit(app, "fabric", &format!("fabric-loader {loader_ver} profile installed"), 1, 1);
    Ok(())
}

/// NeoForge prefix rules: MC 1.21.1 -> "21.1", MC 26.4.x -> "26.4".
fn neoforge_prefix(mc_version: &str) -> String {
    let parts: Vec<&str> = mc_version.split('.').collect();
    match parts.first().copied() {
        Some("1") => match parts.get(1..3) {
            Some([maj, min]) => format!("{maj}.{min}"),
            Some([maj]) => format!("{maj}.0"),
            _ => "0".into(),
        },
        Some(other) => match parts.get(1) {
            Some(min) => format!("{other}.{min}"),
            None => format!("{other}.0"),
        },
        None => "0".into(),
    }
}

fn install_neoforge<R: tauri::Runtime>(app: &tauri::AppHandle<R>, engine: &Engine, mc_version: &str) -> Result<()> {
    let c = client();
    emit(app, "neoforge", "resolving NeoForge…", 0, 0);
    let xml = c
        .get(format!("{NEOFORGE_MAVEN}/maven-metadata.xml"))
        .send()?
        .error_for_status()?
        .text()?;
    let prefix = neoforge_prefix(mc_version);
    let mut candidates: Vec<String> = xml
        .lines()
        .filter_map(|l| l.trim().strip_prefix("<version>")?.strip_suffix("</version>").map(String::from))
        .filter(|v| v.starts_with(&format!("{prefix}.")) && !v.contains('-'))
        .collect();
    if candidates.is_empty() {
        anyhow::bail!("no stable NeoForge for {mc_version} (prefix {prefix})");
    }
    candidates.sort_by(|a, b| semver_key(b).cmp(&semver_key(a)));
    let neo_ver = candidates[0].clone();
    let url = format!("{NEOFORGE_MAVEN}/{neo_ver}/neoforge-{neo_ver}-installer.jar");
    let installer = engine
        .mc_dir
        .join(format!("neoforge-{neo_ver}-installer.jar"));
    if !installer.is_file() {
        emit(app, "neoforge", &format!("downloading neoforge {neo_ver} installer"), 0, 0);
        let bytes = c.get(&url).send()?.error_for_status()?.bytes()?;
        fs::write(&installer, bytes)?;
    }
    // installer writes versions/<mc>-neoforge + libraries; run from mc_dir
    let java = crate::launcher::pick_java_for(mc_version)
        .context("no Java for NeoForge installer")?;
    let lp = engine.mc_dir.join("launcher_profiles.json");
    if !lp.is_file() {
        fs::write(&lp, "{}")?;
    }
    emit(app, "neoforge", &format!("running installer {neo_ver}…"), 0, 0);
    let out = crate::launcher::hide_console(std::process::Command::new(&java))
        .arg("-jar")
        .arg(&installer)
        .args(["--installClient"])
        .current_dir(&engine.mc_dir)
        .output()?;
    let log = format!(
        "{}{}",
        String::from_utf8_lossy(&out.stdout),
        String::from_utf8_lossy(&out.stderr)
    );
    if !out.status.success() {
        anyhow::bail!("neoforge installer failed:\n{log}");
    }
    emit(app, "neoforge", &format!("neoforge {neo_ver} installed"), 1, 1);
    Ok(())
}

/// Numeric sort key for a forge version tail ("52.1.22" -> [52,1,22]).
fn forge_build_key(v: &str) -> Vec<u64> {
    v.split(['.', '-']).filter_map(|p| p.parse().ok()).collect()
}

/// Stable Forge builds for one MC line from the official maven metadata.
/// Prefix keeps 1.21.1 from matching 1.21.10; rc/beta/alpha tails drop.
fn forge_candidates(xml: &str, mc_version: &str) -> Vec<String> {
    let prefix = format!("{mc_version}-");
    xml.lines()
        .filter_map(|l| l.trim().strip_prefix("<version>")?.strip_suffix("</version>").map(String::from))
        .filter(|v| v.starts_with(&prefix))
        .filter(|v| {
            let rest = &v[prefix.len()..];
            let low = rest.to_lowercase();
            !rest.is_empty() && !low.contains("rc") && !low.contains("beta") && !low.contains("alpha")
        })
        .collect()
}

/// Newest stable Forge for this MC line. 1.8.9 stays on the hand-picked
/// build: only it has a tested install_profile.json recipe.
fn resolve_forge_version(c: &reqwest::blocking::Client, mc_version: &str) -> Result<String> {
    if mc_version == "1.8.9" {
        return Ok("1.8.9-11.15.1.2318-1.8.9".to_string());
    }
    let xml = c
        .get(format!("{FORGE_MAVEN}/maven-metadata.xml"))
        .send()?
        .error_for_status()?
        .text()?;
    let mut cands = forge_candidates(&xml, mc_version);
    if cands.is_empty() {
        anyhow::bail!("no stable Forge build for {mc_version} on maven.minecraftforge.net");
    }
    cands.sort_by(|a, b| forge_build_key(b).cmp(&forge_build_key(a)));
    Ok(cands.remove(0))
}

/// Forge for any MC line: resolve the newest stable build from the official
/// maven metadata, run its installer headless, and write the
/// versions/<mc>-forge profile into the shared cache. 1.8.9 keeps the legacy
/// install_profile.json recipe (its installer predates --installClient).
fn install_forge<R: tauri::Runtime>(app: &tauri::AppHandle<R>, engine: &Engine, mc_version: &str) -> Result<()> {
    let c = client();
    let forge_ver = resolve_forge_version(&c, mc_version)?;
    let url = format!("{FORGE_MAVEN}/{forge_ver}/forge-{forge_ver}-installer.jar");
    let installer = engine.mc_dir.join(format!("forge-{forge_ver}-installer.jar"));
    if !installer.is_file() {
        emit(app, "forge", &format!("downloading forge {forge_ver} installer"), 0, 0);
        let bytes = c.get(&url).send()?.error_for_status()?.bytes()?;
        fs::write(&installer, bytes)?;
    }
    let java = crate::launcher::pick_java_for(mc_version)
        .context("no Java for the Forge installer (install a JDK)")?;
    emit(app, "forge", &format!("running forge installer {forge_ver}…"), 0, 0);
    let profile_id = format!("{mc_version}-forge");
    let run = |args: &[&str]| -> Result<std::process::Output> {
        Ok(crate::launcher::hide_console(std::process::Command::new(&java))
            .arg("-jar")
            .arg(&installer)
            .args(args)
            .current_dir(&engine.mc_dir)
            .output()?)
    };

    if mc_version == "1.8.9" {
        // GUI-less client install: the 1.8.9 installer only writes the profile
        // via its Swing panel, so take install_profile.json out of the jar
        // ourselves, re-id it to <mc>-forge, and stage the universal jar.
        let out = run(&["--extract"])?;
        let log = format!(
            "{}{}",
            String::from_utf8_lossy(&out.stdout),
            String::from_utf8_lossy(&out.stderr)
        );
        if !out.status.success() {
            anyhow::bail!("forge installer failed:\n{log}");
        }
        let mut zip = zip::ZipArchive::new(fs::File::open(&installer)?)?;
        let profile: Value = serde_json::from_reader(zip.by_name("install_profile.json")?)?;
        let vi = profile
            .get("versionInfo")
            .context("install_profile.json has no versionInfo")?
            .as_object()
            .context("versionInfo is not an object")?
            .clone();
        let mut vi_obj = vi;
        vi_obj.insert("id".into(), json!(profile_id));
        let vdir = engine.mc_dir.join("versions").join(&profile_id);
        fs::create_dir_all(&vdir)?;
        fs::write(vdir.join(format!("{profile_id}.json")), serde_json::to_string_pretty(&vi_obj)?)?;

        let universal = engine.mc_dir.join(format!("forge-{forge_ver}-universal.jar"));
        let lib_rel = crate::launcher::maven_to_relpath(&format!("net.minecraftforge:forge:{forge_ver}"));
        let lib_dst = engine.mc_dir.join("libraries").join(&lib_rel);
        if universal.is_file() {
            if let Some(p) = lib_dst.parent() {
                fs::create_dir_all(p)?;
            }
            fs::copy(&universal, &lib_dst)?;
        }
        emit(app, "forge", &format!("forge {profile_id} installed"), 1, 1);
        return Ok(());
    }

    // Modern installer: --installClient needs launcher_profiles.json plus the
    // vanilla profile (install_version downloads those first). It writes
    // versions/<mc>-forge-<forgever>; re-id that to <mc>-forge so the
    // launcher's loader_suffix lookup matches.
    let lp = engine.mc_dir.join("launcher_profiles.json");
    if !lp.is_file() {
        fs::write(&lp, "{}")?;
    }
    let out = run(&["--installClient"])?;
    let log = format!(
        "{}{}",
        String::from_utf8_lossy(&out.stdout),
        String::from_utf8_lossy(&out.stderr)
    );
    if !out.status.success() {
        anyhow::bail!("forge installer failed:\n{log}");
    }
    let vroot = engine.mc_dir.join("versions");
    let prefixed = format!("{mc_version}-forge-");
    let src_dir = fs::read_dir(&vroot)
        .ok()
        .and_then(|rd| {
            rd.flatten()
                .find(|e| e.file_name().to_string_lossy().starts_with(&prefixed))
                .map(|e| e.path())
        });
    let dst = vroot.join(&profile_id);
    fs::create_dir_all(&dst)?;
    match src_dir {
        Some(src) => {
            let name = src.file_name().unwrap_or_default().to_string_lossy().to_string();
            let mut vi: Value =
                serde_json::from_str(&fs::read_to_string(src.join(format!("{name}.json")))?)?;
            vi["id"] = json!(profile_id);
            fs::write(
                dst.join(format!("{profile_id}.json")),
                serde_json::to_string_pretty(&vi)?,
            )?;
            let _ = fs::remove_dir_all(&src);
        }
        None => anyhow::ensure!(
            dst.join(format!("{profile_id}.json")).is_file(),
            "forge installer produced no version json"
        ),
    }
    emit(app, "forge", &format!("forge {profile_id} installed"), 1, 1);
    Ok(())
}

fn semver_key(v: &str) -> (u64, u64, u64) {
    let nums: Vec<u64> = v
        .split(['.', '-'])
        .filter_map(|p| p.parse().ok())
        .collect();
    (
        nums.first().copied().unwrap_or(0),
        nums.get(1).copied().unwrap_or(0),
        nums.get(2).copied().unwrap_or(0),
    )
}

// ---------------- servers ----------------

pub fn install_server<R: tauri::Runtime>(
    app: &tauri::AppHandle<R>,
    engine: &Engine,
    mc_version: &str,
    kind: &str,
) -> Result<String> {
    let c = client();
    let dir = engine
        .data_dir
        .join("servers")
        .join(format!("{mc_version}-{kind}"));
    fs::create_dir_all(&dir)?;
    let jar = dir.join("server.jar");
    if jar.is_file() {
        return Ok(jar.to_string_lossy().to_string());
    }
    let url: String = match kind {
        "paper" | "folia" => {
            let proj = if kind == "paper" { "paper" } else { "folia" };
            let latest = c
                .get(format!(
                    "https://fill.papermc.io/v3/projects/{proj}/versions/{mc_version}/builds/latest?channel=RELEASE"
                ))
                .send()?;
            if latest.status().is_success() {
                let v: Value = latest.json()?;
                v["downloads"]["server:default"]["url"]
                    .as_str()
                    .context("no paper download url")?
                    .to_string()
            } else {
                // fallback: papermc v2 (folia on odd versions)
                let builds: Value = c
                    .get(format!(
                        "https://api.papermc.io/v2/projects/{proj}/versions/{mc_version}/builds"
                    ))
                    .send()?
                    .error_for_status()?
                    .json()?;
                let n = builds["builds"]
                    .as_array()
                    .and_then(|a| a.last())
                    .and_then(|b| b["build"].as_u64())
                    .context("no folia builds")?;
                format!("https://api.papermc.io/v2/projects/{proj}/versions/{mc_version}/builds/{n}")
            }
        }
        "purpur" => {
            let v: Value = c
                .get(format!("https://api.purpurmc.org/v2/purpur/{mc_version}"))
                .send()?
                .error_for_status()?
                .json()?;
            let build = v["builds"]["latest"].as_str().context("no purpur build")?;
            format!("https://api.purpurmc.org/v2/purpur/{mc_version}/{build}/download")
        }
        _ => {
            // vanilla: manifest server jar
            let catalog = load_catalog(app, engine, true)?;
            let entry = catalog
                .iter()
                .find(|v| v.id == mc_version)
                .context("version not in catalog")?;
            let vj: Value = c
                .get(&entry.url)
                .send()?
                .error_for_status()?
                .json()?;
            vj["downloads"]["server"]["url"]
                .as_str()
                .context("no vanilla server url")?
                .to_string()
        }
    };
    emit(app, "server", &format!("downloading {kind} {mc_version}…"), 0, 0);
    let bytes = c.get(&url).send()?.error_for_status()?.bytes()?;
    fs::write(&jar, bytes)?;
    emit(app, "server", &format!("{kind} {mc_version} ready"), 1, 1);
    Ok(jar.to_string_lossy().to_string())
}

// ---------------- hangar plugins ----------------

#[derive(Debug, Clone, Serialize)]
pub struct HangarProject {
    pub owner: String,
    pub slug: String,
    pub name: String,
    pub description: String,
    pub downloads: u64,
}

#[derive(Deserialize)]
struct HangarList {
    #[serde(default)]
    #[allow(dead_code)]
    pagination: Value,
    #[serde(default)]
    result: Vec<Value>,
}

pub fn hangar_browse(offset: u32) -> Result<Vec<HangarProject>> {
    let c = client();
    let list: HangarList = c
        .get("https://hangar.papermc.io/api/v1/projects")
        .query(&[("offset", offset.to_string()), ("limit", "30".to_string())])
        .send()?
        .error_for_status()?
        .json()?;
    Ok(list
        .result
        .iter()
        .map(|p| HangarProject {
            owner: p["namespace"]["owner"].as_str().unwrap_or("").into(),
            slug: p["namespace"]["slug"].as_str().unwrap_or("").into(),
            name: p["name"].as_str().unwrap_or("").into(),
            description: p["description"].as_str().unwrap_or("").into(),
            downloads: p["stats"]["downloads"].as_u64().unwrap_or(0),
        })
        .collect())
}

/// Install the newest Release-channel Hangar plugin jar into a server's plugins/.
pub fn hangar_install(
    engine: &Engine,
    owner: &str,
    slug: &str,
    mc_version: &str,
    kind: &str,
) -> Result<String> {
    let c = client();
    let list: HangarList = c
        .get(format!("https://hangar.papermc.io/api/v1/projects/{owner}/{slug}/versions"))
        .send()?
        .error_for_status()?
        .json()?;
    let mut best: Option<(String, String, String)> = None; // (created_at, url, version_name)
    for v in &list.result {
        if v["channel"]["name"].as_str() != Some("Release") {
            continue;
        }
        let created = v["createdAt"].as_str().unwrap_or("").to_string();
        let vname = v["name"].as_str().unwrap_or("").to_string();
        let dl = &v["downloads"]["PAPER"];
        let url = dl["downloadUrl"]
            .as_str()
            .filter(|s| !s.is_empty())
            .or_else(|| dl["externalUrl"].as_str())
            .unwrap_or("")
            .to_string();
        if url.is_empty() {
            continue;
        }
        if best.as_ref().map(|(c, _, _)| created.as_str() > c.as_str()).unwrap_or(true) {
            best = Some((created, url, vname));
        }
    }
    let (_, url, vname) = best.context("no release with a download url")?;
    let plugins = engine
        .data_dir
        .join("servers")
        .join(format!("{mc_version}-{kind}"))
        .join("plugins");
    fs::create_dir_all(&plugins)?;
    let file = format!("{slug}-{vname}.jar");
    let dest = plugins.join(&file);
    if !url.starts_with("http") || url.ends_with(".html") {
        return Ok(format!("external link (no direct jar): {url}"));
    }
    let bytes = c.get(&url).send()?.error_for_status()?.bytes()?;
    fs::write(&dest, bytes)?;
    Ok(dest.to_string_lossy().to_string())
}


