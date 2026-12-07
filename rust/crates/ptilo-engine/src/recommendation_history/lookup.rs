use chrono::{DateTime, NaiveDate, NaiveDateTime};
use ptilo_contracts::PtiloError;
use ptilo_storage::recommendation_history_repo::Lookup;

use super::invalid;

pub fn parse(text: &str) -> Result<Lookup, PtiloError> {
    let text = text.trim();
    let text = text.strip_suffix(" UTC").unwrap_or(text).trim();
    if let Some(id) = text.strip_prefix('#') {
        return prefix(id);
    }
    if !text.is_empty() && text.bytes().all(|b| b.is_ascii_digit()) {
        let value = || {
            text.parse::<i64>()
                .map_err(|_| invalid("invalid timestamp"))
        };
        match text.len() {
            10 => return range(value()? * 1_000, 1_000),
            13 => return range(value()?, 1),
            4..=8 => return prefix(text),
            _ => {
                return Err(invalid(
                    "use a 10- or 13-digit timestamp or prefix a numeric ID with #",
                ));
            }
        }
    }
    let bytes = text.as_bytes();
    if bytes.get(4) == Some(&b'-')
        && bytes.get(7) == Some(&b'-')
        && (bytes.len() == 10 || matches!(bytes.get(10), Some(b' ' | b'T')))
    {
        let error = || invalid("invalid UTC date or time");
        let normalized = text.replace(' ', "T");
        match normalized.len() {
            10 => {
                return range(
                    NaiveDate::parse_from_str(&normalized, "%Y-%m-%d")
                        .map_err(|_| error())?
                        .and_hms_opt(0, 0, 0)
                        .expect("midnight")
                        .and_utc()
                        .timestamp_millis(),
                    86_400_000,
                );
            }
            16 | 19
                if normalized
                    .bytes()
                    .last()
                    .is_some_and(|b| b.is_ascii_digit()) =>
            {
                let (fmt, size) = if normalized.len() == 16 {
                    ("%Y-%m-%dT%H:%M", 60_000)
                } else {
                    ("%Y-%m-%dT%H:%M:%S", 1_000)
                };
                return range(
                    NaiveDateTime::parse_from_str(&normalized, fmt)
                        .map_err(|_| error())?
                        .and_utc()
                        .timestamp_millis(),
                    size,
                );
            }
            _ => {}
        }
        let normalized = if normalized.ends_with('Z') {
            normalized
        } else {
            format!("{normalized}Z")
        };
        return range(
            DateTime::parse_from_rfc3339(&normalized)
                .map_err(|_| error())?
                .timestamp_millis(),
            1,
        );
    }
    prefix(text)
}

fn prefix(id: &str) -> Result<Lookup, PtiloError> {
    if !(4..=128).contains(&id.len())
        || !id
            .bytes()
            .all(|b| b.is_ascii_alphanumeric() || b == b'_' || b == b'-')
    {
        return Err(invalid(
            "use a batch ID prefix of at least four characters or a UTC date",
        ));
    }
    Ok(Lookup::IdPrefix(id.to_owned()))
}

fn range(start: i64, duration: i64) -> Result<Lookup, PtiloError> {
    let end = start
        .checked_add(duration)
        .ok_or_else(|| invalid("timestamp out of range"))?;
    Ok(Lookup::CreatedBetween(start, end))
}
