use std::path::Path;
use std::sync::{Arc, Mutex};
use std::time::Duration;

use ptilo_contracts::{BridgeEvent, PtiloError};
use ptilo_domain::{CollectedWorkSummary, LocalRankingSecondaryFilter};
use ptilo_gesture::{
    GestureCommandBinding, GestureCommandEngine, GestureDispatchResult, GestureEngineConfig,
    GestureRecognitionResult, GestureStroke, GestureTemplate,
};
use ptilo_network::{
    BooruEngineKind, BooruQueryPlan, DownloadControlHandle, DownloadScheduler,
    ProgressThrottlePolicy, RangeDownloadSpec, plan_booru_query,
};
use ptilo_storage::SqliteSchemaSnapshot;
use tokio::sync::broadcast;

/// Pure-Rust unified Ptilo application facade wrapped by both `ptilo-frb` (Venire Flutter)
/// and `ptilo-uniffi` (CMP/Gobley) without any FFI macro coupling.
pub struct PtiloCoreFacade {
    gesture_engine: Mutex<GestureCommandEngine>,
    downloader: Arc<DownloadScheduler>,
}

impl Default for PtiloCoreFacade {
    fn default() -> Self {
        Self::new()
    }
}

impl PtiloCoreFacade {
    pub fn new() -> Self {
        Self {
            gesture_engine: Mutex::new(GestureCommandEngine::default()),
            downloader: Arc::new(DownloadScheduler::new(4, ProgressThrottlePolicy::default())),
        }
    }

    pub fn ping(&self) -> &'static str {
        "ptilo-core:m4:ready"
    }

    pub fn subscribe_events(&self) -> broadcast::Receiver<BridgeEvent> {
        self.downloader.subscribe()
    }

    pub fn get_gesture_config(&self) -> Result<GestureEngineConfig, PtiloError> {
        let engine = self
            .gesture_engine
            .lock()
            .map_err(|_| PtiloError::Internal {
                message: "gesture engine lock poisoned".into(),
            })?;
        Ok(engine.current_config().clone())
    }

    pub fn update_gesture_config(&self, config: GestureEngineConfig) -> Result<(), PtiloError> {
        let mut engine = self
            .gesture_engine
            .lock()
            .map_err(|_| PtiloError::Internal {
                message: "gesture engine lock poisoned".into(),
            })?;
        engine.update_config(config);
        Ok(())
    }

    pub fn list_gesture_templates(&self) -> Result<Vec<GestureTemplate>, PtiloError> {
        let engine = self
            .gesture_engine
            .lock()
            .map_err(|_| PtiloError::Internal {
                message: "gesture engine lock poisoned".into(),
            })?;
        Ok(engine.all_templates())
    }

    pub fn preview_gesture(
        &self,
        stroke: &GestureStroke,
        active_scopes: &[String],
    ) -> Result<(GestureRecognitionResult, Option<GestureCommandBinding>), PtiloError> {
        let engine = self
            .gesture_engine
            .lock()
            .map_err(|_| PtiloError::Internal {
                message: "gesture engine lock poisoned".into(),
            })?;
        Ok(engine.preview(stroke, active_scopes))
    }

    pub fn recognize_gesture(
        &self,
        stroke: &GestureStroke,
        active_scopes: &[String],
    ) -> Result<GestureDispatchResult, PtiloError> {
        let engine = self
            .gesture_engine
            .lock()
            .map_err(|_| PtiloError::Internal {
                message: "gesture engine lock poisoned".into(),
            })?;
        Ok(engine.recognize_and_resolve(stroke, active_scopes))
    }

    pub fn filter_secondary_ranking(
        &self,
        works: &[CollectedWorkSummary],
        filter: &LocalRankingSecondaryFilter,
        ai_tag_assist: bool,
    ) -> Vec<CollectedWorkSummary> {
        filter
            .filter_works(works, ai_tag_assist)
            .into_iter()
            .cloned()
            .collect()
    }

    pub fn plan_booru_search(
        &self,
        engine: BooruEngineKind,
        raw_tags: &[String],
    ) -> Result<BooruQueryPlan, PtiloError> {
        plan_booru_query(engine, raw_tags)
    }

    pub fn inspect_sqlite_database(
        &self,
        db_path: &Path,
    ) -> Result<SqliteSchemaSnapshot, PtiloError> {
        ptilo_storage::inspect_existing_database(db_path)
    }

    pub fn enqueue_download(
        &self,
        spec: RangeDownloadSpec,
        chunk_delay: Duration,
    ) -> Result<DownloadControlHandle, PtiloError> {
        self.downloader.enqueue(spec, chunk_delay)
    }

    /// Unified JSON-RPC dispatcher shared across Venire Flutter (`ptilo-frb` / `dart:ffi`)
    /// and Ptilo Compose Multiplatform (`ptilo-uniffi` / Gobley).
    pub fn dispatch_json(
        &self,
        method: &str,
        params: &serde_json::Value,
    ) -> Result<serde_json::Value, PtiloError> {
        use serde_json::json;
        match method {
            "system.ping" => Ok(json!({
                "pong": "true",
                "engine": "ptilo-core-rust",
                "core": self.ping(),
            })),
            "gesture.templates" => {
                let list: Vec<serde_json::Value> = self
                    .list_gesture_templates()?
                    .into_iter()
                    .map(|t| {
                        json!({
                            "id": t.id,
                            "displayName": t.display_name,
                            "symbol": t.symbol,
                            "isBuiltIn": t.is_built_in,
                            "orientationMode": t.orientation_mode,
                            "closureRequirement": t.closure_requirement,
                        })
                    })
                    .collect();
                Ok(serde_json::Value::Array(list))
            }
            "gesture.config.get" => {
                let cfg = self.get_gesture_config()?;
                serde_json::to_value(cfg).map_err(|e| PtiloError::Internal {
                    message: e.to_string(),
                })
            }
            "gesture.config.set" => {
                let raw_cfg = params
                    .get("config")
                    .cloned()
                    .unwrap_or_else(|| params.clone());
                let cfg: GestureEngineConfig =
                    serde_json::from_value(raw_cfg).map_err(|e| PtiloError::InvalidArgument {
                        message: e.to_string(),
                    })?;
                self.update_gesture_config(cfg.clone())?;
                serde_json::to_value(cfg).map_err(|e| PtiloError::Internal {
                    message: e.to_string(),
                })
            }
            "gesture.preview" => {
                let stroke: GestureStroke = serde_json::from_value(json!({
                    "points": params.get("points").cloned().unwrap_or_else(|| json!([]))
                }))
                .map_err(|e| PtiloError::InvalidArgument {
                    message: e.to_string(),
                })?;
                let scopes: Vec<String> = params
                    .get("activeScopes")
                    .and_then(serde_json::Value::as_array)
                    .map(|arr| {
                        arr.iter()
                            .filter_map(serde_json::Value::as_str)
                            .map(ToOwned::to_owned)
                            .collect()
                    })
                    .unwrap_or_else(|| vec!["global".to_string()]);
                let (recognition, binding) = self.preview_gesture(&stroke, &scopes)?;
                Ok(json!({
                    "recognition": recognition,
                    "binding": binding,
                }))
            }
            "gesture.recognize" => {
                let stroke: GestureStroke = serde_json::from_value(json!({
                    "points": params.get("points").cloned().unwrap_or_else(|| json!([]))
                }))
                .map_err(|e| PtiloError::InvalidArgument {
                    message: e.to_string(),
                })?;
                let scopes: Vec<String> = params
                    .get("activeScopes")
                    .and_then(serde_json::Value::as_array)
                    .map(|arr| {
                        arr.iter()
                            .filter_map(serde_json::Value::as_str)
                            .map(ToOwned::to_owned)
                            .collect()
                    })
                    .unwrap_or_else(|| vec!["global".to_string()]);
                let res = self.recognize_gesture(&stroke, &scopes)?;
                serde_json::to_value(res).map_err(|e| PtiloError::Internal {
                    message: e.to_string(),
                })
            }
            "ranking.secondary_filter" => {
                let works: Vec<CollectedWorkSummary> = serde_json::from_value(
                    params.get("works").cloned().unwrap_or_else(|| json!([])),
                )
                .map_err(|e| PtiloError::InvalidArgument {
                    message: e.to_string(),
                })?;
                let filter: LocalRankingSecondaryFilter = serde_json::from_value(
                    params.get("filter").cloned().unwrap_or_else(|| json!({})),
                )
                .map_err(|e| PtiloError::InvalidArgument {
                    message: e.to_string(),
                })?;
                let ai_assist = params
                    .get("aiTagAssist")
                    .and_then(serde_json::Value::as_bool)
                    .unwrap_or(true);
                let out = self.filter_secondary_ranking(&works, &filter, ai_assist);
                serde_json::to_value(out).map_err(|e| PtiloError::Internal {
                    message: e.to_string(),
                })
            }
            "booru.plan_query" => {
                let engine = params
                    .get("engine")
                    .and_then(serde_json::Value::as_str)
                    .unwrap_or("danbooru");
                let kind = match engine.to_ascii_lowercase().as_str() {
                    "danbooru" => BooruEngineKind::Danbooru,
                    "moebooru" => BooruEngineKind::Moebooru,
                    "gelbooru" => BooruEngineKind::Gelbooru,
                    other => {
                        return Err(PtiloError::InvalidArgument {
                            message: format!("unsupported booru engine: {other}"),
                        });
                    }
                };
                let tags: Vec<String> = params
                    .get("tags")
                    .and_then(serde_json::Value::as_array)
                    .map(|arr| {
                        arr.iter()
                            .filter_map(serde_json::Value::as_str)
                            .map(ToOwned::to_owned)
                            .collect()
                    })
                    .unwrap_or_default();
                let plan = self.plan_booru_search(kind, &tags)?;
                serde_json::to_value(plan).map_err(|e| PtiloError::Internal {
                    message: e.to_string(),
                })
            }
            "storage.inspect" => {
                let db_path = params
                    .get("dbPath")
                    .and_then(serde_json::Value::as_str)
                    .unwrap_or("");
                let snap = self.inspect_sqlite_database(Path::new(db_path))?;
                serde_json::to_value(snap).map_err(|e| PtiloError::Internal {
                    message: e.to_string(),
                })
            }
            other => Err(PtiloError::NotFound {
                message: format!("method not handled by ptilo-core: {other}"),
            }),
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[tokio::test]
    async fn unified_facade_wires_m0_through_m3_capabilities() {
        let facade = PtiloCoreFacade::new();
        assert_eq!(facade.ping(), "ptilo-core:m4:ready");

        let plan = facade
            .plan_booru_search(
                BooruEngineKind::Danbooru,
                &[
                    "ptilopsis_(arknights)".into(),
                    "solo".into(),
                    "highres".into(),
                ],
            )
            .expect("booru query plan");
        assert!(plan.requires_local_pool_emulation);

        let mut rx = facade.subscribe_events();
        let handle = facade
            .enqueue_download(
                RangeDownloadSpec {
                    task_id: "t-facade".into(),
                    work_id: "1001".into(),
                    title: "FacadeTest".into(),
                    total_bytes: 500,
                    resume_from_bytes: 0,
                    chunk_bytes: 250,
                    output_path: "downloads/1001.png".into(),
                },
                Duration::from_millis(5),
            )
            .expect("enqueue download");
        handle.cancel();
        let ev = tokio::time::timeout(Duration::from_millis(100), rx.recv())
            .await
            .expect("recv event")
            .expect("ok event");
        assert_eq!(ev.topic, "download.progress");
    }
}
