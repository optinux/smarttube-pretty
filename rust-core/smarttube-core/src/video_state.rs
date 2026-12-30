use std::collections::HashSet;

use crate::format_common::{
    format_java_float, java_split_str, parse_helpers_str, parse_java_bool, parse_java_float,
    parse_java_int, parse_java_long,
};
use crate::wire::{WireReader, WireWriter};

const DATA_DELIM: &str = "%OB%";
const STATE_DELIM: &str = "&si;";
const FIELD_DELIM: &str = "&sf;";
const OBJ_DELIM: &str = "&vi;";

#[derive(Debug, Clone, PartialEq)]
pub struct ParsedVideoStateEntry {
    pub has_full_video: bool,
    pub id: i32,
    pub category: Option<String>,
    pub title: Option<String>,
    pub video_id: Option<String>,
    pub playlist_id: Option<String>,
    pub channel_id: Option<String>,
    pub bg_image_url: Option<String>,
    pub card_image_url: Option<String>,
    pub playlist_params: Option<String>,
    pub section_id: i32,
    pub reload_page_key: Option<String>,
    pub item_type: i32,
    pub second_title: Option<String>,
    pub preview_url: Option<String>,
    pub percent_watched: f32,
    pub metadata_title: Option<String>,
    pub metadata_second_title: Option<String>,
    pub badge: Option<String>,
    pub is_live: bool,
    pub channel_group_id: Option<String>,
    pub search_query: Option<String>,
    pub position_ms: i64,
    pub duration_ms: i64,
    pub speed: f32,
}

fn parse_video_spec(spec: Option<&str>) -> Option<ParsedVideoStateEntry> {
    let spec = spec?;
    let raw_split = java_split_str(spec, OBJ_DELIM);
    if raw_split.len() < 10 || raw_split.len() > 23 {
        return None;
    }

    let mut fields: Vec<Option<&str>> = raw_split.into_iter().map(Some).collect();
    while fields.len() < 23 {
        let default = match fields.len() {
            11 | 13 | 16 | 21 => Some("-1"),
            20 => Some("false"),
            _ => None,
        };
        fields.push(default);
    }

    let mut channel_group_id = parse_helpers_str(fields[21]).map(str::to_owned);
    if channel_group_id.as_deref() == Some("-1") {
        channel_group_id = None;
    }

    Some(ParsedVideoStateEntry {
        has_full_video: true,
        id: parse_java_int(fields[0], -1),
        category: parse_helpers_str(fields[1]).map(str::to_owned),
        title: parse_helpers_str(fields[2]).map(str::to_owned),
        video_id: parse_helpers_str(fields[3]).map(str::to_owned),
        playlist_id: parse_helpers_str(fields[5]).map(str::to_owned),
        channel_id: parse_helpers_str(fields[6]).map(str::to_owned),
        bg_image_url: parse_helpers_str(fields[7]).map(str::to_owned),
        card_image_url: parse_helpers_str(fields[8]).map(str::to_owned),
        playlist_params: parse_helpers_str(fields[10]).map(str::to_owned),
        section_id: parse_java_int(fields[11], -1),
        reload_page_key: parse_helpers_str(fields[12]).map(str::to_owned),
        item_type: parse_java_int(fields[13], -1),
        second_title: parse_helpers_str(fields[14]).map(str::to_owned),
        preview_url: parse_helpers_str(fields[15]).map(str::to_owned),
        percent_watched: parse_java_float(fields[16], -1.0),
        metadata_title: parse_helpers_str(fields[17]).map(str::to_owned),
        metadata_second_title: parse_helpers_str(fields[18]).map(str::to_owned),
        badge: parse_helpers_str(fields[19]).map(str::to_owned),
        is_live: parse_java_bool(fields[20]),
        channel_group_id,
        search_query: parse_helpers_str(fields[22]).map(str::to_owned),
        position_ms: 0,
        duration_ms: 0,
        speed: 0.0,
    })
}

fn encode_snapshot(is_history_broken: bool, entries: &[ParsedVideoStateEntry]) -> Vec<u8> {
    let mut w = WireWriter::with_capacity(16 + entries.len() * 192);
    w.write_bool(is_history_broken);
    w.write_i32(entries.len() as i32);
    for e in entries {
        w.write_bool(e.has_full_video);
        w.write_i32(e.id);
        w.write_opt_str(e.category.as_deref());
        w.write_opt_str(e.title.as_deref());
        w.write_opt_str(e.video_id.as_deref());
        w.write_opt_str(e.playlist_id.as_deref());
        w.write_opt_str(e.channel_id.as_deref());
        w.write_opt_str(e.bg_image_url.as_deref());
        w.write_opt_str(e.card_image_url.as_deref());
        w.write_opt_str(e.playlist_params.as_deref());
        w.write_i32(e.section_id);
        w.write_opt_str(e.reload_page_key.as_deref());
        w.write_i32(e.item_type);
        w.write_opt_str(e.second_title.as_deref());
        w.write_opt_str(e.preview_url.as_deref());
        w.write_f32(e.percent_watched);
        w.write_opt_str(e.metadata_title.as_deref());
        w.write_opt_str(e.metadata_second_title.as_deref());
        w.write_opt_str(e.badge.as_deref());
        w.write_bool(e.is_live);
        w.write_opt_str(e.channel_group_id.as_deref());
        w.write_opt_str(e.search_query.as_deref());
        w.write_i64(e.position_ms);
        w.write_i64(e.duration_ms);
        w.write_f32(e.speed);
    }
    w.into_vec()
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash)]
enum DedupKey {
    Computed(i32, bool),
    Unique(usize),
}

fn java_string_hash(s: &str) -> i32 {
    let mut h: i32 = 0;
    for unit in s.encode_utf16() {
        h = h.wrapping_mul(31).wrapping_add(unit as i32);
    }
    h
}

fn has_words(s: Option<&str>) -> bool {
    match s {
        Some(text) => text.chars().any(|c| c.is_alphabetic() || c == '_'),
        None => false,
    }
}

/// Mirrors `Video.isMix()` for deserialized entries (`isLiveEnd == false`, `durationMs == 0`,
/// `mediaItem == null`).
fn is_mix(entry: &ParsedVideoStateEntry) -> bool {
    !entry.is_live
        && (entry.playlist_id.is_some() || entry.channel_id.is_some())
        && has_words(entry.badge.as_deref())
}

/// Mirrors `Video.firstValidHash()` for deserialized entries (`mediaItem == null`).
fn first_valid_hash(entry: &ParsedVideoStateEntry) -> i32 {
    if let Some(ref s) = entry.video_id {
        let h = java_string_hash(s);
        if h != -1 {
            return h;
        }
    }
    if let Some(ref s) = entry.playlist_id {
        let h = java_string_hash(s);
        if h != -1 {
            return h;
        }
    }
    if let Some(ref s) = entry.reload_page_key {
        let h = java_string_hash(s);
        if h != -1 {
            return h;
        }
    }
    if let Some(ref s) = entry.playlist_params {
        let h = java_string_hash(s);
        if h != -1 {
            return h;
        }
    }
    if let Some(ref s) = entry.channel_id {
        let h = java_string_hash(s);
        if h != -1 {
            return h;
        }
    }
    if entry.section_id != -1 {
        return entry.section_id;
    }
    if let Some(ref s) = entry.channel_group_id {
        let h = java_string_hash(s);
        if h != -1 {
            return h;
        }
    }
    -1
}

/// Mirrors `Video.equals()` / `Video.hashCode()` for deserialized entries.
fn video_dedup_key(entry: &ParsedVideoStateEntry, index: usize) -> DedupKey {
    let item_hash = first_valid_hash(entry);
    if item_hash != -1 {
        let hash = (-31i32).wrapping_add(item_hash);
        if hash != -1 {
            return DedupKey::Computed(hash.wrapping_abs(), is_mix(entry));
        }
    }
    DedupKey::Unique(index)
}

fn parse_state_spec(spec: &str) -> ParsedVideoStateEntry {
    let split = java_split_str(spec, FIELD_DELIM);
    let raw_video = parse_helpers_str(split.first().copied());
    let position_ms = parse_java_long(split.get(1).copied(), 0);
    let duration_ms = parse_java_long(split.get(2).copied(), 0);
    let speed = parse_java_float(split.get(3).copied(), 0.0);

    let mut entry = parse_video_spec(raw_video).unwrap_or(ParsedVideoStateEntry {
        has_full_video: false,
        id: 0,
        category: None,
        title: None,
        video_id: raw_video.map(str::to_owned),
        playlist_id: None,
        channel_id: None,
        bg_image_url: None,
        card_image_url: None,
        playlist_params: None,
        section_id: -1,
        reload_page_key: None,
        item_type: -1,
        second_title: None,
        preview_url: None,
        percent_watched: -1.0,
        metadata_title: None,
        metadata_second_title: None,
        badge: None,
        is_live: false,
        channel_group_id: None,
        search_query: None,
        position_ms: 0,
        duration_ms: 0,
        speed: 0.0,
    });

    entry.position_ms = position_ms;
    entry.duration_ms = duration_ms;
    entry.speed = speed;
    if duration_ms > 0 {
        entry.percent_watched = (position_ms as f32 * 100.0_f32) / (duration_ms as f32);
    }
    entry
}

/// Parses persisted `state_updater_data` with exact `VideoStateService.restoreState()` parity.
pub fn parse_state_updater_data(raw_utf8: &[u8]) -> Option<Vec<u8>> {
    parse_state_updater_data_bounded(raw_utf8, 0)
}

/// Parses persisted `state_updater_data`. When `max_entries > 0`, deduplicates by `Video`
/// equality (`hashCode` + `isMix`) in recency order and keeps at most `max_entries` most recent
/// entries, matching `Helpers.createLRUMap(mMaxStates + 1)` without allocating discarded entries.
pub fn parse_state_updater_data_bounded(raw_utf8: &[u8], max_entries: usize) -> Option<Vec<u8>> {
    let raw = std::str::from_utf8(raw_utf8).ok()?;
    let outer = java_split_str(raw, DATA_DELIM);
    let (states_blob, is_history_broken) = if outer.len() == 1 && outer[0] == "true" {
        (None, true)
    } else {
        (
            parse_helpers_str(outer.first().copied()),
            parse_java_bool(outer.get(1).copied()),
        )
    };

    let mut entries = Vec::new();
    if let Some(blob) = states_blob {
        let specs = java_split_str(blob, STATE_DELIM);
        if max_entries == 0 {
            entries.reserve(specs.len());
            for spec in specs {
                entries.push(parse_state_spec(spec));
            }
        } else {
            let cap = max_entries.min(specs.len());
            entries.reserve(cap);
            let mut seen = HashSet::with_capacity(cap);
            for (idx, spec) in specs.into_iter().enumerate().rev() {
                if entries.len() >= max_entries {
                    break;
                }
                let entry = parse_state_spec(spec);
                let key = video_dedup_key(&entry, idx);
                if seen.insert(key) {
                    entries.push(entry);
                }
            }
            entries.reverse();
        }
    }

    Some(encode_snapshot(is_history_broken, &entries))
}

fn push_opt_str(out: &mut String, val: Option<&str>) {
    out.push_str(val.unwrap_or("null"));
}

/// Serializes `VideoStateService` snapshot back to exact byte-for-byte `state_updater_data` format.
pub fn serialize_state_updater_data(input_bytes: &[u8]) -> Option<Vec<u8>> {
    let mut r = WireReader::new(input_bytes);
    let is_history_broken = r.read_bool()?;
    let count = r.read_i32()?;
    if !(0..=10_000).contains(&count) {
        return None;
    }

    let mut out = String::with_capacity(count as usize * 180);
    for i in 0..count {
        if i > 0 {
            out.push_str(STATE_DELIM);
        }
        let has_video = r.read_bool()?;
        if has_video {
            let id = r.read_i32()?;
            let category = r.read_opt_str()?;
            let title = r.read_opt_str()?;
            let video_id = r.read_opt_str()?;
            let playlist_id = r.read_opt_str()?;
            let channel_id = r.read_opt_str()?;
            let bg_image_url = r.read_opt_str()?;
            let card_image_url = r.read_opt_str()?;
            let playlist_params = r.read_opt_str()?;
            let section_id = r.read_i32()?;
            let reload_page_key = r.read_opt_str()?;
            let item_type = r.read_i32()?;
            let second_title = r.read_opt_str()?;
            let preview_url = r.read_opt_str()?;
            let percent_watched = r.read_f32()?;
            let metadata_title = r.read_opt_str()?;
            let metadata_second_title = r.read_opt_str()?;
            let badge = r.read_opt_str()?;
            let is_live = r.read_bool()?;
            let channel_group_id = r.read_opt_str()?;
            let search_query = r.read_opt_str()?;

            out.push_str(&id.to_string());
            out.push_str(OBJ_DELIM);
            push_opt_str(&mut out, category.as_deref());
            out.push_str(OBJ_DELIM);
            push_opt_str(&mut out, title.as_deref());
            out.push_str(OBJ_DELIM);
            push_opt_str(&mut out, video_id.as_deref());
            out.push_str(OBJ_DELIM);
            out.push_str("null"); // field 4 (unused videoUrl)
            out.push_str(OBJ_DELIM);
            push_opt_str(&mut out, playlist_id.as_deref());
            out.push_str(OBJ_DELIM);
            push_opt_str(&mut out, channel_id.as_deref());
            out.push_str(OBJ_DELIM);
            push_opt_str(&mut out, bg_image_url.as_deref());
            out.push_str(OBJ_DELIM);
            push_opt_str(&mut out, card_image_url.as_deref());
            out.push_str(OBJ_DELIM);
            out.push_str("null"); // field 9 (unused mediaItem)
            out.push_str(OBJ_DELIM);
            push_opt_str(&mut out, playlist_params.as_deref());
            out.push_str(OBJ_DELIM);
            out.push_str(&section_id.to_string());
            out.push_str(OBJ_DELIM);
            push_opt_str(&mut out, reload_page_key.as_deref());
            out.push_str(OBJ_DELIM);
            out.push_str(&item_type.to_string());
            out.push_str(OBJ_DELIM);
            push_opt_str(&mut out, second_title.as_deref());
            out.push_str(OBJ_DELIM);
            push_opt_str(&mut out, preview_url.as_deref());
            out.push_str(OBJ_DELIM);
            out.push_str(&format_java_float(percent_watched));
            out.push_str(OBJ_DELIM);
            push_opt_str(&mut out, metadata_title.as_deref());
            out.push_str(OBJ_DELIM);
            push_opt_str(&mut out, metadata_second_title.as_deref());
            out.push_str(OBJ_DELIM);
            push_opt_str(&mut out, badge.as_deref());
            out.push_str(OBJ_DELIM);
            out.push_str(if is_live { "true" } else { "false" });
            out.push_str(OBJ_DELIM);
            push_opt_str(&mut out, channel_group_id.as_deref());
            out.push_str(OBJ_DELIM);
            push_opt_str(&mut out, search_query.as_deref());
        } else {
            out.push_str("null");
        }

        let position_ms = r.read_i64()?;
        let duration_ms = r.read_i64()?;
        let speed = r.read_f32()?;

        out.push_str(FIELD_DELIM);
        out.push_str(&position_ms.to_string());
        out.push_str(FIELD_DELIM);
        out.push_str(&duration_ms.to_string());
        out.push_str(FIELD_DELIM);
        out.push_str(&format_java_float(speed));
    }

    if is_history_broken {
        if out.is_empty() {
            out.push(' ');
        }
        out.push_str(DATA_DELIM);
        out.push_str("true");
    }

    Some(out.into_bytes())
}

#[cfg(test)]
mod tests {
    use super::*;

    fn decode_snapshot(bytes: &[u8]) -> (bool, Vec<ParsedVideoStateEntry>) {
        let mut r = WireReader::new(bytes);
        let broken = r.read_bool().unwrap();
        let count = r.read_i32().unwrap();
        let mut entries = Vec::with_capacity(count as usize);
        for _ in 0..count {
            entries.push(ParsedVideoStateEntry {
                has_full_video: r.read_bool().unwrap(),
                id: r.read_i32().unwrap(),
                category: r.read_opt_str().unwrap(),
                title: r.read_opt_str().unwrap(),
                video_id: r.read_opt_str().unwrap(),
                playlist_id: r.read_opt_str().unwrap(),
                channel_id: r.read_opt_str().unwrap(),
                bg_image_url: r.read_opt_str().unwrap(),
                card_image_url: r.read_opt_str().unwrap(),
                playlist_params: r.read_opt_str().unwrap(),
                section_id: r.read_i32().unwrap(),
                reload_page_key: r.read_opt_str().unwrap(),
                item_type: r.read_i32().unwrap(),
                second_title: r.read_opt_str().unwrap(),
                preview_url: r.read_opt_str().unwrap(),
                percent_watched: r.read_f32().unwrap(),
                metadata_title: r.read_opt_str().unwrap(),
                metadata_second_title: r.read_opt_str().unwrap(),
                badge: r.read_opt_str().unwrap(),
                is_live: r.read_bool().unwrap(),
                channel_group_id: r.read_opt_str().unwrap(),
                search_query: r.read_opt_str().unwrap(),
                position_ms: r.read_i64().unwrap(),
                duration_ms: r.read_i64().unwrap(),
                speed: r.read_f32().unwrap(),
            });
        }
        (broken, entries)
    }

    #[test]
    fn parses_typical_video_state_fixture_and_roundtrips() {
        let raw = include_bytes!("../../fixtures/video_state_typical.txt");
        let parsed_bytes = parse_state_updater_data(raw).unwrap();
        let (broken, entries) = decode_snapshot(&parsed_bytes);

        assert!(broken);
        assert_eq!(entries.len(), 4);

        // State 0: full 23-field Video, channelGroupId "-1" reset to None, percent recomputed
        assert!(entries[0].has_full_video);
        assert_eq!(entries[0].id, 42);
        assert_eq!(entries[0].title.as_deref(), Some("Café & Jazz"));
        assert_eq!(entries[0].channel_group_id, None);
        assert!(entries[0].is_live);
        assert_eq!(entries[0].position_ms, 120_000);
        assert_eq!(entries[0].duration_ms, 300_000);
        assert_eq!(entries[0].percent_watched, 40.0);
        assert_eq!(entries[0].speed, 1.25);

        // State 1: durationMs -1 keeps stored percentWatched (15.0)
        assert_eq!(entries[1].duration_ms, -1);
        assert_eq!(entries[1].percent_watched, 15.0);

        // State 2: legacy 10-field Video padded to 23
        assert!(entries[2].has_full_video);
        assert_eq!(entries[2].id, 99);
        assert_eq!(entries[2].section_id, -1);
        assert_eq!(entries[2].item_type, -1);
        assert_eq!(entries[2].percent_watched, 30.0);

        // State 3: bare videoId fallback
        assert!(!entries[3].has_full_video);
        assert_eq!(entries[3].id, 0);
        assert_eq!(entries[3].video_id.as_deref(), Some("dQw4w9WgXcQ"));
        assert_eq!(entries[3].percent_watched, 30.0);

        // Re-serialize reconstructed States (where State.video is always non-null, even for bare videoId fallback)
        let mut r = WireReader::new(&parsed_bytes);
        let _ = r.read_bool().unwrap();
        let cnt = r.read_i32().unwrap();
        let mut rebuilt = WireWriter::with_capacity(parsed_bytes.len());
        rebuilt.write_bool(broken);
        rebuilt.write_i32(cnt);
        for e in &entries {
            rebuilt.write_bool(true);
            rebuilt.write_i32(e.id);
            rebuilt.write_opt_str(e.category.as_deref());
            rebuilt.write_opt_str(e.title.as_deref());
            rebuilt.write_opt_str(e.video_id.as_deref());
            rebuilt.write_opt_str(e.playlist_id.as_deref());
            rebuilt.write_opt_str(e.channel_id.as_deref());
            rebuilt.write_opt_str(e.bg_image_url.as_deref());
            rebuilt.write_opt_str(e.card_image_url.as_deref());
            rebuilt.write_opt_str(e.playlist_params.as_deref());
            rebuilt.write_i32(e.section_id);
            rebuilt.write_opt_str(e.reload_page_key.as_deref());
            rebuilt.write_i32(e.item_type);
            rebuilt.write_opt_str(e.second_title.as_deref());
            rebuilt.write_opt_str(e.preview_url.as_deref());
            rebuilt.write_f32(e.percent_watched);
            rebuilt.write_opt_str(e.metadata_title.as_deref());
            rebuilt.write_opt_str(e.metadata_second_title.as_deref());
            rebuilt.write_opt_str(e.badge.as_deref());
            rebuilt.write_bool(e.is_live);
            rebuilt.write_opt_str(e.channel_group_id.as_deref());
            rebuilt.write_opt_str(e.search_query.as_deref());
            rebuilt.write_i64(e.position_ms);
            rebuilt.write_i64(e.duration_ms);
            rebuilt.write_f32(e.speed);
        }
        let serialized = serialize_state_updater_data(&rebuilt.into_vec()).unwrap();
        let text = String::from_utf8(serialized.clone()).unwrap();
        assert!(text.ends_with("%OB%true"));
        assert!(text.contains("Café & Jazz"));
        assert!(text.contains("&si;0&vi;null&vi;null&vi;dQw4w9WgXcQ&vi;"));

        let reparsed = decode_snapshot(&parse_state_updater_data(&serialized).unwrap());
        assert_eq!(reparsed.0, broken);
        assert_eq!(reparsed.1.len(), 4);
        assert_eq!(reparsed.1[0].video_id, entries[0].video_id);
        assert_eq!(reparsed.1[3].video_id, entries[3].video_id);
    }

    #[test]
    fn handles_empty_and_broken_flag() {
        let empty = encode_snapshot(false, &[]);
        assert_eq!(serialize_state_updater_data(&empty).unwrap(), b"");
        let empty_broken = encode_snapshot(true, &[]);
        let empty_broken_bytes = serialize_state_updater_data(&empty_broken).unwrap();
        assert_eq!(empty_broken_bytes, b" %OB%true");
        let reparsed_empty_broken =
            decode_snapshot(&parse_state_updater_data(&empty_broken_bytes).unwrap());
        assert!(reparsed_empty_broken.0);
        assert!(reparsed_empty_broken.1.is_empty());
        // Legacy format without DATA_DELIM still decodes cleanly without a fake "true" video.
        let reparsed_legacy_broken = decode_snapshot(&parse_state_updater_data(b"true").unwrap());
        assert!(reparsed_legacy_broken.0);
        assert!(reparsed_legacy_broken.1.is_empty());
        assert!(serialize_state_updater_data(&[]).is_none());
    }

    #[test]
    fn bounded_parse_deduplicates_in_recency_order_and_distinguishes_mix() {
        let v_one_10 = "-1&vi;null&vi;null&vi;one&vi;null&vi;null&vi;null&vi;null&vi;null&vi;null&vi;null&vi;-1&vi;null&vi;-1&vi;null&vi;null&vi;-1.0&vi;null&vi;null&vi;null&vi;false&vi;null&vi;null&sf;10&sf;100&sf;1.0";
        let mix_one_20 = "-1&vi;null&vi;null&vi;one&vi;null&vi;RDxxx&vi;null&vi;null&vi;null&vi;null&vi;null&vi;-1&vi;null&vi;-1&vi;null&vi;null&vi;-1.0&vi;null&vi;null&vi;Mix&vi;false&vi;null&vi;null&sf;20&sf;100&sf;1.0";
        let v_two_30 = "-1&vi;null&vi;null&vi;two&vi;null&vi;null&vi;null&vi;null&vi;null&vi;null&vi;null&vi;-1&vi;null&vi;-1&vi;null&vi;null&vi;-1.0&vi;null&vi;null&vi;null&vi;false&vi;null&vi;null&sf;30&sf;100&sf;1.0";
        let v_one_40 = "-1&vi;null&vi;null&vi;one&vi;null&vi;null&vi;null&vi;null&vi;null&vi;null&vi;null&vi;-1&vi;null&vi;-1&vi;null&vi;null&vi;-1.0&vi;null&vi;null&vi;null&vi;false&vi;null&vi;null&sf;40&sf;100&sf;1.0";

        let raw = format!("{v_one_10}&si;{mix_one_20}&si;{v_two_30}&si;{v_one_40}%OB%true");
        let parsed = parse_state_updater_data_bounded(raw.as_bytes(), 301).unwrap();
        let (broken, entries) = decode_snapshot(&parsed);

        assert!(broken);
        assert_eq!(entries.len(), 3);
        assert_eq!(entries[0].video_id.as_deref(), Some("one"));
        assert!(is_mix(&entries[0]));
        assert_eq!(entries[0].position_ms, 20);
        assert_eq!(entries[1].video_id.as_deref(), Some("two"));
        assert_eq!(entries[1].position_ms, 30);
        assert_eq!(entries[2].video_id.as_deref(), Some("one"));
        assert!(!is_mix(&entries[2]));
        assert_eq!(entries[2].position_ms, 40);
    }

    #[test]
    fn bounded_parse_evicts_eldest_beyond_capacity() {
        let mut specs = Vec::new();
        for i in 0..350 {
            specs.push(format!("video{i}&sf;{i}&sf;1000&sf;1.0"));
        }
        let raw = specs.join("&si;");
        let parsed = parse_state_updater_data_bounded(raw.as_bytes(), 301).unwrap();
        let (broken, entries) = decode_snapshot(&parsed);

        assert!(!broken);
        assert_eq!(entries.len(), 301);
        assert_eq!(entries[0].position_ms, 49);
        assert_eq!(entries[300].position_ms, 349);
    }
}
