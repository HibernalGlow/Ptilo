use std::f64::consts::PI;

use crate::direction::StrokeDirection;
use crate::types::{
    ClosureRequirement, GesturePoint, GestureStroke, GestureTemplate, OrientationMode,
};

pub const ID_CIRCLE_CW: &str = "gesture.circle_cw";
pub const ID_CIRCLE_CCW: &str = "gesture.circle_ccw";
pub const ID_CHEVRON_RIGHT: &str = "gesture.chevron_right";
pub const ID_CHEVRON_LEFT: &str = "gesture.chevron_left";
pub const ID_CARET_UP: &str = "gesture.caret_up";
pub const ID_V_DOWN: &str = "gesture.v_down";
pub const ID_CHECK: &str = "gesture.check";
pub const ID_SWIPE_LEFT: &str = "gesture.swipe_left";
pub const ID_SWIPE_RIGHT: &str = "gesture.swipe_right";
pub const ID_SWIPE_UP: &str = "gesture.swipe_up";
pub const ID_SWIPE_DOWN: &str = "gesture.swipe_down";
pub const ID_L_DOWN_RIGHT: &str = "gesture.l_down_right";
pub const ID_L_UP_RIGHT: &str = "gesture.l_up_right";
pub const ID_Z_SHAPE: &str = "gesture.z_shape";

/// Returns the 14 curated built-in command unistroke templates matching `BuiltInGestureTemplates.kt`.
pub fn built_in_templates() -> Vec<GestureTemplate> {
    vec![
        GestureTemplate {
            id: ID_CIRCLE_CW.into(),
            display_name: "Circle (CW)".into(),
            symbol: "○".into(),
            stroke: circle_stroke(true, -90.0, 60.0, 48),
            orientation_mode: OrientationMode::Invariant,
            closure_requirement: ClosureRequirement::ClosedOnly,
            direction_chain: Vec::new(),
            is_built_in: true,
        },
        GestureTemplate {
            id: ID_CIRCLE_CCW.into(),
            display_name: "Circle (CCW)".into(),
            symbol: "↺".into(),
            stroke: circle_stroke(false, -90.0, 60.0, 48),
            orientation_mode: OrientationMode::Invariant,
            closure_requirement: ClosureRequirement::ClosedOnly,
            direction_chain: Vec::new(),
            is_built_in: true,
        },
        GestureTemplate {
            id: ID_CHEVRON_RIGHT.into(),
            display_name: "Chevron Right".into(),
            symbol: ">".into(),
            stroke: polyline_stroke(&[(0.0, 0.0), (100.0, 60.0), (0.0, 120.0)], 16),
            orientation_mode: OrientationMode::Sensitive {
                max_angle_degrees: 28.0,
            },
            closure_requirement: ClosureRequirement::OpenOnly,
            direction_chain: vec![StrokeDirection::DownRight, StrokeDirection::DownLeft],
            is_built_in: true,
        },
        GestureTemplate {
            id: ID_CHEVRON_LEFT.into(),
            display_name: "Chevron Left".into(),
            symbol: "<".into(),
            stroke: polyline_stroke(&[(100.0, 0.0), (0.0, 60.0), (100.0, 120.0)], 16),
            orientation_mode: OrientationMode::Sensitive {
                max_angle_degrees: 28.0,
            },
            closure_requirement: ClosureRequirement::OpenOnly,
            direction_chain: vec![StrokeDirection::DownLeft, StrokeDirection::DownRight],
            is_built_in: true,
        },
        GestureTemplate {
            id: ID_CARET_UP.into(),
            display_name: "Caret Up".into(),
            symbol: "^".into(),
            stroke: polyline_stroke(&[(0.0, 100.0), (60.0, 0.0), (120.0, 100.0)], 16),
            orientation_mode: OrientationMode::Sensitive {
                max_angle_degrees: 28.0,
            },
            closure_requirement: ClosureRequirement::OpenOnly,
            direction_chain: vec![StrokeDirection::UpRight, StrokeDirection::DownRight],
            is_built_in: true,
        },
        GestureTemplate {
            id: ID_V_DOWN.into(),
            display_name: "V Shape".into(),
            symbol: "V".into(),
            stroke: polyline_stroke(&[(0.0, 0.0), (60.0, 110.0), (120.0, 0.0)], 16),
            orientation_mode: OrientationMode::Sensitive {
                max_angle_degrees: 25.0,
            },
            closure_requirement: ClosureRequirement::OpenOnly,
            direction_chain: vec![StrokeDirection::DownRight, StrokeDirection::UpRight],
            is_built_in: true,
        },
        GestureTemplate {
            id: ID_CHECK.into(),
            display_name: "Check".into(),
            symbol: "✓".into(),
            stroke: polyline_stroke(&[(0.0, 65.0), (38.0, 110.0), (130.0, 0.0)], 16),
            orientation_mode: OrientationMode::Sensitive {
                max_angle_degrees: 25.0,
            },
            closure_requirement: ClosureRequirement::OpenOnly,
            direction_chain: Vec::new(),
            is_built_in: true,
        },
        GestureTemplate {
            id: ID_SWIPE_LEFT.into(),
            display_name: "Swipe Left".into(),
            symbol: "←".into(),
            stroke: polyline_stroke(&[(120.0, 0.0), (0.0, 0.0)], 16),
            orientation_mode: OrientationMode::Sensitive {
                max_angle_degrees: 22.0,
            },
            closure_requirement: ClosureRequirement::OpenOnly,
            direction_chain: vec![StrokeDirection::Left],
            is_built_in: true,
        },
        GestureTemplate {
            id: ID_SWIPE_RIGHT.into(),
            display_name: "Swipe Right".into(),
            symbol: "→".into(),
            stroke: polyline_stroke(&[(0.0, 0.0), (120.0, 0.0)], 16),
            orientation_mode: OrientationMode::Sensitive {
                max_angle_degrees: 22.0,
            },
            closure_requirement: ClosureRequirement::OpenOnly,
            direction_chain: vec![StrokeDirection::Right],
            is_built_in: true,
        },
        GestureTemplate {
            id: ID_SWIPE_UP.into(),
            display_name: "Swipe Up".into(),
            symbol: "↑".into(),
            stroke: polyline_stroke(&[(0.0, 120.0), (0.0, 0.0)], 16),
            orientation_mode: OrientationMode::Sensitive {
                max_angle_degrees: 22.0,
            },
            closure_requirement: ClosureRequirement::OpenOnly,
            direction_chain: vec![StrokeDirection::Up],
            is_built_in: true,
        },
        GestureTemplate {
            id: ID_SWIPE_DOWN.into(),
            display_name: "Swipe Down".into(),
            symbol: "↓".into(),
            stroke: polyline_stroke(&[(0.0, 0.0), (0.0, 120.0)], 16),
            orientation_mode: OrientationMode::Sensitive {
                max_angle_degrees: 22.0,
            },
            closure_requirement: ClosureRequirement::OpenOnly,
            direction_chain: vec![StrokeDirection::Down],
            is_built_in: true,
        },
        GestureTemplate {
            id: ID_L_DOWN_RIGHT.into(),
            display_name: "Down then Right".into(),
            symbol: "└".into(),
            stroke: polyline_stroke(&[(0.0, 0.0), (0.0, 100.0), (100.0, 100.0)], 16),
            orientation_mode: OrientationMode::Sensitive {
                max_angle_degrees: 25.0,
            },
            closure_requirement: ClosureRequirement::OpenOnly,
            direction_chain: vec![StrokeDirection::Down, StrokeDirection::Right],
            is_built_in: true,
        },
        GestureTemplate {
            id: ID_L_UP_RIGHT.into(),
            display_name: "Up then Right".into(),
            symbol: "┌".into(),
            stroke: polyline_stroke(&[(0.0, 100.0), (0.0, 0.0), (100.0, 0.0)], 16),
            orientation_mode: OrientationMode::Sensitive {
                max_angle_degrees: 25.0,
            },
            closure_requirement: ClosureRequirement::OpenOnly,
            direction_chain: vec![StrokeDirection::Up, StrokeDirection::Right],
            is_built_in: true,
        },
        GestureTemplate {
            id: ID_Z_SHAPE.into(),
            display_name: "Z Shape".into(),
            symbol: "Z".into(),
            stroke: polyline_stroke(
                &[(0.0, 0.0), (100.0, 0.0), (0.0, 100.0), (100.0, 100.0)],
                16,
            ),
            orientation_mode: OrientationMode::Sensitive {
                max_angle_degrees: 25.0,
            },
            closure_requirement: ClosureRequirement::OpenOnly,
            direction_chain: vec![
                StrokeDirection::Right,
                StrokeDirection::DownLeft,
                StrokeDirection::Right,
            ],
            is_built_in: true,
        },
    ]
}

pub fn circle_stroke(
    clockwise: bool,
    start_angle_deg: f64,
    radius: f32,
    steps: usize,
) -> GestureStroke {
    let dir = if clockwise { 1.0 } else { -1.0 };
    let mut points = Vec::with_capacity(steps + 1);
    for i in 0..=steps {
        let deg = start_angle_deg + dir * (360.0 * (i as f64) / (steps as f64));
        let rad = deg * PI / 180.0;
        points.push(GesturePoint::new(
            (radius as f64 + (radius as f64) * rad.cos()) as f32,
            (radius as f64 + (radius as f64) * rad.sin()) as f32,
        ));
    }
    GestureStroke::new(points)
}

pub fn polyline_stroke(vertices: &[(f32, f32)], subdivisions: usize) -> GestureStroke {
    if vertices.is_empty() {
        return GestureStroke::new(Vec::new());
    }
    if vertices.len() == 1 {
        return GestureStroke::new(vec![GesturePoint::new(vertices[0].0, vertices[0].1)]);
    }
    let mut points = Vec::with_capacity((vertices.len() - 1) * subdivisions + 1);
    for seg in 0..(vertices.len() - 1) {
        let (x0, y0) = vertices[seg];
        let (x1, y1) = vertices[seg + 1];
        let start_step = if seg == 0 { 0 } else { 1 };
        for step in start_step..=subdivisions {
            let t = (step as f32) / (subdivisions as f32);
            points.push(GesturePoint::new(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t));
        }
    }
    GestureStroke::new(points)
}
