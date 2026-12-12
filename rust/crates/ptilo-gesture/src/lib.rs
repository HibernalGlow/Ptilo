pub mod builtin;
pub mod direction;
pub mod protractor;
pub mod recognizer;
pub mod registry;
pub mod types;

pub use builtin::{built_in_templates, circle_stroke, polyline_stroke};
pub use direction::{DirectionChainExtractor, StrokeDirection};
pub use protractor::ProtractorMath;
pub use recognizer::{
    GestureRecognitionResult, GestureRecognizerConfig, HybridGestureRecognizer, RecognitionChannel,
    RejectionReason,
};
pub use registry::{
    GestureCommandBinding, GestureCommandEngine, GestureDispatchResult, GestureEngineConfig,
    SCOPE_GLOBAL,
};
pub use types::{
    ClosureRequirement, GestureBounds, GesturePoint, GestureStroke, GestureTemplate,
    GestureTemplateLibrary, OrientationMode,
};

#[cfg(test)]
mod tests {
    use std::f64::consts::PI;

    use serde::Deserialize;

    use super::*;

    #[derive(Debug, Deserialize)]
    struct SharedParityFixtures {
        cases: Vec<ParityCase>,
    }

    #[derive(Debug, Deserialize)]
    #[serde(tag = "kind", rename_all = "snake_case")]
    enum ParityCase {
        PolylineMatch {
            name: String,
            vertices: Vec<[f32; 2]>,
            expected_id: String,
        },
        CircleMatch {
            name: String,
            clockwise: bool,
            start_angle_deg: f64,
            radius: f32,
            expected_id: String,
        },
        RejectShort {
            name: String,
            points: Vec<[f32; 2]>,
            expected_reason: RejectionReason,
        },
    }

    fn assert_matched(expected_id: &str, result: GestureRecognitionResult) {
        match result {
            GestureRecognitionResult::Matched {
                template_id,
                score,
                direction_chain,
                ..
            } => {
                assert_eq!(
                    template_id, expected_id,
                    "score={score}, chain={direction_chain:?}"
                );
                assert!(
                    score >= 0.78,
                    "score {score} below threshold for {expected_id}"
                );
            }
            other => panic!("expected {expected_id} to match, got {other:?}"),
        }
    }

    #[test]
    fn shared_parity_fixtures_match_kotlin_baseline() {
        let raw = include_str!("../../../../migration/contracts/gesture/parity_cases.json");
        let suite: SharedParityFixtures =
            serde_json::from_str(raw).expect("parse shared gesture parity fixtures");
        let recognizer = HybridGestureRecognizer::default();

        for case in suite.cases {
            match case {
                ParityCase::PolylineMatch {
                    name,
                    vertices,
                    expected_id,
                } => {
                    let pairs: Vec<(f32, f32)> =
                        vertices.into_iter().map(|v| (v[0], v[1])).collect();
                    let stroke = polyline_stroke(&pairs, 16);
                    let res = recognizer.recognize(&stroke);
                    assert_matched(&expected_id, res);
                    let _ = name;
                }
                ParityCase::CircleMatch {
                    name,
                    clockwise,
                    start_angle_deg,
                    radius,
                    expected_id,
                } => {
                    let stroke = circle_stroke(clockwise, start_angle_deg, radius, 48);
                    let res = recognizer.recognize(&stroke);
                    assert_matched(&expected_id, res);
                    let _ = name;
                }
                ParityCase::RejectShort {
                    name,
                    points,
                    expected_reason,
                } => {
                    let stroke = GestureStroke::new(
                        points
                            .into_iter()
                            .map(|p| GesturePoint::new(p[0], p[1]))
                            .collect(),
                    );
                    match recognizer.recognize(&stroke) {
                        GestureRecognitionResult::NoMatch { reason, .. } => {
                            assert_eq!(reason, expected_reason, "case {name}");
                        }
                        other => panic!("expected NoMatch for {name}, got {other:?}"),
                    }
                }
            }
        }
    }

    #[test]
    fn rejects_open_half_arc_for_closed_circle() {
        let recognizer = HybridGestureRecognizer::default();
        let half_arc = GestureStroke::new(
            (0..24)
                .map(|i| {
                    let rad = (-90.0 + 180.0 * (i as f64) / 23.0) * PI / 180.0;
                    GesturePoint::new(
                        (80.0 + 60.0 * rad.cos()) as f32,
                        (80.0 + 60.0 * rad.sin()) as f32,
                    )
                })
                .collect(),
        );
        if let GestureRecognitionResult::Matched { template_id, .. } =
            recognizer.recognize(&half_arc)
        {
            assert_ne!(template_id, builtin::ID_CIRCLE_CW);
            assert_ne!(template_id, builtin::ID_CIRCLE_CCW);
        }
    }

    #[test]
    fn supports_custom_templates_scope_overrides_and_json_round_trip() {
        let custom_stroke = polyline_stroke(
            &[(0.0, 100.0), (40.0, 0.0), (80.0, 100.0), (120.0, 0.0)],
            16,
        );
        let custom_template = GestureTemplate {
            id: "custom.w_wave".into(),
            display_name: "Wave M".into(),
            symbol: "M".into(),
            stroke: custom_stroke.clone(),
            orientation_mode: OrientationMode::Sensitive {
                max_angle_degrees: 25.0,
            },
            closure_requirement: ClosureRequirement::OpenOnly,
            direction_chain: Vec::new(),
            is_built_in: false,
        };
        let initial_config = GestureEngineConfig {
            format_version: 1,
            custom_templates: vec![custom_template],
            bindings: vec![
                GestureCommandBinding {
                    id: "b_global_circle".into(),
                    gesture_id: builtin::ID_CIRCLE_CW.into(),
                    action_id: "global.bookmark".into(),
                    scope: SCOPE_GLOBAL.into(),
                    label: "Bookmark".into(),
                    enabled: true,
                },
                GestureCommandBinding {
                    id: "b_reader_circle".into(),
                    gesture_id: builtin::ID_CIRCLE_CW.into(),
                    action_id: "reader.add_bookmark".into(),
                    scope: "reader".into(),
                    label: "Add Reader Bookmark".into(),
                    enabled: true,
                },
                GestureCommandBinding {
                    id: "b_custom_wave".into(),
                    gesture_id: "custom.w_wave".into(),
                    action_id: "gallery.shuffle".into(),
                    scope: SCOPE_GLOBAL.into(),
                    label: "Shuffle".into(),
                    enabled: true,
                },
            ],
            min_score_threshold: 0.78,
        };

        let engine_for_encode = GestureCommandEngine::new(built_in_templates(), initial_config);
        let encoded = engine_for_encode.encode_config_json().expect("encode json");
        let decoded = GestureCommandEngine::decode_config_json(&encoded).expect("decode json");
        assert_eq!(decoded.bindings.len(), 3);
        assert_eq!(decoded.custom_templates.len(), 1);

        let engine = GestureCommandEngine::new(built_in_templates(), decoded);
        let cw = circle_stroke(true, -90.0, 70.0, 48);

        match engine.recognize_and_resolve(&cw, &["reader".to_string()]) {
            GestureDispatchResult::Executed { binding, .. } => {
                assert_eq!(binding.action_id, "reader.add_bookmark");
            }
            other => panic!("expected Executed for reader scope, got {other:?}"),
        }

        match engine.recognize_and_resolve(&cw, &["gallery".to_string()]) {
            GestureDispatchResult::Executed { binding, .. } => {
                assert_eq!(binding.action_id, "global.bookmark");
            }
            other => panic!("expected Executed fallback to global, got {other:?}"),
        }

        match engine.recognize_and_resolve(&custom_stroke, &[SCOPE_GLOBAL.to_string()]) {
            GestureDispatchResult::Executed { binding, .. } => {
                assert_eq!(binding.action_id, "gallery.shuffle");
            }
            other => panic!("expected Executed for custom wave, got {other:?}"),
        }
    }
}
