use super::*;

/// Project the common Ptilo detail shape without creating a Pixiv identifier or public media URL.
/// The message number is only meaningful together with its signed chat ID.
pub(super) fn project(message: MessageSummary) -> Value {
    let mut item = json!(&message);
    let (kind, w, h) = if let Some(v) = message.video {
        ("video", v.width, v.height)
    } else if let Some(img) = message.image {
        ("illust", img.width, img.height)
    } else {
        ("text", 0, 0)
    };
    let meta = message.attribution;
    let date = chrono::DateTime::from_timestamp_millis(message.sent_at_ms).map(|d| d.to_rfc3339());
    let title: String = message
        .text
        .lines()
        .map(str::trim)
        .find(|s| !s.is_empty())
        .unwrap_or("")
        .chars()
        .take(80)
        .collect();
    item["work"] = json!({
        "key":format!("telegram:{}:{}",message.chat_id,message.id),
        "summary":{
            "id":message.id,"title":title,"type":kind,"width":w,"height":h,"pageCount":1,
            "authorId":message.sender_id,"authorName":meta.sender_name,
            "tags":meta.tags,"tagDetails":meta.tags.iter().map(|t|json!({"name":t})).collect::<Vec<_>>(),
            "totalViews":meta.views,"createDate":date,
        },
        "caption":message.text
    });
    item
}
