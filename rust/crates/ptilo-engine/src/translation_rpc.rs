use std::sync::OnceLock;

use serde_json::{Value, json};
use venire_translation_core::{Error, Request, Translator};

static TRANSLATOR: OnceLock<Translator> = OnceLock::new();

pub(super) async fn translate(params: Value) -> Value {
    let Ok(request) = serde_json::from_value::<Request>(params) else {
        return failure("INVALID_ARGUMENT", "invalid translation request", false);
    };
    match TRANSLATOR
        .get_or_init(Translator::default)
        .translate(&request)
        .await
    {
        Ok(texts) => crate::service::envelope(json!({ "texts": texts })),
        Err(error) => match error {
            Error::Invalid(_) => failure("INVALID_ARGUMENT", &error.to_string(), false),
            Error::InvalidResponse => {
                failure("TRANSLATION_INVALID_RESPONSE", &error.to_string(), true)
            }
            Error::Credentials => failure("TRANSLATION_CREDENTIALS", &error.to_string(), false),
            Error::RateLimited => failure("TRANSLATION_RATE_LIMITED", &error.to_string(), true),
            Error::UnsupportedLanguage => failure(
                "TRANSLATION_UNSUPPORTED_LANGUAGE",
                &error.to_string(),
                false,
            ),
            Error::Provider(_) => failure("TRANSLATION_PROVIDER_ERROR", &error.to_string(), false),
            Error::Http(_) | Error::Transport => {
                failure("TRANSLATION_UNAVAILABLE", &error.to_string(), true)
            }
        },
    }
}

fn failure(code: &str, message: &str, retryable: bool) -> Value {
    json!({"ok": false, "error": {"code": code, "message": message, "retryable": retryable}})
}
