use super::Result;
#[cfg(test)]
use czkawka_core::{
    common::{tool_data::CommonData, traits::Search},
    tools::similar_images::{GeometricInvariance, SimilarImages, SimilarImagesParameters},
};
use czkawka_core::{
    re_exported::{FilterType, HashAlg},
    tools::similar_images::{SimilarityPreset, return_similarity_from_similarity_preset},
};
use image::{ImageFormat, ImageReader, Limits};
use image_hasher::HasherConfig;
use std::io::Cursor;
#[cfg(test)]
use std::sync::{Arc, atomic::AtomicBool};

pub(super) const VERSION: i64 = 1;
const SIZE: u8 = 16;
// Same validity check as Czkawka 12.0.2 SimilarImages::is_hash_valid.
pub(super) fn valid(hash: &[u8]) -> bool {
    hash.len() == 32 && hash.iter().any(|&v| v != 0) && hash.iter().any(|&v| v != 255)
}
pub(super) fn tolerance() -> u32 {
    return_similarity_from_similarity_preset(SimilarityPreset::High, SIZE)
}

pub(super) fn thumbnail(data: &[u8]) -> Result<(Vec<u8>, Vec<u8>)> {
    let mut input = ImageReader::new(Cursor::new(data)).with_guessed_format()?;
    let mut limits = Limits::default();
    limits.max_image_width = Some(16384);
    limits.max_image_height = Some(16384);
    limits.max_alloc = Some(128 << 20);
    input.limits(limits);
    if !matches!(
        input.format(),
        Some(ImageFormat::Png | ImageFormat::Jpeg | ImageFormat::WebP | ImageFormat::Gif)
    ) {
        return Err("unsupported image format".into());
    }
    let image = input.decode()?.thumbnail(256, 256).to_rgb8();
    let hash = HasherConfig::new()
        .hash_size(SIZE.into(), SIZE.into())
        .hash_alg(HashAlg::Gradient)
        .resize_filter(FilterType::Lanczos3)
        .to_hasher()
        .hash_image(&image);
    let mut png = Cursor::new(Vec::new());
    image.write_to(&mut png, ImageFormat::Png)?;
    Ok((png.into_inner(), hash.as_bytes().to_vec()))
}

// Oracle for keeping the cached pair comparison aligned with the upstream scanner.
#[cfg(test)]
pub(super) fn confirm(a: &[u8], b: &[u8]) -> Result<bool> {
    let dir = tempfile::tempdir()?;
    std::fs::write(dir.path().join("a.png"), a)?;
    std::fs::write(dir.path().join("b.png"), b)?;
    let mut scanner = SimilarImages::new(SimilarImagesParameters::new(
        tolerance(),
        SIZE,
        HashAlg::Gradient,
        FilterType::Lanczos3,
        false,
        false,
        GeometricInvariance::Off,
    ));
    scanner.set_use_cache(false);
    scanner.set_minimal_file_size(1);
    scanner.set_included_paths(vec![dir.path().to_owned()]);
    scanner.search(&Arc::new(AtomicBool::new(false)), None);
    Ok(scanner.get_similar_images().iter().any(|g| g.len() == 2))
}
