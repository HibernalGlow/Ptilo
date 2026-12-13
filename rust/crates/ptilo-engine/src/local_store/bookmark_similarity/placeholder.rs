//! Pixiv may report a visible work while serving a common access notice.
use super::{Connection, Result, Value, params};
use sha2::{Digest, Sha256};

pub(super) fn path(source: &str, path: &Value) -> bool {
    if source != "pixiv" {
        return false;
    }
    let Some(file) = path
        .as_str()
        .and_then(|s| s.split(['?', '#']).next())
        .and_then(|s| s.strip_prefix("/common/images/limit_"))
    else {
        return false;
    };
    !file.contains('/')
        && matches!(
            file.rsplit_once('.'),
            Some((_, "png" | "jpg" | "webp" | "gif"))
        )
}

// /common/images/limit_unknown_360.png rendered by v1. A perceptual
// fingerprint only narrows the query. It never authorizes deletion alone.
const GRADIENT: [u8; 32] = [
    0xA0, 0x01, 0x10, 0x03, 0x40, 0x16, 0x40, 0x05, 0x40, 0x05, 0x50, 0x15, 0x0C, 0x06, 0x92, 0x1E,
    0x92, 0x36, 0xB2, 0x3A, 0x48, 0x0C, 0xC8, 0x2C, 0x48, 0x1D, 0x40, 0x1D, 0x60, 0x1D, 0x90, 0x02,
];
const PNG_SHA256: [u8; 32] = [
    0x87, 0xcd, 0x9a, 0x80, 0xa9, 0xe7, 0xf2, 0xf5, 0xb2, 0x7a, 0x72, 0xb6, 0x57, 0xf3, 0x2f, 0x08,
    0x81, 0x24, 0x32, 0x77, 0xe3, 0xfe, 0x5b, 0x16, 0x06, 0xa9, 0xe3, 0x32, 0xa8, 0x0c, 0x7b, 0x69,
];

pub(super) fn known(source: &str, hash: &[u8], thumb: &[u8]) -> bool {
    source == "pixiv" && hash == GRADIENT && Sha256::digest(thumb)[..] == PNG_SHA256
}

pub(super) fn purge_legacy(conn: &Connection, scope: &str) -> Result<()> {
    let mut stmt = conn.prepare_cached(
        "SELECT id,thumb FROM bm_image WHERE scope=? AND version=1 AND hash=? AND source='pixiv'",
    )?;
    let mut rows = stmt.query(params![scope, GRADIENT.as_slice()])?;
    let mut notices = Vec::new();
    while let Some(row) = rows.next()? {
        if known("pixiv", &GRADIENT, row.get_ref(1)?.as_blob()?) {
            notices.push(row.get::<_, i64>(0)?);
        }
    }
    drop(rows);
    if !notices.is_empty() {
        let tx = conn.unchecked_transaction()?;
        for id in notices {
            tx.execute(
                "DELETE FROM bm_image WHERE scope=? AND id=?",
                params![scope, id],
            )?;
        }
        tx.commit()?;
    }
    Ok(())
}
