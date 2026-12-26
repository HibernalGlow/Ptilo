use std::collections::{HashMap, HashSet};

use ptilo_storage::{ReactionSubject, SqliteReactionRepository, clamp_rating_to_tenths};
use rusqlite::Connection;
use serde_json::Value;

use crate::reactions::{has_table, resolve_artist_subject_key, resolve_keep_state};

#[derive(Debug, Clone, Default)]
pub(crate) struct ReactionFilterSpec {
    pub artwork_emoji_ids: Vec<String>,
    pub artwork_match_mode: String,
    pub artist_emoji_ids: Vec<String>,
    pub artist_match_mode: String,
    pub keep_scope: String,
    pub rating_scope: String,
    pub min_rating_tenths: Option<i64>,
    pub max_rating_tenths: Option<i64>,
}

impl ReactionFilterSpec {
    pub fn is_active(&self) -> bool {
        !self.artwork_emoji_ids.is_empty()
            || !self.artist_emoji_ids.is_empty()
            || matches!(
                self.keep_scope.as_str(),
                "plain_keep_only" | "reacted_only" | "kept_only"
            )
            || matches!(self.rating_scope.as_str(), "rated_only" | "unrated_only")
            || self.min_rating_tenths.is_some()
            || self.max_rating_tenths.is_some()
    }
}

fn parse_emoji_id_list(val: Option<&Value>) -> Vec<String> {
    val.and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .map(ToOwned::to_owned)
                .collect()
        })
        .unwrap_or_default()
}

fn parse_match_mode(val: Option<&Value>) -> String {
    match val
        .and_then(Value::as_str)
        .map(|s| s.trim().to_ascii_lowercase())
        .as_deref()
    {
        Some("all") => "all".to_string(),
        Some("exclude") => "exclude".to_string(),
        _ => "any".to_string(),
    }
}

fn parse_keep_scope(val: Option<&Value>) -> String {
    match val
        .and_then(Value::as_str)
        .map(|s| s.trim().to_ascii_lowercase())
        .as_deref()
    {
        Some("plain_keep_only") => "plain_keep_only".to_string(),
        Some("reacted_only") => "reacted_only".to_string(),
        Some("kept_only") => "kept_only".to_string(),
        _ => "all".to_string(),
    }
}

fn parse_rating_scope(val: Option<&Value>) -> String {
    match val
        .and_then(Value::as_str)
        .map(|s| s.trim().to_ascii_lowercase())
        .as_deref()
    {
        Some("rated_only") => "rated_only".to_string(),
        Some("unrated_only") => "unrated_only".to_string(),
        _ => "all".to_string(),
    }
}

fn parse_rating_tenths(val: Option<&Value>) -> Option<i64> {
    let raw = val?.as_f64()?;
    clamp_rating_to_tenths(raw).ok()
}

pub(crate) fn parse_reaction_filter(params: &Value) -> Option<ReactionFilterSpec> {
    let rf = params.get("reactionFilter").filter(|v| v.is_object())?;
    let spec = ReactionFilterSpec {
        artwork_emoji_ids: parse_emoji_id_list(rf.get("artworkEmojiIds")),
        artwork_match_mode: parse_match_mode(rf.get("artworkMatchMode")),
        artist_emoji_ids: parse_emoji_id_list(rf.get("artistEmojiIds")),
        artist_match_mode: parse_match_mode(rf.get("artistMatchMode")),
        keep_scope: parse_keep_scope(rf.get("keepScope")),
        rating_scope: parse_rating_scope(rf.get("ratingScope")),
        min_rating_tenths: parse_rating_tenths(rf.get("minRating")),
        max_rating_tenths: parse_rating_tenths(rf.get("maxRating")),
    };
    spec.is_active().then_some(spec)
}

fn item_artwork_parts(item: &Value) -> (String, String, String) {
    let source_id = item
        .get("sourceId")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or("pixiv")
        .to_ascii_lowercase();
    let native_id = item
        .get("id")
        .and_then(|v| {
            v.as_str()
                .map(|s| s.trim().to_string())
                .or_else(|| v.as_i64().map(|n| n.to_string()))
        })
        .or_else(|| {
            item.get("numericId")
                .and_then(Value::as_i64)
                .filter(|&n| n > 0)
                .map(|n| n.to_string())
        })
        .unwrap_or_default();
    (format!("{source_id}:{native_id}"), source_id, native_id)
}

fn raw_artist_key_for_item(item: &Value) -> Option<String> {
    if let Some(identity_id) = item
        .get("artistIdentityId")
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
    {
        return Some(if identity_id.starts_with("identity:") {
            identity_id.to_string()
        } else {
            format!("identity:{identity_id}")
        });
    }
    if let Some(raw) = item
        .get("artistKey")
        .or_else(|| item.get("artistId"))
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
    {
        return Some(raw.to_string());
    }
    if let Some(uid) = item
        .get("numericArtistId")
        .or_else(|| item.get("authorId"))
        .and_then(|v| {
            v.as_i64()
                .filter(|&n| n > 0)
                .or_else(|| v.as_str()?.trim().parse::<i64>().ok().filter(|&n| n > 0))
        })
    {
        return Some(format!("pixiv:{uid}"));
    }
    None
}

fn match_emoji_set(active: &HashSet<String>, required: &[String], mode: &str) -> bool {
    if required.is_empty() {
        return true;
    }
    match mode {
        "all" => required.iter().all(|id| active.contains(id)),
        "exclude" => !required.iter().any(|id| active.contains(id)),
        _ => required.iter().any(|id| active.contains(id)),
    }
}

pub(crate) fn item_canonical_artwork_key(item: &Value) -> String {
    item_artwork_parts(item).0
}

pub(crate) fn load_equivalent_tags_for_items(
    conn: Option<&Connection>,
    items: &[Value],
) -> HashMap<String, Vec<String>> {
    let mut out = HashMap::new();
    let Some(conn) = conn else {
        return out;
    };
    if items.is_empty()
        || !has_table(conn, "ptilo_reaction_emojis")
        || !has_table(conn, "ptilo_reactions")
    {
        return out;
    }
    let mut emoji_to_tag: HashMap<String, String> = HashMap::new();
    if let Ok(mut stmt) = conn.prepare(
        "SELECT emojiId, equivalentTag FROM ptilo_reaction_emojis \
         WHERE deletedAt IS NULL AND equivalentTag IS NOT NULL AND TRIM(equivalentTag) <> '';",
    ) && let Ok(rows) =
        stmt.query_map([], |r| Ok((r.get::<_, String>(0)?, r.get::<_, String>(1)?)))
    {
        for row in rows.flatten() {
            let trimmed = row.1.trim().to_ascii_lowercase();
            if !trimmed.is_empty() {
                emoji_to_tag.insert(row.0, trimmed);
            }
        }
    }
    if emoji_to_tag.is_empty() {
        return out;
    }
    let mut seen_keys = HashSet::new();
    let mut keys = Vec::new();
    for item in items {
        let key = item_canonical_artwork_key(item);
        if seen_keys.insert(key.clone()) {
            keys.push(key);
        }
    }
    let repo = SqliteReactionRepository::new(conn);
    if let Ok(by_work) = repo.batch_list_subject_emoji_ids(ReactionSubject::Artwork, &keys) {
        for (art_key, emoji_ids) in by_work {
            let mut tags = Vec::new();
            for eid in emoji_ids {
                if let Some(tag) = emoji_to_tag.get(&eid)
                    && !tags.contains(tag)
                {
                    tags.push(tag.clone());
                }
            }
            if !tags.is_empty() {
                out.insert(art_key, tags);
            }
        }
    }
    out
}

pub(crate) struct ReactionFilterLookup {
    artwork_reactions: HashMap<String, HashSet<String>>,
    artwork_ratings: HashMap<String, i64>,
    artwork_kept: HashMap<String, bool>,
    artist_reactions: HashMap<String, HashSet<String>>,
    artist_ratings: HashMap<String, i64>,
    artist_key_aliases: HashMap<String, String>,
}

impl ReactionFilterLookup {
    pub fn artwork_rating_tenths(&self, item: &Value) -> Option<i64> {
        let (art_key, _, _) = item_artwork_parts(item);
        self.artwork_ratings.get(&art_key).copied()
    }

    pub fn load(conn: Option<&Connection>, items: &[Value], account_id: i64) -> Self {
        let mut lookup = Self {
            artwork_reactions: HashMap::new(),
            artwork_ratings: HashMap::new(),
            artwork_kept: HashMap::new(),
            artist_reactions: HashMap::new(),
            artist_ratings: HashMap::new(),
            artist_key_aliases: HashMap::new(),
        };

        for item in items {
            let (art_key, _, _) = item_artwork_parts(item);
            let inline_art = parse_emoji_id_list(item.get("artworkReactions"));
            if !inline_art.is_empty() {
                lookup
                    .artwork_reactions
                    .entry(art_key.clone())
                    .or_default()
                    .extend(inline_art);
            }
            if let Some(tenths) = parse_rating_tenths(item.get("userRating")) {
                lookup.artwork_ratings.insert(art_key.clone(), tenths);
            }
            if let Some(kept) = item.get("isKept").and_then(Value::as_bool) {
                lookup.artwork_kept.insert(art_key, kept);
            }
            if let Some(raw_artist) = raw_artist_key_for_item(item) {
                let inline_artist = parse_emoji_id_list(item.get("artistReactions"));
                if !inline_artist.is_empty() {
                    lookup
                        .artist_reactions
                        .entry(raw_artist)
                        .or_default()
                        .extend(inline_artist);
                }
            }
        }

        let Some(conn) = conn else {
            return lookup;
        };
        if !has_table(conn, "ptilo_reactions") {
            return lookup;
        }
        let repo = SqliteReactionRepository::new(conn);
        let has_ratings_table = has_table(conn, "ptilo_reaction_ratings");

        let mut art_keys_set = HashSet::new();
        let mut art_parts = Vec::new();
        let mut raw_artist_keys = HashSet::new();

        for item in items {
            let (art_key, source_id, native_id) = item_artwork_parts(item);
            if !native_id.is_empty() && art_keys_set.insert(art_key.clone()) {
                art_parts.push((art_key, source_id, native_id));
            }
            if let Some(raw_artist) = raw_artist_key_for_item(item) {
                raw_artist_keys.insert(raw_artist);
            }
        }

        if !art_parts.is_empty() {
            let key_refs: Vec<String> = art_parts.iter().map(|(k, _, _)| k.clone()).collect();
            if let Ok(by_work) =
                repo.batch_list_subject_emoji_ids(ReactionSubject::Artwork, &key_refs)
            {
                for (k, emojis) in by_work {
                    lookup
                        .artwork_reactions
                        .entry(k)
                        .or_default()
                        .extend(emojis);
                }
            }
            if has_ratings_table
                && let Ok(by_rating) = repo.batch_get_ratings(ReactionSubject::Artwork, &key_refs)
            {
                lookup.artwork_ratings.extend(by_rating);
            }
            for (art_key, source_id, native_id) in art_parts {
                if let Ok((is_kept, _)) =
                    resolve_keep_state(conn, account_id, &source_id, &native_id)
                {
                    let reacted = lookup
                        .artwork_reactions
                        .get(&art_key)
                        .is_some_and(|s| !s.is_empty());
                    let rated = lookup.artwork_ratings.contains_key(&art_key);
                    lookup
                        .artwork_kept
                        .insert(art_key, is_kept || reacted || rated);
                }
            }
        }

        let mut canonical_artist_keys = Vec::new();
        let mut seen_canonical = HashSet::new();
        for raw_artist in raw_artist_keys {
            let resolved =
                resolve_artist_subject_key(conn, &raw_artist).unwrap_or(raw_artist.clone());
            lookup
                .artist_key_aliases
                .insert(raw_artist, resolved.clone());
            if seen_canonical.insert(resolved.clone()) {
                canonical_artist_keys.push(resolved);
            }
        }
        if !canonical_artist_keys.is_empty() {
            if let Ok(by_artist) =
                repo.batch_list_subject_emoji_ids(ReactionSubject::Artist, &canonical_artist_keys)
            {
                for (k, emojis) in by_artist {
                    lookup.artist_reactions.entry(k).or_default().extend(emojis);
                }
            }
            if has_ratings_table
                && let Ok(by_artist_rating) =
                    repo.batch_get_ratings(ReactionSubject::Artist, &canonical_artist_keys)
            {
                lookup.artist_ratings.extend(by_artist_rating);
            }
        }

        lookup
    }

    pub fn matches_item(&self, item: &Value, spec: &ReactionFilterSpec) -> bool {
        let (art_key, _, _) = item_artwork_parts(item);
        let empty = HashSet::new();
        let art_set = self.artwork_reactions.get(&art_key).unwrap_or(&empty);
        if !match_emoji_set(art_set, &spec.artwork_emoji_ids, &spec.artwork_match_mode) {
            return false;
        }

        let artist_set = raw_artist_key_for_item(item)
            .and_then(|raw| {
                let canonical = self.artist_key_aliases.get(&raw).unwrap_or(&raw);
                self.artist_reactions
                    .get(canonical)
                    .or_else(|| self.artist_reactions.get(&raw))
            })
            .unwrap_or(&empty);
        if !match_emoji_set(artist_set, &spec.artist_emoji_ids, &spec.artist_match_mode) {
            return false;
        }

        let art_rating = self.artwork_ratings.get(&art_key).copied();
        match spec.rating_scope.as_str() {
            "rated_only" if art_rating.is_none() => return false,
            "unrated_only" if art_rating.is_some() => return false,
            _ => {}
        }
        if spec.min_rating_tenths.is_some() || spec.max_rating_tenths.is_some() {
            let Some(score) = art_rating else {
                return false;
            };
            if let Some(min) = spec.min_rating_tenths
                && score < min
            {
                return false;
            }
            if let Some(max) = spec.max_rating_tenths
                && score > max
            {
                return false;
            }
        }

        let is_kept = self.artwork_kept.get(&art_key).copied().unwrap_or(false)
            || !art_set.is_empty()
            || art_rating.is_some();
        match spec.keep_scope.as_str() {
            "plain_keep_only" => is_kept && art_set.is_empty() && art_rating.is_none(),
            "reacted_only" => !art_set.is_empty(),
            "kept_only" => is_kept,
            _ => true,
        }
    }
}

#[cfg(test)]
mod tests {
    use serde_json::{Value, json};

    use crate::LocalEngine;

    fn ok_data(engine: &LocalEngine, method: &str, params: Value) -> Value {
        let resp = engine
            .try_dispatch(method, &params)
            .expect(method)
            .expect("handled");
        assert_eq!(resp["ok"], true, "method {method} failed: {resp}");
        resp["data"].clone()
    }

    #[test]
    fn reaction_filter_supports_any_all_exclude_cross_scope_linked_identity_and_keep_scopes() {
        let engine = LocalEngine::open_in_memory().unwrap();

        ok_data(
            &engine,
            "reactions.toggle",
            json!({"subjectType": "artwork", "subjectKey": "pixiv:101", "emojiId": "heart"}),
        );
        ok_data(
            &engine,
            "reactions.toggle",
            json!({"subjectType": "artwork", "subjectKey": "pixiv:101", "emojiId": "fire"}),
        );
        ok_data(
            &engine,
            "reactions.toggle",
            json!({"subjectType": "artwork", "subjectKey": "pixiv:102", "emojiId": "style"}),
        );
        ok_data(
            &engine,
            "keep.add",
            json!({"artworkId": 103, "sourceId": "pixiv", "nativeId": "103"}),
        );

        // Link Pixiv 123 and Kemono Fanbox 456 under one cross-site identity,
        // and add artist-scope 'style' reaction.
        ok_data(
            &engine,
            "artist.link",
            json!({
                "workspaceId": "123",
                "targetWorkspaceId": "booru:kemono:fanbox:456"
            }),
        );
        ok_data(
            &engine,
            "reactions.toggle",
            json!({"subjectType": "artist", "workspaceId": "123", "emojiId": "style"}),
        );

        let items = json!([
            {"id": "101", "sourceId": "pixiv", "artistId": "artist:123", "title": "A"},
            {"id": "102", "sourceId": "pixiv", "artistId": "123", "title": "B"},
            {"id": "103", "sourceId": "pixiv", "artistId": "artist:999", "title": "C"},
            {"id": "k1", "sourceId": "kemono", "artistId": "booru:kemono:fanbox:456", "title": "K1"}
        ]);

        // ALL match: heart + fire -> only 101
        let all_res = ok_data(
            &engine,
            "collection.filter",
            json!({
                "items": items,
                "reactionFilter": {
                    "artworkEmojiIds": ["heart", "fire"],
                    "artworkMatchMode": "all"
                }
            }),
        );
        assert_eq!(all_res["totalCount"], 1);
        assert_eq!(all_res["items"][0]["id"], "101");

        // EXCLUDE fire -> 102, 103, k1
        let exc_res = ok_data(
            &engine,
            "collection.filter",
            json!({
                "items": items,
                "reactionFilter": {
                    "artworkEmojiIds": ["fire"],
                    "artworkMatchMode": "exclude"
                }
            }),
        );
        assert_eq!(exc_res["totalCount"], 3);

        // Cross-scope: artist 'style' AND artwork 'fire' -> 101 only
        let cross_res = ok_data(
            &engine,
            "collection.filter",
            json!({
                "items": items,
                "reactionFilter": {
                    "artistEmojiIds": ["style"],
                    "artistMatchMode": "any",
                    "artworkEmojiIds": ["fire"],
                    "artworkMatchMode": "any"
                }
            }),
        );
        assert_eq!(cross_res["totalCount"], 1);
        assert_eq!(cross_res["items"][0]["id"], "101");

        // Linked artist identity matches Pixiv 101/102 AND Kemono Fanbox k1
        let artist_only = ok_data(
            &engine,
            "collection.filter",
            json!({
                "items": items,
                "reactionFilter": {
                    "artistEmojiIds": ["style"],
                    "artistMatchMode": "any"
                }
            }),
        );
        let ids: Vec<&str> = artist_only["items"]
            .as_array()
            .unwrap()
            .iter()
            .filter_map(|v| v["id"].as_str())
            .collect();
        assert_eq!(ids, vec!["101", "102", "k1"]);

        // Keep scope: plain_keep_only -> 103; reacted_only -> 101, 102
        let plain_only = ok_data(
            &engine,
            "collection.filter",
            json!({
                "items": items,
                "reactionFilter": {"keepScope": "plain_keep_only"}
            }),
        );
        assert_eq!(plain_only["totalCount"], 1);
        assert_eq!(plain_only["items"][0]["id"], "103");

        let reacted_only = ok_data(
            &engine,
            "collection.filter",
            json!({
                "items": items,
                "reactionFilter": {"keepScope": "reacted_only"}
            }),
        );
        assert_eq!(reacted_only["totalCount"], 2);
    }
}
