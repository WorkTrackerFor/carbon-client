//! instance.rs — profile/instance model, isolated gameDirs, accounts & session storage.
use anyhow::{Context, Result};
use serde::{Deserialize, Serialize};
use std::fs;
use std::path::PathBuf;

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum Loader {
    Vanilla,
    Fabric,
    Forge,
    NeoForge,
}

impl Loader {
    pub fn as_str(&self) -> &'static str {
        match self {
            Loader::Vanilla => "vanilla",
            Loader::Fabric => "fabric",
            Loader::Forge => "forge",
            Loader::NeoForge => "neoforge",
        }
    }
    pub fn from_str(s: &str) -> Loader {
        match s.to_ascii_lowercase().as_str() {
            "fabric" => Loader::Fabric,
            "forge" => Loader::Forge,
            "neoforge" => Loader::NeoForge,
            _ => Loader::Vanilla,
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Instance {
    pub id: String,
    pub name: String,
    pub mc_version: String,
    pub loader: String, // "vanilla" | "fabric" | "forge" | "neoforge"
    pub mem_mb: u32,    // 0 = auto-detect (scaled to free RAM)
    #[serde(default)]
    pub java_path: Option<String>,
    #[serde(default)]
    pub shaders_enabled: bool,
    /// Lunar-style closed ecosystem: Carbon-managed profile — only the
    /// manifest stack (plus the GLIDE core jar) may live in mods/.
    #[serde(default)]
    pub carbon: bool,
}

#[derive(Debug, Default, Serialize, Deserialize)]
pub struct InstanceStore {
    pub instances: Vec<Instance>,
    pub selected: Option<String>,
}

/// Launcher-owned settings persisted in data_dir/settings.json.
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct LauncherSettings {
    #[serde(default = "default_preset")]
    pub jvm_preset: String,
    #[serde(default = "default_width")]
    pub width: u32,
    #[serde(default = "default_height")]
    pub height: u32,
    #[serde(default)]
    pub ms_client_id: String,
    /// install the performance mod stack automatically before a Fabric launch
    #[serde(default = "default_true")]
    pub auto_fps_boost: bool,
}

fn default_true() -> bool {
    true
}

fn default_preset() -> String {
    "performance".into()
}
fn default_width() -> u32 {
    1280
}
fn default_height() -> u32 {
    720
}

impl Default for LauncherSettings {
    fn default() -> Self {
        Self {
            jvm_preset: default_preset(),
            width: default_width(),
            height: default_height(),
            ms_client_id: String::new(),
            auto_fps_boost: true,
        }
    }
}

/// Public account entry exposed to the frontend (never includes secrets/tokens).
#[derive(Debug, Clone, Serialize)]
pub struct PublicAccount {
    pub id: String,
    pub name: String,
    pub uuid: String,
    pub kind: String, // "offline" | "microsoft"
    pub active: bool,
}

/// Internal persisted account record (tokens live ONLY in secrets/accounts.json).
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct AccountRecord {
    pub id: String,
    pub name: String,
    pub uuid: String,
    pub kind: String, // "offline" | "microsoft"
    #[serde(default)]
    pub token: String,
    #[serde(default)]
    pub refresh_token: Option<String>,
    #[serde(default)]
    pub xuid: Option<String>,
    #[serde(default)]
    pub expires_at: Option<u64>,
}

impl AccountRecord {
    pub fn offline(name: &str) -> Self {
        let s = SessionInfo::offline(name);
        Self {
            id: format!("offline:{}", name.to_ascii_lowercase()),
            name: s.name,
            uuid: s.uuid,
            kind: "offline".into(),
            token: "0".into(),
            refresh_token: None,
            xuid: None,
            expires_at: None,
        }
    }

    pub fn to_session(&self) -> SessionInfo {
        SessionInfo {
            name: self.name.clone(),
            uuid: self.uuid.clone(),
            token: if self.token.is_empty() {
                "0".into()
            } else {
                self.token.clone()
            },
            account_type: if self.kind == "microsoft" {
                "msa".into()
            } else {
                "legacy".into()
            },
            xuid: self.xuid.clone().unwrap_or_else(|| "0".into()),
        }
    }

    pub fn to_public(&self, active_id: Option<&str>) -> PublicAccount {
        PublicAccount {
            id: self.id.clone(),
            name: self.name.clone(),
            uuid: self.uuid.clone(),
            kind: self.kind.clone(),
            active: active_id == Some(self.id.as_str()),
        }
    }
}

#[derive(Debug, Default, Serialize, Deserialize)]
pub struct AccountStore {
    #[serde(default)]
    pub accounts: Vec<AccountRecord>,
    #[serde(default)]
    pub active_id: Option<String>,
}

impl AccountStore {
    pub fn active(&self) -> Option<&AccountRecord> {
        if let Some(id) = self.active_id.as_deref() {
            if let Some(a) = self.accounts.iter().find(|a| a.id == id) {
                return Some(a);
            }
        }
        self.accounts.first()
    }

    pub fn upsert(&mut self, rec: AccountRecord, set_active: bool) {
        let id = rec.id.clone();
        if let Some(existing) = self.accounts.iter_mut().find(|a| a.id == id) {
            *existing = rec;
        } else {
            self.accounts.push(rec);
        }
        if set_active || self.active_id.is_none() {
            self.active_id = Some(id);
        }
    }

    pub fn remove(&mut self, id: &str) {
        self.accounts.retain(|a| a.id != id);
        if self.active_id.as_deref() == Some(id) {
            self.active_id = self.accounts.first().map(|a| a.id.clone());
        }
    }

    pub fn to_public(&self) -> Vec<PublicAccount> {
        let active = self.active().map(|a| a.id.as_str());
        self.accounts.iter().map(|a| a.to_public(active)).collect()
    }
}

/// Validate a Minecraft Java Edition username (3-16 chars, ASCII letters/digits/underscore).
pub fn validate_username(name: &str) -> Result<String> {
    let trimmed = name.trim();
    if trimmed.len() < 3 || trimmed.len() > 16 {
        anyhow::bail!("Username must be 3–16 characters");
    }
    if !trimmed
        .chars()
        .all(|c| c.is_ascii_alphanumeric() || c == '_')
    {
        anyhow::bail!("Username can only contain letters, numbers, and underscores");
    }
    Ok(trimmed.to_string())
}

/// All launcher-owned state lives under %APPDATA%\CarbonClient (or keeps
/// existing %APPDATA%\LunarRs if already populated so no instances are lost).
#[derive(Clone)]
pub struct Engine {
    pub data_dir: PathBuf, // instances.json, settings.json, secrets/, mod-cache/
    pub mc_dir: PathBuf,   // shared vanilla cache: %APPDATA%\.minecraft
}

impl Engine {
    pub fn new() -> Result<Engine> {
        let appdata = dirs::data_dir().context("no %APPDATA%")?;
        let carbon = appdata.join("CarbonClient");
        let legacy = appdata.join("LunarRs");
        // Preserve existing user instances/mods/cache seamlessly.
        let data_dir = if carbon.exists() {
            carbon
        } else if legacy.exists() {
            legacy
        } else {
            carbon
        };
        let mc_dir = appdata.join(".minecraft");
        fs::create_dir_all(&data_dir)?;
        fs::create_dir_all(data_dir.join("secrets"))?;
        fs::create_dir_all(data_dir.join("mod-cache"))?;
        fs::create_dir_all(data_dir.join("instances"))?;
        // Default Carbon profiles: seeded on fresh machines, and re-ensured on
        // EVERY launch (idempotent) so deletes/clobbers never lose them.
        let store_path = data_dir.join("instances.json");
        let mut store: InstanceStore = if store_path.exists() {
            fs::read_to_string(&store_path)
                .ok()
                .and_then(|s| serde_json::from_str(&s).ok())
                .unwrap_or_default()
        } else {
            InstanceStore::default()
        };
        let defaults = [
            ("carbon-26.3", "26.3 PvP", "26.3", "fabric", false),
            ("carbon-189", "1.8.9 PvP", "1.8.9", "forge", false),
        ];
        let mut added = false;
        // rename the old default names; names the user chose are left alone
        for i in &mut store.instances {
            for (old, new) in [("Carbon 26.3", "26.3 PvP"), ("Carbon 1.8.9", "1.8.9 PvP")] {
                if i.name == old {
                    i.name = new.to_string();
                    added = true;
                }
            }
        }
        for (id, name, mc, loader, shaders) in defaults {
            if !store.instances.iter().any(|i| i.id == id) {
                store.instances.push(Instance {
                    id: id.to_string(),
                    name: name.to_string(),
                    mc_version: mc.to_string(),
                    loader: loader.to_string(),
                    mem_mb: 0,
                    java_path: None,
                    shaders_enabled: shaders,
                    carbon: true,
                });
                added = true;
            }
        }
        if added && store.selected.is_none() {
            store.selected = Some("carbon-26.3".to_string());
        }
        if added {
            if let Ok(json) = serde_json::to_string_pretty(&store) {
                let _ = fs::write(&store_path, json);
            }
        }
        Ok(Engine { data_dir, mc_dir })
    }

    pub fn store_path(&self) -> PathBuf {
        self.data_dir.join("instances.json")
    }

    pub fn load_store(&self) -> InstanceStore {
        fs::read_to_string(self.store_path())
            .ok()
            .and_then(|s| serde_json::from_str(&s).ok())
            .unwrap_or_default()
    }

    pub fn save_store(&self, store: &InstanceStore) -> Result<()> {
        fs::write(self.store_path(), serde_json::to_string_pretty(store)?)?;
        Ok(())
    }

    pub fn settings_path(&self) -> PathBuf {
        self.data_dir.join("settings.json")
    }

    pub fn load_settings(&self) -> LauncherSettings {
        fs::read_to_string(self.settings_path())
            .ok()
            .and_then(|s| serde_json::from_str(&s).ok())
            .unwrap_or_default()
    }

    pub fn save_settings(&self, s: &LauncherSettings) -> Result<()> {
        fs::write(self.settings_path(), serde_json::to_string_pretty(s)?)?;
        Ok(())
    }

    /// Fully isolated gameDir per profile.
    pub fn game_dir(&self, id: &str) -> PathBuf {
        self.data_dir.join("instances").join(id)
    }

    pub fn instance(&self, id: &str) -> Option<Instance> {
        self.load_store().instances.into_iter().find(|i| i.id == id)
    }

    pub fn create_instance(
        &self,
        id: &str,
        name: &str,
        mc_version: &str,
        loader: Loader,
        carbon: bool,
    ) -> Result<Instance> {
        let mut store = self.load_store();
        if store.instances.iter().any(|i| i.id == id) {
            anyhow::bail!("instance '{id}' already exists");
        }
        let inst = Instance {
            id: id.to_string(),
            name: name.to_string(),
            mc_version: mc_version.to_string(),
            loader: loader.as_str().to_string(),
            mem_mb: 0,
            java_path: None,
            shaders_enabled: false,
            carbon,
        };
        let gd = self.game_dir(id);
        for sub in [
            "mods",
            "shaderpacks",
            "resourcepacks",
            "config",
            "saves",
            "logs",
        ] {
            fs::create_dir_all(gd.join(sub))?;
        }
        store.instances.push(inst.clone());
        if store.selected.is_none() {
            store.selected = Some(id.to_string());
        }
        self.save_store(&store)?;
        Ok(inst)
    }

    pub fn delete_instance(&self, id: &str) -> Result<()> {
        let mut store = self.load_store();
        store.instances.retain(|i| i.id != id);
        if store.selected.as_deref() == Some(id) {
            store.selected = store.instances.first().map(|i| i.id.clone());
        }
        self.save_store(&store)?;
        Ok(())
    }

    /// ---- secrets: tokens/API keys live in data_dir/secrets, never hardcoded ----
    pub fn secrets_path(&self) -> PathBuf {
        self.data_dir.join("secrets").join("session.json")
    }

    pub fn accounts_path(&self) -> PathBuf {
        self.data_dir.join("secrets").join("accounts.json")
    }

    pub fn load_accounts(&self) -> AccountStore {
        let mut store: AccountStore = fs::read_to_string(self.accounts_path())
            .ok()
            .and_then(|s| serde_json::from_str(&s).ok())
            .unwrap_or_default();
        // One-time import from legacy session.json if accounts.json is empty
        if store.accounts.is_empty() {
            let legacy = self.load_session();
            if !legacy.name.trim().is_empty() {
                let kind = if legacy.token != "0" && !legacy.token.is_empty() {
                    "microsoft"
                } else {
                    "offline"
                };
                let rec = AccountRecord {
                    id: format!("{kind}:{}", legacy.name.to_ascii_lowercase()),
                    name: legacy.name,
                    uuid: legacy.uuid,
                    kind: kind.into(),
                    token: legacy.token,
                    refresh_token: None,
                    xuid: None,
                    expires_at: None,
                };
                store.upsert(rec, true);
            }
        }
        store
    }

    pub fn save_accounts(&self, store: &AccountStore) -> Result<()> {
        fs::create_dir_all(self.data_dir.join("secrets"))?;
        fs::write(self.accounts_path(), serde_json::to_string_pretty(store)?)?;
        if let Some(active) = store.active() {
            let _ = self.save_session(&active.to_session());
        }
        Ok(())
    }

    pub fn load_session(&self) -> SessionInfo {
        fs::read_to_string(self.secrets_path())
            .ok()
            .and_then(|s| serde_json::from_str(&s).ok())
            .unwrap_or_default()
    }

    pub fn save_session(&self, s: &SessionInfo) -> Result<()> {
        fs::create_dir_all(self.data_dir.join("secrets"))?;
        fs::write(self.secrets_path(), serde_json::to_string_pretty(s)?)?;
        Ok(())
    }
}

#[derive(Debug, Default, Clone, Serialize, Deserialize)]
pub struct SessionInfo {
    pub name: String,
    pub uuid: String,
    pub token: String, // access token; launcher reads it, UI only sees a masked status
    #[serde(default = "default_account_type")]
    pub account_type: String, // "msa" | "legacy"
    #[serde(default = "default_zero")]
    pub xuid: String,
}

fn default_account_type() -> String {
    "legacy".into()
}
fn default_zero() -> String {
    "0".into()
}

impl SessionInfo {
    /// Cracked/offline session: deterministic UUID derived from the name,
    /// identical to vanilla's OfflinePlayer hashing so cracked servers match.
    pub fn offline(name: &str) -> Self {
        use md5::Digest;
        let mut d = md5::Md5::digest(format!("OfflinePlayer:{}", name.to_lowercase()).as_bytes());
        d[6] = (d[6] & 0x0f) | 0x50;
        d[8] = (d[8] & 0x3f) | 0x80;
        let hex = d.iter().map(|b| format!("{b:02x}")).collect::<String>();
        Self {
            name: name.to_string(),
            uuid: format!(
                "{}-{}-{}-{}-{}",
                &hex[0..8],
                &hex[8..12],
                &hex[12..16],
                &hex[16..20],
                &hex[20..32]
            ),
            token: "0".into(),
            account_type: "legacy".into(),
            xuid: "0".into(),
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn username_validation() {
        assert_eq!(validate_username("Steve_123").unwrap(), "Steve_123");
        assert!(validate_username("ab").is_err());
        assert!(validate_username("this_name_is_way_too_long").is_err());
        assert!(validate_username("bad name!").is_err());
    }

    #[test]
    fn account_store_switch_and_remove() {
        let mut s = AccountStore::default();
        s.upsert(AccountRecord::offline("Alpha"), true);
        s.upsert(AccountRecord::offline("Beta"), true);
        assert_eq!(s.active().unwrap().name, "Beta");
        s.remove("offline:beta");
        assert_eq!(s.active().unwrap().name, "Alpha");
    }
}
