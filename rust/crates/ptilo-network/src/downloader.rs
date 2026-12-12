use std::collections::HashMap;
use std::sync::atomic::{AtomicBool, AtomicU64, Ordering};
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant, SystemTime, UNIX_EPOCH};

use ptilo_contracts::{BridgeEvent, DownloadProgressPayload, PtiloError, TaskStatus, topics};
use tokio::sync::{Semaphore, broadcast};

/// Throttling policy aligned with ADR-0014: >=150ms interval OR >=2% step; terminal states never throttled.
#[derive(Debug, Clone, Copy)]
pub struct ProgressThrottlePolicy {
    pub min_interval: Duration,
    pub min_progress_delta: f32,
}

impl Default for ProgressThrottlePolicy {
    fn default() -> Self {
        Self {
            min_interval: Duration::from_millis(150),
            min_progress_delta: 0.02,
        }
    }
}

#[derive(Debug, Clone)]
pub struct RangeDownloadSpec {
    pub task_id: String,
    pub work_id: String,
    pub title: String,
    pub total_bytes: u64,
    pub resume_from_bytes: u64,
    pub chunk_bytes: u64,
    pub output_path: String,
}

#[derive(Debug, Clone)]
pub struct DownloadControlHandle {
    pub task_id: String,
    paused: Arc<AtomicBool>,
    cancelled: Arc<AtomicBool>,
}

impl DownloadControlHandle {
    pub fn pause(&self) {
        self.paused.store(true, Ordering::SeqCst);
    }

    pub fn resume(&self) {
        self.paused.store(false, Ordering::SeqCst);
    }

    pub fn cancel(&self) {
        self.cancelled.store(true, Ordering::SeqCst);
    }

    pub fn is_paused(&self) -> bool {
        self.paused.load(Ordering::SeqCst)
    }

    pub fn is_cancelled(&self) -> bool {
        self.cancelled.load(Ordering::SeqCst)
    }
}

/// Concurrent Range-aware download scheduler emitting ADR-0014 v1.1 `download.progress` frames.
pub struct DownloadScheduler {
    semaphore: Arc<Semaphore>,
    throttle: ProgressThrottlePolicy,
    seq: AtomicU64,
    event_tx: broadcast::Sender<BridgeEvent>,
    controls: Mutex<HashMap<String, DownloadControlHandle>>,
}

impl DownloadScheduler {
    pub fn new(max_concurrency: usize, throttle: ProgressThrottlePolicy) -> Self {
        let (event_tx, _) = broadcast::channel(512);
        Self {
            semaphore: Arc::new(Semaphore::new(max_concurrency.max(1))),
            throttle,
            seq: AtomicU64::new(0),
            event_tx,
            controls: Mutex::new(HashMap::new()),
        }
    }

    pub fn subscribe(&self) -> broadcast::Receiver<BridgeEvent> {
        self.event_tx.subscribe()
    }

    pub fn enqueue(
        self: &Arc<Self>,
        spec: RangeDownloadSpec,
        chunk_delay: Duration,
    ) -> Result<DownloadControlHandle, PtiloError> {
        if spec.total_bytes == 0 || spec.chunk_bytes == 0 {
            return Err(PtiloError::InvalidArgument {
                message: "total_bytes and chunk_bytes must be > 0".into(),
            });
        }
        if spec.resume_from_bytes > spec.total_bytes {
            return Err(PtiloError::InvalidArgument {
                message: "resume_from_bytes cannot exceed total_bytes".into(),
            });
        }

        let handle = DownloadControlHandle {
            task_id: spec.task_id.clone(),
            paused: Arc::new(AtomicBool::new(false)),
            cancelled: Arc::new(AtomicBool::new(false)),
        };
        {
            let mut guard = self.controls.lock().map_err(|_| PtiloError::Internal {
                message: "controls lock poisoned".into(),
            })?;
            guard.insert(spec.task_id.clone(), handle.clone());
        }

        let scheduler = Arc::clone(self);
        let ctrl = handle.clone();
        tokio::spawn(async move {
            scheduler.emit(DownloadProgressPayload {
                task_id: spec.task_id.clone(),
                work_id: spec.work_id.clone(),
                title: spec.title.clone(),
                status: TaskStatus::Queued,
                progress: (spec.resume_from_bytes as f32) / (spec.total_bytes as f32),
                downloaded_bytes: spec.resume_from_bytes,
                total_bytes: spec.total_bytes,
                output_path: None,
                error: None,
            });

            let Ok(_permit) = scheduler.semaphore.clone().acquire_owned().await else {
                return;
            };

            let mut downloaded = spec.resume_from_bytes;
            let mut last_emitted_at = Instant::now() - scheduler.throttle.min_interval;
            let mut last_emitted_progress = (downloaded as f32) / (spec.total_bytes as f32);
            let mut was_paused = false;

            while downloaded < spec.total_bytes {
                if ctrl.is_cancelled() {
                    scheduler.emit(DownloadProgressPayload {
                        task_id: spec.task_id.clone(),
                        work_id: spec.work_id.clone(),
                        title: spec.title.clone(),
                        status: TaskStatus::Cancelled,
                        progress: (downloaded as f32) / (spec.total_bytes as f32),
                        downloaded_bytes: downloaded,
                        total_bytes: spec.total_bytes,
                        output_path: None,
                        error: Some("cancelled".into()),
                    });
                    return;
                }

                if ctrl.is_paused() {
                    if !was_paused {
                        was_paused = true;
                        scheduler.emit(DownloadProgressPayload {
                            task_id: spec.task_id.clone(),
                            work_id: spec.work_id.clone(),
                            title: spec.title.clone(),
                            status: TaskStatus::Paused,
                            progress: (downloaded as f32) / (spec.total_bytes as f32),
                            downloaded_bytes: downloaded,
                            total_bytes: spec.total_bytes,
                            output_path: None,
                            error: None,
                        });
                    }
                    tokio::time::sleep(Duration::from_millis(10)).await;
                    continue;
                }
                was_paused = false;

                if !chunk_delay.is_zero() {
                    tokio::time::sleep(chunk_delay).await;
                }
                downloaded = (downloaded + spec.chunk_bytes).min(spec.total_bytes);
                let progress = (downloaded as f32) / (spec.total_bytes as f32);

                if downloaded == spec.total_bytes {
                    scheduler.emit(DownloadProgressPayload {
                        task_id: spec.task_id.clone(),
                        work_id: spec.work_id.clone(),
                        title: spec.title.clone(),
                        status: TaskStatus::Completed,
                        progress: 1.0,
                        downloaded_bytes: downloaded,
                        total_bytes: spec.total_bytes,
                        output_path: Some(spec.output_path.clone()),
                        error: None,
                    });
                    return;
                }

                let now = Instant::now();
                let interval_ok =
                    now.duration_since(last_emitted_at) >= scheduler.throttle.min_interval;
                let step_ok =
                    (progress - last_emitted_progress) >= scheduler.throttle.min_progress_delta;
                if interval_ok || step_ok {
                    last_emitted_at = now;
                    last_emitted_progress = progress;
                    scheduler.emit(DownloadProgressPayload {
                        task_id: spec.task_id.clone(),
                        work_id: spec.work_id.clone(),
                        title: spec.title.clone(),
                        status: TaskStatus::Running,
                        progress,
                        downloaded_bytes: downloaded,
                        total_bytes: spec.total_bytes,
                        output_path: None,
                        error: None,
                    });
                }
            }
        });

        Ok(handle)
    }

    fn emit(&self, payload: DownloadProgressPayload) {
        let seq = self.seq.fetch_add(1, Ordering::SeqCst) + 1;
        let ts = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .map(|d| d.as_millis() as i64)
            .unwrap_or(0);
        if let Ok(val) = serde_json::to_value(payload) {
            let _ = self
                .event_tx
                .send(BridgeEvent::new(seq, topics::DOWNLOAD_PROGRESS, ts, val));
        }
    }
}
