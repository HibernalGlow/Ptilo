use std::collections::BTreeMap;

use serde::{Deserialize, Serialize};

use crate::builtin::built_in_templates;
use crate::direction::{DirectionChainExtractor, StrokeDirection};
use crate::protractor::ProtractorMath;
use crate::types::{ClosureRequirement, GestureStroke, GestureTemplate};

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum RecognitionChannel {
    DirectionChain,
    Protractor,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum RejectionReason {
    EmptyLibrary,
    TooFewPoints,
    PathTooShort,
    BelowThreshold,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(tag = "status", rename_all = "snake_case")]
pub enum GestureRecognitionResult {
    Matched {
        #[serde(rename = "templateId")]
        template_id: String,
        #[serde(rename = "displayName")]
        display_name: String,
        symbol: String,
        score: f32,
        channel: RecognitionChannel,
        #[serde(rename = "directionChain")]
        direction_chain: Vec<StrokeDirection>,
        #[serde(rename = "runnerUpScore")]
        runner_up_score: f32,
    },
    NoMatch {
        reason: RejectionReason,
        #[serde(rename = "bestScore")]
        best_score: f32,
        #[serde(rename = "bestCandidateId")]
        best_candidate_id: Option<String>,
        #[serde(rename = "directionChain")]
        direction_chain: Vec<StrokeDirection>,
    },
}

#[derive(Debug, Clone, Copy, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct GestureRecognizerConfig {
    pub min_score_threshold: f32,
    pub min_path_length: f32,
    pub min_points: usize,
    pub sample_count: usize,
    pub closed_loop_max_ratio: f32,
    pub open_stroke_min_ratio: f32,
    pub direction_chain_boost: f32,
}

impl Default for GestureRecognizerConfig {
    fn default() -> Self {
        Self {
            min_score_threshold: 0.78,
            min_path_length: 48.0,
            min_points: 5,
            sample_count: ProtractorMath::DEFAULT_SAMPLE_COUNT,
            closed_loop_max_ratio: 0.32,
            open_stroke_min_ratio: 0.20,
            direction_chain_boost: 0.06,
        }
    }
}

struct PreparedTemplate {
    template: GestureTemplate,
    vector: Vec<f32>,
}

/// Two-stage pure-Rust unistroke recognizer matching `HybridGestureRecognizer.kt`.
pub struct HybridGestureRecognizer {
    config: GestureRecognizerConfig,
    prepared: Vec<PreparedTemplate>,
}

impl Default for HybridGestureRecognizer {
    fn default() -> Self {
        Self::new(built_in_templates(), GestureRecognizerConfig::default())
    }
}

impl HybridGestureRecognizer {
    pub fn new(templates: Vec<GestureTemplate>, config: GestureRecognizerConfig) -> Self {
        let prepared = prepare(&templates, config.sample_count);
        Self { config, prepared }
    }

    pub fn templates(&self) -> Vec<GestureTemplate> {
        self.prepared.iter().map(|p| p.template.clone()).collect()
    }

    pub fn update_templates(&mut self, templates: Vec<GestureTemplate>) {
        self.prepared = prepare(&templates, self.config.sample_count);
    }

    pub fn preview(&self, stroke: &GestureStroke) -> GestureRecognitionResult {
        if self.prepared.is_empty() {
            return no_match(RejectionReason::EmptyLibrary);
        }
        if stroke.len() < self.config.min_points
            || stroke.path_length() < self.config.min_path_length
        {
            return no_match(RejectionReason::PathTooShort);
        }

        let chain = DirectionChainExtractor::extract_default(stroke);
        if !chain.is_empty() {
            if let Some(entry) = self.prepared.iter().find(|entry| {
                !entry.template.direction_chain.is_empty()
                    && entry.template.direction_chain == chain
            }) {
                if self.satisfies_closure(stroke, entry.template.closure_requirement) {
                    return GestureRecognitionResult::Matched {
                        template_id: entry.template.id.clone(),
                        display_name: entry.template.display_name.clone(),
                        symbol: entry.template.symbol.clone(),
                        score: 0.92,
                        channel: RecognitionChannel::DirectionChain,
                        direction_chain: chain,
                        runner_up_score: 0.0,
                    };
                }
            }
        }
        self.recognize(stroke)
    }

    pub fn recognize(&self, stroke: &GestureStroke) -> GestureRecognitionResult {
        if self.prepared.is_empty() {
            return no_match(RejectionReason::EmptyLibrary);
        }
        if stroke.len() < self.config.min_points {
            return no_match(RejectionReason::TooFewPoints);
        }
        if stroke.path_length() < self.config.min_path_length {
            return no_match(RejectionReason::PathTooShort);
        }

        let chain = DirectionChainExtractor::extract_default(stroke);
        let candidate_vector = ProtractorMath::vectorize(stroke, self.config.sample_count);

        // Preserve insertion order deterministically by indexing into prepared.
        let mut best_by_id: BTreeMap<&str, (&GestureTemplate, f32, RecognitionChannel)> =
            BTreeMap::new();

        for entry in &self.prepared {
            let tpl = &entry.template;
            if !self.satisfies_closure(stroke, tpl.closure_requirement) {
                continue;
            }

            let mut score =
                ProtractorMath::similarity(&candidate_vector, &entry.vector, tpl.orientation_mode);
            let mut channel = RecognitionChannel::Protractor;
            if !tpl.direction_chain.is_empty() && tpl.direction_chain == chain {
                score = (score + self.config.direction_chain_boost).min(1.0);
                channel = RecognitionChannel::DirectionChain;
            }

            match best_by_id.get(tpl.id.as_str()) {
                Some((_, existing_score, _)) if *existing_score >= score => {}
                _ => {
                    best_by_id.insert(tpl.id.as_str(), (tpl, score, channel));
                }
            }
        }

        let mut best_template: Option<&GestureTemplate> = None;
        let mut best_score = 0.0f32;
        let mut best_channel = RecognitionChannel::Protractor;
        let mut runner_up_score = 0.0f32;

        for (tpl, score, channel) in best_by_id.values().copied() {
            if score > best_score {
                runner_up_score = best_score;
                best_score = score;
                best_template = Some(tpl);
                best_channel = channel;
            } else if score > runner_up_score {
                runner_up_score = score;
            }
        }

        match best_template {
            Some(winner) if best_score >= self.config.min_score_threshold => {
                GestureRecognitionResult::Matched {
                    template_id: winner.id.clone(),
                    display_name: winner.display_name.clone(),
                    symbol: winner.symbol.clone(),
                    score: best_score,
                    channel: best_channel,
                    direction_chain: chain,
                    runner_up_score,
                }
            }
            winner => GestureRecognitionResult::NoMatch {
                reason: RejectionReason::BelowThreshold,
                best_score,
                best_candidate_id: winner.map(|w| w.id.clone()),
                direction_chain: chain,
            },
        }
    }

    fn satisfies_closure(&self, stroke: &GestureStroke, requirement: ClosureRequirement) -> bool {
        let ratio = stroke.closure_ratio();
        match requirement {
            ClosureRequirement::Any => true,
            ClosureRequirement::ClosedOnly => ratio <= self.config.closed_loop_max_ratio,
            ClosureRequirement::OpenOnly => ratio >= self.config.open_stroke_min_ratio,
        }
    }
}

fn no_match(reason: RejectionReason) -> GestureRecognitionResult {
    GestureRecognitionResult::NoMatch {
        reason,
        best_score: 0.0,
        best_candidate_id: None,
        direction_chain: Vec::new(),
    }
}

fn prepare(templates: &[GestureTemplate], sample_count: usize) -> Vec<PreparedTemplate> {
    templates
        .iter()
        .cloned()
        .map(|template| {
            let vector = ProtractorMath::vectorize(&template.stroke, sample_count);
            PreparedTemplate { template, vector }
        })
        .collect()
}
