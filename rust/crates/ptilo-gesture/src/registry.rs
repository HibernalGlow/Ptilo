use serde::{Deserialize, Serialize};

use crate::builtin::built_in_templates;
use crate::recognizer::{
    GestureRecognitionResult, GestureRecognizerConfig, HybridGestureRecognizer,
};
use crate::types::{GestureStroke, GestureTemplate};

pub const SCOPE_GLOBAL: &str = "global";

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct GestureCommandBinding {
    pub id: String,
    pub gesture_id: String,
    pub action_id: String,
    #[serde(default = "default_scope")]
    pub scope: String,
    #[serde(default)]
    pub label: String,
    #[serde(default = "default_enabled")]
    pub enabled: bool,
}

fn default_scope() -> String {
    SCOPE_GLOBAL.to_string()
}

fn default_enabled() -> bool {
    true
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct GestureEngineConfig {
    #[serde(default = "default_format_version")]
    pub format_version: i32,
    #[serde(default)]
    pub custom_templates: Vec<GestureTemplate>,
    #[serde(default)]
    pub bindings: Vec<GestureCommandBinding>,
    #[serde(default = "default_min_score_threshold")]
    pub min_score_threshold: f32,
}

fn default_format_version() -> i32 {
    1
}

fn default_min_score_threshold() -> f32 {
    0.78
}

impl Default for GestureEngineConfig {
    fn default() -> Self {
        Self {
            format_version: 1,
            custom_templates: Vec::new(),
            bindings: Vec::new(),
            min_score_threshold: 0.78,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(tag = "outcome", rename_all = "snake_case")]
pub enum GestureDispatchResult {
    Executed {
        recognition: GestureRecognitionResult,
        binding: GestureCommandBinding,
        handled: bool,
    },
    UnboundGesture {
        recognition: GestureRecognitionResult,
        #[serde(rename = "activeScopes")]
        active_scopes: Vec<String>,
    },
    NotRecognized {
        recognition: GestureRecognitionResult,
    },
}

/// Host-agnostic facade tying `HybridGestureRecognizer` to scoped command bindings.
pub struct GestureCommandEngine {
    built_ins: Vec<GestureTemplate>,
    config: GestureEngineConfig,
    recognizer: HybridGestureRecognizer,
}

impl Default for GestureCommandEngine {
    fn default() -> Self {
        Self::new(built_in_templates(), GestureEngineConfig::default())
    }
}

impl GestureCommandEngine {
    pub fn new(built_ins: Vec<GestureTemplate>, initial_config: GestureEngineConfig) -> Self {
        let recognizer = build_recognizer(&built_ins, &initial_config);
        Self {
            built_ins,
            config: initial_config,
            recognizer,
        }
    }

    pub fn current_config(&self) -> &GestureEngineConfig {
        &self.config
    }

    pub fn all_templates(&self) -> Vec<GestureTemplate> {
        let mut all = self.built_ins.clone();
        all.extend(self.config.custom_templates.iter().cloned());
        all
    }

    pub fn update_config(&mut self, new_config: GestureEngineConfig) {
        self.recognizer = build_recognizer(&self.built_ins, &new_config);
        self.config = new_config;
    }

    pub fn preview(
        &self,
        stroke: &GestureStroke,
        active_scopes: &[String],
    ) -> (GestureRecognitionResult, Option<GestureCommandBinding>) {
        let result = self.recognizer.preview(stroke);
        let binding = match &result {
            GestureRecognitionResult::Matched { template_id, .. } => {
                self.resolve_binding(template_id, active_scopes)
            }
            GestureRecognitionResult::NoMatch { .. } => None,
        };
        (result, binding)
    }

    pub fn encode_config_json(&self) -> Result<String, serde_json::Error> {
        serde_json::to_string_pretty(&self.config)
    }

    pub fn decode_config_json(raw: &str) -> Result<GestureEngineConfig, serde_json::Error> {
        serde_json::from_str(raw)
    }

    pub fn resolve_binding(
        &self,
        gesture_id: &str,
        active_scopes: &[String],
    ) -> Option<GestureCommandBinding> {
        let mut ordered: Vec<&str> = active_scopes.iter().map(String::as_str).collect();
        if !ordered.contains(&SCOPE_GLOBAL) {
            ordered.push(SCOPE_GLOBAL);
        }
        for scope in ordered {
            if let Some(found) = self
                .config
                .bindings
                .iter()
                .find(|b| b.enabled && b.gesture_id == gesture_id && b.scope == scope)
            {
                return Some(found.clone());
            }
        }
        None
    }

    pub fn recognize_and_resolve(
        &self,
        stroke: &GestureStroke,
        active_scopes: &[String],
    ) -> GestureDispatchResult {
        let result = self.recognizer.recognize(stroke);
        match &result {
            GestureRecognitionResult::NoMatch { .. } => {
                GestureDispatchResult::NotRecognized { recognition: result }
            }
            GestureRecognitionResult::Matched { template_id, .. } => {
                match self.resolve_binding(template_id, active_scopes) {
                    Some(binding) => GestureDispatchResult::Executed {
                        recognition: result,
                        binding,
                        handled: true,
                    },
                    None => GestureDispatchResult::UnboundGesture {
                        recognition: result,
                        active_scopes: active_scopes.to_vec(),
                    },
                }
            }
        }
    }
}

fn build_recognizer(
    built_ins: &[GestureTemplate],
    cfg: &GestureEngineConfig,
) -> HybridGestureRecognizer {
    let mut all = built_ins.to_vec();
    all.extend(cfg.custom_templates.iter().cloned());
    HybridGestureRecognizer::new(
        all,
        GestureRecognizerConfig {
            min_score_threshold: cfg.min_score_threshold,
            ..GestureRecognizerConfig::default()
        },
    )
}
