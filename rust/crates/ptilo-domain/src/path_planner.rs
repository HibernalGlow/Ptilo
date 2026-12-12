use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DownloadPathContext {
    pub source_id: String,
    pub artist_id: String,
    pub artist_name: String,
    pub work_id: String,
    pub title: String,
    pub page_index: usize,
    pub extension: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PlannedMigrationStep {
    pub from_relative_path: String,
    pub to_relative_path: String,
}

/// Reversible template-based download path planner (`DownloadPathPlanner`).
pub struct DownloadPathPlanner {
    template: String,
    max_segment_len: usize,
}

impl Default for DownloadPathPlanner {
    fn default() -> Self {
        Self::new("{source}/{artist}_{artist_id}/{work_id}_p{page}.{ext}")
    }
}

impl DownloadPathPlanner {
    pub fn new(template: impl Into<String>) -> Self {
        Self {
            template: template.into(),
            max_segment_len: 120,
        }
    }

    pub fn plan_relative_path(&self, ctx: &DownloadPathContext) -> String {
        let raw = self
            .template
            .replace(
                "{source}",
                &sanitize_segment(&ctx.source_id, self.max_segment_len),
            )
            .replace(
                "{artist_id}",
                &sanitize_segment(&ctx.artist_id, self.max_segment_len),
            )
            .replace(
                "{artist}",
                &sanitize_segment(&ctx.artist_name, self.max_segment_len),
            )
            .replace(
                "{work_id}",
                &sanitize_segment(&ctx.work_id, self.max_segment_len),
            )
            .replace(
                "{title}",
                &sanitize_segment(&ctx.title, self.max_segment_len),
            )
            .replace("{page}", &ctx.page_index.to_string())
            .replace("{ext}", &sanitize_ext(&ctx.extension));

        raw.split('/')
            .filter(|seg| !seg.is_empty() && *seg != "." && *seg != "..")
            .map(|seg| sanitize_segment(seg, self.max_segment_len))
            .collect::<Vec<_>>()
            .join("/")
    }

    /// Generates a reversible migration plan when the user changes their path template.
    pub fn plan_migration(
        from_planner: &Self,
        to_planner: &Self,
        items: &[DownloadPathContext],
    ) -> Vec<PlannedMigrationStep> {
        items
            .iter()
            .filter_map(|ctx| {
                let from_path = from_planner.plan_relative_path(ctx);
                let to_path = to_planner.plan_relative_path(ctx);
                if from_path == to_path {
                    None
                } else {
                    Some(PlannedMigrationStep {
                        from_relative_path: from_path,
                        to_relative_path: to_path,
                    })
                }
            })
            .collect()
    }
}

pub fn sanitize_segment(input: &str, max_chars: usize) -> String {
    let mut out = String::with_capacity(input.len());
    for ch in input.chars() {
        let forbidden = matches!(
            ch,
            '<' | '>' | ':' | '"' | '/' | '\\' | '|' | '?' | '*' | '\0'..='\x1f'
        );
        out.push(if forbidden { '_' } else { ch });
    }
    let trimmed = out.trim().trim_matches('.');
    let truncated: String = trimmed.chars().take(max_chars).collect();
    if truncated.is_empty() {
        "untitled".to_string()
    } else {
        truncated
    }
}

fn sanitize_ext(ext: &str) -> String {
    let cleaned: String = ext
        .trim_start_matches('.')
        .chars()
        .filter(char::is_ascii_alphanumeric)
        .collect();
    if cleaned.is_empty() {
        "bin".to_string()
    } else {
        cleaned.to_lowercase()
    }
}
