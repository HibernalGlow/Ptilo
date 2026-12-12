//! Staggered (Happy-Eyeballs style) race across Pixiv image origin IPs.
//!
//! ref/pipixiv `RacingOriginDnsResolver` (first answer wins) and pixiv-shaft's HttpDns fallback
//! IPs: instead of walking origin IPs serially (each stalled IP burning the full 8s connect
//! timeout), start one attempt every `stagger`, take the first success and drop the rest.

use std::future::Future;
use std::net::IpAddr;
use std::time::Duration;

use futures_util::stream::{FuturesUnordered, StreamExt};

/// Default delay between starting successive origin attempts.
pub const ORIGIN_RACE_STAGGER: Duration = Duration::from_millis(250);

/// Outcome of a single origin attempt.
pub enum OriginAttempt<T> {
    /// Usable result; stops the race.
    Done(T),
    /// This IP failed; keep racing the others.
    Failed(String),
    /// Definitive answer that no other IP will change (e.g. HTTP 404); stops the race.
    Abort(String),
}

/// Result of the whole race.
pub enum RaceOutcome<T> {
    Won {
        ip: IpAddr,
        value: T,
        failures: Vec<(IpAddr, String)>,
    },
    Aborted {
        ip: IpAddr,
        reason: String,
        failures: Vec<(IpAddr, String)>,
    },
    AllFailed(Vec<(IpAddr, String)>),
}

/// Races `attempt(ip)` over `ips`, launching one every `stagger` (also immediately when an
/// in-flight attempt fails). Pending attempts are dropped (cancelled) once one wins.
pub async fn race_origins<T, F, Fut>(
    ips: Vec<IpAddr>,
    stagger: Duration,
    attempt: F,
) -> RaceOutcome<T>
where
    F: Fn(IpAddr) -> Fut,
    Fut: Future<Output = OriginAttempt<T>>,
{
    let mut pending = ips.into_iter();
    let mut inflight = FuturesUnordered::new();
    let mut failures: Vec<(IpAddr, String)> = Vec::new();

    let launch = |ip: IpAddr| {
        let fut = attempt(ip);
        async move { (ip, fut.await) }
    };

    match pending.next() {
        Some(ip) => inflight.push(launch(ip)),
        None => return RaceOutcome::AllFailed(failures),
    }

    loop {
        let has_more = pending.len() > 0;
        let next = if has_more {
            tokio::select! {
                r = inflight.next() => r,
                _ = tokio::time::sleep(stagger) => {
                    if let Some(ip) = pending.next() {
                        inflight.push(launch(ip));
                    }
                    continue;
                }
            }
        } else {
            inflight.next().await
        };

        match next {
            Some((ip, OriginAttempt::Done(value))) => {
                return RaceOutcome::Won {
                    ip,
                    value,
                    failures,
                };
            }
            Some((ip, OriginAttempt::Abort(reason))) => {
                return RaceOutcome::Aborted {
                    ip,
                    reason,
                    failures,
                };
            }
            Some((ip, OriginAttempt::Failed(reason))) => {
                failures.push((ip, reason));
                // A failure frees a slot: start the next IP right away instead of waiting.
                if let Some(ip) = pending.next() {
                    inflight.push(launch(ip));
                }
            }
            None => {
                if let Some(ip) = pending.next() {
                    inflight.push(launch(ip));
                } else {
                    return RaceOutcome::AllFailed(failures);
                }
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn ip(n: u8) -> IpAddr {
        IpAddr::from([210, 140, 139, n])
    }

    #[tokio::test]
    async fn stalled_first_ip_does_not_block_healthy_second() {
        let start = std::time::Instant::now();
        let out = race_origins(
            vec![ip(133), ip(134)],
            Duration::from_millis(50),
            |addr| async move {
                if addr == ip(133) {
                    tokio::time::sleep(Duration::from_secs(8)).await;
                    OriginAttempt::Failed("connect timeout".into())
                } else {
                    OriginAttempt::Done(addr)
                }
            },
        )
        .await;
        match out {
            RaceOutcome::Won { ip: w, .. } => assert_eq!(w, ip(134)),
            _ => panic!("expected a winner"),
        }
        assert!(start.elapsed() < Duration::from_secs(1));
    }

    #[tokio::test]
    async fn collects_all_failures() {
        let out: RaceOutcome<()> = race_origins(
            vec![ip(131), ip(133)],
            Duration::from_millis(10),
            |_| async { OriginAttempt::Failed("reset".into()) },
        )
        .await;
        match out {
            RaceOutcome::AllFailed(f) => assert_eq!(f.len(), 2),
            _ => panic!("expected all failed"),
        }
    }

    #[tokio::test]
    async fn abort_stops_race() {
        let out: RaceOutcome<()> = race_origins(
            vec![ip(131), ip(133)],
            Duration::from_millis(10),
            |_| async { OriginAttempt::Abort("HTTP 404".into()) },
        )
        .await;
        assert!(matches!(out, RaceOutcome::Aborted { .. }));
    }
}
