use std::path::Path;
use std::sync::OnceLock;

use ptilo_core::PtiloCoreFacade;
use ptilo_domain::{CollectedWorkSummary, LocalRankingSecondaryFilter};
use ptilo_gesture::GestureStroke;
use ptilo_network::BooruEngineKind;

static FACADE: OnceLock<PtiloCoreFacade> = OnceLock::new();

fn facade() -> &'static PtiloCoreFacade {
    FACADE.get_or_init(PtiloCoreFacade::new)
}

#[flutter_rust_bridge::frb(init)]
pub fn init_ptilo_frb() {
    flutter_rust_bridge::setup_default_user_utils();
}

/// Direct typed image cache result returned by `ptilo_frb_fetch_image_direct`.
#[derive(Debug, Clone)]
pub struct PtiloDirectImageResult {
    pub url: String,
    pub path: String,
    pub size_bytes: u64,
    pub cached: bool,
}

/// Initializes writable SQLite / Freya storage spec before the first RPC or direct call.
/// Allows pure-Rust Flutter hosts (Android/Desktop) to skip Kotlin/Gobley database bootstrap.
#[flutter_rust_bridge::frb(sync)]
pub fn ptilo_frb_init_storage_spec(spec_or_path: String) -> Result<(), String> {
    ptilo_engine::ffi::initialize_service_at(Path::new(&spec_or_path))
}

/// Mode 1 (Generic JSON-RPC): runs on FRB's worker pool backed by `ptilo-engine`'s
/// multi-threaded Tokio runtime (4–8 workers) across all 41 domains.
pub fn ptilo_frb_dispatch_json(method: String, params_json: String) -> String {
    ptilo_engine::ffi::dispatch_json_string(&method, &params_json)
}

/// Telegram has a long-lived MTProto connection owned by the engine runtime.
pub async fn ptilo_frb_telegram(method: String, params_json: String) -> String {
    ptilo_engine::ffi::dispatch_telegram(method, params_json).await
}

/// Mode 2 (Direct Fast-Path): zero-JSON typed async image fetch with Rust singleflight
/// deduplication, 12-way foreground concurrency, and HTTP/2 ECH/DirectTLS routing.
pub async fn ptilo_frb_fetch_image_direct(
    url: String,
    cache_dir: Option<String>,
) -> Result<PtiloDirectImageResult, String> {
    let entry = ptilo_engine::ffi::fetch_image_direct_async(&url, cache_dir.as_deref()).await?;
    Ok(PtiloDirectImageResult {
        url: entry.url,
        path: entry.path,
        size_bytes: entry.size_bytes,
        cached: entry.cached,
    })
}

/// Mode 2 (Direct Fast-Path): zero-JSON batch thumbnail prefetch for Discover/Feed scrolling.
pub async fn ptilo_frb_prefetch_images_direct(
    urls: Vec<String>,
    cache_dir: Option<String>,
    max_count: u32,
) -> Result<u32, String> {
    let scheduled = ptilo_engine::ffi::prefetch_images_direct_async(
        urls,
        cache_dir.as_deref(),
        max_count as usize,
    )
    .await?;
    Ok(scheduled as u32)
}

#[flutter_rust_bridge::frb(sync)]
pub fn ptilo_frb_ping() -> String {
    facade().ping().to_string()
}

#[flutter_rust_bridge::frb(sync)]
pub fn ptilo_frb_recognize_gesture_json(
    stroke_json: String,
    active_scopes: Vec<String>,
) -> Result<String, String> {
    let stroke: GestureStroke = serde_json::from_str(&stroke_json).map_err(|e| e.to_string())?;
    let res = facade()
        .recognize_gesture(&stroke, &active_scopes)
        .map_err(|e| e.to_string())?;
    serde_json::to_string(&res).map_err(|e| e.to_string())
}

#[flutter_rust_bridge::frb(sync)]
pub fn ptilo_frb_secondary_filter_json(
    works_json: String,
    filter_json: String,
    ai_tag_assist: bool,
) -> Result<String, String> {
    let works: Vec<CollectedWorkSummary> =
        serde_json::from_str(&works_json).map_err(|e| e.to_string())?;
    let filter: LocalRankingSecondaryFilter =
        serde_json::from_str(&filter_json).map_err(|e| e.to_string())?;
    let filtered = facade().filter_secondary_ranking(&works, &filter, ai_tag_assist);
    serde_json::to_string(&filtered).map_err(|e| e.to_string())
}

#[flutter_rust_bridge::frb(sync)]
pub fn ptilo_frb_plan_booru_query_json(
    engine: String,
    raw_tags: Vec<String>,
) -> Result<String, String> {
    let kind = match engine.trim().to_ascii_lowercase().as_str() {
        "danbooru" => BooruEngineKind::Danbooru,
        "moebooru" => BooruEngineKind::Moebooru,
        "gelbooru" => BooruEngineKind::Gelbooru,
        other => return Err(format!("unsupported booru engine: {other}")),
    };
    let plan = facade()
        .plan_booru_search(kind, &raw_tags)
        .map_err(|e| e.to_string())?;
    serde_json::to_string(&plan).map_err(|e| e.to_string())
}

#[flutter_rust_bridge::frb(sync)]
pub fn ptilo_frb_inspect_sqlite_json(db_path: String) -> Result<String, String> {
    let snapshot = facade()
        .inspect_sqlite_database(Path::new(&db_path))
        .map_err(|e| e.to_string())?;
    serde_json::to_string(&snapshot).map_err(|e| e.to_string())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn frb_api_entrypoints_return_valid_json() {
        assert_eq!(ptilo_frb_ping(), "ptilo-core:m4:ready");
        let empty =
            ptilo_frb_secondary_filter_json("[]".into(), "{}".into(), true).expect("empty filter");
        assert_eq!(empty, "[]");
        let plan = ptilo_frb_plan_booru_query_json(
            "danbooru".into(),
            vec![
                "ptilopsis_(arknights)".into(),
                "solo".into(),
                "highres".into(),
            ],
        )
        .expect("booru plan");
        assert!(plan.contains("requiresLocalPoolEmulation"));
    }
}
