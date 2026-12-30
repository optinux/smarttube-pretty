use std::sync::{Mutex, OnceLock};

use serde::Deserialize;

use crate::cache::{CacheLookup, TtlLruCache};
use crate::format_common::format_java_float;
use crate::wire::{encode_cache_hit, WireWriter, CACHE_MISS, CACHE_NEGATIVE_HIT};

pub const THUMBNAIL_URL: &str = "https://dearrow-thumb.ajay.app/api/v1/getThumbnail";

const CACHE_CAPACITY: usize = 512;
const POSITIVE_TTL_MS: u64 = 30 * 60 * 1_000;
const NEGATIVE_TTL_MS: u64 = 10 * 60 * 1_000;

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct DeArrowDto {
    pub video_id: String,
    pub title: Option<String>,
    pub thumbnail_url: Option<String>,
}

#[derive(Deserialize)]
struct RawBranding {
    titles: Option<Vec<Option<RawTitle>>>,
    thumbnails: Option<Vec<Option<RawThumbnail>>>,
}

#[derive(Deserialize)]
struct RawTitle {
    title: Option<String>,
    original: Option<bool>,
}

#[derive(Deserialize)]
struct RawThumbnail {
    timestamp: Option<f32>,
    original: Option<bool>,
}

fn cache() -> &'static Mutex<TtlLruCache<Vec<u8>>> {
    static CACHE: OnceLock<Mutex<TtlLruCache<Vec<u8>>>> = OnceLock::new();
    CACHE.get_or_init(|| Mutex::new(TtlLruCache::new(CACHE_CAPACITY, POSITIVE_TTL_MS, NEGATIVE_TTL_MS)))
}

pub fn parse_dearrow_json(video_id: &str, json: &[u8]) -> Option<DeArrowDto> {
    let raw: RawBranding = serde_json::from_slice(json).ok()?;

    let title = raw
        .titles
        .and_then(|list| {
            list.into_iter()
                .flatten()
                .find(|t| !t.original.unwrap_or(false))
        })
        .and_then(|t| t.title)
        .map(|t| t.replace('>', ""));

    let thumbnail_url = raw
        .thumbnails
        .and_then(|list| {
            list.into_iter()
                .flatten()
                .find(|t| !t.original.unwrap_or(false))
        })
        .map(|t| {
            let ts = t
                .timestamp
                .map(format_java_float)
                .unwrap_or_else(|| "null".to_string());
            format!("{}?videoID={}&time={}", THUMBNAIL_URL, video_id, ts)
        });

    Some(DeArrowDto {
        video_id: video_id.to_string(),
        title,
        thumbnail_url,
    })
}

pub fn encode_dearrow(dto: &DeArrowDto) -> Vec<u8> {
    let mut writer = WireWriter::with_capacity(128);
    writer.write_opt_str(Some(&dto.video_id));
    writer.write_opt_str(dto.title.as_deref());
    writer.write_opt_str(dto.thumbnail_url.as_deref());
    writer.into_vec()
}

pub fn cache_lookup(video_id: &str, now_ms: u64) -> Vec<u8> {
    let mut guard = match cache().lock() {
        Ok(g) => g,
        Err(poisoned) => poisoned.into_inner(),
    };

    match guard.get(video_id, now_ms) {
        CacheLookup::Miss => vec![CACHE_MISS],
        CacheLookup::NegativeHit => vec![CACHE_NEGATIVE_HIT],
        CacheLookup::Hit(encoded) => encode_cache_hit(&encoded),
    }
}

pub fn cache_put_json(video_id: &str, json: &[u8], now_ms: u64) -> Option<Vec<u8>> {
    // Valid empty JSON (`{}`) parses as Some(_); None means invalid JSON/HTML — do not negative-cache.
    let encoded = encode_dearrow(&parse_dearrow_json(video_id, json)?);

    let mut guard = match cache().lock() {
        Ok(g) => g,
        Err(poisoned) => poisoned.into_inner(),
    };
    guard.put_positive(video_id.to_string(), encoded.clone(), now_ms);
    Some(encoded)
}

pub fn cache_put_empty(video_id: String, now_ms: u64) {
    let mut guard = match cache().lock() {
        Ok(g) => g,
        Err(poisoned) => poisoned.into_inner(),
    };
    guard.put_negative(video_id, now_ms);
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
    fn parses_typical_fixture() {
        let bytes = include_bytes!("../../fixtures/dearrow_typical.json");
        let dto = parse_dearrow_json("abc123", bytes).expect("expected dto");
        assert_eq!(dto.video_id, "abc123");
        assert_eq!(dto.title.as_deref(), Some("How To Fix Bugs"));
        assert_eq!(
            dto.thumbnail_url.as_deref(),
            Some("https://dearrow-thumb.ajay.app/api/v1/getThumbnail?videoID=abc123&time=12.5")
        );
    }

    #[test]
    fn parses_edge_case_and_null_timestamp_fixtures() {
        let edge = include_bytes!("../../fixtures/dearrow_edge_cases.json");
        let dto = parse_dearrow_json("edge1", edge).expect("expected dto");
        assert_eq!(dto.title, None);
        assert_eq!(
            dto.thumbnail_url.as_deref(),
            Some("https://dearrow-thumb.ajay.app/api/v1/getThumbnail?videoID=edge1&time=42.0")
        );

        let null_ts = include_bytes!("../../fixtures/dearrow_null_timestamp.json");
        let dto2 = parse_dearrow_json("nullts", null_ts).expect("expected dto");
        assert_eq!(dto2.title.as_deref(), Some("Clean Title Without Flag"));
        assert_eq!(
            dto2.thumbnail_url.as_deref(),
            Some("https://dearrow-thumb.ajay.app/api/v1/getThumbnail?videoID=nullts&time=null")
        );
    }

    #[test]
    fn rejects_invalid_json() {
        assert!(parse_dearrow_json("bad", b"[]").is_none());
        assert!(parse_dearrow_json("bad", b"not json").is_none());
        clear_cache();
        assert!(cache_put_json("bad", b"<html>bad</html>", 1_000).is_none());
        assert_eq!(cache_lookup("bad", 1_001), vec![CACHE_MISS]);
        clear_cache();
    }
}
