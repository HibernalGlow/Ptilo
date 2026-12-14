use std::sync::OnceLock;

use serde_json::{Value, json};
use venire_translation_core::{Error, Request, TranslationPlan, Translator};

static TRANSLATOR: OnceLock<Translator> = OnceLock::new();

pub(super) async fn translate(params: Value) -> Value {
    let translator = TRANSLATOR.get_or_init(Translator::default);
    if params.get("providers").is_some() {
        let Ok(plan) = serde_json::from_value::<TranslationPlan>(params) else {
            return failure("INVALID_ARGUMENT", "invalid translation plan", false);
        };
        return match translator.translate_plan(&plan).await {
            Ok(fields) => {
                let providers: Vec<Option<usize>> = fields
                    .iter()
                    .map(|field| field.as_ref().and_then(|(_, provider)| *provider))
                    .collect();
                let texts: Vec<Option<String>> = fields
                    .into_iter()
                    .map(|field| field.map(|(text, _)| text))
                    .collect();
                crate::service::envelope(json!({ "texts": texts, "providers": providers }))
            }
            Err(error) => translation_error(error),
        };
    }
    let Ok(request) = serde_json::from_value::<Request>(params) else {
        return failure("INVALID_ARGUMENT", "invalid translation request", false);
    };
    match translator.translate(&request).await {
        Ok(texts) => crate::service::envelope(json!({ "texts": texts })),
        Err(error) => translation_error(error),
    }
}

fn translation_error(error: Error) -> Value {
    match error {
        Error::Invalid(_) => failure("INVALID_ARGUMENT", &error.to_string(), false),
        Error::InvalidResponse => failure("TRANSLATION_INVALID_RESPONSE", &error.to_string(), true),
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
    }
}

fn failure(code: &str, message: &str, retryable: bool) -> Value {
    json!({"ok": false, "error": {"code": code, "message": message, "retryable": retryable}})
}
