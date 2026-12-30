use std::collections::HashMap;

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum CacheLookup<V> {
    Miss,
    NegativeHit,
    Hit(V),
}

struct CacheEntry<V> {
    value: Option<V>,
    expires_at_ms: u64,
    last_used_seq: u64,
}

pub struct TtlLruCache<V> {
    entries: HashMap<String, CacheEntry<V>>,
    capacity: usize,
    positive_ttl_ms: u64,
    negative_ttl_ms: u64,
    seq: u64,
}

impl<V: Clone> TtlLruCache<V> {
    pub fn new(capacity: usize, positive_ttl_ms: u64, negative_ttl_ms: u64) -> Self {
        Self {
            entries: HashMap::new(),
            capacity: capacity.max(1),
            positive_ttl_ms,
            negative_ttl_ms,
            seq: 0,
        }
    }

    pub fn get(&mut self, key: &str, now_ms: u64) -> CacheLookup<V> {
        if let Some(entry) = self.entries.get(key) {
            if now_ms >= entry.expires_at_ms {
                self.entries.remove(key);
                return CacheLookup::Miss;
            }
        } else {
            return CacheLookup::Miss;
        }

        self.seq = self.seq.wrapping_add(1);
        let seq = self.seq;
        let entry = match self.entries.get_mut(key) {
            Some(e) => e,
            None => return CacheLookup::Miss,
        };
        entry.last_used_seq = seq;

        match &entry.value {
            Some(v) => CacheLookup::Hit(v.clone()),
            None => CacheLookup::NegativeHit,
        }
    }

    pub fn put_positive(&mut self, key: String, value: V, now_ms: u64) {
        self.insert(key, Some(value), now_ms, self.positive_ttl_ms);
    }

    pub fn put_negative(&mut self, key: String, now_ms: u64) {
        self.insert(key, None, now_ms, self.negative_ttl_ms);
    }

    pub fn clear(&mut self) {
        self.entries.clear();
        self.seq = 0;
    }

    fn insert(&mut self, key: String, value: Option<V>, now_ms: u64, ttl_ms: u64) {
        if !self.entries.contains_key(&key) && self.entries.len() >= self.capacity {
            self.entries.retain(|_, entry| now_ms < entry.expires_at_ms);
            if self.entries.len() >= self.capacity {
                if let Some(lru_key) = self
                    .entries
                    .iter()
                    .min_by_key(|(_, entry)| entry.last_used_seq)
                    .map(|(k, _)| k.clone())
                {
                    self.entries.remove(&lru_key);
                }
            }
        }

        self.seq = self.seq.wrapping_add(1);
        self.entries.insert(
            key,
            CacheEntry {
                value,
                expires_at_ms: now_ms.saturating_add(ttl_ms),
                last_used_seq: self.seq,
            },
        );
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn hit_negative_hit_and_ttl_expiry() {
        let mut cache: TtlLruCache<u32> = TtlLruCache::new(4, 1_000, 300);

        assert_eq!(cache.get("a", 0), CacheLookup::Miss);

        cache.put_positive("a".to_string(), 7, 100);
        assert_eq!(cache.get("a", 1_099), CacheLookup::Hit(7));
        assert_eq!(cache.get("a", 1_100), CacheLookup::Miss);

        cache.put_negative("b".to_string(), 200);
        assert_eq!(cache.get("b", 499), CacheLookup::NegativeHit);
        assert_eq!(cache.get("b", 500), CacheLookup::Miss);
    }

    #[test]
    fn lru_eviction_and_clear() {
        let mut cache: TtlLruCache<u32> = TtlLruCache::new(2, 10_000, 10_000);
        cache.put_positive("a".to_string(), 1, 0);
        cache.put_positive("b".to_string(), 2, 1);
        // Touch "a" so "b" becomes least recently used.
        assert_eq!(cache.get("a", 2), CacheLookup::Hit(1));
        cache.put_positive("c".to_string(), 3, 3);

        assert_eq!(cache.get("a", 4), CacheLookup::Hit(1));
        assert_eq!(cache.get("b", 4), CacheLookup::Miss);
        assert_eq!(cache.get("c", 4), CacheLookup::Hit(3));

        cache.clear();
        assert_eq!(cache.get("a", 5), CacheLookup::Miss);
        assert_eq!(cache.get("c", 5), CacheLookup::Miss);
    }
}
