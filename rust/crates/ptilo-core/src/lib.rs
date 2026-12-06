use std::path::Path;
use std::sync::{Arc, Mutex};
use std::time::Duration;

use ptilo_contracts::{BridgeEvent, PtiloError};
use ptilo_domain::{CollectedWorkSummary, LocalRankingSecondaryFilter};
use ptilo_gesture::{GestureCommandEngine, GestureDispatchResult, GestureStroke};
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

    pub fn recognize_gesture(
        &self,
        stroke: &GestureStroke,
        active_scopes: &[String],
    ) -> Result<GestureDispatchResult, PtiloError> {
        let engine = self.gesture_engine.lock().map_err(|_| PtiloError::Internal {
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

    pub fn inspect_sqlite_database(&self, db_path: &Path) -> Result<SqliteSchemaSnapshot, PtiloError> {
        ptilo_storage::inspect_existing_database(db_path)
    }

    pub fn enqueue_download(
        &self,
        spec: RangeDownloadSpec,
        chunk_delay: Duration,
    ) -> Result<DownloadControlHandle, PtiloError> {
        self.downloader.enqueue(spec, chunk_delay)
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
                &["ptilopsis_(arknights)".into(), "solo".into(), "highres".into()],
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
