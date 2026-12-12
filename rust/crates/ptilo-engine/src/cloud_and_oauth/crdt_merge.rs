//! Per-key CRDT (`crdts::LWWReg`) + Hybrid Logical Clock (`uhlc::HLC`) merge primitives.
//!
//! Used by cloud sync so that:
//! 1. Cross-device wall-clock skew cannot cause an older remote edit to overwrite a newer local edit.
//! 2. Per-setting and per-board conflict resolution uses mathematically associative, commutative,
//!    idempotent `LWWReg` merges rather than coarse whole-snapshot timestamps.
//! 3. Equal-timestamp ties deterministically favor the local device so just-made local edits are
//!    never clobbered by legacy snapshots lacking per-key timestamps.

use std::cmp::Ordering;
use std::time::{Duration, UNIX_EPOCH};

use crdts::{CvRDT, LWWReg};
use serde_json::Value;
use uhlc::{HLC, HLCBuilder, ID, NTP64, Timestamp};

/// Maximum forward clock drift (1 hour) accepted from a remote peer into the local HLC.
/// Protects local monotonic timestamps from being poisoned by a misconfigured remote clock.
const MAX_REMOTE_DRIFT: Duration = Duration::from_secs(3600);

/// Total-order marker for `crdts::LWWReg` backed by `uhlc::Timestamp`.
///
/// Ordering priority:
/// 1. `NTP64` hybrid logical time (physical + logical counter).
/// 2. `prefer_local` tie-breaker (`true > false`) so equal-millisecond or legacy ties keep local.
/// 3. `uhlc::ID` for strict antisymmetric total order.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct LwwMarker {
    pub ts: Timestamp,
    pub prefer_local: bool,
}

impl Ord for LwwMarker {
    fn cmp(&self, other: &Self) -> Ordering {
        self.ts
            .get_time()
            .cmp(other.ts.get_time())
            .then_with(|| self.prefer_local.cmp(&other.prefer_local))
            .then_with(|| self.ts.get_id().cmp(other.ts.get_id()))
    }
}

impl PartialOrd for LwwMarker {
    fn partial_cmp(&self, other: &Self) -> Option<Ordering> {
        Some(self.cmp(other))
    }
}

#[derive(Debug, Clone, PartialEq, Eq)]
struct LwwEntry {
    value: Value,
    ts_ms: i64,
    from_remote: bool,
}

fn ntp64_from_ms(ts_ms: i64) -> NTP64 {
    let clamped = ts_ms.max(0) as u64;
    NTP64::from(Duration::from_millis(clamped))
}

fn ms_from_ntp64(ntp: &NTP64) -> i64 {
    ntp.to_system_time()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

fn fixed_node_id(byte: u8) -> ID {
    ID::try_from([byte; 16].as_slice()).expect("16-byte uhlc ID")
}

/// Merges a conflicting local and remote value using `crdts::LWWReg` with `uhlc::Timestamp` markers.
///
/// Returns `(winning_value, winning_ts_ms, chose_remote)`.
pub fn merge_lww_value(
    local: &Value,
    local_ts_ms: i64,
    remote: &Value,
    remote_ts_ms: i64,
) -> (Value, i64, bool) {
    let local_marker = LwwMarker {
        ts: Timestamp::new(ntp64_from_ms(local_ts_ms), fixed_node_id(0x02)),
        prefer_local: true,
    };
    let remote_marker = LwwMarker {
        ts: Timestamp::new(ntp64_from_ms(remote_ts_ms), fixed_node_id(0x01)),
        prefer_local: false,
    };
    let mut local_reg = LWWReg {
        val: LwwEntry {
            value: local.clone(),
            ts_ms: local_ts_ms,
            from_remote: false,
        },
        marker: local_marker,
    };
    let remote_reg = LWWReg {
        val: LwwEntry {
            value: remote.clone(),
            ts_ms: remote_ts_ms,
            from_remote: true,
        },
        marker: remote_marker,
    };
    local_reg.merge(remote_reg);
    let winning = local_reg.val;
    (winning.value, winning.ts_ms, winning.from_remote)
}

/// Thread-safe Hybrid Logical Clock backed by `uhlc::HLC` to keep local SQLite write timestamps
/// monotonic even when another device's wall clock is ahead.
pub struct SyncClock {
    hlc: HLC,
}

impl SyncClock {
    pub fn new(initial_watermark_ms: i64) -> Self {
        let hlc = HLCBuilder::new().with_max_delta(MAX_REMOTE_DRIFT).build();
        let clock = Self { hlc };
        if initial_watermark_ms > 0 {
            let _ = clock.observe_remote_ms(initial_watermark_ms);
        }
        clock
    }

    /// Generates a monotonic unix millisecond timestamp using `uhlc::HLC`.
    pub fn now_ms(&self) -> i64 {
        let ts = self.hlc.new_timestamp();
        ms_from_ntp64(ts.get_time())
    }

    /// Advances the local HLC using a remote peer's timestamp (subject to `MAX_REMOTE_DRIFT`).
    /// Returns the new HLC time in milliseconds if accepted.
    pub fn observe_remote_ms(&self, remote_ts_ms: i64) -> Option<i64> {
        if remote_ts_ms <= 0 {
            return None;
        }
        let remote_ts = Timestamp::new(ntp64_from_ms(remote_ts_ms), fixed_node_id(0xFF));
        if self.hlc.update_with_timestamp(&remote_ts).is_ok() {
            let next = self.hlc.new_timestamp();
            Some(ms_from_ntp64(next.get_time()))
        } else {
            None
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    #[test]
    fn lww_reg_picks_newer_timestamp_and_prefers_local_on_tie() {
        let (val, ts, remote) = merge_lww_value(&json!("local"), 2000, &json!("remote"), 1500);
        assert_eq!(val, json!("local"));
        assert_eq!(ts, 2000);
        assert!(!remote);

        let (val2, ts2, remote2) = merge_lww_value(&json!("local"), 1500, &json!("remote"), 2500);
        assert_eq!(val2, json!("remote"));
        assert_eq!(ts2, 2500);
        assert!(remote2);

        // Equal timestamp tie -> local wins deterministically
        let (val3, ts3, remote3) = merge_lww_value(&json!("local"), 2000, &json!("remote"), 2000);
        assert_eq!(val3, json!("local"));
        assert_eq!(ts3, 2000);
        assert!(!remote3);
    }

    #[test]
    fn sync_clock_advances_past_slightly_ahead_remote_clock_and_rejects_extreme_drift() {
        let clock = SyncClock::new(0);
        let base = clock.now_ms();
        let ahead = base + 30_000; // 30s ahead remote clock
        let observed = clock.observe_remote_ms(ahead);
        assert!(observed.is_some());
        let after = clock.now_ms();
        assert!(
            after >= ahead,
            "HLC should advance past 30s ahead remote clock"
        );

        // Extreme drift (10 days in the future) must be rejected so local clock is not poisoned
        let poisoned = base + 10 * 86_400_000;
        assert!(clock.observe_remote_ms(poisoned).is_none());
    }
}
