use serde_json::Value;

fn private(key: &str) -> bool {
    let normalized = key.to_ascii_lowercase().replace(['-', '_'], "");
    normalized.split('.').any(|k| {
        matches!(
            k,
            "ptiloaccount"
                | "authorization"
                | "sessionid"
                | "syncsecrets"
                | "syncconfig"
                | "cookie"
                | "cookies"
        ) || k.ends_with("password")
            || k.ends_with("apikey")
            || k.ends_with("secret")
            || (k.ends_with("token") && k != "shapetoken")
    })
}

// Legacy configurations contain nested JSON strings, including in widget settings.
// Re-encode only changed strings to preserve equality and the content fingerprint.
pub(crate) fn strip_cloud_credentials(value: &mut Value) -> bool {
    fn visit(value: &mut Value, depth: usize) -> bool {
        if depth > 128 {
            *value = Value::Null;
            return true;
        }
        match value {
            Value::Object(map) => {
                let size = map.len();
                map.retain(|k, _| !private(k));
                let mut changed = size != map.len();
                for child in map.values_mut() {
                    changed |= visit(child, depth + 1);
                }
                changed
            }
            Value::Array(items) => {
                let mut changed = false;
                for item in items {
                    changed |= visit(item, depth + 1);
                }
                changed
            }
            Value::String(text) if text.trim_start().starts_with(['{', '[']) => {
                if let Ok(mut inner) = serde_json::from_str::<Value>(text)
                    && visit(&mut inner, depth + 1)
                {
                    *text = inner.to_string();
                    return true;
                }
                false
            }
            _ => false,
        }
    }
    visit(value, 0)
}

#[test]
fn sync_excludes_nested_secrets_before_fingerprinting() {
    use serde_json::json;
    let nested = json!({"ptiloAccount":{"accessToken":"private"},"settings":[{"api_key":"private","shapeToken":"round","cookie":"private"}]});
    for raw in [None, Some(nested.to_string())] {
        let merged = json!({"settings":{"ptiloAccount":nested.to_string(),"theme":"light"},"settingsJson":nested.to_string()});
        let env =
            crate::ptilo_compat_sync::build_cmp_sync_envelope_value(&merged, raw.as_deref(), 1);
        assert!(!env.to_string().contains("private"));
        assert!(env.to_string().contains("round"));
    }
}
