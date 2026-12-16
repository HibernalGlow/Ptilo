use ptilo_contracts::PtiloError;
use ptilo_dictionary::{DictionaryStore, TranslationSource};
use serde_json::{Value, json};
use venire_translation_core::{Provider, Request as TranslationRequest, Translator};

use crate::dictionary_rpc::map_dict_error;
use crate::external_sites::{ExternalPostItem, ExternalSiteCredentials, ExternalSiteEngine};
use crate::service::VendorPixivService;

fn opt_str<'a>(params: &'a Value, key: &str) -> Option<&'a str> {
    params
        .get(key)
        .and_then(Value::as_str)
        .map(str::trim)
        .filter(|s| !s.is_empty())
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

pub(crate) fn record_pixiv_illust_tags(
    dict: &DictionaryStore,
    illust: &pixiv_client::models::illust::Illust,
) {
    let Some(tags) = illust.tags.as_deref() else {
        return;
    };
    for tag in tags {
        let name = tag.name.trim();
        let Some(tr) = tag
            .translated_name
            .as_deref()
            .map(str::trim)
            .filter(|s| !s.is_empty())
        else {
            continue;
        };
        if !name.is_empty() {
            let _ = dict.upsert_online_cache(
                "pixiv",
                None,
                name,
                "zh_CN",
                tr,
                "",
                "",
                "",
                TranslationSource::SiteNative,
                "pixiv_app_api",
                0.95,
                None,
            );
        }
    }
}

pub(crate) fn record_pixiv_value_tags(dict: &DictionaryStore, items: &[Value]) {
    for item in items {
        let Some(details) = item.get("tagDetails").and_then(Value::as_array) else {
            continue;
        };
        for detail in details {
            let Some(name) = detail
                .get("name")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
            else {
                continue;
            };
            let Some(tr) = detail
                .get("translatedName")
                .or_else(|| detail.get("translated_name"))
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
            else {
                continue;
            };
            let _ = dict.upsert_online_cache(
                "pixiv",
                None,
                name,
                "zh_CN",
                tr,
                "",
                "",
                "",
                TranslationSource::SiteNative,
                "pixiv_app_api",
                0.95,
                None,
            );
        }
    }
}

pub(crate) fn record_booru_wiki(
    dict: &DictionaryStore,
    site: &str,
    title: &str,
    markdown_body: &str,
) {
    if title.trim().is_empty() || markdown_body.trim().is_empty() {
        return;
    }
    let _ = dict.upsert_online_cache(
        site,
        None,
        title,
        "zh_CN",
        "",
        "",
        markdown_body,
        "",
        TranslationSource::OnlineCache,
        "booru_wiki",
        0.9,
        None,
    );
}

pub(crate) fn record_booru_tag_metadata(
    dict: &DictionaryStore,
    site: &str,
    items: &[crate::external_sites::commentary_and_wiki::ExternalTagMetadata],
) {
    for item in items {
        let name = item.name.trim();
        if name.is_empty() {
            continue;
        }
        let _ = dict.upsert_online_cache(
            site,
            None,
            name,
            "zh_CN",
            "",
            "",
            "",
            &item.category,
            TranslationSource::OnlineCache,
            "booru_tag_metadata",
            0.85,
            None,
        );
    }
}

pub(crate) fn record_pawchive_posts(
    dict: &DictionaryStore,
    site_id: &str,
    items: &[ExternalPostItem],
) {
    for item in items {
        let Some(svc) = item
            .creator_service
            .as_deref()
            .map(str::trim)
            .filter(|s| !s.is_empty())
        else {
            continue;
        };
        if item.tags.is_empty() {
            continue;
        }
        let _ = dict.record_observed_archive_tags(site_id, svc, &item.author_id, &item.tags);
    }
}

pub(crate) fn record_pawchive_json_posts(
    dict: &DictionaryStore,
    site_id: &str,
    service: &str,
    creator_id: &str,
    items: &[Value],
) {
    let clean_svc = service.trim();
    if clean_svc.is_empty() {
        return;
    }
    for item in items {
        let tags: Vec<String> = item
            .get("tags")
            .and_then(Value::as_array)
            .map(|arr| {
                arr.iter()
                    .filter_map(Value::as_str)
                    .map(str::trim)
                    .filter(|s| !s.is_empty())
                    .map(ToOwned::to_owned)
                    .collect()
            })
            .unwrap_or_default();
        if tags.is_empty() {
            continue;
        }
        let cid = item
            .get("authorId")
            .or_else(|| item.get("user"))
            .and_then(Value::as_str)
            .unwrap_or(creator_id);
        let _ = dict.record_observed_archive_tags(site_id, clean_svc, cid, &tags);
    }
}

fn pixiv_web_base(params: &Value) -> String {
    if let Some(b) = opt_str(params, "pixivWebBaseUrl") {
        return b.trim_end_matches('/').to_string();
    }
    if let Ok(env_b) = std::env::var("PTILO_PIXIV_WEB_BASE_URL")
        && !env_b.trim().is_empty()
    {
        return env_b.trim().trim_end_matches('/').to_string();
    }
    "https://www.pixiv.net".to_string()
}

fn bcp47_locale(locale: &str) -> String {
    match locale.trim() {
        "" | "zh_CN" => "zh-CN".to_string(),
        "zh_TW" => "zh-TW".to_string(),
        other => other.replace('_', "-"),
    }
}

async fn lookup_pixiv_web_tag_info(
    dict: &DictionaryStore,
    base_url: &str,
    tag: &str,
    locale: &str,
    credentials: &crate::external_sites::ExternalSiteCredentials,
) -> bool {
    let Ok(client) = crate::external_sites::build_http_client(credentials, 15) else {
        return false;
    };
    let encoded: String = url::form_urlencoded::byte_serialize(tag.as_bytes()).collect();
    let url = format!("{base_url}/ajax/tag/info?tag={encoded}&lang=zh");
    let Ok(resp) = client
        .get(&url)
        .header("Referer", format!("{base_url}/"))
        .send()
        .await
    else {
        return false;
    };
    if !resp.status().is_success() {
        return false;
    }
    let Ok(body) = resp.json::<Value>().await else {
        return false;
    };
    let trans_map = body
        .get("body")
        .and_then(|b| b.get("tagTranslation"))
        .or_else(|| body.get("tagTranslation"));
    let Some(entry) = trans_map.and_then(|m| m.get(tag).or_else(|| m.as_object()?.values().next()))
    else {
        return false;
    };
    let zh = entry.get("zh").and_then(Value::as_str).unwrap_or("").trim();
    let en = entry.get("en").and_then(Value::as_str).unwrap_or("").trim();
    let romaji = entry
        .get("romaji")
        .and_then(Value::as_str)
        .unwrap_or("")
        .trim();
    if zh.is_empty() && en.is_empty() {
        return false;
    }
    let display = if !zh.is_empty() { zh } else { en };
    let desc = if !romaji.is_empty() {
        format!("romaji: {romaji}")
    } else {
        String::new()
    };
    let _ = dict.upsert_online_cache(
        "pixiv",
        None,
        tag,
        locale,
        display,
        en,
        &desc,
        "",
        TranslationSource::SiteNative,
        "pixiv_web_ajax",
        0.95,
        None,
    );
    true
}

/// Opt-in online & LLM enrichment flow (`allowOnlineLookup` and `allowLlmFallback` both default to false).
pub(crate) async fn translate_batch_with_enrichment(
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

    let (ns, _) = ptilo_dictionary::normalize_site_scope(site, svc);
    let pixiv_credentials = service.external_site_credentials(params, "pixiv");

    let mut online_used = false;
    let mut llm_used = false;
    let initial_cards = service
        .local
        .dictionary
        .translate_batch(site, svc, &tags, locale)
        .map_err(map_dict_error)?;

    let mut missing_after_online = Vec::new();
    let web_base = pixiv_web_base(params);
    for (tag, card) in tags.iter().zip(initial_cards.iter()) {
        let has_display = card
            .as_ref()
            .and_then(|c| c.preferred_display.as_ref())
            .is_some();
        if has_display {
            continue;
        }
        let mut resolved_online = false;
        if allow_online && ns == "pixiv" {
            online_used = true;
            resolved_online = lookup_pixiv_web_tag_info(
                &service.local.dictionary,
                &web_base,
                tag,
                locale,
                &pixiv_credentials,
            )
            .await;
        }
        if !resolved_online {
            missing_after_online.push(tag.clone());
        }
    }

    if allow_llm && !missing_after_online.is_empty() {
        if let Some(raw_provider) = params.get("llmProvider").filter(|v| v.is_object()) {
            let provider: Provider = serde_json::from_value(raw_provider.clone()).map_err(|e| {
                PtiloError::InvalidArgument {
                    message: format!("invalid llmProvider config: {e}"),
                }
            })?;
            let req = TranslationRequest {
                provider,
                source: opt_str(params, "sourceLocale").map(bcp47_locale),
                target: bcp47_locale(locale),
                texts: missing_after_online.clone(),
            };
            let translator = Translator::default();
            match translator.translate(&req).await {
                Ok(outputs) => {
                    llm_used = true;
                    for (raw_tag, translated) in missing_after_online.iter().zip(outputs.iter()) {
                        let _ = service.local.dictionary.upsert_online_cache(
                            site,
                            svc,
                            raw_tag,
                            locale,
                            translated,
                            "",
                            "",
                            "",
                            TranslationSource::LlmFallback,
                            "llm_fallback",
                            0.6,
                            None,
                        );
                    }
                }
                Err(err) => {
                    return Err(PtiloError::Internal {
                        message: format!("LLM tag translation fallback failed: {err}"),
                    });
                }
            }
        }
    }

    // Also inspect Pawchive health or credentials unused suppression
    let _ = (
        ExternalSiteEngine::Pawchive,
        ExternalSiteCredentials::default(),
    );

    let final_cards = service
        .local
        .dictionary
        .translate_batch(site, svc, &tags, locale)
        .map_err(map_dict_error)?;
    let items: Vec<Value> = tags
        .iter()
        .zip(final_cards.into_iter())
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
        "onlineLookupUsed": online_used,
        "llmFallbackUsed": llm_used,
        "count": items.len(),
        "items": items,
    }))
}
