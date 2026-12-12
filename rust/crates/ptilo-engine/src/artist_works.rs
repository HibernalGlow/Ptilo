//! Mixed multi-source artist works feed core (ADR-0026 M2).
//!
//! Pure logic: composite cursor, sort-key merge, cross-site dedup (`alsoOn`)
//! and per-source status. Network fetching lives in the RPC adapter.

use std::collections::BTreeMap;

use ptilo_contracts::PtiloError;
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};

use crate::external_sites::ExternalPostItem;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum WorksSort {
    DateDesc,
    DateAsc,
    Popular,
    Score,
    Title,
}

impl WorksSort {
    pub fn parse(raw: &str) -> Self {
        match raw {
            "date_asc" => Self::DateAsc,
            "popular" => Self::Popular,
            "score" => Self::Score,
            "title" => Self::Title,
            _ => Self::DateDesc,
        }
    }

    /// Whether a site engine can sort server-side by this key.
    pub fn server_side(self, engine: &str) -> bool {
        match self {
            Self::DateDesc => true,
            Self::DateAsc | Self::Title => engine == "pixiv",
            Self::Popular => !matches!(engine, "kemono" | "coomer"),
            Self::Score => !matches!(engine, "pixiv" | "kemono" | "coomer" | "pawchive"),
        }
    }
}

/// Per-handle paging state inside the opaque composite cursor.
#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
pub struct HandleCursor {
    pub page: u32,
    pub offset: usize,
    pub exhausted: bool,
}

#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
pub struct CompositeCursor(pub BTreeMap<String, HandleCursor>);

impl CompositeCursor {
    pub fn encode(&self) -> String {
        serde_json::to_string(&self.0).unwrap_or_default()
    }

    pub fn decode(raw: Option<&str>) -> Result<Self, PtiloError> {
        match raw.map(str::trim).filter(|s| !s.is_empty()) {
            None => Ok(Self::default()),
            Some(s) => serde_json::from_str(s)
                .map(Self)
                .map_err(|e| PtiloError::InvalidArgument {
                    message: format!("bad artist.works cursor: {e}"),
                }),
        }
    }

    pub fn get(&self, key: &str) -> HandleCursor {
        self.0.get(key).cloned().unwrap_or(HandleCursor {
            page: 1,
            ..Default::default()
        })
    }

    pub fn all_exhausted(&self, keys: &[String]) -> bool {
        !keys.is_empty()
            && keys
                .iter()
                .all(|k| self.0.get(k).is_some_and(|c| c.exhausted))
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum SourceState {
    Ok,
    Timeout,
    RateLimited,
    Error,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SourceStatus {
    pub handle: String,
    pub state: SourceState,
    pub count: usize,
    pub sort_local: bool,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub message: Option<String>,
}

pub fn classify_error(msg: &str) -> SourceState {
    let m = msg.to_ascii_lowercase();
    if m.contains("timeout") || m.contains("timed out") {
        SourceState::Timeout
    } else if m.contains("429") || m.contains("rate") {
        SourceState::RateLimited
    } else {
        SourceState::Error
    }
}

/// One merged feed entry: the post plus other sources it was also seen on.
#[derive(Debug, Clone)]
pub struct MixedWork {
    pub item: ExternalPostItem,
    pub also_on: Vec<String>,
}

/// Extracts a pixiv illust id from a post's `sourceUrl` / pixiv native id.
pub fn pixiv_origin(item: &ExternalPostItem) -> Option<String> {
    if item.source_id == "pixiv" {
        return Some(item.native_id.clone());
    }
    let url = item.source_url.as_str();
    let pos = url.find("pixiv.net/")?;
    let rest = &url[pos..];
    let after = rest
        .split_once("artworks/")
        .map(|(_, r)| r)
        .or_else(|| rest.split_once("illust_id=").map(|(_, r)| r))?;
    let id: String = after.chars().take_while(char::is_ascii_digit).collect();
    (!id.is_empty()).then_some(id)
}

fn sort_key_cmp(sort: WorksSort, a: &ExternalPostItem, b: &ExternalPostItem) -> std::cmp::Ordering {
    let date = |i: &ExternalPostItem| i.published_at.clone().unwrap_or_default();
    match sort {
        WorksSort::DateDesc => date(b).cmp(&date(a)),
        WorksSort::DateAsc => date(a).cmp(&date(b)),
        WorksSort::Popular => b
            .favorite_count
            .max(b.score)
            .cmp(&a.favorite_count.max(a.score)),
        WorksSort::Score => b.score.cmp(&a.score),
        WorksSort::Title => a.title.to_lowercase().cmp(&b.title.to_lowercase()),
    }
}

/// Merges per-source batches: dedups reposts onto the pixiv original (or the
/// first-seen copy) by pixiv origin / md5, records `also_on`, then sorts.
pub fn merge_works(
    batches: Vec<Vec<ExternalPostItem>>,
    sort: WorksSort,
) -> (Vec<MixedWork>, usize) {
    let mut out: Vec<MixedWork> = Vec::new();
    let mut by_key: BTreeMap<String, usize> = BTreeMap::new();
    let mut deduped = 0usize;
    // Pixiv batches first so originals win over reposts.
    let mut batches = batches;
    batches.sort_by_key(|b| b.first().map(|i| i.source_id != "pixiv").unwrap_or(true));
    for batch in batches {
        for item in batch {
            let mut keys = vec![format!("id:{}:{}", item.source_id, item.native_id)];
            if let Some(p) = pixiv_origin(&item) {
                keys.push(format!("pixiv:{p}"));
            }
            let md5 = item.md5.trim().to_ascii_lowercase();
            if !md5.is_empty() {
                keys.push(format!("md5:{md5}"));
            }
            if let Some(&idx) = keys.iter().find_map(|k| by_key.get(k)) {
                deduped += 1;
                let w = &mut out[idx];
                if w.item.source_id != item.source_id && !w.also_on.contains(&item.source_id) {
                    w.also_on.push(item.source_id.clone());
                }
                for k in keys {
                    by_key.entry(k).or_insert(idx);
                }
                continue;
            }
            let idx = out.len();
            for k in keys {
                by_key.insert(k, idx);
            }
            out.push(MixedWork {
                item,
                also_on: Vec::new(),
            });
        }
    }
    out.sort_by(|a, b| sort_key_cmp(sort, &a.item, &b.item));
    (out, deduped)
}

/// Local filters applied after merge: query (title/tags) and tag.
pub fn filter_works(
    works: Vec<MixedWork>,
    query: Option<&str>,
    tag: Option<&str>,
) -> Vec<MixedWork> {
    let q = query
        .map(|s| s.trim().to_lowercase())
        .filter(|s| !s.is_empty());
    let tag = tag.map(str::trim).filter(|s| !s.is_empty());
    works
        .into_iter()
        .filter(|w| tag.is_none_or(|t| w.item.tags.iter().any(|x| x == t)))
        .filter(|w| {
            q.as_ref().is_none_or(|q| {
                w.item.title.to_lowercase().contains(q)
                    || w.item.tags.iter().any(|t| t.to_lowercase().contains(q))
            })
        })
        .collect()
}

pub fn works_to_json(
    works: &[MixedWork],
    statuses: &[SourceStatus],
    cursor: &CompositeCursor,
    deduped: usize,
    done: bool,
) -> Value {
    let items: Vec<Value> = works
        .iter()
        .map(|w| {
            let mut v = w.item.to_summary_json();
            v["sourceDisplayName"] = json!(w.item.source_id);
            v["alsoOn"] = json!(w.also_on);
            v
        })
        .collect();
    json!({
        "items": items,
        "sources": statuses,
        "cursor": if done { Value::Null } else { json!(cursor.encode()) },
        "deduplicated": deduped,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    fn post(
        src: &str,
        id: &str,
        date: &str,
        src_url: &str,
        md5: &str,
        fav: i32,
    ) -> ExternalPostItem {
        let mut v = json!({
            "sourceId": src, "nativeId": id, "title": format!("t{id}"), "authorId": "a",
            "authorName": "a", "authorAvatarUrl": "", "rating": "g", "width": 1, "height": 1,
            "score": fav, "favoriteCount": fav, "md5": md5, "previewUrl": "", "fileUrl": "",
            "pageUrls": [], "tags": ["owl"], "mediaHeaders": {}, "description": "",
            "sourceUrl": src_url, "primaryFileType": "image", "creatorService": null,
            "attachments": [], "publishedAt": date
        });
        if id == "q" {
            v["tags"] = json!(["moon"]);
        }
        serde_json::from_value(v).unwrap()
    }

    #[test]
    fn cursor_roundtrip_and_exhaustion() {
        let mut c = CompositeCursor::default();
        assert_eq!(c.get("pixiv:1").page, 1);
        c.0.insert(
            "pixiv:1".into(),
            HandleCursor {
                page: 3,
                offset: 0,
                exhausted: true,
            },
        );
        let d = CompositeCursor::decode(Some(&c.encode())).unwrap();
        assert_eq!(d, c);
        assert!(d.all_exhausted(&["pixiv:1".into()]));
        assert!(!d.all_exhausted(&["pixiv:1".into(), "e621:tag:x".into()]));
        assert!(CompositeCursor::decode(Some("{bad")).is_err());
    }

    #[test]
    fn merge_dedups_reposts_onto_pixiv_with_also_on() {
        let pixiv = vec![post("pixiv", "100", "2026-12-02", "", "", 5)];
        let dan = vec![
            post(
                "danbooru",
                "9",
                "2026-12-03",
                "https://www.pixiv.net/artworks/100",
                "abc",
                1,
            ),
            post("danbooru", "10", "2026-12-04", "", "", 1),
        ];
        let e621 = vec![post("e621", "7", "2026-12-01", "", "ABC", 1)];
        let (w, d) = merge_works(vec![dan, e621, pixiv], WorksSort::DateDesc);
        assert_eq!(d, 2);
        assert_eq!(w.len(), 2);
        assert_eq!(w[0].item.native_id, "10");
        let orig = w.iter().find(|x| x.item.source_id == "pixiv").unwrap();
        assert_eq!(orig.also_on, vec!["danbooru", "e621"]);
    }

    #[test]
    fn sort_filter_and_capabilities() {
        let b = vec![
            post("e621", "1", "2026-01-01", "", "", 9),
            post("e621", "q", "2026-02-01", "", "", 3),
        ];
        let (w, _) = merge_works(vec![b], WorksSort::Popular);
        assert_eq!(w[0].item.native_id, "1");
        assert_eq!(filter_works(w.clone(), None, Some("moon")).len(), 1);
        assert_eq!(filter_works(w, Some("T1"), None).len(), 1);
        assert!(!WorksSort::Popular.server_side("kemono"));
        assert!(WorksSort::Score.server_side("danbooru"));
        assert_eq!(classify_error("request timed out"), SourceState::Timeout);
        assert_eq!(classify_error("HTTP 429"), SourceState::RateLimited);
    }
}
