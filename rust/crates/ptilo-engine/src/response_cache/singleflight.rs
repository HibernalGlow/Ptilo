//! Share a result for the lifetime of overlapping callers only. No map lock
//! is held over an await. Tokio lets a waiter take over a cancelled initializer.
use std::collections::HashMap;
use std::hash::Hash;
use std::sync::{Arc, Mutex};

use tokio::sync::OnceCell;

struct Entry<V> {
    value: Arc<OnceCell<V>>,
    users: usize,
}

pub(crate) struct Flights<K, V>(Mutex<HashMap<K, Entry<V>>>);

impl<K: Eq + Hash + Clone, V> Flights<K, V> {
    pub(crate) fn new() -> Self {
        Self(Mutex::new(HashMap::new()))
    }

    pub(crate) fn join(&self, key: K) -> Flight<'_, K, V> {
        let mut entries = self.0.lock().unwrap();
        let entry = entries.entry(key.clone()).or_insert_with(|| Entry {
            value: Arc::new(OnceCell::new()),
            users: 0,
        });
        entry.users += 1;
        Flight {
            owner: self,
            key,
            value: entry.value.clone(),
        }
    }

    #[cfg(test)]
    pub(crate) fn is_empty(&self) -> bool {
        self.0.lock().unwrap().is_empty()
    }
}

pub(crate) struct Flight<'a, K: Eq + Hash, V> {
    owner: &'a Flights<K, V>,
    key: K,
    pub(crate) value: Arc<OnceCell<V>>,
}

impl<K: Eq + Hash, V> Drop for Flight<'_, K, V> {
    fn drop(&mut self) {
        let mut entries = self.owner.0.lock().unwrap();
        let entry = entries.get_mut(&self.key).unwrap();
        entry.users -= 1;
        if entry.users == 0 {
            entries.remove(&self.key);
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::future::pending;
    use std::time::Duration;

    #[tokio::test]
    async fn late_subscriber_observes_completion_and_failure_is_retryable() {
        let flights = Flights::new();
        let first = flights.join(1);
        let second = flights.join(1);
        first.value.set(Err::<(), _>("failed")).unwrap();
        drop(first);
        assert_eq!(
            second.value.get_or_init(|| async { Ok(()) }).await,
            &Err("failed")
        );
        drop(second);
        assert!(flights.is_empty());
        assert!(flights.join(1).value.get().is_none());
    }

    #[tokio::test]
    async fn cancelled_leader_hands_initialization_to_waiter() {
        let flights = Flights::new();
        let follower = flights.join(1);
        let mut init = Box::pin(async {
            let leader = flights.join(1);
            leader.value.get_or_init(pending::<u8>).await;
        });
        assert!(futures_util::poll!(&mut init).is_pending());
        let mut next = Box::pin(follower.value.get_or_init(|| async { 42 }));
        assert!(futures_util::poll!(&mut next).is_pending());
        drop(init);
        assert_eq!(
            *tokio::time::timeout(Duration::from_secs(1), next)
                .await
                .unwrap(),
            42
        );
        drop(follower);
        assert!(flights.is_empty());
    }
}
