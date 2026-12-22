//! auth.rs — Microsoft login via OAuth2 device-code flow (pure blocking Rust).
//!
//! Fixes the broken endpoints from the previous revision:
//!  1. Uses `consumers/oauth2/v2.0/devicecode` and emits `ms-auth-code` so the
//!     UI shows the 8-character code and verification link immediately.
//!  2. Authenticates with the real Xbox Live endpoint (`/user/authenticate`),
//!     XSTS (`/xsts/authorize` with `RelyingParty: rp://api.minecraftservices.com/`
//!     and friendly `XErr` decoding), MinecraftServices (`login_with_xbox` with
//!     `identityToken: "XBL3.0 x=<uhs>;<xsts>"`), and profile (`/minecraft/profile`).
//!  3. Supports cancellation and refresh tokens.
use anyhow::{Context, Result};
use serde::Deserialize;
use serde_json::json;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::Arc;
use std::time::{Duration, Instant, SystemTime, UNIX_EPOCH};
use tauri::Emitter;

use crate::instance::{AccountRecord, Engine};

/// Default client ID (env `CARBON_MS_CLIENT_ID` or saved settings override it).
/// Note: Microsoft requires custom Azure AD apps to have "Allow public client
/// flows" enabled to use device-code flow.
pub const DEFAULT_CLIENT_ID: &str = "00000000402b5328";
const SCOPE: &str = "XboxLive.signin offline_access";

#[derive(Deserialize)]
struct DeviceCode {
    device_code: String,
    user_code: String,
    verification_uri: String,
    #[serde(default = "default_interval")]
    interval: u64,
    #[serde(default = "default_expires")]
    expires_in: u64,
}
fn default_interval() -> u64 {
    5
}
fn default_expires() -> u64 {
    900
}

#[derive(Deserialize)]
struct TokenResp {
    access_token: Option<String>,
    refresh_token: Option<String>,
    error: Option<String>,
    error_description: Option<String>,
}

#[derive(Deserialize)]
struct XblResp {
    #[serde(rename = "Token")]
    token: String,
    #[serde(rename = "DisplayClaims")]
    display_claims: Option<serde_json::Value>,
}

#[derive(Deserialize)]
struct McProfile {
    name: Option<String>,
    id: Option<String>,
}

fn now_secs() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_secs())
        .unwrap_or(0)
}

fn effective_client_id(engine: &Engine, override_id: Option<&str>) -> String {
    if let Some(s) = override_id.map(str::trim).filter(|s| !s.is_empty()) {
        return s.to_string();
    }
    let saved = engine.load_settings().ms_client_id;
    if !saved.trim().is_empty() {
        return saved.trim().to_string();
    }
    if let Ok(env_id) = std::env::var("CARBON_MS_CLIENT_ID") {
        if !env_id.trim().is_empty() {
            return env_id.trim().to_string();
        }
    }
    DEFAULT_CLIENT_ID.to_string()
}

fn post_json(client: &reqwest::blocking::Client, url: &str, body: serde_json::Value) -> Result<(u16, serde_json::Value)> {
    let resp = client
        .post(url)
        .header("Accept", "application/json")
        .json(&body)
        .send()
        .with_context(|| format!("POST {url}"))?;
    let status = resp.status().as_u16();
    let val: serde_json::Value = resp.json().unwrap_or_else(|_| json!({}));
    Ok((status, val))
}

fn uhs_from(claims: &Option<serde_json::Value>) -> Option<String> {
    claims
        .as_ref()?
        .get("xui")?
        .as_array()?
        .first()?
        .get("uhs")?
        .as_str()
        .map(|s| s.to_string())
}

fn dash_uuid(raw: &str) -> String {
    let h: String = raw.chars().filter(|c| c.is_ascii_hexdigit()).collect();
    if h.len() != 32 {
        return raw.to_string();
    }
    format!(
        "{}-{}-{}-{}-{}",
        &h[0..8],
        &h[8..12],
        &h[12..16],
        &h[16..20],
        &h[20..32]
    )
}

fn xsts_error_message(val: &serde_json::Value) -> String {
    let xerr = val.get("XErr").and_then(|v| v.as_u64()).unwrap_or(0);
    match xerr {
        2148916233 => "This Microsoft account has no Xbox profile yet. Sign in to xbox.com once to create one.".into(),
        2148916235 => "Xbox Live is not available in your country/region.".into(),
        2148916236 | 2148916237 => "Account requires adult verification on xbox.com.".into(),
        2148916238 => "Child account must be added to a Microsoft Family before playing Minecraft.".into(),
        0 => val
            .get("Message")
            .and_then(|m| m.as_str())
            .map(|s| format!("XSTS error: {s}"))
            .unwrap_or_else(|| "Xbox Live XSTS authentication failed.".into()),
        other => format!("Xbox Live XSTS error ({other})."),
    }
}

/// Complete Xbox Live -> XSTS -> MinecraftServices -> profile chain from an MS access token.
fn exchange_ms_token(
    client: &reqwest::blocking::Client,
    ms_access_token: &str,
    refresh_token: Option<String>,
) -> Result<AccountRecord> {
    // 1. Xbox Live user authenticate
    let (xbl_status, xbl_val) = post_json(
        client,
        "https://user.auth.xboxlive.com/user/authenticate",
        json!({
            "Properties": {
                "AuthMethod": "RPS",
                "SiteName": "user.auth.xboxlive.com",
                "RpsTicket": format!("d={ms_access_token}")
            },
            "RelyingParty": "http://auth.xboxlive.com",
            "TokenType": "JWT"
        }),
    )
    .context("Xbox Live authenticate")?;
    if xbl_status >= 400 {
        anyhow::bail!("Xbox Live login failed (HTTP {xbl_status}). Check your Microsoft account.");
    }
    let xbl: XblResp = serde_json::from_value(xbl_val).context("parse Xbox Live response")?;
    let uhs = uhs_from(&xbl.display_claims).context("Xbox Live response missing user hash (uhs)")?;

    // 2. XSTS authorize
    let (xsts_status, xsts_val) = post_json(
        client,
        "https://xsts.auth.xboxlive.com/xsts/authorize",
        json!({
            "Properties": {
                "SandboxId": "RETAIL",
                "UserTokens": [xbl.token]
            },
            "RelyingParty": "rp://api.minecraftservices.com/",
            "TokenType": "JWT"
        }),
    )
    .context("XSTS authorize")?;
    if xsts_status >= 400 {
        anyhow::bail!("{}", xsts_error_message(&xsts_val));
    }
    let xsts: XblResp = serde_json::from_value(xsts_val).context("parse XSTS response")?;

    // 3. Minecraft Services login_with_xbox
    let (mc_status, mc_val) = post_json(
        client,
        "https://api.minecraftservices.com/authentication/login_with_xbox",
        json!({
            "identityToken": format!("XBL3.0 x={uhs};{}", xsts.token)
        }),
    )
    .context("Minecraft Services auth")?;
    if mc_status >= 400 {
        let msg = mc_val
            .get("errorMessage")
            .and_then(|v| v.as_str())
            .unwrap_or("Minecraft Services rejected the Xbox token");
        anyhow::bail!("{msg} (HTTP {mc_status})");
    }
    let mc_token = mc_val["access_token"]
        .as_str()
        .context("No Minecraft access_token returned")?
        .to_string();
    let expires_in = mc_val["expires_in"].as_u64().unwrap_or(86400);

    // 4. Minecraft profile
    let prof_resp = client
        .get("https://api.minecraftservices.com/minecraft/profile")
        .bearer_auth(&mc_token)
        .send()
        .context("Fetch Minecraft profile")?;
    if prof_resp.status().as_u16() == 404 {
        anyhow::bail!("This Microsoft account does not own Minecraft Java Edition.");
    }
    let profile: McProfile = prof_resp
        .error_for_status()
        .context("Minecraft profile request failed")?
        .json()
        .context("Parse Minecraft profile")?;

    let name = profile
        .name
        .clone()
        .context("Minecraft profile missing username")?;
    let uuid = profile
        .id
        .map(|id| dash_uuid(&id))
        .context("Minecraft profile missing UUID")?;

    Ok(AccountRecord {
        id: format!("microsoft:{uuid}"),
        name,
        uuid,
        kind: "microsoft".into(),
        token: mc_token,
        refresh_token,
        xuid: Some(uhs),
        expires_at: Some(now_secs() + expires_in.saturating_sub(120)),
    })
}

/// Full device-code login. Emits `ms-auth-code` with `{ user_code, verification_uri, expires_in }`
/// so the UI can show the code clearly before polling completes.
pub fn login_microsoft(
    app: &tauri::AppHandle,
    engine: &Engine,
    cancel: Arc<AtomicBool>,
    client_id_override: Option<&str>,
) -> Result<AccountRecord> {
    let client_id = effective_client_id(engine, client_id_override);
    let client = reqwest::blocking::Client::builder()
        .user_agent("CarbonClient/0.1.0")
        .timeout(Duration::from_secs(30))
        .build()?;

    // 1. Request device code from Microsoft consumers endpoint
    let dc_resp = client
        .post("https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode")
        .form(&[("client_id", client_id.as_str()), ("scope", SCOPE)])
        .send()
        .context("Microsoft device code request failed")?;
    let dc_status = dc_resp.status().as_u16();
    if dc_status >= 400 {
        let body: serde_json::Value = dc_resp.json().unwrap_or_else(|_| json!({}));
        let err = body["error"].as_str().unwrap_or("request_failed");
        if err == "unauthorized_client" || err == "invalid_client" {
            anyhow::bail!(
                "Microsoft rejected client ID ({err}). Enter your own Azure App Client ID (with Public Client Flows enabled) in the Microsoft tab, or use an Offline account."
            );
        }
        let desc = body["error_description"].as_str().unwrap_or(err);
        anyhow::bail!("Microsoft sign-in failed: {desc}");
    }
    let dc: DeviceCode = dc_resp.json().context("parse device code response")?;

    // Emit code to UI immediately so user can see and copy it
    let _ = app.emit(
        "ms-auth-code",
        json!({
            "user_code": dc.user_code,
            "verification_uri": dc.verification_uri,
            "expires_in": dc.expires_in,
        }),
    );

    // Open the default browser (hidden console: no stray cmd tab)
    let _ = crate::launcher::hide_console(std::process::Command::new("cmd"))
        .args(["/C", "start", "", &dc.verification_uri])
        .spawn();

    // 2. Poll for tokens until approved, expired, or cancelled
    let mut interval = Duration::from_secs(dc.interval.max(3));
    let deadline = Instant::now() + Duration::from_secs(dc.expires_in.max(60));
    let (access, refresh) = loop {
        if cancel.load(Ordering::Relaxed) {
            anyhow::bail!("Sign-in cancelled.");
        }
        std::thread::sleep(interval);
        if cancel.load(Ordering::Relaxed) {
            anyhow::bail!("Sign-in cancelled.");
        }

        let t_resp = client
            .post("https://login.microsoftonline.com/consumers/oauth2/v2.0/token")
            .form(&[
                ("client_id", client_id.as_str()),
                ("grant_type", "urn:ietf:params:oauth:grant-type:device_code"),
                ("device_code", dc.device_code.as_str()),
            ])
            .send()
            .context("poll Microsoft token")?;
        let t: TokenResp = t_resp.json().context("parse token response")?;
        if let Some(tok) = t.access_token {
            break (tok, t.refresh_token);
        }
        match t.error.as_deref() {
            None | Some("authorization_pending") => {}
            Some("slow_down") => interval += Duration::from_secs(2),
            Some("authorization_declined") => anyhow::bail!("Sign-in was declined in the browser."),
            Some("expired_token") => anyhow::bail!("Device code expired. Try again."),
            Some(other) => {
                let d = t.error_description.unwrap_or_default();
                anyhow::bail!("Microsoft auth error: {other} {d}");
            }
        }
        if Instant::now() > deadline {
            anyhow::bail!("Microsoft sign-in timed out.");
        }
    };

    let account = exchange_ms_token(&client, &access, refresh)?;

    let mut store = engine.load_accounts();
    store.upsert(account.clone(), true);
    engine.save_accounts(&store)?;
    Ok(account)
}

/// Refresh an expired Microsoft account transparently before launching.
pub fn refresh_if_needed(engine: &Engine, acct: &AccountRecord) -> Result<AccountRecord> {
    if acct.kind != "microsoft" {
        return Ok(acct.clone());
    }
    if let Some(exp) = acct.expires_at {
        if now_secs() < exp {
            return Ok(acct.clone());
        }
    }
    let Some(rt) = acct.refresh_token.as_deref() else {
        return Ok(acct.clone());
    };
    let client_id = effective_client_id(engine, None);
    let client = reqwest::blocking::Client::builder()
        .user_agent("CarbonClient/0.1.0")
        .timeout(Duration::from_secs(25))
        .build()?;
    let resp = client
        .post("https://login.microsoftonline.com/consumers/oauth2/v2.0/token")
        .form(&[
            ("client_id", client_id.as_str()),
            ("grant_type", "refresh_token"),
            ("refresh_token", rt),
            ("scope", SCOPE),
        ])
        .send()?;
    if !resp.status().is_success() {
        anyhow::bail!("Microsoft session expired — please sign in again from Accounts.");
    }
    let t: TokenResp = resp.json()?;
    let access = t.access_token.context("no refreshed access token")?;
    let next = exchange_ms_token(&client, &access, t.refresh_token.or_else(|| acct.refresh_token.clone()))?;
    let mut store = engine.load_accounts();
    store.upsert(next.clone(), true);
    engine.save_accounts(&store)?;
    Ok(next)
}
