use std::sync::{Mutex, OnceLock};

use serde::Deserialize;

use crate::cache::{CacheLookup, TtlLruCache};
use crate::wire::{encode_cache_hit, WireWriter, CACHE_MISS, CACHE_NEGATIVE_HIT};

const CACHE_CAPACITY: usize = 128;
const POSITIVE_TTL_MS: u64 = 15 * 60 * 1_000;
const NEGATIVE_TTL_MS: u64 = 5 * 60 * 1_000;

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct SponsorSegmentDto {
    pub start_ms: i64,
    pub end_ms: i64,
    pub category: Option<String>,
    pub action: Option<String>,
}

#[derive(Deserialize)]
struct RawSegment {
    category: Option<String>,
    #[serde(rename = "actionType")]
    action_type: Option<String>,
    segment: Option<Vec<Option<f64>>>,
    #[serde(rename = "UUID")]
    uuid: Option<String>,
}

fn cache() -> &'static Mutex<TtlLruCache<Vec<u8>>> {
    static CACHE: OnceLock<Mutex<TtlLruCache<Vec<u8>>>> = OnceLock::new();
    CACHE.get_or_init(|| Mutex::new(TtlLruCache::new(CACHE_CAPACITY, POSITIVE_TTL_MS, NEGATIVE_TTL_MS)))
}

fn parse_segments_json_checked(json: &[u8]) -> Result<Option<Vec<SponsorSegmentDto>>, ()> {
    let raw: Vec<RawSegment> = serde_json::from_slice(json).map_err(|_| ())?;
    let mut result = Vec::with_capacity(raw.len());

    for item in raw {
        if item.category.is_none()
            && item.action_type.is_none()
            && item.segment.is_none()
            && item.uuid.is_none()
        {
            continue;
        }

        let start = item
            .segment
            .as_ref()
            .and_then(|s| s.first())
            .and_then(|v| *v)
            .unwrap_or(0.0) as f32;
        let end = item
            .segment
            .as_ref()
            .and_then(|s| s.get(1))
            .and_then(|v| *v)
            .unwrap_or(0.0) as f32;

        result.push(SponsorSegmentDto {
            start_ms: (start * 1_000.0_f32) as i64,
            end_ms: (end * 1_000.0_f32) as i64,
            category: item.category,
            action: item.action_type,
        });
    }

    if result.is_empty() {
        Ok(None)
    } else {
        Ok(Some(result))
    }
}

pub fn parse_segments_json(json: &[u8]) -> Option<Vec<SponsorSegmentDto>> {
    parse_segments_json_checked(json).ok().flatten()
}

pub fn encode_segments(segments: &[SponsorSegmentDto]) -> Vec<u8> {
    let mut writer = WireWriter::with_capacity(4 + segments.len() * 40);
    writer.write_u32(segments.len() as u32);
    for seg in segments {
        writer.write_i64(seg.start_ms);
        writer.write_i64(seg.end_ms);
        writer.write_opt_str(seg.category.as_deref());
        writer.write_opt_str(seg.action.as_deref());
    }
    writer.into_vec()
}

pub fn cache_lookup(key: &str, now_ms: u64) -> Vec<u8> {
    let mut guard = match cache().lock() {
        Ok(g) => g,
        Err(poisoned) => poisoned.into_inner(),
    };

    match guard.get(key, now_ms) {
        CacheLookup::Miss => vec![CACHE_MISS],
        CacheLookup::NegativeHit => vec![CACHE_NEGATIVE_HIT],
        CacheLookup::Hit(encoded) => encode_cache_hit(&encoded),
    }
}

pub fn cache_put_json(key: String, json: &[u8], now_ms: u64) -> Option<Vec<u8>> {
    // Only cache valid empty JSON responses (`[]` / all-empty objects) as negative hits;
    // malformed HTTP 200 bodies (e.g. captive portal HTML) must not suppress retries.
    let parsed = match parse_segments_json_checked(json) {
        Ok(segs) => segs.map(|s| encode_segments(&s)),
        Err(()) => return None,
    };

    let mut guard = match cache().lock() {
        Ok(g) => g,
        Err(poisoned) => poisoned.into_inner(),
    };

    match &parsed {
        Some(bytes) => guard.put_positive(key, bytes.clone(), now_ms),
        None => guard.put_negative(key, now_ms),
    }

    parsed
}

pub fn cache_put_empty(key: String, now_ms: u64) {
    let mut guard = match cache().lock() {
        Ok(g) => g,
        Err(poisoned) => poisoned.into_inner(),
    };
    guard.put_negative(key, now_ms);
}

pub fn clear_cache() {
    let mut guard = match cache().lock() {
        Ok(g) => g,
        Err(poisoned) => poisoned.into_inner(),
    };
    guard.clear();
}

fn is_position_inside(position_ms: i64, start_ms: i64, end_ms: i64, speed: f32, full_match: bool) -> bool {
    if full_match {
        position_ms >= start_ms && position_ms <= end_ms
    } else {
        let window_size_ms = (2_000.0_f32 * speed) as i64;
        position_ms >= start_ms && position_ms <= start_ms.saturating_add(window_size_ms).min(end_ms)
    }
}

pub fn match_segments(
    position_ms: i64,
    speed: f32,
    full_match: bool,
    starts_ms: &[i64],
    ends_ms: &[i64],
    is_skip_action: &[u8],
) -> Vec<i32> {
    let len = starts_ms.len().min(ends_ms.len()).min(is_skip_action.len());
    let mut matched: Vec<i32> = Vec::new();

    for i in 0..len {
        let skip = is_skip_action[i] != 0;
        if matched.is_empty() {
            if is_position_inside(position_ms, starts_ms[i], ends_ms[i], speed, full_match) {
                matched.push(i as i32);
                if !skip {
                    break;
                }
            }
        } else {
            let last_idx = *matched.last().unwrap() as usize;
            let chain_pos = ends_ms[last_idx].saturating_add(3_000);
            if skip && is_position_inside(chain_pos, starts_ms[i], ends_ms[i], speed, full_match) {
                matched.push(i as i32);
            }
        }
    }

    matched
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_typical_fixture() {
        let bytes = include_bytes!("../../fixtures/sponsorblock_typical.json");
        let segments = parse_segments_json(bytes).expect("expected segments");
        assert_eq!(segments.len(), 9);
        assert_eq!(segments[0].category.as_deref(), Some("sponsor"));
        assert_eq!(segments[0].action.as_deref(), Some("skip"));
        assert_eq!(segments[0].start_ms, (12.345_f32 * 1_000.0_f32) as i64);
        assert_eq!(segments[0].end_ms, (45.678_f32 * 1_000.0_f32) as i64);
        assert_eq!(segments[1].start_ms, 0);
        assert_eq!(segments[1].end_ms, 10_000);
        assert_eq!(segments[5].category.as_deref(), Some("music_offtopic"));
        assert_eq!(segments[5].action.as_deref(), Some("mute"));
    }

    #[test]
    fn handles_empty_and_sparse_fixtures() {
        let empty = include_bytes!("../../fixtures/sponsorblock_edge_cases.json");
        assert!(parse_segments_json(empty).is_none());

        let sparse = include_bytes!("../../fixtures/sponsorblock_sparse.json");
        let segments = parse_segments_json(sparse).expect("expected 2 non-empty segments");
        assert_eq!(segments.len(), 2);
        assert_eq!(segments[0].category.as_deref(), Some("sponsor"));
        assert_eq!(segments[0].action, None);
        assert_eq!(segments[0].start_ms, (123.456_79_f32 * 1_000.0_f32) as i64);
        assert_eq!(segments[1].category.as_deref(), Some("intro"));
        assert_eq!(segments[1].action.as_deref(), Some("mute"));
    }

    #[test]
    fn matches_window_chaining_and_dialog_break() {
        let starts = [10_000, 12_000, 32_000, 34_000, 50_000, 52_000];
        let ends = [30_000, 20_000, 40_000, 45_000, 60_000, 62_000];
        let skip = [1, 1, 1, 0, 0, 1];

        // Inside window of seg 0 chains into seg 2 (end=30_000, +3_000=33_000 inside [32_000, 34_000]).
        assert_eq!(match_segments(11_000, 1.0, false, &starts, &ends, &skip), vec![0, 2]);
        // Outside 2s window at 1x, inside at 2x.
        assert_eq!(match_segments(13_000, 1.0, false, &starts, &ends, &skip), vec![1]);
        assert_eq!(match_segments(13_000, 2.0, false, &starts, &ends, &skip), vec![0, 2]);
        // full_match matches deep inside seg 0 and chains seg 2 (skips non-skip seg 3).
        assert_eq!(match_segments(25_000, 1.0, true, &starts, &ends, &skip), vec![0, 2]);
        // Dialog (non-skip) stops immediately without chaining even when a skip segment overlaps.
        assert_eq!(match_segments(41_000, 1.0, true, &starts, &ends, &skip), vec![3]);
        assert_eq!(match_segments(52_500, 1.0, true, &starts, &ends, &skip), vec![4]);
    }

    #[test]
    fn malformed_json_is_not_negatively_cached() {
        clear_cache();
        assert!(cache_put_json("bad_sb".to_string(), b"<html>error</html>", 1_000).is_none());
        assert_eq!(cache_lookup("bad_sb", 1_001), vec![crate::wire::CACHE_MISS]);
        assert!(cache_put_json("empty_sb".to_string(), b"[]", 1_000).is_none());
        assert_eq!(cache_lookup("empty_sb", 1_001), vec![CACHE_NEGATIVE_HIT]);
        clear_cache();
    }
}
