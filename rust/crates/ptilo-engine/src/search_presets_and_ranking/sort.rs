/// 将 CMP / 旧版排序枚举名归一为 Ptilo 小写排序键。
pub fn normalize_search_sort(raw: &str) -> String {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return "popular_desc".to_string();
    }
    match trimmed.to_ascii_uppercase().as_str() {
        "POPULAR_DESC" | "BOOKMARK_DESC" => "popular_desc".to_string(),
        "DATE_DESC" => "date_desc".to_string(),
        "DATE_ASC" => "date_asc".to_string(),
        "POPULAR_MALE_DESC" => "popular_male_desc".to_string(),
        "POPULAR_FEMALE_DESC" => "popular_female_desc".to_string(),
        _ => trimmed.to_string(),
    }
}
