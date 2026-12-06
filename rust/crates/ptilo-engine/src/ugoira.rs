use std::collections::HashMap;
use std::io::{Cursor, Read};

use gif::{Encoder, Frame, Repeat};
use image::GenericImageView;
use image::imageops::FilterType;
use thiserror::Error;
use zip::ZipArchive;
use zip::result::ZipError;

/// Adapted from `vendor/freepiv/rust/src/api/zip_utils.rs` and `image_utils.rs`
/// (pure Rust, zero C/FFmpeg).
#[derive(Debug, Error)]
pub enum UgoiraError {
    #[error("failed to read ugoira zip archive: {source}")]
    ZipRead {
        #[source]
        source: ZipError,
    },
    #[error("failed to read ugoira zip entry at index {index}: {source}")]
    ZipEntryRead {
        index: usize,
        #[source]
        source: ZipError,
    },
    #[error("failed to extract ugoira entry {name} at index {index}: {source}")]
    ZipEntryExtract {
        index: usize,
        name: String,
        #[source]
        source: std::io::Error,
    },
    #[error("ugoira frame list is empty")]
    EmptyFrames,
    #[error("delay count ({delays}) does not match frame count ({frames})")]
    DelayLengthMismatch { frames: usize, delays: usize },
    #[error("invalid image dimensions: {width}x{height}")]
    InvalidImageSize { width: u32, height: u32 },
    #[error("failed to decode frame {index}: {source}")]
    ImageDecode {
        index: usize,
        #[source]
        source: image::ImageError,
    },
    #[error("failed to encode gif: {source}")]
    GifEncode {
        #[from]
        source: gif::EncodingError,
    },
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct UgoiraExtractedFrame {
    pub file_name: String,
    pub bytes: Vec<u8>,
}

/// Extracts all regular frame files from a Pixiv Ugoira ZIP archive in memory.
pub fn unpack_ugoira_zip(zip_bytes: &[u8]) -> Result<Vec<UgoiraExtractedFrame>, UgoiraError> {
    let cursor = Cursor::new(zip_bytes);
    let mut archive = ZipArchive::new(cursor).map_err(|source| UgoiraError::ZipRead { source })?;
    let mut frames = Vec::with_capacity(archive.len());

    for index in 0..archive.len() {
        let mut entry = archive
            .by_index(index)
            .map_err(|source| UgoiraError::ZipEntryRead { index, source })?;
        if entry.is_dir() {
            continue;
        }
        let name = entry.name().to_string();
        let mut buf = Vec::new();
        entry
            .read_to_end(&mut buf)
            .map_err(|source| UgoiraError::ZipEntryExtract {
                index,
                name: name.clone(),
                source,
            })?;
        frames.push(UgoiraExtractedFrame {
            file_name: name,
            bytes: buf,
        });
    }

    Ok(frames)
}

/// Encodes ordered image frame bytes (PNG/JPEG/WebP) + per-frame delays (ms) into an animated GIF.
/// Reused from `vendor/freepiv/rust/src/api/image_utils.rs::ImageUtils::images_to_gif`.
pub fn encode_frames_to_gif(frames: &[&[u8]], delays_ms: &[u32]) -> Result<Vec<u8>, UgoiraError> {
    if frames.is_empty() {
        return Err(UgoiraError::EmptyFrames);
    }
    if frames.len() != delays_ms.len() {
        return Err(UgoiraError::DelayLengthMismatch {
            frames: frames.len(),
            delays: delays_ms.len(),
        });
    }

    let first_img =
        image::load_from_memory(frames[0]).map_err(|source| UgoiraError::ImageDecode {
            index: 0,
            source,
        })?;
    let (width, height) = first_img.dimensions();
    if width == 0 || height == 0 || width > u16::MAX as u32 || height > u16::MAX as u32 {
        return Err(UgoiraError::InvalidImageSize { width, height });
    }

    let mut output = Vec::new();
    {
        let mut encoder = Encoder::new(&mut output, width as u16, height as u16, &[])?;
        encoder.set_repeat(Repeat::Infinite)?;

        for (index, raw_bytes) in frames.iter().enumerate() {
            let img = if index == 0 {
                first_img.clone()
            } else {
                image::load_from_memory(raw_bytes).map_err(|source| UgoiraError::ImageDecode {
                    index,
                    source,
                })?
            };
            let img = if img.dimensions() != (width, height) {
                img.resize_exact(width, height, FilterType::Lanczos3)
            } else {
                img
            };
            let mut rgba = img.to_rgba8().into_raw();
            let mut frame = Frame::from_rgba_speed(width as u16, height as u16, &mut rgba, 5);
            frame.delay = ((delays_ms[index] + 9) / 10).min(u16::MAX as u32) as u16;
            encoder.write_frame(&frame)?;
        }
    }

    Ok(output)
}

/// Unpacks a Pixiv Ugoira ZIP archive and encodes it into an animated GIF according to
/// Pixiv's `(file_name, delay_ms)` metadata order.
pub fn ugoira_zip_to_gif(
    zip_bytes: &[u8],
    frame_delays: &[(String, u32)],
) -> Result<Vec<u8>, UgoiraError> {
    let extracted = unpack_ugoira_zip(zip_bytes)?;
    if extracted.is_empty() {
        return Err(UgoiraError::EmptyFrames);
    }

    if frame_delays.is_empty() {
        let slices: Vec<&[u8]> = extracted.iter().map(|f| f.bytes.as_slice()).collect();
        let delays = vec![80u32; slices.len()];
        return encode_frames_to_gif(&slices, &delays);
    }

    let by_name: HashMap<&str, &[u8]> = extracted
        .iter()
        .map(|f| (f.file_name.as_str(), f.bytes.as_slice()))
        .collect();

    let mut ordered_frames = Vec::with_capacity(frame_delays.len());
    let mut ordered_delays = Vec::with_capacity(frame_delays.len());
    for (name, delay) in frame_delays {
        if let Some(bytes) = by_name.get(name.as_str()) {
            ordered_frames.push(*bytes);
            ordered_delays.push(*delay);
        }
    }

    encode_frames_to_gif(&ordered_frames, &ordered_delays)
}
