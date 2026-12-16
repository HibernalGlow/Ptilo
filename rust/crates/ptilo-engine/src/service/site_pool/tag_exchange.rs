use super::{PtiloError, Value, invalid, json};
use crate::discovery_and_tags::{BOORU_TO_PIXIV_JA, ZH_TO_BOORU};
use crate::external_sites::{ExternalSiteCredentials, build_http_client};
use std::collections::BTreeSet;

fn local(tag: &str, to_pixiv: bool) -> BTreeSet<String> {
    let lower = tag.to_lowercase().replace(' ', "_");
    let english = ZH_TO_BOORU
        .iter()
        .find(|(zh, _)| *zh == tag)
        .map_or(lower.as_str(), |p| p.1);
    BOORU_TO_PIXIV_JA
        .iter()
        .filter(|(en, ja)| *en == english || *ja == tag)
        .map(|&(en, ja)| {
            if to_pixiv {
                ja.to_owned()
            } else {
                en.to_owned()
            }
        })
        .collect()
}

fn aliases(pages: &Value, tag: &str, to_pixiv: bool) -> BTreeSet<String> {
    let mut out = BTreeSet::new();
    for page in pages.as_array().into_iter().flatten() {
        if page["is_deleted"] == true {
            continue;
        }
        let Some(title) = page["title"].as_str() else {
            continue;
        };
        for alias in page["other_names"]
            .as_array()
            .into_iter()
            .flatten()
            .filter_map(Value::as_str)
        {
            if to_pixiv
                && title.eq_ignore_ascii_case(tag)
                && alias.chars().any(|c| matches!(c,'ぁ'..='ヿ'|'一'..='龯'))
            {
                out.insert(alias.to_owned());
            } else if !to_pixiv && alias.eq_ignore_ascii_case(tag) {
                out.insert(title.to_owned());
            }
        }
    }
    out
}

fn failed(_: reqwest::Error) -> PtiloError {
    PtiloError::Internal {
        message: "Danbooru request failed".into(),
    }
}

#[allow(dead_code)]
pub(super) async fn candidates(args: &Value) -> Result<Value, PtiloError> {
    candidates_with_dict_opt(None, args, &ExternalSiteCredentials::default()).await
}

pub(super) async fn candidates_with_dict(
    dict: &ptilo_dictionary::DictionaryStore,
    args: &Value,
    credentials: &ExternalSiteCredentials,
) -> Result<Value, PtiloError> {
    candidates_with_dict_opt(Some(dict), args, credentials).await
}

async fn candidates_with_dict_opt(
    dict: Option<&ptilo_dictionary::DictionaryStore>,
    args: &Value,
    credentials: &ExternalSiteCredentials,
) -> Result<Value, PtiloError> {
    let tags = args["tags"]
        .as_array()
        .ok_or_else(|| invalid("missing tags"))?;
    let to_pixiv = args["targetId"] == "pixiv";
    let src_site = args["sourceId"].as_str().unwrap_or("danbooru");
    let tgt_site = args["targetId"].as_str().unwrap_or("pixiv");
    let mut rows = json!({});
    for tag in tags.iter().filter_map(Value::as_str) {
        let options = if args["sourceId"] != "pixiv" && !to_pixiv {
            let mut set = BTreeSet::new();
            if let Some(d) = dict
                && let Ok(Some(card)) = d.lookup(src_site, None, tag, "zh_CN")
            {
                set.insert(card.canonical_tag);
            }
            if set.is_empty() {
                set.insert(tag.to_owned());
            }
            set
        } else if args["wiki"] == true {
            if tags.len() != 1 {
                return Err(invalid("expected one wiki query"));
            }
            let key = if to_pixiv {
                "search[title]"
            } else {
                "search[other_names_include_any_lower_array][]"
            };
            let pages: Value = build_http_client(credentials, 12)?
                .get("https://danbooru.donmai.us/wiki_pages.json")
                .query(&[
                    (key, tag),
                    ("limit", "20"),
                    ("only", "title,other_names,is_deleted"),
                ])
                .send()
                .await
                .map_err(failed)?
                .error_for_status()
                .map_err(failed)?
                .json()
                .await
                .map_err(failed)?;
            aliases(&pages, tag, to_pixiv)
        } else {
            let mut set = BTreeSet::new();
            if let Some(d) = dict {
                if let Ok(links) = d.cross_site_links(src_site, tgt_site, tag) {
                    for link in links {
                        set.insert(link.target_canonical);
                    }
                }
                if let Ok(Some(card)) = d.lookup(tgt_site, None, tag, "zh_CN") {
                    set.insert(card.canonical_tag);
                }
            }
            set.extend(local(tag, to_pixiv));
            set
        };
        rows[tag] = json!(options);
    }
    Ok(json!({"candidates":rows}))
}

// A Danbooru saved search is a query, never a post favorite.
pub(super) async fn save(
    args: &Value,
    credentials: &ExternalSiteCredentials,
) -> Result<Value, PtiloError> {
    let tag = args["tag"].as_str().unwrap_or_default();
    let login = args["login"].as_str().unwrap_or_default();
    let key = args["apiKey"].as_str().unwrap_or_default();
    if args["targetId"] != "danbooru"
        || login.is_empty()
        || key.is_empty()
        || tag.is_empty()
        || tag.starts_with(['-', '~'])
        || tag.contains(['*', '?'])
        || tag.chars().any(char::is_whitespace)
    {
        return Err(invalid(
            "expected one tag and a configured Danbooru account",
        ));
    }
    let client = build_http_client(credentials, 15)?;
    let base = "https://danbooru.donmai.us";
    let matched: Value = client
        .get(format!("{base}/tags.json"))
        .basic_auth(login, Some(key))
        .query(&[("search[name]", tag), ("limit", "1")])
        .send()
        .await
        .map_err(failed)?
        .error_for_status()
        .map_err(failed)?
        .json()
        .await
        .map_err(failed)?;
    if matched[0]["name"] != tag {
        return Err(invalid("unknown Danbooru tag"));
    }
    let existing: Value = client
        .get(format!("{base}/saved_searches.json"))
        .basic_auth(login, Some(key))
        .query(&[("search[query]", tag), ("limit", "100")])
        .send()
        .await
        .map_err(failed)?
        .error_for_status()
        .map_err(failed)?
        .json()
        .await
        .map_err(failed)?;
    if existing
        .as_array()
        .ok_or_else(|| invalid("invalid search response"))?
        .iter()
        .any(|s| s["query"] == tag)
    {
        return Ok(json!({"saved":true,"created":false}));
    }
    let response: Value = client
        .post(format!("{base}/saved_searches.json"))
        .basic_auth(login, Some(key))
        .json(&json!({"saved_search":{"query":tag}}))
        .send()
        .await
        .map_err(failed)?
        .error_for_status()
        .map_err(failed)?
        .json()
        .await
        .map_err(failed)?;
    if response["query"] != tag || !response["id"].is_number() {
        return Err(invalid("unconfirmed saved search"));
    }
    Ok(json!({"saved":true,"created":true}))
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn site_tags_candidates() {
        assert_eq!(
            local("ブルーアーカイブ", false),
            BTreeSet::from(["blue_archive".into()])
        );
        assert_eq!(
            local("blue_archive", true),
            BTreeSet::from(["ブルーアーカイブ".into()])
        );
        assert_eq!(local("風景", false).len(), 2);
        assert!(local("unknown", true).is_empty());
        let wiki = json!([{"title":"example","other_names":["例","サンプル"]},{"title":"extra","other_names":["例外"]}]);
        assert_eq!(
            aliases(&wiki, "例", false),
            BTreeSet::from(["example".into()])
        );
        assert_eq!(aliases(&wiki, "example", true).len(), 2);
    }
}
