use serde::{Deserialize, Serialize};

/// Input task descriptor for download queue summarization and filtering.
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DownloadTaskInput {
    pub task_id: String,
    #[serde(default)]
    pub work_id: i64,
    #[serde(default)]
    pub title: String,
    #[serde(default)]
    pub author_name: String,
    #[serde(default)]
    pub work_type: String,
    #[serde(default)]
    pub status: String,
    #[serde(default)]
    pub downloaded_bytes: i64,
    #[serde(default)]
    pub total_bytes: i64,
    #[serde(default)]
    pub output_path: String,
}

impl DownloadTaskInput {
    pub fn is_novel(&self) -> bool {
        self.work_type.eq_ignore_ascii_case("novel")
            || self.output_path.to_ascii_lowercase().ends_with(".txt")
            || self.output_path.to_ascii_lowercase().ends_with(".epub")
    }

    pub fn normalized_state(&self) -> &'static str {
        match self.status.trim().to_ascii_lowercase().as_str() {
            "completed" | "done" | "succeeded" => "completed",
            "paused" => "paused",
            "running" | "downloading" | "queued" | "pending" => "running",
            "failed" | "cancelled" | "canceled" | "error" => "failed",
            _ => "running",
        }
    }
}

/// Aggregated queue counts, byte totals, overall progress, and filtered IDs.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DownloadQueueSummary {
    pub total: usize,
    pub running: usize,
    pub paused: usize,
    pub completed: usize,
    pub failed: usize,
    pub progress: f64,
    pub progress_percent: u32,
    pub total_bytes: i64,
    pub downloaded_bytes: i64,
    pub has_illusts: bool,
    pub has_novels: bool,
    pub filtered_indices: Vec<usize>,
    pub filtered_task_ids: Vec<String>,
}

/// Summarizes download queue state counts, progress, and filters by state/type/query.
pub fn summarize_download_queue(
    tasks: &[DownloadTaskInput],
    state_filter: &str,
    type_filter: &str,
    query: &str,
) -> DownloadQueueSummary {
    let mut running = 0usize;
    let mut paused = 0usize;
    let mut completed = 0usize;
    let mut failed = 0usize;
    let mut total_bytes = 0i64;
    let mut downloaded_bytes = 0i64;
    let mut has_illusts = false;
    let mut has_novels = false;

    for task in tasks {
        if task.is_novel() {
            has_novels = true;
        } else {
            has_illusts = true;
        }
        total_bytes =
            total_bytes.saturating_add(task.total_bytes.max(task.downloaded_bytes).max(0));
        downloaded_bytes = downloaded_bytes.saturating_add(task.downloaded_bytes.max(0));

        match task.normalized_state() {
            "completed" => completed += 1,
            "paused" => {
                running += 1;
                paused += 1;
            }
            "failed" => failed += 1,
            _ => running += 1,
        }
    }

    let progress = if tasks.is_empty() {
        1.0
    } else {
        (completed as f64 / tasks.len() as f64).clamp(0.0, 1.0)
    };
    let progress_percent = (progress * 100.0).round() as u32;

    let state_norm = state_filter.trim().to_ascii_lowercase();
    let type_norm = type_filter.trim().to_ascii_lowercase();
    let needle = query.trim().to_ascii_lowercase();

    let mut filtered_indices = Vec::new();
    let mut filtered_task_ids = Vec::new();

    for (idx, task) in tasks.iter().enumerate() {
        let state_ok = match state_norm.as_str() {
            "" | "all" => true,
            "running" | "active" => matches!(task.normalized_state(), "running" | "paused"),
            "completed" => task.normalized_state() == "completed",
            "failed" => task.normalized_state() == "failed",
            _ => true,
        };
        if !state_ok {
            continue;
        }

        let type_ok = match type_norm.as_str() {
            "" | "all" => true,
            "illust" => !task.is_novel(),
            "novel" => task.is_novel(),
            _ => true,
        };
        if !type_ok {
            continue;
        }

        if !needle.is_empty() {
            let matches_q = task.title.to_ascii_lowercase().contains(&needle)
                || task.author_name.to_ascii_lowercase().contains(&needle)
                || task.work_id.to_string().contains(&needle)
                || task.output_path.to_ascii_lowercase().contains(&needle);
            if !matches_q {
                continue;
            }
        }

        filtered_indices.push(idx);
        filtered_task_ids.push(task.task_id.clone());
    }

    DownloadQueueSummary {
        total: tasks.len(),
        running,
        paused,
        completed,
        failed,
        progress,
        progress_percent,
        total_bytes,
        downloaded_bytes,
        has_illusts,
        has_novels,
        filtered_indices,
        filtered_task_ids,
    }
}
