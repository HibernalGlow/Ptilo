use std::f64::consts::PI;

use crate::types::{GesturePoint, GestureStroke, OrientationMode};

/// Pure-Rust port of Ptilo's Protractor unistroke vectorization and closed-form
/// optimal angular distance algorithm (Yang Li, CHI 2010).
pub struct ProtractorMath;

impl ProtractorMath {
    pub const DEFAULT_SAMPLE_COUNT: usize = 64;

    /// Resamples `stroke` into `sample_count` equidistant points along its arc length.
    pub fn resample(stroke: &GestureStroke, sample_count: usize) -> Vec<GesturePoint> {
        assert!(sample_count >= 2, "sample_count must be >= 2");
        let src = &stroke.points;
        if src.is_empty() {
            return Vec::new();
        }
        if src.len() == 1 {
            return vec![src[0]; sample_count];
        }

        let total_length = stroke.path_length();
        if total_length <= 1e-5 {
            return vec![src[0]; sample_count];
        }

        let interval = total_length / ((sample_count - 1) as f32);
        let mut result = Vec::with_capacity(sample_count);
        result.push(src[0]);

        let mut accumulated = 0.0f32;
        let mut prev = src[0];
        let mut i = 1usize;

        while i < src.len() && result.len() < sample_count {
            let curr = src[i];
            let seg_len = prev.distance_to(curr);
            if seg_len <= 1e-6 {
                i += 1;
                continue;
            }
            if accumulated + seg_len >= interval {
                let t = ((interval - accumulated) / seg_len).clamp(0.0, 1.0);
                let interpolated = GesturePoint::with_timestamp(
                    prev.x + t * (curr.x - prev.x),
                    prev.y + t * (curr.y - prev.y),
                    prev.timestamp_ms
                        + (((curr.timestamp_ms - prev.timestamp_ms) as f32) * t) as i64,
                );
                result.push(interpolated);
                prev = interpolated;
                accumulated = 0.0;
            } else {
                accumulated += seg_len;
                prev = curr;
                i += 1;
            }
        }

        let last = src[src.len() - 1];
        while result.len() < sample_count {
            result.push(last);
        }
        result
    }

    /// Converts a raw stroke into an L2-normalized flat `[x0, y0, x1, y1, ...]` vector centered at origin.
    pub fn vectorize(stroke: &GestureStroke, sample_count: usize) -> Vec<f32> {
        let points = Self::resample(stroke, sample_count);
        if points.is_empty() {
            return Vec::new();
        }

        let mut cx = 0.0f32;
        let mut cy = 0.0f32;
        for p in &points {
            cx += p.x;
            cy += p.y;
        }
        let inv_n = 1.0 / (points.len() as f32);
        cx *= inv_n;
        cy *= inv_n;

        let mut vector = vec![0.0f32; points.len() * 2];
        let mut sum_sq = 0.0f64;
        for (i, p) in points.iter().enumerate() {
            let dx = p.x - cx;
            let dy = p.y - cy;
            vector[i * 2] = dx;
            vector[i * 2 + 1] = dy;
            sum_sq += (dx * dx + dy * dy) as f64;
        }

        let magnitude = sum_sq.sqrt() as f32;
        if magnitude > 1e-6 {
            let inv_mag = 1.0 / magnitude;
            for v in &mut vector {
                *v *= inv_mag;
            }
        }
        vector
    }

    /// Computes similarity in `[0.0, 1.0]` between two unit-normalized Protractor vectors.
    pub fn similarity(v1: &[f32], v2: &[f32], orientation_mode: OrientationMode) -> f32 {
        if v1.is_empty() || v1.len() != v2.len() {
            return 0.0;
        }

        let mut a = 0.0f64;
        let mut b = 0.0f64;
        let mut i = 0usize;
        while i < v1.len() {
            let x1 = v1[i] as f64;
            let y1 = v1[i + 1] as f64;
            let x2 = v2[i] as f64;
            let y2 = v2[i + 1] as f64;
            a += x1 * x2 + y1 * y2;
            b += x1 * y2 - y1 * x2;
            i += 2;
        }

        let optimal_angle = b.atan2(a);
        let clamped_angle = match orientation_mode {
            OrientationMode::Invariant => optimal_angle,
            OrientationMode::Sensitive { max_angle_degrees } => {
                let max_rad = (max_angle_degrees.clamp(0.0, 180.0) as f64) * PI / 180.0;
                optimal_angle.clamp(-max_rad, max_rad)
            }
        };

        let cosine = (a * clamped_angle.cos() + b * clamped_angle.sin()).clamp(-1.0, 1.0);
        let angular_distance = cosine.acos();
        ((1.0 - angular_distance / PI) as f32).clamp(0.0, 1.0)
    }
}
