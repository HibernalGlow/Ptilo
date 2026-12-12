use std::f64::consts::PI;

use serde::{Deserialize, Serialize};

use crate::types::{GesturePoint, GestureStroke};

/// 8-way quantized stroke segment direction in screen coordinates (X-right, Y-down).
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
pub enum StrokeDirection {
    #[serde(rename = "right")]
    Right,
    #[serde(rename = "down-right")]
    DownRight,
    #[serde(rename = "down")]
    Down,
    #[serde(rename = "down-left")]
    DownLeft,
    #[serde(rename = "left")]
    Left,
    #[serde(rename = "up-left")]
    UpLeft,
    #[serde(rename = "up")]
    Up,
    #[serde(rename = "up-right")]
    UpRight,
}

impl StrokeDirection {
    pub const fn symbol(self) -> &'static str {
        match self {
            Self::Right => "→",
            Self::DownRight => "↘",
            Self::Down => "↓",
            Self::DownLeft => "↙",
            Self::Left => "←",
            Self::UpLeft => "↖",
            Self::Up => "↑",
            Self::UpRight => "↗",
        }
    }
}

/// Extracts a simplified sequence of directional segments using RDP simplification and quantization.
pub struct DirectionChainExtractor;

impl DirectionChainExtractor {
    pub fn extract_default(stroke: &GestureStroke) -> Vec<StrokeDirection> {
        Self::extract(stroke, true, 24.0, 0.08, 6)
    }

    pub fn extract(
        stroke: &GestureStroke,
        use_eight_directions: bool,
        min_segment_length: f32,
        simplify_epsilon_ratio: f32,
        max_segments: usize,
    ) -> Vec<StrokeDirection> {
        if stroke.len() < 2 {
            return Vec::new();
        }
        let diagonal = stroke.bounds().diagonal();
        if diagonal < min_segment_length {
            return Vec::new();
        }

        let epsilon = (diagonal * simplify_epsilon_ratio).max(6.0);
        let simplified = Self::rdp_simplify(&stroke.points, epsilon);
        if simplified.len() < 2 {
            return Vec::new();
        }

        let mut directions = Vec::with_capacity(simplified.len());
        let mut anchor = simplified[0];
        for &next in simplified.iter().skip(1) {
            let dx = next.x - anchor.x;
            let dy = next.y - anchor.y;
            if dx.hypot(dy) < min_segment_length {
                continue;
            }

            let dir = Self::quantize(dx, dy, use_eight_directions);
            if directions.last().copied() != Some(dir) {
                directions.push(dir);
                if directions.len() >= max_segments {
                    break;
                }
            }
            anchor = next;
        }
        directions
    }

    pub(crate) fn quantize(dx: f32, dy: f32, use_eight_directions: bool) -> StrokeDirection {
        let angle_deg = ((dy as f64).atan2(dx as f64) * 180.0 / PI + 360.0) % 360.0;
        if use_eight_directions {
            let sector = (((angle_deg + 22.5) % 360.0) / 45.0) as i32;
            match sector {
                0 => StrokeDirection::Right,
                1 => StrokeDirection::DownRight,
                2 => StrokeDirection::Down,
                3 => StrokeDirection::DownLeft,
                4 => StrokeDirection::Left,
                5 => StrokeDirection::UpLeft,
                6 => StrokeDirection::Up,
                _ => StrokeDirection::UpRight,
            }
        } else {
            let sector = (((angle_deg + 45.0) % 360.0) / 90.0) as i32;
            match sector {
                0 => StrokeDirection::Right,
                1 => StrokeDirection::Down,
                2 => StrokeDirection::Left,
                _ => StrokeDirection::Up,
            }
        }
    }

    pub(crate) fn rdp_simplify(points: &[GesturePoint], epsilon: f32) -> Vec<GesturePoint> {
        if points.len() <= 2 {
            return points.to_vec();
        }
        let mut max_dist = 0.0f32;
        let mut index = 0usize;
        let start = points[0];
        let end = points[points.len() - 1];

        for (i, &p) in points.iter().enumerate().take(points.len() - 1).skip(1) {
            let d = perpendicular_distance(p, start, end);
            if d > max_dist {
                max_dist = d;
                index = i;
            }
        }

        if max_dist > epsilon {
            let mut left = Self::rdp_simplify(&points[..=index], epsilon);
            let right = Self::rdp_simplify(&points[index..], epsilon);
            left.pop();
            left.extend_from_slice(&right);
            left
        } else {
            vec![start, end]
        }
    }
}

fn perpendicular_distance(
    p: GesturePoint,
    line_start: GesturePoint,
    line_end: GesturePoint,
) -> f32 {
    let dx = line_end.x - line_start.x;
    let dy = line_end.y - line_start.y;
    let len_sq = dx * dx + dy * dy;
    if len_sq <= 1e-6 {
        return p.distance_to(line_start);
    }
    let cross = (dy * p.x - dx * p.y + line_end.x * line_start.y - line_end.y * line_start.x).abs();
    cross / len_sq.sqrt()
}
