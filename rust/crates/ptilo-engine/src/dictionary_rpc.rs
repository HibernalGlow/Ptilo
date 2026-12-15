use std::time::Duration;

use ptilo_contracts::PtiloError;
use ptilo_dictionary::{
    DictionaryError, DictionaryStore, ImportFormat, ImportOptions, RemoteTagResolutionMode,
};
use serde::Serialize;
use serde_json::{Value, json};

use crate::service::VendorPixivService;

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub(crate) struct DictionaryPresetSpec {
    pub id: &'static str,
    pub site: &'static str,
    pub input_format: &'static str,
    pub title: &'static str,
    pub description: &'static str,
    pub approx_size_mb: u32,
    pub recommended: bool,
    pub urls: &'static [&'static str],
}

pub(crate) const DICTIONARY_PRESETS: &[DictionaryPresetSpec] = &[
    DictionaryPresetSpec {
        id: "ffdkj_pixiv",
        site: "pixiv",
        input_format: "ffdkj_pixiv_sqlite",
        title: "Pixiv 中文标签词典 (ffdkj)",
        description: "每日更新 ~16.9 万条 Pixiv 日/英/中对照标签 (SQLite)",
        approx_size_mb: 15,
        recommended: true,
        urls: &[
            "https://raw.githubusercontent.com/ffdkj/Pixiv_Tag-Chinese-English-Translation-Table/main/tag.sqlite",
            "https://cdn.jsdelivr.net/gh/ffdkj/Pixiv_Tag-Chinese-English-Translation-Table@main/tag.sqlite",
        ],
    },
    DictionaryPresetSpec {
        id: "ffdkj_danbooru",
        site: "danbooru",
        input_format: "ffdkj_danbooru_sqlite",
        title: "Danbooru 中文标签词典 (ffdkj)",
        description: "约 34.2 万条 Danbooru 标签中英文对照与分类 (SQLite)",
        approx_size_mb: 25,
        recommended: true,
        urls: &[
            "https://raw.githubusercontent.com/ffdkj/ffdkj-Danbooru_Tag-Chinese-English-Translation-Table/main/tag.sqlite",
        ],
    },
    DictionaryPresetSpec {
        id: "deepghs_danbooru",
        site: "danbooru",
        input_format: "deepghs_site_tags_sqlite",
        title: "Danbooru 全量站点标签 (deepghs/site_tags)",
        description: "HuggingFace deepghs/site_tags danbooru.donmai.us 全量库",
        approx_size_mb: 440,
        recommended: false,
        urls: &[
            "https://huggingface.co/datasets/deepghs/site_tags/resolve/main/danbooru.donmai.us/tags.sqlite",
        ],
    },
    DictionaryPresetSpec {
        id: "deepghs_danbooru_wiki",
        site: "danbooru",
        input_format: "danbooru_wiki_pages_csv",
        title: "Danbooru Wiki Other names (deepghs/danbooru_wikis_full)",
        description: "约 68 MB 的 Danbooru Wiki 页 CSV，含 other_names（Pixiv/Twitter 外站别名），用于派生跨站标签映射",
        approx_size_mb: 68,
        recommended: true,
        urls: &[
            "https://huggingface.co/datasets/deepghs/danbooru_wikis_full/resolve/main/wiki_pages.csv",
        ],
    },
    DictionaryPresetSpec {
        id: "deepghs_danbooru_alias",
        site: "danbooru",
        input_format: "danbooru_tag_aliases_csv",
        title: "Danbooru Tag Aliases (deepghs/danbooru_wikis_full)",
        description: "约 3.7 MB 的 Danbooru 别名表（antecedent → consequent，仅 active），补足旧名/拼写变体的跨站映射",
        approx_size_mb: 4,
        recommended: true,
        urls: &[
            "https://huggingface.co/datasets/deepghs/danbooru_wikis_full/resolve/main/tag_aliases.csv",
        ],
    },
    DictionaryPresetSpec {
        id: "deepghs_e621",
        site: "e621",
        input_format: "deepghs_site_tags_sqlite",
        title: "e621 站点标签库 (deepghs/site_tags)",
        description: "HuggingFace deepghs/site_tags e621.net 全量标签库",
        approx_size_mb: 281,
        recommended: false,
        urls: &[
            "https://huggingface.co/datasets/deepghs/site_tags/resolve/main/e621.net/tags.sqlite",
        ],
    },
    DictionaryPresetSpec {
        id: "deepghs_gelbooru",
        site: "gelbooru",
        input_format: "deepghs_site_tags_sqlite",
        title: "Gelbooru 站点标签库 (deepghs/site_tags)",
        description: "HuggingFace deepghs/site_tags gelbooru.com 全量标签库",
        approx_size_mb: 120,
        recommended: false,
        urls: &[
            "https://huggingface.co/datasets/deepghs/site_tags/resolve/main/gelbooru.com/tags.sqlite",
        ],
    },
    DictionaryPresetSpec {
        id: "deepghs_pixiv",
        site: "pixiv",
        input_format: "deepghs_site_tags_sqlite",
        title: "Pixiv 扩展标签元数据 (deepghs/site_tags)",
        description: "HuggingFace deepghs/site_tags en.pixiv.net 全量标签库",
        approx_size_mb: 60,
        recommended: false,
        urls: &[
            "https://huggingface.co/datasets/deepghs/site_tags/resolve/main/en.pixiv.net/tags.sqlite",
        ],
    },
];

fn find_preset(id: &str) -> Option<&'static DictionaryPresetSpec> {
    DICTIONARY_PRESETS.iter().find(|p| p.id == id)
}

fn envelope(data: Value) -> Value {
    json!({ "ok": true, "data": data })
}

pub(crate) fn map_dict_error(err: DictionaryError) -> PtiloError {
    match err {
        DictionaryError::InvalidArgument(message)
        | DictionaryError::GuardViolation(message)
        | DictionaryError::InvalidData(message) => PtiloError::InvalidArgument { message },
        DictionaryError::Sqlite(e) => PtiloError::Storage {
            message: e.to_string(),
        },
        DictionaryError::Io(e) => PtiloError::Internal {
            message: format!("dictionary I/O error: {e}"),
        },
    }
}

fn opt_str<'a>(params: &'a Value, key: &str) -> Option<&'a str> {
    params
        .get(key)
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
}

fn req_str<'a>(params: &'a Value, key: &str) -> Result<&'a str, PtiloError> {
    opt_str(params, key).ok_or_else(|| PtiloError::InvalidArgument {
        message: format!("missing required string parameter: {key}"),
    })
}

fn str_list(params: &Value, key: &str) -> Vec<String> {
    params
        .get(key)
        .and_then(Value::as_array)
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

fn to_json<T: serde::Serialize>(val: T) -> Result<Value, PtiloError> {
    serde_json::to_value(val).map_err(|e| PtiloError::Internal {
        message: format!("serialize dictionary payload failed: {e}"),
    })
}

/// Synchronous local dictionary & tag resolution RPC dispatch.
pub(crate) fn try_dispatch_local(
    store: &DictionaryStore,
    method: &str,
    params: &Value,
) -> Result<Option<Value>, PtiloError> {
    let data = match method {
        "dictionary.presets" => {
            json!({ "count": DICTIONARY_PRESETS.len(), "items": DICTIONARY_PRESETS })
        }
        "dictionary.status" => to_json(store.status().map_err(map_dict_error)?)?,
        "dictionary.list_versions" => {
            let site = opt_str(params, "site").or_else(|| opt_str(params, "siteNamespace"));
            let items = store.list_versions(site).map_err(map_dict_error)?;
            json!({ "count": items.len(), "items": items })
        }
        "dictionary.rollback" => {
            let site = opt_str(params, "site")
                .or_else(|| opt_str(params, "siteNamespace"))
                .ok_or_else(|| PtiloError::InvalidArgument {
                    message: "missing required string parameter: site".into(),
                })?;
            let rev = opt_str(params, "revision").or_else(|| opt_str(params, "targetRev"));
            let entry = store.rollback(site, rev).map_err(map_dict_error)?;
            to_json(entry)?
        }
        "dictionary.override.set" => {
            let site = req_str(params, "site")?;
            let service = opt_str(params, "service");
            let raw_tag = req_str(params, "rawTag").or_else(|_| req_str(params, "raw_tag"))?;
            let locale = opt_str(params, "locale").unwrap_or("zh_CN");
            let display_name =
                req_str(params, "displayName").or_else(|_| req_str(params, "display_name"))?;
            let is_locked = params
                .get("isLocked")
                .or_else(|| params.get("is_locked"))
                .or_else(|| params.get("locked"))
                .and_then(Value::as_bool)
                .unwrap_or(false);
            let note = opt_str(params, "note").unwrap_or("");
            let rec = store
                .set_user_override(
                    site,
                    service,
                    raw_tag,
                    locale,
                    display_name,
                    is_locked,
                    note,
                )
                .map_err(map_dict_error)?;
            to_json(rec)?
        }
        "dictionary.override.delete" => {
            let site = req_str(params, "site")?;
            let service = opt_str(params, "service");
            let raw_tag = req_str(params, "rawTag").or_else(|_| req_str(params, "raw_tag"))?;
            let locale = opt_str(params, "locale").unwrap_or("zh_CN");
            let removed = store
                .delete_user_override(site, service, raw_tag, locale)
                .map_err(map_dict_error)?;
            json!({ "deleted": removed })
        }
        "dictionary.override.list" => {
            let site = opt_str(params, "site");
            let service = opt_str(params, "service");
            let locale = opt_str(params, "locale");
            let items = store
                .list_user_overrides(site, service, locale)
                .map_err(map_dict_error)?;
            json!({ "count": items.len(), "items": items })
        }
        "dictionary.alias.add" => {
            let site = req_str(params, "site")?;
            let service = opt_str(params, "service");
            let alias = req_str(params, "alias")?;
            let target = req_str(params, "targetCanonical")
                .or_else(|_| req_str(params, "target_canonical"))?;
            let locale = opt_str(params, "locale").unwrap_or("zh_CN");
            let rec = store
                .add_user_alias(site, service, alias, target, locale)
                .map_err(map_dict_error)?;
            to_json(rec)?
        }
        "dictionary.alias.delete" => {
            let site = req_str(params, "site")?;
            let service = opt_str(params, "service");
            let alias = req_str(params, "alias")?;
            let locale = opt_str(params, "locale").unwrap_or("zh_CN");
            let removed = store
                .delete_user_alias(site, service, alias, locale)
                .map_err(map_dict_error)?;
            json!({ "deleted": removed })
        }
        "dictionary.alias.list" => {
            let site = opt_str(params, "site");
            let service = opt_str(params, "service");
            let locale = opt_str(params, "locale");
            let items = store
                .list_user_aliases(site, service, locale)
                .map_err(map_dict_error)?;
            json!({ "count": items.len(), "items": items })
        }
        "tags.lookup" => {
            let site = opt_str(params, "site").unwrap_or("pixiv");
            let service = opt_str(params, "service");
            let tag = req_str(params, "tag")?;
            let locale = opt_str(params, "locale").unwrap_or("zh_CN");
            let card = store
                .lookup(site, service, tag, locale)
                .map_err(map_dict_error)?;
            json!({ "found": card.is_some(), "card": card })
        }
        "tags.correspond" => {
            let site = opt_str(params, "site").unwrap_or("pixiv");
            let service = opt_str(params, "service");
            let tag = req_str(params, "tag")?;
            let locale = opt_str(params, "locale").unwrap_or("zh_CN");
            let mut targets = str_list(params, "targets");
            targets.extend(str_list(params, "target"));
            let targets = if targets.is_empty() {
                None
            } else {
                Some(targets)
            };
            let resolution = store
                .resolve_cross_site(site, service, tag, locale, targets.as_deref())
                .map_err(map_dict_error)?;
            to_json(resolution)?
        }
        "dictionary.crosslink.build" => {
            let source = opt_str(params, "source").unwrap_or("pixiv");
            let target = opt_str(params, "target").unwrap_or("danbooru");
            let report = store
                .build_cross_site_links(source, target)
                .map_err(map_dict_error)?;
            to_json(report)?
        }
        "tags.search" => {
            let site = opt_str(params, "site").unwrap_or("pixiv");
            let service = opt_str(params, "service");
            let query = req_str(params, "query")?;
            let locale = opt_str(params, "locale").unwrap_or("zh_CN");
            let limit = params
                .get("limit")
                .and_then(Value::as_u64)
                .unwrap_or(20)
                .clamp(1, 200) as usize;
            let items = store
                .search(site, service, query, locale, limit)
                .map_err(map_dict_error)?;
            json!({ "count": items.len(), "items": items })
        }
        "tags.resolve_for_remote" => {
            let site = opt_str(params, "site").unwrap_or("pixiv");
            let service = opt_str(params, "service");
            let tags = str_list(params, "tags");
            let locale = opt_str(params, "locale").unwrap_or("zh_CN");
            let raw_mode = opt_str(params, "mode").or_else(|| opt_str(params, "tagResolutionMode"));
            let mode = RemoteTagResolutionMode::parse(raw_mode).ok_or_else(|| {
                PtiloError::InvalidArgument {
                    message: format!("unknown remote tag resolution mode: {:?}", raw_mode),
                }
            })?;
            let report = store
                .resolve_for_remote(site, service, &tags, mode, locale)
                .map_err(map_dict_error)?;
            to_json(report)?
        }
        "tags.archive.observed_list" => {
            let site = opt_str(params, "site").unwrap_or("pawchive");
            let service = req_str(params, "service")?;
            let creator_id = opt_str(params, "creatorId").or_else(|| opt_str(params, "creator_id"));
            let keyword = opt_str(params, "keyword");
            let limit = params
                .get("limit")
                .and_then(Value::as_u64)
                .unwrap_or(50)
                .clamp(1, 500) as usize;
            let items = store
                .list_observed_archive_tags(site, service, creator_id, keyword, limit)
                .map_err(map_dict_error)?;
            json!({ "count": items.len(), "items": items })
        }
        _ => return Ok(None),
    };
    Ok(Some(envelope(data)))
}

fn build_streaming_http_client(proxy_url: &str) -> Result<reqwest::Client, PtiloError> {
    let mut builder = reqwest::Client::builder()
        .connect_timeout(Duration::from_secs(20))
        .timeout(Duration::from_secs(300))
        .tcp_nodelay(true);
    let trimmed = proxy_url.trim();
    if !trimmed.is_empty() {
        let proxy = reqwest::Proxy::all(trimmed).map_err(|e| PtiloError::InvalidArgument {
            message: format!("invalid proxy url: {e}"),
        })?;
        builder = builder.proxy(proxy);
    }
    builder.build().map_err(|e| PtiloError::Internal {
        message: format!("failed to build dictionary streaming HTTP client: {e}"),
    })
}

fn expand_mirror_urls(urls: &[String], mirror: &str) -> Vec<String> {
    let prefix = match mirror.trim().to_ascii_uppercase().as_str() {
        "GH_PROXY" => Some("https://gh-proxy.com/"),
        "GHFAST" => Some("https://ghfast.top/"),
        _ => None,
    };
    let mut out = Vec::new();
    if let Some(p) = prefix {
        for url in urls {
            if url.starts_with("https://raw.githubusercontent.com/") {
                out.push(format!("{p}{url}"));
            }
        }
    }
    for url in urls {
        if !out.contains(url) {
            out.push(url.clone());
        }
    }
    out
}

async fn download_one_streaming(
    client: &reqwest::Client,
    url: &str,
) -> Result<(tempfile::NamedTempFile, u64), PtiloError> {
    use std::io::Write;
    let mut resp = client
        .get(url)
        .send()
        .await
        .map_err(|e| PtiloError::Internal {
            message: format!("download dictionary failed for {url}: {e}"),
        })?
        .error_for_status()
        .map_err(|e| PtiloError::Internal {
            message: format!("download dictionary HTTP error for {url}: {e}"),
        })?;
    let mut tmp = tempfile::NamedTempFile::new().map_err(|e| PtiloError::Internal {
        message: format!("create temp file failed: {e}"),
    })?;
    let mut total_bytes: u64 = 0;
    while let Some(chunk) = resp.chunk().await.map_err(|e| PtiloError::Internal {
        message: format!("stream dictionary chunk failed for {url}: {e}"),
    })? {
        total_bytes += chunk.len() as u64;
        tmp.write_all(&chunk).map_err(|e| PtiloError::Internal {
            message: format!("write temp dictionary file failed: {e}"),
        })?;
    }
    if total_bytes == 0 {
        return Err(PtiloError::InvalidArgument {
            message: format!("downloaded dictionary payload is empty: {url}"),
        });
    }
    tmp.as_file().sync_all().map_err(|e| PtiloError::Internal {
        message: format!("sync temp dictionary file failed: {e}"),
    })?;
    Ok((tmp, total_bytes))
}

async fn download_to_temp_candidates(
    urls: &[String],
    mirror: &str,
    proxy_url: &str,
) -> Result<tempfile::NamedTempFile, PtiloError> {
    let candidates = expand_mirror_urls(urls, mirror);
    let client = build_streaming_http_client(proxy_url)?;
    let mut errors = Vec::new();
    for url in &candidates {
        match download_one_streaming(&client, url).await {
            Ok((tmp, _bytes)) => return Ok(tmp),
            Err(err) => errors.push(format!("{url}: {err}")),
        }
    }
    Err(PtiloError::Internal {
        message: format!(
            "all dictionary download URLs failed: {}",
            errors.join(" | ")
        ),
    })
}

fn parse_import_options(params: &Value) -> ImportOptions {
    ImportOptions {
        revision: opt_str(params, "revision").map(ToOwned::to_owned),
        source_id: opt_str(params, "sourceId")
            .or_else(|| opt_str(params, "source_id"))
            .map(ToOwned::to_owned),
        min_rows: params
            .get("minRows")
            .or_else(|| params.get("min_rows"))
            .and_then(Value::as_u64)
            .unwrap_or(1)
            .max(1) as usize,
        merge_with_active: params
            .get("mergeWithActive")
            .or_else(|| params.get("merge_with_active"))
            .and_then(Value::as_bool)
            .unwrap_or(true),
        default_locale: opt_str(params, "locale").unwrap_or("zh_CN").to_string(),
    }
}

fn resolve_input_format(params: &Value) -> Result<ImportFormat, PtiloError> {
    let raw = opt_str(params, "inputFormat")
        .or_else(|| opt_str(params, "input_format"))
        .or_else(|| {
            opt_str(params, "format").filter(|f| !matches!(*f, "human" | "json" | "ndjson"))
        })
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: "missing required string parameter: inputFormat".into(),
        })?;
    ImportFormat::parse(raw).ok_or_else(|| PtiloError::InvalidArgument {
        message: format!("unsupported dictionary format: {raw}"),
    })
}

/// Async dictionary RPCs (`dictionary.import`, `dictionary.sync`, `tags.translate_batch`).
pub(crate) async fn try_dispatch_async(
    service: &VendorPixivService,
    method: &str,
    params: &Value,
) -> Option<Result<Value, PtiloError>> {
    match method {
        "dictionary.import" => Some(handle_import(service, params).await.map(envelope)),
        "dictionary.sync" => Some(handle_sync(service, params).await.map(envelope)),
        "tags.translate_batch" => Some(handle_translate_batch(service, params).await.map(envelope)),
        _ => None,
    }
}

async fn handle_import(service: &VendorPixivService, params: &Value) -> Result<Value, PtiloError> {
    let site = req_str(params, "site")?;
    let format = resolve_input_format(params)?;
    let opts = parse_import_options(params);
    if let Some(local_path) = opt_str(params, "path").or_else(|| opt_str(params, "localPath")) {
        let report = service
            .local
            .dictionary
            .import_file(site, format, std::path::Path::new(local_path), &opts)
            .map_err(map_dict_error)?;
        return to_json(report);
    }
    let mut urls: Vec<String> = Vec::new();
    if let Some(url) = opt_str(params, "url") {
        urls.push(url.to_string());
    }
    urls.extend(str_list(params, "urls"));
    if !urls.is_empty() {
        let net_cfg = service.local.load_effective_network_config();
        let proxy = net_cfg.explicit_proxy_url().unwrap_or_default();
        let mirror = opt_str(params, "mirror").unwrap_or("DIRECT");
        let tmp = download_to_temp_candidates(&urls, mirror, &proxy).await?;
        let report = service
            .local
            .dictionary
            .import_file(site, format, tmp.path(), &opts)
            .map_err(map_dict_error)?;
        return to_json(report);
    }
    Err(PtiloError::InvalidArgument {
        message: "dictionary.import requires either 'path', 'url', or 'urls'".into(),
    })
}

async fn handle_sync(service: &VendorPixivService, params: &Value) -> Result<Value, PtiloError> {
    let preset_spec = match opt_str(params, "preset") {
        Some(id) => Some(find_preset(id).ok_or_else(|| PtiloError::InvalidArgument {
            message: format!("unknown dictionary sync preset: {id}"),
        })?),
        None => None,
    };
    let mut patched = params.clone();
    if let Some(obj) = patched.as_object_mut() {
        obj.remove("format");
        if let Some(preset) = preset_spec {
            if !obj.contains_key("site") {
                obj.insert("site".into(), json!(preset.site));
            }
            if !obj.contains_key("inputFormat") && !obj.contains_key("input_format") {
                obj.insert("inputFormat".into(), json!(preset.input_format));
            }
            if !obj.contains_key("sourceId") && !obj.contains_key("source_id") {
                obj.insert("sourceId".into(), json!(preset.id));
            }
            if !obj.contains_key("url")
                && !obj.contains_key("urls")
                && !obj.contains_key("path")
                && !obj.contains_key("localPath")
            {
                obj.insert("urls".into(), json!(preset.urls));
            }
        }
    }
    handle_import(service, &patched).await
}

async fn handle_translate_batch(
    service: &VendorPixivService,
    params: &Value,
) -> Result<Value, PtiloError> {
    let site = opt_str(params, "site").unwrap_or("pixiv");
    let svc = opt_str(params, "service");
    let locale = opt_str(params, "locale").unwrap_or("zh_CN");
    let tags = str_list(params, "tags");
    let allow_online = params
        .get("allowOnlineLookup")
        .and_then(Value::as_bool)
        .unwrap_or(false);
    let allow_llm = params
        .get("allowLlmFallback")
        .and_then(Value::as_bool)
        .unwrap_or(false);

    if allow_online || allow_llm {
        return crate::dictionary_enrichment::translate_batch_with_enrichment(service, params)
            .await;
    }

    let cards = service
        .local
        .dictionary
        .translate_batch(site, svc, &tags, locale)
        .map_err(map_dict_error)?;
    let items: Vec<Value> = tags
        .iter()
        .zip(cards.into_iter())
        .map(|(tag, card)| {
            let display = card
                .as_ref()
                .and_then(|c| c.preferred_display.as_ref())
                .map(|d| d.display_name.clone());
            json!({
                "tag": tag,
                "found": card.is_some(),
                "displayName": display,
                "card": card,
            })
        })
        .collect();
    Ok(json!({
        "site": site,
        "service": svc,
        "locale": locale,
        "onlineLookupUsed": false,
        "llmFallbackUsed": false,
        "count": items.len(),
        "items": items,
    }))
}
