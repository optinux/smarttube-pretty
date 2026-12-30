use std::sync::{Mutex, OnceLock};

use serde::Deserialize;

use crate::cache::{CacheLookup, TtlLruCache};
use crate::wire::{encode_cache_hit, WireWriter, CACHE_MISS, CACHE_NEGATIVE_HIT};

const CACHE_CAPACITY: usize = 256;
const POSITIVE_TTL_MS: u64 = 30 * 60 * 1_000;
const NEGATIVE_TTL_MS: u64 = 5 * 60 * 1_000;

const SUFFIX: [char; 7] = [' ', 'K', 'M', 'B', 'T', 'P', 'E'];

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct DislikeDto {
    pub video_id: Option<String>,
    pub like_count: Option<String>,
    pub dislike_count: Option<String>,
    pub view_count: i64,
}

#[derive(Deserialize)]
struct RawDislikes {
    id: Option<String>,
    likes: Option<i64>,
    dislikes: Option<i64>,
    #[serde(rename = "viewCount")]
    view_count: Option<i64>,
}

fn cache() -> &'static Mutex<TtlLruCache<Vec<u8>>> {
    static CACHE: OnceLock<Mutex<TtlLruCache<Vec<u8>>>> = OnceLock::new();
    CACHE.get_or_init(|| Mutex::new(TtlLruCache::new(CACHE_CAPACITY, POSITIVE_TTL_MS, NEGATIVE_TTL_MS)))
}

pub fn pretty_count(num_value: i64, decimal_sep: char) -> String {
    if num_value <= 0 {
        return num_value.to_string();
    }

    let value = (num_value as f64).log10().floor() as i32;
    let base = value / 3;

    if value >= 3 && (base as usize) < SUFFIX.len() {
        let scaled = (num_value as f64) / 10_f64.powi(base * 3);
        // Match Java DecimalFormat("#0.#"): exact IEEE-754 HALF_EVEN rounding to 1 decimal place.
        let mut formatted = format!("{:.1}", scaled);
        if formatted.ends_with(".0") {
            formatted.truncate(formatted.len() - 2);
        } else if decimal_sep != '.' {
            if let Some(dot) = formatted.find('.') {
                let mut out = String::with_capacity(formatted.len() + decimal_sep.len_utf8());
                out.push_str(&formatted[..dot]);
                out.push(decimal_sep);
                out.push_str(&formatted[dot + 1..]);
                out.push(SUFFIX[base as usize]);
                return out;
            }
        }
        formatted.push(SUFFIX[base as usize]);
        formatted
    } else {
        num_value.to_string()
    }
}

pub fn parse_ryd_json(json: &[u8], decimal_sep: char) -> Option<DislikeDto> {
    let raw: RawDislikes = serde_json::from_slice(json).ok()?;
    let like_count = raw.likes.filter(|&v| v > 0).map(|v| pretty_count(v, decimal_sep));
    let dislike_count = raw
        .dislikes
        .filter(|&v| v > 0)
        .map(|v| pretty_count(v, decimal_sep));

    Some(DislikeDto {
        video_id: raw.id,
        like_count,
        dislike_count,
        view_count: raw.view_count.unwrap_or(0),
    })
}

pub fn encode_ryd(dto: &DislikeDto) -> Vec<u8> {
    let mut writer = WireWriter::with_capacity(64);
    writer.write_opt_str(dto.video_id.as_deref());
    writer.write_opt_str(dto.like_count.as_deref());
    writer.write_opt_str(dto.dislike_count.as_deref());
    writer.write_i64(dto.view_count);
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

pub fn cache_put_json(key: String, json: &[u8], decimal_sep: char, now_ms: u64) -> Option<Vec<u8>> {
    // Valid empty JSON (`{}`) parses as Some(_); None means invalid JSON/HTML — do not negative-cache.
    let encoded = encode_ryd(&parse_ryd_json(json, decimal_sep)?);

    let mut guard = match cache().lock() {
        Ok(g) => g,
        Err(poisoned) => poisoned.into_inner(),
    };
    guard.put_positive(key, encoded.clone(), now_ms);
    Some(encoded)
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

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_typical_and_edge_case_fixtures() {
        let typical = include_bytes!("../../fixtures/ryd_typical.json");
        let dto = parse_ryd_json(typical, '.').expect("expected dto");
        assert_eq!(dto.video_id.as_deref(), Some("0e3GPea1Tyg"));
        assert_eq!(dto.like_count.as_deref(), Some("1.2M"));
        assert_eq!(dto.dislike_count.as_deref(), Some("45.7K"));
        assert_eq!(dto.view_count, 9_876_543_210);

        let edge = include_bytes!("../../fixtures/ryd_edge_cases.json");
        let dto2 = parse_ryd_json(edge, '.').expect("expected dto");
        assert_eq!(dto2.video_id.as_deref(), Some("empty_counts"));
        assert_eq!(dto2.like_count, None);
        assert_eq!(dto2.dislike_count, None);
        assert_eq!(dto2.view_count, 0);
    }

    #[test]
    fn formats_pretty_count_with_locale_separator() {
        assert_eq!(pretty_count(1, '.'), "1");
        assert_eq!(pretty_count(999, '.'), "999");
        assert_eq!(pretty_count(1_000, '.'), "1K");
        assert_eq!(pretty_count(1_049, '.'), "1K");
        assert_eq!(pretty_count(1_234_567, '.'), "1.2M");
        assert_eq!(pretty_count(1_234_567, ','), "1,2M");
        assert_eq!(pretty_count(1_000_000_000, '.'), "1B");
        assert_eq!(pretty_count(i32::MAX as i64, '.'), "2.1B");
        clear_cache();
        assert!(cache_put_json("bad_ryd".to_string(), b"<html>err</html>", '.', 1_000).is_none());
        assert_eq!(cache_lookup("bad_ryd", 1_001), vec![CACHE_MISS]);
        clear_cache();
    }
}
