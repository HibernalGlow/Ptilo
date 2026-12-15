//! 1:1 Rust port of CMP `org.ptilo.core.domain.workspace.WorkspaceModels` and
//! `WorkspaceStateStore` (multi-source data-driven Workspaces + per-workspace
//! session snapshots), persisted in SQLite and exposed through FRB/UniFFI.

use std::collections::BTreeMap;

use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OptionalExtension, params};
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};

pub const ID_PTILO: &str = "ptilo";
pub const ID_PAWCHIVE: &str = "pawchive";
pub const ID_DANBOORU: &str = "danbooru";
pub const ID_YANDERE: &str = "yandere";
pub const ID_BOORUFLOW: &str = "booruflow";
pub const ID_UNIFIED: &str = "unified";

pub const WORKSPACE_REGISTRY_METHODS: &[&str] = &[
    "workspace.list",
    "workspace.active",
    "workspace.switch",
    "workspace.upsert",
    "workspace.delete",
    "workspace.move",
    "workspace.toggle_pin",
    "workspace.remove_instance",
    "workspace.reset_presets",
    "workspace.set_category_order",
    "workspace.toggle_hidden_site",
    "workspace.session.get",
    "workspace.session.save",
];

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum FeatureId {
    Gallery,
    Detail,
    Search,
    TagExplorer,
    Collection,
    Download,
    History,
    PixivFollowing,
    PixivRanking,
    PixivNovel,
    BooruSiteManager,
    BooruPools,
}

impl FeatureId {
    pub fn all() -> Vec<Self> {
        vec![
            Self::Gallery,
            Self::Detail,
            Self::Search,
            Self::TagExplorer,
            Self::Collection,
            Self::Download,
            Self::History,
            Self::PixivFollowing,
            Self::PixivRanking,
            Self::PixivNovel,
            Self::BooruSiteManager,
            Self::BooruPools,
        ]
    }

    pub fn default_custom() -> Vec<Self> {
        vec![
            Self::Gallery,
            Self::Detail,
            Self::Search,
            Self::Collection,
            Self::Download,
            Self::History,
        ]
    }
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct ProviderBinding {
    pub provider_id: String,
    pub instance_id: String,
    #[serde(default = "default_true")]
    pub enabled: bool,
    #[serde(default)]
    pub options: BTreeMap<String, String>,
}

fn default_true() -> bool {
    true
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct WorkspaceNavigationConfig {
    #[serde(default)]
    pub visible_tab_names: Vec<String>,
    #[serde(default = "default_home_tab")]
    pub home_tab_name: String,
}

fn default_home_tab() -> String {
    "RECOMMEND".to_string()
}

impl Default for WorkspaceNavigationConfig {
    fn default() -> Self {
        Self {
            visible_tab_names: Vec::new(),
            home_tab_name: default_home_tab(),
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct WorkspacePreferences {
    #[serde(default = "default_gallery_scope")]
    pub default_gallery_scope: String,
    #[serde(default)]
    pub default_search_instance_id: Option<String>,
    #[serde(default)]
    pub accent_color_argb: i64,
}

fn default_gallery_scope() -> String {
    "ALL_ENABLED".to_string()
}

impl Default for WorkspacePreferences {
    fn default() -> Self {
        Self {
            default_gallery_scope: default_gallery_scope(),
            default_search_instance_id: None,
            accent_color_argb: 0,
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct WorkspaceDefinition {
    pub id: String,
    pub name: String,
    #[serde(default = "default_icon")]
    pub icon: String,
    #[serde(default)]
    pub subtitle: String,
    #[serde(default)]
    pub providers: Vec<ProviderBinding>,
    #[serde(default = "FeatureId::default_custom")]
    pub features: Vec<FeatureId>,
    #[serde(default)]
    pub navigation: WorkspaceNavigationConfig,
    #[serde(default)]
    pub preferences: WorkspacePreferences,
    #[serde(default)]
    pub built_in: bool,
    #[serde(default)]
    pub pinned: bool,
    #[serde(default)]
    pub last_used_at: i64,
}

fn default_icon() -> String {
    "PT".to_string()
}

impl WorkspaceDefinition {
    pub fn enabled_instance_ids(&self) -> Vec<String> {
        let mut seen = std::collections::HashSet::new();
        self.providers
            .iter()
            .filter(|p| p.enabled && !p.instance_id.trim().is_empty())
            .filter_map(|p| {
                let id = p.instance_id.trim().to_string();
                seen.insert(id.clone()).then_some(id)
            })
            .collect()
    }

    pub fn resolve_default_search_instance_id(&self) -> Option<String> {
        let enabled = self.enabled_instance_ids();
        if let Some(ref pref) = self.preferences.default_search_instance_id
            && enabled.iter().any(|id| id == pref)
        {
            return Some(pref.clone());
        }
        enabled.into_iter().next()
    }

    pub fn with_removed_instance(&self, instance_id: &str) -> Self {
        let mut next = self.clone();
        next.providers.retain(|p| p.instance_id != instance_id);
        let preferred = next
            .preferences
            .default_search_instance_id
            .as_deref()
            .filter(|id| *id != instance_id)
            .map(ToOwned::to_owned)
            .or_else(|| next.enabled_instance_ids().into_iter().next());
        next.preferences.default_search_instance_id = preferred;
        next
    }

    pub fn normalize(mut self) -> Self {
        self.name = self.name.trim().to_string();
        let trimmed_icon = self.icon.trim().to_string();
        self.icon = if trimmed_icon.is_empty() {
            self.name.chars().take(2).collect::<String>().to_uppercase()
        } else {
            trimmed_icon
                .chars()
                .take(2)
                .collect::<String>()
                .to_uppercase()
        };
        if self.features.is_empty() {
            self.features = FeatureId::default_custom();
        }
        if self.preferences.default_search_instance_id.is_none() {
            self.preferences.default_search_instance_id = self.resolve_default_search_instance_id();
        }
        self
    }
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase")]
pub struct WorkspaceSettings {
    pub active_workspace_id: String,
    pub workspaces: Vec<WorkspaceDefinition>,
    #[serde(default)]
    pub category_order: Vec<String>,
    #[serde(default)]
    pub hidden_site_keys: Vec<String>,
}

impl WorkspaceSettings {
    pub fn defaults() -> Self {
        Self {
            active_workspace_id: ID_PTILO.to_string(),
            workspaces: default_preset_workspaces(),
            category_order: Vec::new(),
            hidden_site_keys: Vec::new(),
        }
    }

    pub fn active_workspace(&self) -> WorkspaceDefinition {
        self.workspaces
            .iter()
            .find(|w| w.id == self.active_workspace_id)
            .or_else(|| self.workspaces.first())
            .cloned()
            .unwrap_or_else(ptilo_preset_workspace)
    }

    /// 1:1 with CMP `WorkspaceSettings.orderedWorkspaces()`:
    /// pinned DESC -> active DESC -> lastUsedAt DESC.
    pub fn ordered_workspaces(&self) -> Vec<WorkspaceDefinition> {
        let mut list = self.workspaces.clone();
        let active_id = self.active_workspace_id.as_str();
        list.sort_by(|a, b| {
            b.pinned
                .cmp(&a.pinned)
                .then_with(|| (b.id == active_id).cmp(&(a.id == active_id)))
                .then_with(|| b.last_used_at.cmp(&a.last_used_at))
        });
        list
    }

    pub fn switch_to(&mut self, workspace_id: &str, now_ms: i64) -> bool {
        if let Some(ws) = self.workspaces.iter_mut().find(|w| w.id == workspace_id) {
            ws.last_used_at = now_ms;
            self.active_workspace_id = workspace_id.to_string();
            true
        } else {
            false
        }
    }

    pub fn upsert(&mut self, def: WorkspaceDefinition) {
        let normalized = def.normalize();
        if let Some(existing) = self.workspaces.iter_mut().find(|w| w.id == normalized.id) {
            *existing = normalized;
        } else {
            self.workspaces.push(normalized);
        }
    }

    pub fn delete(&mut self, workspace_id: &str) -> bool {
        if self.workspaces.len() <= 1 {
            return false;
        }
        let before = self.workspaces.len();
        self.workspaces.retain(|w| w.id != workspace_id);
        if self.workspaces.len() == before {
            return false;
        }
        if self.active_workspace_id == workspace_id
            && let Some(first) = self.workspaces.first()
        {
            self.active_workspace_id = first.id.clone();
        }
        true
    }

    pub fn move_workspace(&mut self, from_index: usize, to_index: usize) -> bool {
        let len = self.workspaces.len();
        if from_index >= len || to_index >= len || from_index == to_index {
            return false;
        }
        let item = self.workspaces.remove(from_index);
        self.workspaces.insert(to_index, item);
        true
    }

    pub fn toggle_pin(&mut self, workspace_id: &str) -> bool {
        if let Some(ws) = self.workspaces.iter_mut().find(|w| w.id == workspace_id) {
            ws.pinned = !ws.pinned;
            true
        } else {
            false
        }
    }

    pub fn remove_instance_everywhere(&mut self, instance_id: &str) {
        for ws in &mut self.workspaces {
            *ws = ws.with_removed_instance(instance_id);
        }
    }

    pub fn set_category_order(&mut self, order: Vec<String>) {
        let mut seen = std::collections::HashSet::new();
        self.category_order = order
            .into_iter()
            .map(|s| s.trim().to_lowercase())
            .filter(|s| !s.is_empty() && seen.insert(s.clone()))
            .collect();
    }

    pub fn toggle_hidden_site(&mut self, site_key: &str, hidden: Option<bool>) -> bool {
        let normalized = site_key.trim().to_lowercase();
        if normalized.is_empty() {
            return false;
        }
        let currently_hidden = self.hidden_site_keys.iter().any(|k| k == &normalized);
        let target_hidden = hidden.unwrap_or(!currently_hidden);
        if target_hidden {
            if !currently_hidden {
                self.hidden_site_keys.push(normalized);
                return true;
            }
            false
        } else {
            let before = self.hidden_site_keys.len();
            self.hidden_site_keys.retain(|k| k != &normalized);
            self.hidden_site_keys.len() != before
        }
    }

    pub fn to_response_json(&self) -> Value {
        let active = self.active_workspace();
        let ordered = self.ordered_workspaces();
        json!({
            "activeWorkspaceId": self.active_workspace_id,
            "activeWorkspace": active,
            "enabledInstanceIds": active.enabled_instance_ids(),
            "defaultSearchInstanceId": active.resolve_default_search_instance_id(),
            "workspaces": self.workspaces,
            "orderedWorkspaces": ordered,
            "categoryOrder": self.category_order,
            "hiddenSiteKeys": self.hidden_site_keys,
        })
    }
}

pub fn ptilo_preset_workspace() -> WorkspaceDefinition {
    WorkspaceDefinition {
        id: ID_PTILO.into(),
        name: "Pixiv".into(),
        icon: "PX".into(),
        subtitle: "Pixiv 独立空间".into(),
        providers: vec![ProviderBinding {
            provider_id: "pixiv".into(),
            instance_id: "pixiv".into(),
            enabled: true,
            options: BTreeMap::new(),
        }],
        features: vec![
            FeatureId::Gallery,
            FeatureId::Detail,
            FeatureId::Search,
            FeatureId::TagExplorer,
            FeatureId::Collection,
            FeatureId::Download,
            FeatureId::History,
            FeatureId::PixivFollowing,
            FeatureId::PixivRanking,
            FeatureId::PixivNovel,
        ],
        navigation: WorkspaceNavigationConfig {
            visible_tab_names: Vec::new(),
            home_tab_name: "RECOMMEND".into(),
        },
        preferences: WorkspacePreferences {
            default_gallery_scope: "SINGLE".into(),
            default_search_instance_id: Some("pixiv".into()),
            accent_color_argb: 0,
        },
        built_in: true,
        pinned: true,
        last_used_at: 0,
    }
}

fn default_booru_bindings() -> Vec<ProviderBinding> {
    let entries = [
        ("moebooru", "booru.yandere"),
        ("moebooru", "booru.konachan"),
        ("moebooru", "booru.konachan_com"),
        ("danbooru_v2", "booru.danbooru"),
        ("danbooru_v2", "booru.aibooru"),
        ("gelbooru_dapi", "booru.gelbooru"),
        ("wallhaven", "booru.wallhaven"),
        ("anime_pictures", "booru.anime_pictures"),
    ];
    entries
        .into_iter()
        .map(|(provider_id, instance_id)| ProviderBinding {
            provider_id: provider_id.into(),
            instance_id: instance_id.into(),
            enabled: true,
            options: BTreeMap::new(),
        })
        .collect()
}

pub fn booruflow_preset_workspace() -> WorkspaceDefinition {
    let bindings = default_booru_bindings();
    let first_id = bindings.first().map(|b| b.instance_id.clone());
    WorkspaceDefinition {
        id: ID_BOORUFLOW.into(),
        name: "BooruFlow".into(),
        icon: "BF".into(),
        subtitle: "Booru 多图源空间".into(),
        providers: bindings,
        features: vec![
            FeatureId::Gallery,
            FeatureId::Detail,
            FeatureId::Search,
            FeatureId::TagExplorer,
            FeatureId::Collection,
            FeatureId::Download,
            FeatureId::History,
            FeatureId::BooruSiteManager,
            FeatureId::BooruPools,
        ],
        navigation: WorkspaceNavigationConfig {
            visible_tab_names: Vec::new(),
            home_tab_name: "DISCOVER".into(),
        },
        preferences: WorkspacePreferences {
            default_gallery_scope: "ALL_ENABLED".into(),
            default_search_instance_id: first_id,
            accent_color_argb: 0,
        },
        built_in: false,
        pinned: false,
        last_used_at: 0,
    }
}

pub fn unified_preset_workspace() -> WorkspaceDefinition {
    let mut providers = vec![ProviderBinding {
        provider_id: "pixiv".into(),
        instance_id: "pixiv".into(),
        enabled: true,
        options: BTreeMap::new(),
    }];
    providers.extend(default_booru_bindings());
    WorkspaceDefinition {
        id: ID_UNIFIED.into(),
        name: "Unified".into(),
        icon: "UN".into(),
        subtitle: "Pixiv + Booru 混合空间".into(),
        providers,
        features: FeatureId::all(),
        navigation: WorkspaceNavigationConfig {
            visible_tab_names: Vec::new(),
            home_tab_name: "DISCOVER".into(),
        },
        preferences: WorkspacePreferences {
            default_gallery_scope: "ALL_ENABLED".into(),
            default_search_instance_id: Some("pixiv".into()),
            accent_color_argb: 0,
        },
        built_in: false,
        pinned: false,
        last_used_at: 0,
    }
}

pub fn pawchive_preset_workspace() -> WorkspaceDefinition {
    WorkspaceDefinition {
        id: ID_PAWCHIVE.into(),
        name: "Pawchive".into(),
        icon: "PW".into(),
        subtitle: "创作者归档 · Fanbox / Patreon".into(),
        providers: vec![ProviderBinding {
            provider_id: "pawchive".into(),
            instance_id: "pawchive".into(),
            enabled: true,
            options: BTreeMap::new(),
        }],
        features: vec![
            FeatureId::Gallery,
            FeatureId::Detail,
            FeatureId::Search,
            FeatureId::Collection,
            FeatureId::Download,
            FeatureId::History,
            FeatureId::PixivFollowing,
        ],
        navigation: WorkspaceNavigationConfig {
            visible_tab_names: Vec::new(),
            home_tab_name: "SEARCH".into(),
        },
        preferences: WorkspacePreferences {
            default_gallery_scope: "SINGLE".into(),
            default_search_instance_id: Some("pawchive".into()),
            accent_color_argb: 0xFFC05621,
        },
        built_in: true,
        pinned: false,
        last_used_at: 0,
    }
}

pub fn danbooru_preset_workspace() -> WorkspaceDefinition {
    WorkspaceDefinition {
        id: ID_DANBOORU.into(),
        name: "Danbooru".into(),
        icon: "DB".into(),
        subtitle: "高精度标签 · Booru 原型".into(),
        providers: vec![ProviderBinding {
            provider_id: "danbooru_v2".into(),
            instance_id: "booru.danbooru".into(),
            enabled: true,
            options: BTreeMap::new(),
        }],
        features: vec![
            FeatureId::Gallery,
            FeatureId::Detail,
            FeatureId::Search,
            FeatureId::TagExplorer,
            FeatureId::Collection,
            FeatureId::Download,
            FeatureId::History,
            FeatureId::BooruSiteManager,
            FeatureId::BooruPools,
        ],
        navigation: WorkspaceNavigationConfig {
            visible_tab_names: Vec::new(),
            home_tab_name: "SEARCH".into(),
        },
        preferences: WorkspacePreferences {
            default_gallery_scope: "SINGLE".into(),
            default_search_instance_id: Some("booru.danbooru".into()),
            accent_color_argb: 0xFF2B6CB0,
        },
        built_in: true,
        pinned: false,
        last_used_at: 0,
    }
}

pub fn yandere_preset_workspace() -> WorkspaceDefinition {
    WorkspaceDefinition {
        id: ID_YANDERE.into(),
        name: "Yande.re".into(),
        icon: "YD".into(),
        subtitle: "高清原图 · Booru 原型".into(),
        providers: vec![ProviderBinding {
            provider_id: "moebooru".into(),
            instance_id: "booru.yandere".into(),
            enabled: true,
            options: BTreeMap::new(),
        }],
        features: vec![
            FeatureId::Gallery,
            FeatureId::Detail,
            FeatureId::Search,
            FeatureId::TagExplorer,
            FeatureId::Collection,
            FeatureId::Download,
            FeatureId::History,
            FeatureId::BooruSiteManager,
            FeatureId::BooruPools,
        ],
        navigation: WorkspaceNavigationConfig {
            visible_tab_names: Vec::new(),
            home_tab_name: "SEARCH".into(),
        },
        preferences: WorkspacePreferences {
            default_gallery_scope: "SINGLE".into(),
            default_search_instance_id: Some("booru.yandere".into()),
            accent_color_argb: 0xFFB83254,
        },
        built_in: true,
        pinned: false,
        last_used_at: 0,
    }
}

pub fn default_preset_workspaces() -> Vec<WorkspaceDefinition> {
    vec![
        ptilo_preset_workspace(),
        pawchive_preset_workspace(),
        danbooru_preset_workspace(),
        yandere_preset_workspace(),
    ]
}

fn load_settings(conn: &Connection) -> Result<WorkspaceSettings, PtiloError> {
    let raw: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = '__workspaces__';",
            [],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    if let Some(s) = raw
        && let Ok(mut parsed) = serde_json::from_str::<WorkspaceSettings>(&s)
        && !parsed.workspaces.is_empty()
    {
        for ws in &mut parsed.workspaces {
            if ws.id == ID_PTILO && ws.name.trim().eq_ignore_ascii_case("ptilo") {
                ws.name = "Pixiv".into();
                if ws.icon.trim().eq_ignore_ascii_case("pt") {
                    ws.icon = "PX".into();
                }
            }
            if ws.id == ID_BOORUFLOW || ws.id == ID_UNIFIED {
                ws.built_in = false;
            }
            *ws = ws.clone().normalize();
        }
        return Ok(parsed);
    }
    Ok(WorkspaceSettings::defaults())
}

fn save_settings(
    conn: &Connection,
    settings: &WorkspaceSettings,
    now_ms: i64,
) -> Result<(), PtiloError> {
    let encoded = serde_json::to_string(settings).map_err(|e| PtiloError::Internal {
        message: e.to_string(),
    })?;
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES ('__workspaces__', ?1, ?2);",
        params![encoded, now_ms],
    )
    .map_err(sql_err)?;
    Ok(())
}

fn load_session_snapshot(conn: &Connection, workspace_id: &str) -> Result<Value, PtiloError> {
    let key = format!("__workspace_session__:{workspace_id}");
    let raw: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = ?1;",
            params![key],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    if let Some(s) = raw
        && let Ok(val) = serde_json::from_str::<Value>(&s)
    {
        return Ok(val);
    }
    Ok(json!({ "workspaceId": workspace_id }))
}

fn save_session_snapshot(
    conn: &Connection,
    workspace_id: &str,
    snapshot: &Value,
    now_ms: i64,
) -> Result<(), PtiloError> {
    let key = format!("__workspace_session__:{workspace_id}");
    let encoded = serde_json::to_string(snapshot).map_err(|e| PtiloError::Internal {
        message: e.to_string(),
    })?;
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES (?1, ?2, ?3);",
        params![key, encoded, now_ms],
    )
    .map_err(sql_err)?;
    Ok(())
}

pub fn try_dispatch_workspace_registry(
    conn: &Connection,
    method: &str,
    params: &Value,
    now_ms: i64,
) -> Result<Option<Value>, PtiloError> {
    if !WORKSPACE_REGISTRY_METHODS.contains(&method) {
        return Ok(None);
    }
    let out =
        match method {
            "workspace.list" => load_settings(conn)?.to_response_json(),
            "workspace.active" => {
                let settings = load_settings(conn)?;
                let active = settings.active_workspace();
                json!({
                    "activeWorkspaceId": settings.active_workspace_id,
                    "workspace": active,
                    "enabledInstanceIds": active.enabled_instance_ids(),
                    "defaultSearchInstanceId": active.resolve_default_search_instance_id(),
                })
            }
            "workspace.switch" => {
                let id = params
                    .get("workspaceId")
                    .and_then(Value::as_str)
                    .unwrap_or("");
                let mut settings = load_settings(conn)?;
                if settings.switch_to(id, now_ms) {
                    save_settings(conn, &settings, now_ms)?;
                }
                settings.to_response_json()
            }
            "workspace.upsert" => {
                let raw = params.get("workspace").cloned().ok_or_else(|| {
                    PtiloError::InvalidArgument {
                        message: "missing workspace object".into(),
                    }
                })?;
                let def: WorkspaceDefinition =
                    serde_json::from_value(raw).map_err(|e| PtiloError::InvalidArgument {
                        message: format!("invalid workspace definition: {e}"),
                    })?;
                if def.id.trim().is_empty() {
                    return Err(PtiloError::InvalidArgument {
                        message: "workspace.id cannot be empty".into(),
                    });
                }
                let mut settings = load_settings(conn)?;
                settings.upsert(def);
                save_settings(conn, &settings, now_ms)?;
                settings.to_response_json()
            }
            "workspace.delete" => {
                let id = params
                    .get("workspaceId")
                    .and_then(Value::as_str)
                    .unwrap_or("");
                let mut settings = load_settings(conn)?;
                if settings.delete(id) {
                    save_settings(conn, &settings, now_ms)?;
                }
                settings.to_response_json()
            }
            "workspace.move" => {
                let from = params.get("fromIndex").and_then(Value::as_u64).unwrap_or(0) as usize;
                let to = params.get("toIndex").and_then(Value::as_u64).unwrap_or(0) as usize;
                let mut settings = load_settings(conn)?;
                if settings.move_workspace(from, to) {
                    save_settings(conn, &settings, now_ms)?;
                }
                settings.to_response_json()
            }
            "workspace.toggle_pin" => {
                let id = params
                    .get("workspaceId")
                    .and_then(Value::as_str)
                    .unwrap_or("");
                let mut settings = load_settings(conn)?;
                if settings.toggle_pin(id) {
                    save_settings(conn, &settings, now_ms)?;
                }
                settings.to_response_json()
            }
            "workspace.remove_instance" => {
                let instance_id = params
                    .get("instanceId")
                    .and_then(Value::as_str)
                    .unwrap_or("");
                let mut settings = load_settings(conn)?;
                if !instance_id.trim().is_empty() {
                    settings.remove_instance_everywhere(instance_id.trim());
                    save_settings(conn, &settings, now_ms)?;
                }
                settings.to_response_json()
            }
            "workspace.reset_presets" => {
                let mut settings = load_settings(conn)?;
                for preset in default_preset_workspaces() {
                    settings.upsert(preset);
                }
                save_settings(conn, &settings, now_ms)?;
                settings.to_response_json()
            }
            "workspace.set_category_order" => {
                let order = params
                    .get("categoryOrder")
                    .and_then(Value::as_array)
                    .map(|arr| {
                        arr.iter()
                            .filter_map(Value::as_str)
                            .map(ToOwned::to_owned)
                            .collect::<Vec<_>>()
                    })
                    .unwrap_or_default();
                let mut settings = load_settings(conn)?;
                settings.set_category_order(order);
                save_settings(conn, &settings, now_ms)?;
                settings.to_response_json()
            }
            "workspace.toggle_hidden_site" => {
                let site_key = params
                    .get("siteKey")
                    .and_then(Value::as_str)
                    .unwrap_or("");
                let hidden = params.get("hidden").and_then(Value::as_bool);
                let mut settings = load_settings(conn)?;
                if settings.toggle_hidden_site(site_key, hidden) {
                    save_settings(conn, &settings, now_ms)?;
                }
                settings.to_response_json()
            }
            "workspace.session.get" => {
                let id = params
                    .get("workspaceId")
                    .and_then(Value::as_str)
                    .filter(|s| !s.trim().is_empty())
                    .unwrap_or(ID_PTILO);
                load_session_snapshot(conn, id)?
            }
            "workspace.session.save" => {
                let id = params
                    .get("workspaceId")
                    .and_then(Value::as_str)
                    .filter(|s| !s.trim().is_empty())
                    .ok_or_else(|| PtiloError::InvalidArgument {
                        message: "missing workspaceId".into(),
                    })?;
                let snapshot = params.get("snapshot").cloned().unwrap_or_else(|| json!({}));
                save_session_snapshot(conn, id, &snapshot, now_ms)?;
                json!({ "workspaceId": id, "saved": true, "snapshot": snapshot })
            }
            _ => unreachable!(),
        };
    Ok(Some(json!({ "ok": true, "data": out })))
}

fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn mem_conn() -> Connection {
        let conn = Connection::open_in_memory().unwrap();
        conn.execute_batch(
            "CREATE TABLE ptilo_settings_kv (key TEXT PRIMARY KEY, value TEXT NOT NULL, updatedAt INTEGER NOT NULL DEFAULT 0);",
        )
        .unwrap();
        conn
    }

    #[test]
    fn cmp_workspace_registry_full_lifecycle_works() {
        let conn = mem_conn();
        let listed = try_dispatch_workspace_registry(&conn, "workspace.list", &json!({}), 100)
            .unwrap()
            .unwrap()["data"]
            .clone();
        assert_eq!(listed["activeWorkspaceId"], "ptilo");
        assert_eq!(listed["workspaces"].as_array().unwrap().len(), 4);
        assert_eq!(
            listed["activeWorkspace"]["features"]
                .as_array()
                .unwrap()
                .len(),
            10
        );

        // Create custom workspace
        let upserted = try_dispatch_workspace_registry(
            &conn,
            "workspace.upsert",
            &json!({
                "workspace": {
                    "id": "ws_custom_1",
                    "name": "壁纸精选",
                    "icon": "WP",
                    "subtitle": "Wallhaven + Danbooru",
                    "providers": [
                        { "providerId": "wallhaven", "instanceId": "booru.wallhaven", "enabled": true },
                        { "providerId": "danbooru_v2", "instanceId": "booru.danbooru", "enabled": true }
                    ]
                }
            }),
            200,
        )
        .unwrap()
        .unwrap()["data"]
            .clone();
        assert_eq!(upserted["workspaces"].as_array().unwrap().len(), 5);

        // Switch & pin & move
        let switched = try_dispatch_workspace_registry(
            &conn,
            "workspace.switch",
            &json!({ "workspaceId": "ws_custom_1" }),
            300,
        )
        .unwrap()
        .unwrap()["data"]
            .clone();
        assert_eq!(switched["activeWorkspaceId"], "ws_custom_1");
        assert_eq!(switched["defaultSearchInstanceId"], "booru.wallhaven");

        let pinned = try_dispatch_workspace_registry(
            &conn,
            "workspace.toggle_pin",
            &json!({ "workspaceId": "ws_custom_1" }),
            400,
        )
        .unwrap()
        .unwrap()["data"]
            .clone();
        assert_eq!(pinned["orderedWorkspaces"][0]["id"], "ws_custom_1");

        let moved = try_dispatch_workspace_registry(
            &conn,
            "workspace.move",
            &json!({ "fromIndex": 4, "toIndex": 1 }),
            500,
        )
        .unwrap()
        .unwrap()["data"]
            .clone();
        assert_eq!(moved["workspaces"][1]["id"], "ws_custom_1");

        // Remove provider instance everywhere repairs defaultSearchInstanceId
        let repaired = try_dispatch_workspace_registry(
            &conn,
            "workspace.remove_instance",
            &json!({ "instanceId": "booru.wallhaven" }),
            600,
        )
        .unwrap()
        .unwrap()["data"]
            .clone();
        assert_eq!(repaired["defaultSearchInstanceId"], "booru.danbooru");

        // Session snapshot roundtrip
        try_dispatch_workspace_registry(
            &conn,
            "workspace.session.save",
            &json!({
                "workspaceId": "ws_custom_1",
                "snapshot": { "activeTab": "discover", "searchQuery": "landscape" }
            }),
            700,
        )
        .unwrap();
        let sess = try_dispatch_workspace_registry(
            &conn,
            "workspace.session.get",
            &json!({ "workspaceId": "ws_custom_1" }),
            800,
        )
        .unwrap()
        .unwrap()["data"]
            .clone();
        assert_eq!(sess["activeTab"], "discover");
        assert_eq!(sess["searchQuery"], "landscape");

        // Delete active custom workspace falls back cleanly
        let deleted = try_dispatch_workspace_registry(
            &conn,
            "workspace.delete",
            &json!({ "workspaceId": "ws_custom_1" }),
            900,
        )
        .unwrap()
        .unwrap()["data"]
            .clone();
        assert_eq!(deleted["workspaces"].as_array().unwrap().len(), 4);
        assert_eq!(deleted["activeWorkspaceId"], "ptilo");
    }

    #[test]
    fn legacy_ptilo_name_migrates_and_category_order_and_hidden_sites_persist() {
        let conn = mem_conn();
        let legacy = json!({
            "activeWorkspaceId": "ptilo",
            "workspaces": [
                {
                    "id": "ptilo",
                    "name": "Ptilo",
                    "icon": "PT",
                    "builtIn": true,
                    "pinned": true,
                    "providers": [{ "providerId": "pixiv", "instanceId": "pixiv", "enabled": true }]
                },
                {
                    "id": "booruflow",
                    "name": "BooruFlow",
                    "icon": "BF",
                    "builtIn": true,
                    "providers": [
                        { "providerId": "danbooru_v2", "instanceId": "booru.danbooru", "enabled": true },
                        { "providerId": "moebooru", "instanceId": "booru.yandere", "enabled": true }
                    ]
                },
                {
                    "id": "unified",
                    "name": "Unified",
                    "icon": "UN",
                    "builtIn": true,
                    "providers": [
                        { "providerId": "pixiv", "instanceId": "pixiv", "enabled": true },
                        { "providerId": "danbooru_v2", "instanceId": "booru.danbooru", "enabled": true }
                    ]
                }
            ]
        });
        conn.execute(
            "INSERT INTO ptilo_settings_kv (key, value, updatedAt) VALUES ('__workspaces__', ?1, 1);",
            params![legacy.to_string()],
        )
        .unwrap();

        let listed = try_dispatch_workspace_registry(&conn, "workspace.list", &json!({}), 100)
            .unwrap()
            .unwrap()["data"]
            .clone();
        assert_eq!(listed["activeWorkspace"]["name"], "Pixiv");
        assert_eq!(listed["activeWorkspace"]["icon"], "PX");
        let list = listed["workspaces"].as_array().unwrap();
        assert_eq!(list[1]["builtIn"], false);
        assert_eq!(list[2]["builtIn"], false);

        // Delete both legacy aggregated workspaces
        try_dispatch_workspace_registry(&conn, "workspace.delete", &json!({ "workspaceId": "booruflow" }), 200).unwrap();
        let after_del = try_dispatch_workspace_registry(&conn, "workspace.delete", &json!({ "workspaceId": "unified" }), 300)
            .unwrap()
            .unwrap()["data"]
            .clone();
        assert_eq!(after_del["workspaces"].as_array().unwrap().len(), 1);

        // Category order + hidden sites roundtrip
        let ordered = try_dispatch_workspace_registry(
            &conn,
            "workspace.set_category_order",
            &json!({ "categoryOrder": ["social", "booru", "pixiv"] }),
            400,
        )
        .unwrap()
        .unwrap()["data"]
            .clone();
        assert_eq!(ordered["categoryOrder"], json!(["social", "booru", "pixiv"]));

        let hidden = try_dispatch_workspace_registry(
            &conn,
            "workspace.toggle_hidden_site",
            &json!({ "siteKey": "wallhaven" }),
            500,
        )
        .unwrap()
        .unwrap()["data"]
            .clone();
        assert_eq!(hidden["hiddenSiteKeys"], json!(["wallhaven"]));

        let unhidden = try_dispatch_workspace_registry(
            &conn,
            "workspace.toggle_hidden_site",
            &json!({ "siteKey": "wallhaven" }),
            600,
        )
        .unwrap()
        .unwrap()["data"]
            .clone();
        assert_eq!(unhidden["hiddenSiteKeys"], json!([]));
    }
}
