use serde::{Deserialize, Serialize};

use crate::direction::StrokeDirection;

/// A single 2D sample along a pointer or touch trajectory.
#[derive(Debug, Clone, Copy, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct GesturePoint {
    pub x: f32,
    pub y: f32,
    #[serde(default)]
    pub timestamp_ms: i64,
}

impl GesturePoint {
    pub const fn new(x: f32, y: f32) -> Self {
        Self {
            x,
            y,
            timestamp_ms: 0,
        }
    }

    pub const fn with_timestamp(x: f32, y: f32, timestamp_ms: i64) -> Self {
        Self { x, y, timestamp_ms }
    }

    pub fn distance_to(self, other: Self) -> f32 {
        (self.x - other.x).hypot(self.y - other.y)
    }
}

/// Axis-aligned bounding box of a stroke.
#[derive(Debug, Clone, Copy, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct GestureBounds {
    pub min_x: f32,
    pub min_y: f32,
    pub max_x: f32,
    pub max_y: f32,
}

impl GestureBounds {
    pub fn width(self) -> f32 {
        (self.max_x - self.min_x).max(0.0)
    }

    pub fn height(self) -> f32 {
        (self.max_y - self.min_y).max(0.0)
    }

    pub fn diagonal(self) -> f32 {
        self.width().hypot(self.height())
    }

    pub fn center_x(self) -> f32 {
        (self.min_x + self.max_x) * 0.5
    }

    pub fn center_y(self) -> f32 {
        (self.min_y + self.max_y) * 0.5
    }
}

/// A single continuous unistroke captured from mouse, pen, or touch input.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct GestureStroke {
    pub points: Vec<GesturePoint>,
}

impl GestureStroke {
    pub fn new(points: Vec<GesturePoint>) -> Self {
        Self { points }
    }

    pub fn is_empty(&self) -> bool {
        self.points.is_empty()
    }

    pub fn len(&self) -> usize {
        self.points.len()
    }

    pub fn path_length(&self) -> f32 {
        if self.points.len() < 2 {
            return 0.0;
        }
        let mut length = 0.0f32;
        for pair in self.points.windows(2) {
            length += pair[0].distance_to(pair[1]);
        }
        length
    }

    pub fn bounds(&self) -> GestureBounds {
        if self.points.is_empty() {
            return GestureBounds {
                min_x: 0.0,
                min_y: 0.0,
                max_x: 0.0,
                max_y: 0.0,
            };
        }
        let mut min_x = f32::INFINITY;
        let mut min_y = f32::INFINITY;
        let mut max_x = f32::NEG_INFINITY;
        let mut max_y = f32::NEG_INFINITY;
        for p in &self.points {
            min_x = min_x.min(p.x);
            min_y = min_y.min(p.y);
            max_x = max_x.max(p.x);
            max_y = max_y.max(p.y);
        }
        GestureBounds {
            min_x,
            min_y,
            max_x,
            max_y,
        }
    }

    pub fn centroid(&self) -> GesturePoint {
        if self.points.is_empty() {
            return GesturePoint::new(0.0, 0.0);
        }
        let mut sx = 0.0f32;
        let mut sy = 0.0f32;
        for p in &self.points {
            sx += p.x;
            sy += p.y;
        }
        let inv = 1.0 / (self.points.len() as f32);
        GesturePoint::new(sx * inv, sy * inv)
    }

    /// Ratio of start-to-end distance over total path length.
    pub fn closure_ratio(&self) -> f32 {
        let len = self.path_length();
        if len <= 1e-4 || self.points.len() < 2 {
            return 1.0;
        }
        let first = self.points[0];
        let last = self.points[self.points.len() - 1];
        (first.distance_to(last) / len).clamp(0.0, 1.0)
    }

    /// Signed area (shoelace formula) in screen coordinates (Y-down).
    pub fn signed_area(&self) -> f32 {
        let n = self.points.len();
        if n < 3 {
            return 0.0;
        }
        let mut sum = 0.0f32;
        for i in 0..n {
            let a = self.points[i];
            let b = self.points[(i + 1) % n];
            sum += a.x * b.y - b.x * a.y;
        }
        sum * 0.5
    }
}

/// Controls rotation freedom permitted during Protractor matching.
#[derive(Debug, Clone, Copy, PartialEq, Serialize, Deserialize)]
#[serde(tag = "type")]
pub enum OrientationMode {
    #[serde(rename = "sensitive")]
    Sensitive {
        #[serde(rename = "maxAngleDegrees", default = "default_max_angle_degrees")]
        max_angle_degrees: f32,
    },
    #[serde(rename = "invariant")]
    Invariant,
}

fn default_max_angle_degrees() -> f32 {
    30.0
}

impl Default for OrientationMode {
    fn default() -> Self {
        Self::Sensitive {
            max_angle_degrees: default_max_angle_degrees(),
        }
    }
}

/// Geometric constraint preventing false positives between closed loops and open strokes.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default, Serialize, Deserialize)]
pub enum ClosureRequirement {
    #[default]
    #[serde(rename = "any")]
    Any,
    #[serde(rename = "closed")]
    ClosedOnly,
    #[serde(rename = "open")]
    OpenOnly,
}

/// A single named unistroke template stored in a gesture library.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct GestureTemplate {
    pub id: String,
    pub display_name: String,
    #[serde(default)]
    pub symbol: String,
    pub stroke: GestureStroke,
    #[serde(default)]
    pub orientation_mode: OrientationMode,
    #[serde(default)]
    pub closure_requirement: ClosureRequirement,
    #[serde(default)]
    pub direction_chain: Vec<StrokeDirection>,
    #[serde(default)]
    pub is_built_in: bool,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct GestureTemplateLibrary {
    #[serde(default = "default_format_version")]
    pub format_version: i32,
    pub templates: Vec<GestureTemplate>,
}

fn default_format_version() -> i32 {
    1
}
