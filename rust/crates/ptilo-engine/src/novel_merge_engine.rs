use std::cmp::Ordering;
use std::collections::{BTreeMap, HashMap};
use std::io::{Cursor, Write};

use ptilo_contracts::PtiloError;
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};
use zip::write::SimpleFileOptions;
use zip::{CompressionMethod, ZipWriter};

/// Cross-series novel merge & smart sorting engine (1:1 framework-agnostic Rust port
/// of Ptilo `7ff4aa32f` `NovelMergeSortEngine` + `DefaultNovelExportGateway`).
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct NovelMergeCandidate {
    #[serde(default)]
    pub id: String,
    #[serde(default)]
    pub title: String,
    #[serde(default)]
    pub author_id: i64,
    #[serde(default)]
    pub author_name: String,
    #[serde(default)]
    pub series_id: Option<i64>,
    #[serde(default)]
    pub series_title: Option<String>,
    #[serde(default)]
    pub text_length: usize,
    #[serde(default)]
    pub total_bookmarks: i64,
    #[serde(default)]
    pub create_date: String,
    #[serde(default)]
    pub content: String,
    #[serde(default)]
    pub series_order_hint: Option<i64>,
}

impl NovelMergeCandidate {
    pub fn numeric_id(&self) -> i64 {
        self.id.trim().parse::<i64>().unwrap_or(0)
    }

    pub fn effective_length(&self) -> usize {
        if self.text_length > 0 {
            self.text_length
        } else {
            self.content.chars().count()
        }
    }
}

/// Semantic chapter order key:
/// - `tier`: `-1` = prologue/intro, `0` = main chapter, `1` = epilogue, `2` = extra/bonus/IF
/// - `major_number`: primary chapter number (Chinese, Arabic, English, Roman, bracket)
/// - `minor_number`: sub-part order (`上/前=1`, `中=2`, `下/后=3`, `完结=4`)
#[derive(Debug, Clone, Copy, PartialEq)]
pub struct ChapterOrderKey {
    pub tier: i8,
    pub major_number: Option<f64>,
    pub minor_number: i8,
}

impl ChapterOrderKey {
    pub fn cmp_key(&self, other: &Self) -> Ordering {
        if self.tier != other.tier {
            return self.tier.cmp(&other.tier);
        }
        match (self.major_number, other.major_number) {
            (Some(a), Some(b)) => a
                .partial_cmp(&b)
                .unwrap_or(Ordering::Equal)
                .then_with(|| self.minor_number.cmp(&other.minor_number)),
            (Some(_), None) => Ordering::Less,
            (None, Some(_)) => Ordering::Greater,
            (None, None) => self.minor_number.cmp(&other.minor_number),
        }
    }
}

pub fn sort_candidates(
    items: &[NovelMergeCandidate],
    mode: &str,
    custom_order_ids: &[String],
) -> Vec<NovelMergeCandidate> {
    if items.len() <= 1 {
        return items.to_vec();
    }
    let mut out = items.to_vec();
    match mode.to_ascii_lowercase().as_str() {
        "custom" => {
            if !custom_order_ids.is_empty() {
                let order: HashMap<&str, usize> = custom_order_ids
                    .iter()
                    .enumerate()
                    .map(|(i, id)| (id.as_str(), i))
                    .collect();
                let mut indexed: Vec<(usize, NovelMergeCandidate)> =
                    out.into_iter().enumerate().collect();
                indexed.sort_by_key(|(idx, item)| {
                    (
                        order.get(item.id.as_str()).copied().unwrap_or(usize::MAX),
                        *idx,
                    )
                });
                out = indexed.into_iter().map(|(_, item)| item).collect();
            }
        }
        "series_group_then_chapter" => out = sort_by_series_group(out),
        "author_group_then_series" => out = sort_by_author_group(out),
        "title_natural_asc" => out.sort_by(cmp_natural_title),
        "title_natural_desc" => out.sort_by(|a, b| cmp_natural_title(b, a)),
        "publish_time_asc" => out.sort_by(cmp_publish_time),
        "publish_time_desc" => out.sort_by(|a, b| cmp_publish_time(b, a)),
        "bookmarks_desc" => out.sort_by(|a, b| {
            b.total_bookmarks
                .cmp(&a.total_bookmarks)
                .then_with(|| a.numeric_id().cmp(&b.numeric_id()))
        }),
        "word_count_desc" => out.sort_by(|a, b| {
            b.effective_length()
                .cmp(&a.effective_length())
                .then_with(|| a.numeric_id().cmp(&b.numeric_id()))
        }),
        "word_count_asc" => out.sort_by(|a, b| {
            a.effective_length()
                .cmp(&b.effective_length())
                .then_with(|| a.numeric_id().cmp(&b.numeric_id()))
        }),
        _ => out = sort_smart_auto(out), // "smart_auto" default
    }
    out
}

pub fn suggest_book_title(items: &[NovelMergeCandidate]) -> String {
    if items.is_empty() {
        return "小说合集".into();
    }
    if items.len() == 1 {
        let t = items[0].title.trim();
        return if t.is_empty() {
            format!("小说 #{}", items[0].id)
        } else {
            t.to_string()
        };
    }
    let series_titles: Vec<&str> = unique_non_empty(
        items
            .iter()
            .filter_map(|i| i.series_title.as_deref().map(str::trim)),
    );
    if series_titles.len() == 1
        && items.iter().all(|i| {
            i.series_title
                .as_deref()
                .is_some_and(|s| !s.trim().is_empty())
        })
    {
        return format!("{}（合集）", series_titles[0]);
    }
    let authors: Vec<&str> = unique_non_empty(items.iter().map(|i| i.author_name.trim()));
    if authors.len() == 1 {
        format!("{} 小说合集（{}篇）", authors[0], items.len())
    } else if series_titles.len() > 1 {
        format!(
            "跨系列小说合集（{}系列 · {}篇）",
            series_titles.len(),
            items.len()
        )
    } else {
        format!("自定义小说合集（{}篇）", items.len())
    }
}

pub fn summarize_authors(items: &[NovelMergeCandidate]) -> String {
    let authors: Vec<&str> = unique_non_empty(items.iter().map(|i| i.author_name.trim()));
    match authors.len() {
        0 => "未知作者".into(),
        1 => authors[0].to_string(),
        2..=3 => authors.join("、"),
        n => format!("{} 等 {} 位作者", authors[..3].join("、"), n),
    }
}

pub fn extract_chapter_rank(raw_title: &str) -> ChapterOrderKey {
    let title = normalize_fullwidth_digits(raw_title).trim().to_string();
    let lower = title.to_lowercase();

    let tier = if contains_any(
        &lower,
        &[
            "序章",
            "序幕",
            "序言",
            "前言",
            "楔子",
            "引子",
            "プロローグ",
            "prologue",
            "intro",
        ],
    ) {
        -1
    } else if contains_any(
        &lower,
        &[
            "番外", "外传", "外傳", "后记", "後記", "特典", "闲话", "閑話", "幕间", "幕間", "if线",
            "if線", "extra", "omake", "bonus",
        ],
    ) {
        2
    } else if contains_any(
        &lower,
        &[
            "终章",
            "終章",
            "尾声",
            "尾聲",
            "完结篇",
            "完結編",
            "エピローグ",
            "epilogue",
        ],
    ) {
        1
    } else {
        0
    };

    let minor = extract_part_sub_order(&title);
    let major = extract_major_number(&title);
    if major.is_none() && minor != 0 && tier == 0 {
        return ChapterOrderKey {
            tier: 0,
            major_number: Some(minor as f64),
            minor_number: 0,
        };
    }
    ChapterOrderKey {
        tier,
        major_number: major,
        minor_number: minor,
    }
}

pub fn natural_compare(a: &str, b: &str) -> Ordering {
    let na = normalize_fullwidth_digits(a).trim().to_lowercase();
    let nb = normalize_fullwidth_digits(b).trim().to_lowercase();
    crate::dart_migrated::natural_cmp(&na, &nb)
}

/// Renders merged novels to TXT, Markdown, or standalone HTML5.
pub fn render_merged_text(items: &[NovelMergeCandidate], book_title: &str, format: &str) -> String {
    let authors = summarize_authors(items);
    match format.to_ascii_lowercase().as_str() {
        "md" | "markdown" => {
            let mut out = format!(
                "# {book_title}\n\n> 作者：{authors} · 共 {} 篇\n\n",
                items.len()
            );
            for (idx, item) in items.iter().enumerate() {
                out.push_str(&format!(
                    "## 第 {} 章 · {}（{}）\n\n",
                    idx + 1,
                    item.title,
                    item.author_name
                ));
                if let Some(series) = item
                    .series_title
                    .as_deref()
                    .filter(|s| !s.trim().is_empty())
                {
                    out.push_str(&format!("> 系列：{series}\n\n"));
                }
                out.push_str(item.content.trim());
                out.push_str("\n\n");
            }
            out.trim().to_string()
        }
        "html" | "htm" => {
            let mut out = format!(
                "<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\"><title>{}</title>\
                 <style>body{{max-width:44em;margin:2rem auto;padding:0 1.2rem;line-height:1.85;font-family:system-ui,sans-serif;}}\
                 h1{{border-bottom:1px solid #ddd;padding-bottom:.4rem;}}nav ol{{line-height:1.7;}}\
                 article{{margin-top:2.4rem;}}p{{text-indent:2em;margin:.7rem 0;}}</style></head><body>\
                 <h1>{}</h1><p>作者：{} · 共 {} 篇</p><nav><ol>",
                escape_xml(book_title),
                escape_xml(book_title),
                escape_xml(&authors),
                items.len()
            );
            for (idx, item) in items.iter().enumerate() {
                out.push_str(&format!(
                    "<li><a href=\"#ch-{}\">{}</a></li>",
                    idx + 1,
                    escape_xml(&item.title)
                ));
            }
            out.push_str("</ol></nav>");
            for (idx, item) in items.iter().enumerate() {
                out.push_str(&format!(
                    "<article id=\"ch-{}\"><h2>第 {} 章 · {}</h2>",
                    idx + 1,
                    idx + 1,
                    escape_xml(&item.title)
                ));
                for line in item.content.replace("\r\n", "\n").split('\n') {
                    let t = line.trim();
                    if !t.is_empty() {
                        out.push_str(&format!("<p>{}</p>", escape_xml(t)));
                    }
                }
                out.push_str("</article>");
            }
            out.push_str("</body></html>");
            out
        }
        _ => {
            let mut out = format!("{book_title}\n作者：{authors} · 共 {} 篇\n\n", items.len());
            for (idx, item) in items.iter().enumerate() {
                out.push_str(&format!(
                    "第 {} 章 {} - {}\n",
                    idx + 1,
                    item.title,
                    item.author_name
                ));
                if let Some(series) = item
                    .series_title
                    .as_deref()
                    .filter(|s| !s.trim().is_empty())
                {
                    out.push_str(&format!("系列：{series}\n"));
                }
                out.push('\n');
                out.push_str(item.content.trim());
                out.push_str("\n\n");
            }
            out.trim().to_string()
        }
    }
}

/// Builds a valid EPUB 3.0 archive in pure Rust using the `zip` crate.
pub fn build_merged_epub_bytes(
    items: &[NovelMergeCandidate],
    book_title: &str,
) -> Result<Vec<u8>, PtiloError> {
    let authors = summarize_authors(items);
    let mut cursor = Cursor::new(Vec::new());
    {
        let mut zip = ZipWriter::new(&mut cursor);
        let stored = SimpleFileOptions::default().compression_method(CompressionMethod::Stored);
        let deflated = SimpleFileOptions::default().compression_method(CompressionMethod::Deflated);

        zip.start_file("mimetype", stored).map_err(zip_err)?;
        zip.write_all(b"application/epub+zip").map_err(io_err)?;

        zip.start_file("META-INF/container.xml", deflated)
            .map_err(zip_err)?;
        zip.write_all(
            br#"<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
  <rootfiles>
    <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
  </rootfiles>
</container>"#,
        )
        .map_err(io_err)?;

        let mut manifest = String::from(
            r#"<item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>"#,
        );
        let mut spine = String::new();
        let mut nav_items = String::new();

        for (idx, item) in items.iter().enumerate() {
            let n = idx + 1;
            let filename = format!("chapter_{n:04}.xhtml");
            manifest.push_str(&format!(
                "\n    <item id=\"ch{n}\" href=\"{filename}\" media-type=\"application/xhtml+xml\"/>"
            ));
            spine.push_str(&format!("\n    <itemref idref=\"ch{n}\"/>"));
            nav_items.push_str(&format!(
                "\n      <li><a href=\"{filename}\">{}</a></li>",
                escape_xml(&item.title)
            ));

            let mut body = format!("<h1>{}</h1>", escape_xml(&item.title));
            for line in item.content.replace("\r\n", "\n").split('\n') {
                let t = line.trim();
                if !t.is_empty() {
                    body.push_str(&format!("<p>{}</p>", escape_xml(t)));
                }
            }
            let xhtml = format!(
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\
                 <!DOCTYPE html><html xmlns=\"http://www.w3.org/1999/xhtml\" lang=\"zh-CN\">\
                 <head><meta charset=\"utf-8\"/><title>{}</title></head><body>{}</body></html>",
                escape_xml(&item.title),
                body
            );
            zip.start_file(format!("OEBPS/{filename}"), deflated)
                .map_err(zip_err)?;
            zip.write_all(xhtml.as_bytes()).map_err(io_err)?;
        }

        let nav_xhtml = format!(
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\
             <!DOCTYPE html><html xmlns=\"http://www.w3.org/1999/xhtml\" xmlns:epub=\"http://www.idpf.org/2007/ops\" lang=\"zh-CN\">\
             <head><meta charset=\"utf-8\"/><title>{}</title></head>\
             <body><nav epub:type=\"toc\"><h1>目录</h1><ol>{}\n    </ol></nav></body></html>",
            escape_xml(book_title),
            nav_items
        );
        zip.start_file("OEBPS/nav.xhtml", deflated)
            .map_err(zip_err)?;
        zip.write_all(nav_xhtml.as_bytes()).map_err(io_err)?;

        let opf = format!(
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\
             <package xmlns=\"http://www.idpf.org/2007/opf\" version=\"3.0\" unique-identifier=\"bookid\">\
             <metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">\
             <dc:identifier id=\"bookid\">urn:venire:novel-merge</dc:identifier>\
             <dc:title>{}</dc:title><dc:creator>{}</dc:creator><dc:language>zh-CN</dc:language>\
             </metadata><manifest>\n    {}\n  </manifest><spine>{}\n  </spine></package>",
            escape_xml(book_title),
            escape_xml(&authors),
            manifest,
            spine
        );
        zip.start_file("OEBPS/content.opf", deflated)
            .map_err(zip_err)?;
        zip.write_all(opf.as_bytes()).map_err(io_err)?;
        zip.finish().map_err(zip_err)?;
    }
    Ok(cursor.into_inner())
}

pub fn try_dispatch_novel_merge(method: &str, params: &Value) -> Result<Option<Value>, PtiloError> {
    match method {
        "novel.merge.sort" => {
            let items: Vec<NovelMergeCandidate> = parse_candidates(params)?;
            let mode = params
                .get("sortMode")
                .and_then(Value::as_str)
                .unwrap_or("smart_auto");
            let custom_ids = parse_string_vec(params.get("customOrderIds"));
            let sorted = sort_candidates(&items, mode, &custom_ids);
            let suggested_title = suggest_book_title(&sorted);
            let author_summary = summarize_authors(&sorted);
            Ok(Some(json!({
                "ok": true,
                "data": {
                    "sortMode": mode,
                    "suggestedTitle": suggested_title,
                    "authorSummary": author_summary,
                    "items": sorted,
                }
            })))
        }
        "novel.merge" => {
            let items: Vec<NovelMergeCandidate> = parse_candidates(params)?;
            let sort_mode = params
                .get("sortMode")
                .and_then(Value::as_str)
                .unwrap_or_else(|| {
                    if params
                        .get("smartSort")
                        .and_then(Value::as_bool)
                        .unwrap_or(true)
                    {
                        "smart_auto"
                    } else {
                        "custom"
                    }
                });
            let custom_ids = parse_string_vec(params.get("customOrderIds"));
            let sorted = sort_candidates(&items, sort_mode, &custom_ids);
            let book_title = params
                .get("bookTitle")
                .and_then(Value::as_str)
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .map(ToOwned::to_owned)
                .unwrap_or_else(|| suggest_book_title(&sorted));
            let format = params
                .get("format")
                .and_then(Value::as_str)
                .unwrap_or("txt");
            let output_path = params
                .get("outputPath")
                .and_then(Value::as_str)
                .filter(|s| !s.trim().is_empty());

            if format.eq_ignore_ascii_case("epub") {
                let bytes = build_merged_epub_bytes(&sorted, &book_title)?;
                if let Some(path) = output_path {
                    std::fs::write(path, &bytes).map_err(io_err)?;
                }
                return Ok(Some(json!({
                    "ok": true,
                    "data": {
                        "bookTitle": book_title,
                        "authorSummary": summarize_authors(&sorted),
                        "format": "epub",
                        "chapterCount": sorted.len(),
                        "sizeBytes": bytes.len(),
                        "outputPath": output_path,
                    }
                })));
            }

            let merged = render_merged_text(&sorted, &book_title, format);
            if let Some(path) = output_path {
                std::fs::write(path, &merged).map_err(io_err)?;
            }
            Ok(Some(json!({
                "ok": true,
                "data": {
                    "bookTitle": book_title,
                    "authorSummary": summarize_authors(&sorted),
                    "format": format,
                    "chapterCount": sorted.len(),
                    "charCount": merged.chars().count(),
                    "text": merged,
                    "outputPath": output_path,
                }
            })))
        }
        _ => Ok(None),
    }
}

fn parse_candidates(params: &Value) -> Result<Vec<NovelMergeCandidate>, PtiloError> {
    let raw = params
        .get("items")
        .cloned()
        .ok_or_else(|| PtiloError::InvalidArgument {
            message: "missing items array".into(),
        })?;
    serde_json::from_value(raw).map_err(|e| PtiloError::InvalidArgument {
        message: format!("invalid novel merge items: {e}"),
    })
}

fn parse_string_vec(val: Option<&Value>) -> Vec<String> {
    val.and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .filter_map(|v| {
                    v.as_str()
                        .map(ToOwned::to_owned)
                        .or_else(|| v.as_i64().map(|n| n.to_string()))
                })
                .collect()
        })
        .unwrap_or_default()
}

fn series_group_key(item: &NovelMergeCandidate) -> Option<String> {
    if let Some(sid) = item.series_id.filter(|&id| id > 0) {
        return Some(format!("sid:{sid}"));
    }
    if let Some(t) = item
        .series_title
        .as_deref()
        .map(str::trim)
        .filter(|s| !s.is_empty())
    {
        return Some(format!("stitle:{}", t.to_lowercase()));
    }
    None
}

fn sort_smart_auto(items: Vec<NovelMergeCandidate>) -> Vec<NovelMergeCandidate> {
    let mut groups: BTreeMap<Option<String>, Vec<NovelMergeCandidate>> = BTreeMap::new();
    for item in items {
        groups
            .entry(series_group_key(&item))
            .or_default()
            .push(item);
    }
    let mut entries: Vec<(Option<String>, Vec<NovelMergeCandidate>)> = groups.into_iter().collect();
    entries.sort_by(|a, b| {
        a.0.is_none()
            .cmp(&b.0.is_none())
            .then_with(|| {
                let min_a =
                    a.1.iter()
                        .map(|x| {
                            if x.create_date.is_empty() {
                                "9999-99-99"
                            } else {
                                &x.create_date
                            }
                        })
                        .min()
                        .unwrap_or("9999-99-99");
                let min_b =
                    b.1.iter()
                        .map(|x| {
                            if x.create_date.is_empty() {
                                "9999-99-99"
                            } else {
                                &x.create_date
                            }
                        })
                        .min()
                        .unwrap_or("9999-99-99");
                min_a.cmp(min_b)
            })
            .then_with(|| {
                let id_a =
                    a.1.iter()
                        .map(NovelMergeCandidate::numeric_id)
                        .min()
                        .unwrap_or(0);
                let id_b =
                    b.1.iter()
                        .map(NovelMergeCandidate::numeric_id)
                        .min()
                        .unwrap_or(0);
                id_a.cmp(&id_b)
            })
    });
    let mut result = Vec::new();
    for (_, mut grp) in entries {
        grp.sort_by(cmp_chapter_within_series);
        result.extend(grp);
    }
    result
}

fn sort_by_series_group(items: Vec<NovelMergeCandidate>) -> Vec<NovelMergeCandidate> {
    let mut groups: BTreeMap<Option<String>, Vec<NovelMergeCandidate>> = BTreeMap::new();
    for item in items {
        groups
            .entry(series_group_key(&item))
            .or_default()
            .push(item);
    }
    let mut entries: Vec<(Option<String>, Vec<NovelMergeCandidate>)> = groups.into_iter().collect();
    entries.sort_by(|a, b| {
        a.0.is_none().cmp(&b.0.is_none()).then_with(|| {
            let ta =
                a.1.first()
                    .and_then(|x| x.series_title.as_deref())
                    .unwrap_or("");
            let tb =
                b.1.first()
                    .and_then(|x| x.series_title.as_deref())
                    .unwrap_or("");
            natural_compare(ta, tb)
        })
    });
    let mut result = Vec::new();
    for (_, mut grp) in entries {
        grp.sort_by(cmp_chapter_within_series);
        result.extend(grp);
    }
    result
}

fn sort_by_author_group(items: Vec<NovelMergeCandidate>) -> Vec<NovelMergeCandidate> {
    let mut by_author: BTreeMap<String, Vec<NovelMergeCandidate>> = BTreeMap::new();
    for item in items {
        let key = {
            let trimmed = item.author_name.trim().to_lowercase();
            if trimmed.is_empty() {
                format!("id:{}", item.author_id)
            } else {
                trimmed
            }
        };
        by_author.entry(key).or_default().push(item);
    }
    let mut entries: Vec<(String, Vec<NovelMergeCandidate>)> = by_author.into_iter().collect();
    entries.sort_by(|a, b| {
        let na = a.1.first().map(|x| x.author_name.as_str()).unwrap_or("");
        let nb = b.1.first().map(|x| x.author_name.as_str()).unwrap_or("");
        natural_compare(na, nb)
    });
    let mut result = Vec::new();
    for (_, grp) in entries {
        result.extend(sort_by_series_group(grp));
    }
    result
}

fn cmp_chapter_within_series(a: &NovelMergeCandidate, b: &NovelMergeCandidate) -> Ordering {
    if let (Some(ha), Some(hb)) = (a.series_order_hint, b.series_order_hint)
        && ha != hb
    {
        return ha.cmp(&hb);
    }
    let ra = extract_chapter_rank(&a.title);
    let rb = extract_chapter_rank(&b.title);
    ra.cmp_key(&rb)
        .then_with(|| cmp_publish_time(a, b))
        .then_with(|| natural_compare(&a.title, &b.title))
}

fn cmp_natural_title(a: &NovelMergeCandidate, b: &NovelMergeCandidate) -> Ordering {
    natural_compare(&a.title, &b.title).then_with(|| a.numeric_id().cmp(&b.numeric_id()))
}

fn cmp_publish_time(a: &NovelMergeCandidate, b: &NovelMergeCandidate) -> Ordering {
    let da = a.create_date.trim();
    let db = b.create_date.trim();
    if !da.is_empty() && !db.is_empty() && da != db {
        da.cmp(db)
    } else {
        a.numeric_id().cmp(&b.numeric_id())
    }
}

fn extract_major_number(title: &str) -> Option<f64> {
    if let Some(n) = extract_chinese_chapter_num(title) {
        return Some(n);
    }
    if let Some(n) = extract_english_chapter_num(title) {
        return Some(n);
    }
    if let Some(n) = extract_first_number_token(title) {
        return Some(n);
    }
    extract_roman_numeral(title).map(|n| n as f64)
}

fn extract_chinese_chapter_num(title: &str) -> Option<f64> {
    let chars: Vec<char> = title.chars().collect();
    for i in 0..chars.len() {
        if chars[i] != '第' {
            continue;
        }
        let mut j = i + 1;
        while j < chars.len() && chars[j].is_whitespace() {
            j += 1;
        }
        let start = j;
        while j < chars.len()
            && (is_cn_num_char(chars[j]) || chars[j].is_ascii_digit() || chars[j] == '.')
        {
            j += 1;
        }
        if j > start {
            let mut k = j;
            while k < chars.len() && chars[k].is_whitespace() {
                k += 1;
            }
            if k < chars.len() && "章話话回节節卷集篇部幕".contains(chars[k]) {
                let token: String = chars[start..j].iter().collect();
                if let Some(val) = parse_cn_or_arabic(&token) {
                    return Some(val);
                }
            }
        }
    }
    None
}

fn extract_english_chapter_num(title: &str) -> Option<f64> {
    let lower = title.to_ascii_lowercase();
    for kw in [
        "chapter", "episode", "volume", "part", "stage", "scene", "ch", "ep", "vol", "act",
    ] {
        if let Some(pos) = lower.find(kw) {
            let after = &lower[pos + kw.len()..];
            let trimmed = after.trim_start_matches([' ', '.', '#', ':', '-']);
            let num_str: String = trimmed
                .chars()
                .take_while(|c| c.is_ascii_digit() || *c == '.')
                .collect();
            if let Ok(n) = num_str.parse::<f64>() {
                return Some(n);
            }
        }
    }
    None
}

fn extract_first_number_token(title: &str) -> Option<f64> {
    let mut buf = String::new();
    for ch in title.chars() {
        if ch.is_ascii_digit() || (ch == '.' && !buf.is_empty() && !buf.contains('.')) {
            buf.push(ch);
        } else if !buf.is_empty() {
            if let Ok(v) = buf.parse::<f64>() {
                return Some(v);
            }
            buf.clear();
        }
    }
    if !buf.is_empty() {
        return buf.parse::<f64>().ok();
    }
    None
}

fn extract_roman_numeral(title: &str) -> Option<i32> {
    for raw in title.split(|c: char| !c.is_ascii_alphabetic()) {
        let s = raw.to_ascii_uppercase();
        if s.is_empty() || !s.chars().all(|c| matches!(c, 'I' | 'V' | 'X')) {
            continue;
        }
        let mut sum = 0i32;
        let mut prev = 0i32;
        for ch in s.chars().rev() {
            let v = match ch {
                'I' => 1,
                'V' => 5,
                'X' => 10,
                _ => return None,
            };
            if v < prev {
                sum -= v;
            } else {
                sum += v;
            }
            prev = v;
        }
        if (1..=29).contains(&sum) {
            return Some(sum);
        }
    }
    None
}

fn extract_part_sub_order(title: &str) -> i8 {
    for (kw, order) in [
        ("上篇", 1),
        ("上卷", 1),
        ("上册", 1),
        ("上集", 1),
        ("前篇", 1),
        ("前編", 1),
        ("前编", 1),
        ("中篇", 2),
        ("中卷", 2),
        ("中册", 2),
        ("中集", 2),
        ("下篇", 3),
        ("下卷", 3),
        ("下册", 3),
        ("下集", 3),
        ("后篇", 3),
        ("後編", 3),
        ("后编", 3),
        ("完结", 4),
        ("完結", 4),
    ] {
        if title.contains(kw) {
            return order;
        }
    }
    if title.ends_with("上") || title.contains("(上)") || title.contains("（上）") {
        return 1;
    }
    if title.ends_with("中") || title.contains("(中)") || title.contains("（中）") {
        return 2;
    }
    if title.ends_with("下") || title.contains("(下)") || title.contains("（下）") {
        return 3;
    }
    0
}

fn is_cn_num_char(c: char) -> bool {
    "零〇一二两兩三四五六七八九十百千万萬".contains(c)
}

fn parse_cn_or_arabic(token: &str) -> Option<f64> {
    if let Ok(v) = token.parse::<f64>() {
        return Some(v);
    }
    let mut total = 0i64;
    let mut section = 0i64;
    let mut number = 0i64;
    let mut matched = false;
    for ch in token.chars() {
        let digit = match ch {
            '零' | '〇' => Some(0),
            '一' => Some(1),
            '二' | '两' | '兩' => Some(2),
            '三' => Some(3),
            '四' => Some(4),
            '五' => Some(5),
            '六' => Some(6),
            '七' => Some(7),
            '八' => Some(8),
            '九' => Some(9),
            _ => None,
        };
        if let Some(d) = digit {
            number = d;
            matched = true;
            continue;
        }
        let unit = match ch {
            '十' => Some(10),
            '百' => Some(100),
            '千' => Some(1000),
            '万' | '萬' => Some(10000),
            _ => None,
        };
        if let Some(u) = unit {
            matched = true;
            if u == 10000 {
                section = (section + number) * u;
                total += section;
                section = 0;
                number = 0;
            } else {
                let effective = if number == 0 && u == 10 { 1 } else { number };
                section += effective * u;
                number = 0;
            }
        }
    }
    if matched {
        Some((total + section + number) as f64)
    } else {
        None
    }
}

fn normalize_fullwidth_digits(s: &str) -> String {
    s.chars()
        .map(|c| {
            if ('０'..='９').contains(&c) {
                char::from_u32('0' as u32 + (c as u32 - '０' as u32)).unwrap_or(c)
            } else {
                c
            }
        })
        .collect()
}

fn contains_any(haystack: &str, needles: &[&str]) -> bool {
    needles.iter().any(|n| haystack.contains(n))
}

fn unique_non_empty<'a>(iter: impl Iterator<Item = &'a str>) -> Vec<&'a str> {
    let mut seen = Vec::new();
    for s in iter {
        if !s.is_empty() && !seen.contains(&s) {
            seen.push(s);
        }
    }
    seen
}

fn escape_xml(s: &str) -> String {
    s.replace('&', "&amp;")
        .replace('<', "&lt;")
        .replace('>', "&gt;")
        .replace('"', "&quot;")
}

fn io_err(err: std::io::Error) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}

fn zip_err(err: zip::result::ZipError) -> PtiloError {
    PtiloError::Storage {
        message: err.to_string(),
    }
}
