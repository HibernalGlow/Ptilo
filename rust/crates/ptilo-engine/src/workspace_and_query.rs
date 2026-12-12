use ptilo_contracts::PtiloError;
use rusqlite::{Connection, OptionalExtension, params};
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};

/// 1. BooruFlow 8 Preset Sites & Runtime Query Expression AST Planner (Ptilo `6605ab5cb`)
/// 2. Data-Driven Workspace / Provider Registry (Ptilo `5104007a9`)
/// 3. Special-Panel Detail Return & Keep-Alive Navigation Reducer (Ptilo `23412a3f5` + `825b4ec08`)

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(tag = "kind", rename_all = "snake_case")]
pub enum QueryExpr {
    Tag { name: String },
    Not { expr: Box<QueryExpr> },
    And { children: Vec<QueryExpr> },
    Or { children: Vec<QueryExpr> },
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SearchCapabilitySpec {
    #[serde(default = "default_true")]
    pub supports_exclude: bool,
    #[serde(default)]
    pub supports_or: bool,
    pub max_tags: Option<usize>,
    #[serde(default)]
    pub free_metatag_prefixes: Vec<String>,
    pub limit_reason: Option<String>,
}

fn default_true() -> bool {
    true
}

impl Default for SearchCapabilitySpec {
    fn default() -> Self {
        Self {
            supports_exclude: true,
            supports_or: false,
            max_tags: None,
            free_metatag_prefixes: Vec::new(),
            limit_reason: None,
        }
    }
}

pub fn parse_query_expression(raw: &str) -> Option<QueryExpr> {
    let tokens: Vec<&str> = raw.split_whitespace().filter(|t| !t.is_empty()).collect();
    if tokens.is_empty() {
        return None;
    }

    let mut and_clauses: Vec<QueryExpr> = Vec::new();
    let mut i = 0;
    while i < tokens.len() {
        if tokens[i].eq_ignore_ascii_case("OR") {
            i += 1;
            continue;
        }
        let current = parse_atom(tokens[i]);
        if i + 2 < tokens.len() && tokens[i + 1].eq_ignore_ascii_case("OR") {
            let mut or_group = vec![current];
            let mut cursor = i;
            while cursor + 2 < tokens.len() && tokens[cursor + 1].eq_ignore_ascii_case("OR") {
                or_group.push(parse_atom(tokens[cursor + 2]));
                cursor += 2;
            }
            and_clauses.push(QueryExpr::Or { children: or_group });
            i = cursor + 1;
        } else {
            and_clauses.push(current);
            i += 1;
        }
    }

    let mut tilde_items = Vec::new();
    let mut normal = Vec::new();
    for clause in and_clauses {
        if let QueryExpr::Tag { ref name } = clause
            && let Some(stripped) = name.strip_prefix('~')
            && !stripped.is_empty()
        {
            tilde_items.push(QueryExpr::Tag {
                name: stripped.to_string(),
            });
        } else {
            normal.push(clause);
        }
    }
    match tilde_items.len() {
        0 => {}
        1 => normal.push(tilde_items.remove(0)),
        _ => normal.push(QueryExpr::Or {
            children: tilde_items,
        }),
    }

    match normal.len() {
        0 => None,
        1 => Some(normal.remove(0)),
        _ => Some(QueryExpr::And { children: normal }),
    }
}

fn parse_atom(token: &str) -> QueryExpr {
    if let Some(rest) = token.strip_prefix('-')
        && !rest.is_empty()
    {
        return QueryExpr::Not {
            expr: Box::new(QueryExpr::Tag {
                name: rest.to_string(),
            }),
        };
    }
    QueryExpr::Tag {
        name: token.to_string(),
    }
}

pub fn plan_query_execution(raw: &str, cap: &SearchCapabilitySpec) -> Value {
    let Some(expr) = parse_query_expression(raw) else {
        return json!({
            "remoteQuery": "",
            "localExpression": Value::Null,
            "warnings": [],
            "truncatedTagCount": 0,
            "appliedLocalFilter": false,
        });
    };

    let clauses = match expr {
        QueryExpr::And { children } => children,
        other => vec![other],
    };

    let mut remote = Vec::new();
    let mut local = Vec::new();
    let mut warnings: Vec<String> = Vec::new();

    for clause in clauses {
        match clause {
            QueryExpr::Not { .. } if !cap.supports_exclude => {
                local.push(clause);
                push_unique(
                    &mut warnings,
                    "当前图源不支持排除语法，已转为本地后置过滤".into(),
                );
            }
            QueryExpr::Or { .. } if !cap.supports_or => {
                local.push(clause);
                push_unique(
                    &mut warnings,
                    "当前图源不支持 OR 组合语法，已转为本地后置过滤".into(),
                );
            }
            other => remote.push(other),
        }
    }

    let mut truncated_count = 0usize;
    let mut final_remote = Vec::new();
    if let Some(max_tags) = cap.max_tags
        && max_tags > 0
    {
        remote.sort_by_key(|c| {
            if token_cost(c, &cap.free_metatag_prefixes) == 0 {
                -1
            } else {
                match c {
                    QueryExpr::Tag { .. } => 0,
                    QueryExpr::Or { .. } => 1,
                    QueryExpr::Not { .. } => 2,
                    QueryExpr::And { .. } => 0,
                }
            }
        });
        let mut used = 0usize;
        let mut dropped = Vec::new();
        for clause in remote {
            let cost = token_cost(&clause, &cap.free_metatag_prefixes);
            if used + cost <= max_tags {
                final_remote.push(clause);
                used += cost;
            } else {
                dropped.push(render_clause(&clause));
                local.push(clause);
                truncated_count += cost;
            }
        }
        if truncated_count > 0 {
            let prefix = cap
                .limit_reason
                .as_deref()
                .filter(|s| !s.trim().is_empty())
                .map(ToOwned::to_owned)
                .unwrap_or_else(|| format!("当前图源单次最多支持 {max_tags} 个查询标签"));
            push_unique(
                &mut warnings,
                format!("{prefix}；已将 {} 转为本地后置过滤", dropped.join(" ")),
            );
        }
    } else {
        final_remote = remote;
    }

    let remote_query = final_remote
        .iter()
        .map(render_clause)
        .collect::<Vec<_>>()
        .join(" ")
        .trim()
        .to_string();
    let local_expr = match local.len() {
        0 => None,
        1 => Some(local.remove(0)),
        _ => Some(QueryExpr::And { children: local }),
    };

    json!({
        "remoteQuery": remote_query,
        "localExpression": local_expr,
        "warnings": warnings,
        "truncatedTagCount": truncated_count,
        "appliedLocalFilter": local_expr.is_some(),
    })
}

pub fn evaluate_query_expr(expr: &QueryExpr, artwork: &Value) -> bool {
    match expr {
        QueryExpr::Tag { name } => matches_tag_token(name, artwork),
        QueryExpr::Not { expr } => !evaluate_query_expr(expr, artwork),
        QueryExpr::And { children } => children.iter().all(|c| evaluate_query_expr(c, artwork)),
        QueryExpr::Or { children } => children.iter().any(|c| evaluate_query_expr(c, artwork)),
    }
}

fn matches_tag_token(raw_token: &str, artwork: &Value) -> bool {
    let token = raw_token.trim().to_lowercase();
    if token.is_empty() {
        return true;
    }
    if let Some(target) = token.strip_prefix("rating:") {
        let rating = artwork
            .get("rating")
            .and_then(Value::as_str)
            .unwrap_or("")
            .to_lowercase();
        return rating == target || rating.starts_with(target);
    }
    if let Some(cmp_expr) = token.strip_prefix("score:") {
        let score = artwork.get("score").and_then(Value::as_i64).unwrap_or(0);
        return matches_numeric_cmp(cmp_expr, score);
    }
    if let Some(artist) = token.strip_prefix("artist:") {
        let author = artwork
            .get("authorName")
            .and_then(Value::as_str)
            .unwrap_or("")
            .to_lowercase();
        if author == artist {
            return true;
        }
    }
    let norm_space = token.replace('_', " ");
    let norm_under = token.replace(' ', "_");
    if let Some(tags) = artwork.get("tags").and_then(Value::as_array) {
        for t in tags {
            if let Some(s) = t.as_str() {
                let n = s.to_lowercase();
                if n == token || n == norm_space || n == norm_under {
                    return true;
                }
            } else if let Some(obj) = t.as_object() {
                for key in ["name", "translatedName"] {
                    if let Some(s) = obj.get(key).and_then(Value::as_str) {
                        let n = s.to_lowercase();
                        if n == token || n == norm_space || n == norm_under {
                            return true;
                        }
                    }
                }
            }
        }
    }
    artwork
        .get("title")
        .and_then(Value::as_str)
        .is_some_and(|t| t.to_lowercase().contains(&norm_space))
}

fn matches_numeric_cmp(expr: &str, actual: i64) -> bool {
    if let Some(v) = expr.strip_prefix(">=").and_then(|s| s.parse::<i64>().ok()) {
        actual >= v
    } else if let Some(v) = expr.strip_prefix("<=").and_then(|s| s.parse::<i64>().ok()) {
        actual <= v
    } else if let Some(v) = expr.strip_prefix('>').and_then(|s| s.parse::<i64>().ok()) {
        actual > v
    } else if let Some(v) = expr.strip_prefix('<').and_then(|s| s.parse::<i64>().ok()) {
        actual < v
    } else if let Ok(v) = expr.parse::<i64>() {
        actual == v
    } else {
        true
    }
}

fn token_cost(expr: &QueryExpr, free_prefixes: &[String]) -> usize {
    match expr {
        QueryExpr::Tag { name } => {
            let lower = name.trim().to_lowercase();
            if free_prefixes
                .iter()
                .any(|p| lower.starts_with(&p.to_lowercase()))
            {
                0
            } else {
                1
            }
        }
        QueryExpr::Not { expr } => token_cost(expr, free_prefixes),
        QueryExpr::And { children } | QueryExpr::Or { children } => {
            children.iter().map(|c| token_cost(c, free_prefixes)).sum()
        }
    }
}

fn render_clause(expr: &QueryExpr) -> String {
    match expr {
        QueryExpr::Tag { name } => name.clone(),
        QueryExpr::Not { expr } => format!("-{}", render_clause(expr)),
        QueryExpr::And { children } => children
            .iter()
            .map(render_clause)
            .collect::<Vec<_>>()
            .join(" "),
        QueryExpr::Or { children } => children
            .iter()
            .map(|c| format!("~{}", render_clause(c)))
            .collect::<Vec<_>>()
            .join(" "),
    }
}

fn https_host(labels: &[&str]) -> String {
    format!("https://{}", labels.join("."))
}

/// Built-in 15 unified BooruFlow + Prisma preset sites.
pub fn booru_preset_sites() -> Value {
    json!([
        { "id": "booru.yandere", "displayName": "Yande.re", "engineType": "MOEBOORU", "baseUrl": https_host(&["yande", "re"]), "enabled": true, "builtIn": true, "minRequestIntervalMs": 300, "maxRating": "SENSITIVE" },
        { "id": "booru.konachan", "displayName": "Konachan.net", "engineType": "MOEBOORU", "baseUrl": https_host(&["konachan", "net"]), "enabled": true, "builtIn": true, "minRequestIntervalMs": 300, "maxRating": "GENERAL" },
        { "id": "booru.konachan_com", "displayName": "Konachan.com", "engineType": "MOEBOORU", "baseUrl": https_host(&["konachan", "com"]), "enabled": true, "builtIn": true, "minRequestIntervalMs": 300, "maxRating": "SENSITIVE" },
        { "id": "booru.danbooru", "displayName": "Danbooru", "engineType": "DANBOORU_V2", "baseUrl": https_host(&["danbooru", "donmai", "us"]), "enabled": true, "builtIn": true, "minRequestIntervalMs": 250, "maxRating": "SENSITIVE" },
        { "id": "booru.aibooru", "displayName": "AIBooru", "engineType": "DANBOORU_V2", "baseUrl": https_host(&["aibooru", "online"]), "enabled": true, "builtIn": true, "minRequestIntervalMs": 250, "maxRating": "SENSITIVE" },
        { "id": "booru.gelbooru", "displayName": "Gelbooru", "engineType": "GELBOORU_DAPI", "baseUrl": https_host(&["gelbooru", "com"]), "enabled": true, "builtIn": true, "minRequestIntervalMs": 300, "maxRating": "SENSITIVE" },
        { "id": "booru.wallhaven", "displayName": "Wallhaven", "engineType": "WALLHAVEN", "baseUrl": https_host(&["wallhaven", "cc"]), "enabled": true, "builtIn": true, "minRequestIntervalMs": 1400, "maxRating": "GENERAL" },
        { "id": "booru.anime_pictures", "displayName": "Anime-Pictures", "engineType": "ANIME_PICTURES", "baseUrl": https_host(&["anime-pictures", "net"]), "enabled": true, "builtIn": true, "minRequestIntervalMs": 400, "maxRating": "GENERAL" },
        { "id": "pawchive", "displayName": "Pawchive", "engineType": "PAWCHIVE", "baseUrl": https_host(&["pawchive", "pw"]), "enabled": true, "builtIn": true, "minRequestIntervalMs": 300, "maxRating": "SENSITIVE" },
        { "id": "kemono", "displayName": "Kemono", "engineType": "CREATOR_ARCHIVE", "baseUrl": https_host(&["kemono", "cr"]), "enabled": true, "builtIn": true, "minRequestIntervalMs": 350, "maxRating": "SENSITIVE" },
        { "id": "coomer", "displayName": "Coomer", "engineType": "CREATOR_ARCHIVE", "baseUrl": https_host(&["coomer", "st"]), "enabled": true, "builtIn": true, "minRequestIntervalMs": 350, "maxRating": "SENSITIVE" },
        { "id": "booru.e621", "displayName": "e621 / e926", "engineType": "E621", "baseUrl": https_host(&["e926", "net"]), "enabled": true, "builtIn": true, "minRequestIntervalMs": 500, "maxRating": "GENERAL" },
        { "id": "booru.safebooru", "displayName": "Safebooru", "engineType": "GELBOORU_DAPI", "baseUrl": https_host(&["safebooru", "org"]), "enabled": true, "builtIn": true, "minRequestIntervalMs": 300, "maxRating": "GENERAL" },
        { "id": "booru.rule34", "displayName": "Rule34", "engineType": "GELBOORU_DAPI", "baseUrl": https_host(&["api", "rule34", "xxx"]), "enabled": true, "builtIn": true, "minRequestIntervalMs": 350, "maxRating": "SENSITIVE" },
        { "id": "booru.realbooru", "displayName": "Realbooru", "engineType": "GELBOORU_DAPI", "baseUrl": https_host(&["realbooru", "com"]), "enabled": true, "builtIn": true, "minRequestIntervalMs": 350, "maxRating": "SENSITIVE" }
    ])
}

/// Framework-agnostic Special-Panel Detail Return & Keep-Alive Navigation State
/// (aligned with Ptilo `23412a3f5` + `c6ae93416` + `825b4ec08`).
#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct WorkspaceNavState {
    pub active_special_panel: Option<String>,
    pub detail_overlay_id: Option<String>,
    pub external_artist_id: Option<String>,
    pub external_artist_source_id: Option<String>,
    #[serde(default)]
    pub keep_alive_panels: Vec<String>,
}

pub fn reduce_workspace_back(state: &WorkspaceNavState) -> Value {
    let mut next = state.clone();
    if next.detail_overlay_id.is_some() {
        let closed = next.detail_overlay_id.take();
        if let Some(ref panel) = next.active_special_panel
            && !next.keep_alive_panels.contains(panel)
        {
            next.keep_alive_panels.push(panel.clone());
        }
        return json!({
            "consumed": true,
            "action": "close_detail",
            "closedId": closed,
            "preservedKeepAlive": true,
            "nextState": next,
        });
    }
    if next.external_artist_id.is_some() {
        let closed = next.external_artist_id.take();
        next.external_artist_source_id = None;
        return json!({
            "consumed": true,
            "action": "close_artist_workspace",
            "closedId": closed,
            "preservedKeepAlive": true,
            "nextState": next,
        });
    }
    if next.active_special_panel.is_some() {
        let closed = next.active_special_panel.take();
        return json!({
            "consumed": true,
            "action": "close_special_panel",
            "closedId": closed,
            "preservedKeepAlive": false,
            "nextState": next,
        });
    }
    json!({
        "consumed": false,
        "action": "none",
        "nextState": next,
    })
}

pub fn try_dispatch_workspace_and_query(
    conn: &Connection,
    method: &str,
    params: &Value,
    now_ms: i64,
) -> Result<Option<Value>, PtiloError> {
    let out =
        match method {
            "booru.presets" => json!({ "ok": true, "data": booru_preset_sites() }),
            "query.plan" => {
                let raw = params.get("query").and_then(Value::as_str).unwrap_or("");
                let cap: SearchCapabilitySpec = params
                    .get("capabilities")
                    .cloned()
                    .map(serde_json::from_value)
                    .transpose()
                    .map_err(|e| PtiloError::InvalidArgument {
                        message: format!("invalid capabilities: {e}"),
                    })?
                    .unwrap_or_default();
                json!({ "ok": true, "data": plan_query_execution(raw, &cap) })
            }
            "query.filter_local" => {
                let expr: Option<QueryExpr> = params
                    .get("expression")
                    .cloned()
                    .filter(|v| !v.is_null())
                    .map(serde_json::from_value)
                    .transpose()
                    .map_err(|e| PtiloError::InvalidArgument {
                        message: format!("invalid query expression: {e}"),
                    })?
                    .or_else(|| {
                        params
                            .get("query")
                            .and_then(Value::as_str)
                            .and_then(parse_query_expression)
                    });
                let items = params
                    .get("items")
                    .and_then(Value::as_array)
                    .cloned()
                    .unwrap_or_default();
                let filtered: Vec<Value> = match expr {
                    Some(ref e) => items
                        .into_iter()
                        .filter(|it| evaluate_query_expr(e, it))
                        .collect(),
                    None => items,
                };
                json!({ "ok": true, "data": { "count": filtered.len(), "items": filtered } })
            }
            "workspace.list" => json!({ "ok": true, "data": load_workspace_settings(conn)? }),
            "workspace.switch" => {
                let id = params
                    .get("workspaceId")
                    .and_then(Value::as_str)
                    .unwrap_or("");
                let mut ws = load_workspace_settings(conn)?;
                let exists = ws["workspaces"]
                    .as_array()
                    .is_some_and(|a| a.iter().any(|w| w["id"].as_str() == Some(id)));
                if exists {
                    ws["activeWorkspaceId"] = json!(id);
                    if let Some(arr) = ws["workspaces"].as_array_mut() {
                        for w in arr {
                            if w["id"].as_str() == Some(id) {
                                w["lastUsedAt"] = json!(now_ms);
                            }
                        }
                    }
                    save_workspace_settings(conn, &ws, now_ms)?;
                }
                json!({ "ok": true, "data": ws })
            }
            "workspace.upsert" => {
                let def = params.get("workspace").cloned().ok_or_else(|| {
                    PtiloError::InvalidArgument {
                        message: "missing workspace object".into(),
                    }
                })?;
                let id = def
                    .get("id")
                    .and_then(Value::as_str)
                    .unwrap_or("")
                    .to_string();
                if id.is_empty() {
                    return Err(PtiloError::InvalidArgument {
                        message: "workspace.id cannot be empty".into(),
                    });
                }
                let mut ws = load_workspace_settings(conn)?;
                if let Some(arr) = ws["workspaces"].as_array_mut() {
                    if let Some(pos) = arr
                        .iter()
                        .position(|w| w["id"].as_str() == Some(id.as_str()))
                    {
                        arr[pos] = def;
                    } else {
                        arr.push(def);
                    }
                }
                save_workspace_settings(conn, &ws, now_ms)?;
                json!({ "ok": true, "data": ws })
            }
            "workspace.delete" => {
                let id = params
                    .get("workspaceId")
                    .and_then(Value::as_str)
                    .unwrap_or("");
                let mut ws = load_workspace_settings(conn)?;
                let next_fallback_id = if let Some(arr) = ws["workspaces"].as_array_mut()
                    && arr.len() > 1
                {
                    arr.retain(|w| w["id"].as_str() != Some(id));
                    arr.first()
                        .and_then(|w| w["id"].as_str())
                        .map(ToOwned::to_owned)
                } else {
                    None
                };
                if ws["activeWorkspaceId"].as_str() == Some(id)
                    && let Some(first_id) = next_fallback_id
                {
                    ws["activeWorkspaceId"] = json!(first_id);
                }
                save_workspace_settings(conn, &ws, now_ms)?;
                json!({ "ok": true, "data": ws })
            }
            "workspace.nav.back" => {
                let state: WorkspaceNavState = params
                    .get("state")
                    .cloned()
                    .map(serde_json::from_value)
                    .transpose()
                    .map_err(|e| PtiloError::InvalidArgument {
                        message: format!("invalid nav state: {e}"),
                    })?
                    .unwrap_or_default();
                json!({ "ok": true, "data": reduce_workspace_back(&state) })
            }
            _ => return Ok(None),
        };
    Ok(Some(out))
}

fn default_workspace_settings() -> Value {
    json!({
        "activeWorkspaceId": "ptilo",
        "workspaces": [
            {
                "id": "ptilo",
                "name": "Ptilo",
                "icon": "PT",
                "subtitle": "Pixiv 独立空间",
                "providers": [{ "providerId": "pixiv", "instanceId": "pixiv", "enabled": true }],
                "builtIn": true,
                "pinned": true,
                "lastUsedAt": 0
            },
            {
                "id": "booruflow",
                "name": "BooruFlow",
                "icon": "BF",
                "subtitle": "Booru 多图源空间",
                "providers": [
                    { "providerId": "moebooru", "instanceId": "booru.yandere", "enabled": true },
                    { "providerId": "moebooru", "instanceId": "booru.konachan", "enabled": true },
                    { "providerId": "danbooru_v2", "instanceId": "booru.danbooru", "enabled": true },
                    { "providerId": "gelbooru_dapi", "instanceId": "booru.gelbooru", "enabled": true },
                    { "providerId": "wallhaven", "instanceId": "booru.wallhaven", "enabled": true },
                    { "providerId": "anime_pictures", "instanceId": "booru.anime_pictures", "enabled": true }
                ],
                "builtIn": true,
                "pinned": false,
                "lastUsedAt": 0
            },
            {
                "id": "unified",
                "name": "Unified",
                "icon": "UN",
                "subtitle": "Pixiv + Booru 混合空间",
                "providers": [
                    { "providerId": "pixiv", "instanceId": "pixiv", "enabled": true },
                    { "providerId": "danbooru_v2", "instanceId": "booru.danbooru", "enabled": true },
                    { "providerId": "moebooru", "instanceId": "booru.yandere", "enabled": true }
                ],
                "builtIn": true,
                "pinned": false,
                "lastUsedAt": 0
            }
        ]
    })
}

fn load_workspace_settings(conn: &Connection) -> Result<Value, PtiloError> {
    let raw: Option<String> = conn
        .query_row(
            "SELECT value FROM ptilo_settings_kv WHERE key = '__workspaces__';",
            [],
            |r| r.get(0),
        )
        .optional()
        .map_err(sql_err)?;
    if let Some(s) = raw
        && let Ok(v) = serde_json::from_str::<Value>(&s)
    {
        return Ok(v);
    }
    Ok(default_workspace_settings())
}

fn save_workspace_settings(conn: &Connection, val: &Value, now_ms: i64) -> Result<(), PtiloError> {
    let encoded = serde_json::to_string(val).map_err(|e| PtiloError::Internal {
        message: e.to_string(),
    })?;
    conn.execute(
        "INSERT OR REPLACE INTO ptilo_settings_kv (key, value, updatedAt) VALUES ('__workspaces__', ?1, ?2);",
        params![encoded, now_ms],
    )
    .map_err(sql_err)?;
    Ok(())
}

fn push_unique(list: &mut Vec<String>, item: String) {
    if !list.contains(&item) {
        list.push(item);
    }
}

fn sql_err(err: rusqlite::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}
