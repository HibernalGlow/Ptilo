use std::path::PathBuf;

use ptilo_contracts::PtiloError;

use crate::booru_download_and_diag::part_file_for;

pub(super) async fn copy_external_image_cache(
    cache_path: &str,
    dest_path: &str,
) -> Result<bool, PtiloError> {
    let cache_root = std::env::temp_dir().join("ptilo-image-cache");
    let canonical_root = match tokio::fs::canonicalize(&cache_root).await {
        Ok(path) => path,
        Err(_) => return Ok(false),
    };
    let canonical_source = match tokio::fs::canonicalize(cache_path).await {
        Ok(path) => path,
        Err(_) => return Ok(false),
    };
    if !canonical_source.starts_with(&canonical_root) {
        return Ok(false);
    }
    let metadata = match tokio::fs::metadata(&canonical_source).await {
        Ok(metadata) if metadata.is_file() && metadata.len() > 0 => metadata,
        _ => return Ok(false),
    };
    let dest = PathBuf::from(dest_path);
    if let Some(parent) = dest.parent() {
        tokio::fs::create_dir_all(parent)
            .await
            .map_err(storage_error)?;
    }
    let part = part_file_for(dest_path);
    if let Err(error) = tokio::fs::copy(&canonical_source, &part).await {
        let _ = tokio::fs::remove_file(&part).await;
        if error.kind() == std::io::ErrorKind::NotFound {
            return Ok(false);
        }
        return Err(storage_error(error));
    }
    let copied_len = tokio::fs::metadata(&part)
        .await
        .map(|value| value.len())
        .unwrap_or(0);
    if copied_len != metadata.len() {
        let _ = tokio::fs::remove_file(&part).await;
        return Ok(false);
    }
    if tokio::fs::try_exists(&dest).await.unwrap_or(false) {
        tokio::fs::remove_file(&dest).await.map_err(storage_error)?;
    }
    tokio::fs::rename(&part, &dest)
        .await
        .map_err(storage_error)?;
    Ok(true)
}

fn storage_error(error: impl std::fmt::Display) -> PtiloError {
    PtiloError::Storage {
        message: error.to_string(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[tokio::test]
    async fn copies_only_files_inside_the_image_cache_root() {
        let root = std::env::temp_dir().join("ptilo-image-cache");
        tokio::fs::create_dir_all(&root).await.unwrap();
        let nonce = format!("cache-test-{}", rand::random::<u64>());
        let cached = root.join(&nonce);
        let outside = std::env::temp_dir().join(format!("{nonce}-outside"));
        let target_dir = tempfile::tempdir().unwrap();
        let target = target_dir.path().join("download.bin");
        tokio::fs::write(&cached, b"cached-media").await.unwrap();
        tokio::fs::write(&outside, b"outside-media").await.unwrap();

        assert!(
            copy_external_image_cache(cached.to_str().unwrap(), target.to_str().unwrap())
                .await
                .unwrap()
        );
        assert_eq!(tokio::fs::read(&target).await.unwrap(), b"cached-media");
        assert!(
            !copy_external_image_cache(outside.to_str().unwrap(), target.to_str().unwrap())
                .await
                .unwrap()
        );
        let _ = tokio::fs::remove_file(cached).await;
        let _ = tokio::fs::remove_file(outside).await;
    }
}
