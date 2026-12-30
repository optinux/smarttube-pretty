use std::cmp::Ordering;
use std::collections::HashSet;
use std::sync::{OnceLock, RwLock};

use crate::format_common::{java_split_str, java_trim, parse_helpers_str};
use crate::wire::{WireReader, WireWriter};

const DATA_DELIM: &str = "%OB%";
const ARRAY_DELIM: &str = "%AR%";
const OBJ_DELIM: &str = "&vi;";
const PAIR_DELIM: &str = "%PR%";

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct BlockedChannel {
    pub channel_id: Option<String>,
    pub channel_name: Option<String>,
}

#[derive(Default)]
struct BlockedChannelIndex {
    ids: HashSet<String>,
    names_all_lower: HashSet<String>,
    names_without_id_lower: HashSet<String>,
}

fn global_index() -> &'static RwLock<BlockedChannelIndex> {
    static INDEX: OnceLock<RwLock<BlockedChannelIndex>> = OnceLock::new();
    INDEX.get_or_init(|| RwLock::new(BlockedChannelIndex::default()))
}

/// Exact parity with `BlockedChannelData.normalizeName(name)`.
pub fn normalize_channel_name(name: &str) -> String {
    let prefix = name.split(['\u{00A0}', '\u{2022}']).next().unwrap_or(name);
    let trimmed = java_trim(prefix);
    if trimmed.is_empty() {
        java_trim(name).to_owned()
    } else {
        trimmed.to_owned()
    }
}

fn normalize_opt_name(name: Option<&str>) -> Option<String> {
    name.map(normalize_channel_name)
}

fn build_index(channels: &[(Option<String>, Option<String>)]) -> BlockedChannelIndex {
    let mut index = BlockedChannelIndex::default();
    for (id, name) in channels {
        if let Some(id_val) = id.as_deref() {
            index.ids.insert(id_val.to_owned());
        }
        if let Some(name_val) = name.as_deref() {
            let lower = normalize_channel_name(name_val).to_lowercase();
            if id.is_none() {
                index.names_without_id_lower.insert(lower.clone());
            }
            index.names_all_lower.insert(lower);
        }
    }
    index
}

fn read_pairs(input_bytes: &[u8]) -> Option<Vec<(Option<String>, Option<String>)>> {
    let mut r = WireReader::new(input_bytes);
    let count = r.read_i32()?;
    if !(0..=50_000).contains(&count) {
        return None;
    }
    let mut pairs = Vec::with_capacity(count as usize);
    for _ in 0..count {
        let id = r.read_opt_str()?;
        let name = r.read_opt_str()?;
        pairs.push((id, name));
    }
    Some(pairs)
}

fn is_blocked_in_index(
    index: &BlockedChannelIndex,
    channel_id: Option<&str>,
    channel_name: Option<&str>,
) -> bool {
    let norm_name = normalize_opt_name(channel_name);
    if channel_id.is_none() && norm_name.is_none() {
        return false;
    }
    if let Some(id) = channel_id {
        if !index.ids.is_empty() && index.ids.contains(id) {
            return true;
        }
        if let Some(name) = norm_name.as_deref() {
            if !index.names_without_id_lower.is_empty() {
                return index.names_without_id_lower.contains(&name.to_lowercase());
            }
        }
        return false;
    }
    if let Some(name) = norm_name.as_deref() {
        return !index.names_all_lower.is_empty()
            && index.names_all_lower.contains(&name.to_lowercase());
    }
    false
}

pub fn sync_blocked_channels(input_bytes: &[u8]) -> Option<()> {
    let pairs = read_pairs(input_bytes)?;
    let next_index = build_index(&pairs);
    let mut guard = match global_index().write() {
        Ok(g) => g,
        Err(poisoned) => poisoned.into_inner(),
    };
    *guard = next_index;
    Some(())
}

pub fn filter_blocked_channels(input_bytes: &[u8]) -> Option<Vec<u8>> {
    let pairs = read_pairs(input_bytes)?;
    let guard = match global_index().read() {
        Ok(g) => g,
        Err(poisoned) => poisoned.into_inner(),
    };
    let mut mask = Vec::with_capacity(pairs.len());
    for (id, name) in &pairs {
        let blocked = is_blocked_in_index(&guard, id.as_deref(), name.as_deref());
        mask.push(if blocked { 1u8 } else { 0u8 });
    }
    Some(mask)
}

struct NormalizedChannel {
    channel: BlockedChannel,
    lower_name: Option<String>,
}

impl NormalizedChannel {
    fn new(channel_id: Option<String>, channel_name: Option<String>) -> Self {
        let lower_name = channel_name.as_deref().map(|n| n.to_lowercase());
        Self {
            channel: BlockedChannel {
                channel_id,
                channel_name,
            },
            lower_name,
        }
    }

    fn matches(&self, channel_id: Option<&str>, lower_name: Option<&str>) -> bool {
        if let (Some(a), Some(b)) = (channel_id, self.channel.channel_id.as_deref()) {
            return a == b;
        }
        match (lower_name, self.lower_name.as_deref()) {
            (Some(a), Some(b)) => a == b,
            _ => false,
        }
    }
}

fn compare_normalized(a: &NormalizedChannel, b: &NormalizedChannel) -> Ordering {
    let name_cmp = match (a.lower_name.as_deref(), b.lower_name.as_deref()) {
        (None, None) => Ordering::Equal,
        (None, Some(_)) => Ordering::Less,
        (Some(_), None) => Ordering::Greater,
        (Some(na), Some(nb)) => na.cmp(nb),
    };
    if name_cmp != Ordering::Equal {
        name_cmp
    } else {
        a.channel
            .channel_id
            .as_deref()
            .unwrap_or("null")
            .cmp(b.channel.channel_id.as_deref().unwrap_or("null"))
    }
}

/// Parses persisted `blocked_channel_data` (current `%AR%`/`&vi;` list + legacy `%PR%` map).
pub fn parse_blocked_channels_data(raw_utf8: &[u8]) -> Option<Vec<u8>> {
    use std::collections::HashMap;

    let raw = std::str::from_utf8(raw_utf8).ok()?;
    let outer = java_split_str(raw, DATA_DELIM);
    let mut channels: Vec<NormalizedChannel> = Vec::new();

    if let Some(list_spec) = parse_helpers_str(outer.first().copied()) {
        for item in java_split_str(list_spec, ARRAY_DELIM) {
            let parts = java_split_str(item, OBJ_DELIM);
            if parts.len() != 2 {
                continue;
            }
            let id = parse_helpers_str(Some(parts[0])).map(str::to_owned);
            let name = normalize_opt_name(parse_helpers_str(Some(parts[1])));
            let candidate = NormalizedChannel::new(id, name);
            channels.retain(|e| {
                !e.matches(
                    candidate.channel.channel_id.as_deref(),
                    candidate.lower_name.as_deref(),
                )
            });
            channels.push(candidate);
        }
    }

    // Legacy map: Java Helpers.parseMap() uses HashMap (duplicate keys keep the last value).
    if let Some(map_spec) = parse_helpers_str(outer.get(1).copied()) {
        let mut legacy_map: HashMap<Option<String>, Option<String>> = HashMap::new();
        let mut legacy_order: Vec<Option<String>> = Vec::new();
        for item in java_split_str(map_spec, ARRAY_DELIM) {
            let parts = java_split_str(item, PAIR_DELIM);
            if parts.len() != 2 {
                continue;
            }
            let id = parse_helpers_str(Some(parts[0])).map(str::to_owned);
            let name = normalize_opt_name(parse_helpers_str(Some(parts[1])));
            if !legacy_map.contains_key(&id) {
                legacy_order.push(id.clone());
            }
            legacy_map.insert(id, name);
        }
        for id in legacy_order {
            let name = legacy_map.remove(&id).flatten();
            let candidate = NormalizedChannel::new(id, name);
            let already_present = channels.iter().any(|e| {
                e.matches(
                    candidate.channel.channel_id.as_deref(),
                    candidate.lower_name.as_deref(),
                )
            });
            if !already_present {
                channels.push(candidate);
            }
        }
    }

    channels.sort_by(compare_normalized);
    channels.dedup_by(|a, b| compare_normalized(a, b) == Ordering::Equal);

    let mut w = WireWriter::with_capacity(8 + channels.len() * 32);
    w.write_i32(channels.len() as i32);
    for ch in &channels {
        w.write_opt_str(ch.channel.channel_id.as_deref());
        w.write_opt_str(ch.channel.channel_name.as_deref());
    }
    Some(w.into_vec())
}

/// Serializes blocked channels matching exact `Helpers.mergeData(mChannels, null)` format.
pub fn serialize_blocked_channels_data(input_bytes: &[u8]) -> Option<Vec<u8>> {
    let pairs = read_pairs(input_bytes)?;
    let mut out = String::with_capacity(16 + pairs.len() * 32);
    if pairs.is_empty() {
        out.push(' '); // Helpers.mergeList(empty) returns " "
    } else {
        for (i, (id, name)) in pairs.iter().enumerate() {
            if i > 0 {
                out.push_str(ARRAY_DELIM);
            }
            out.push_str(id.as_deref().unwrap_or("null"));
            out.push_str(OBJ_DELIM);
            out.push_str(name.as_deref().unwrap_or("null"));
        }
    }
    out.push_str(DATA_DELIM);
    out.push_str("null");
    Some(out.into_bytes())
}

#[cfg(test)]
mod tests {
    use super::*;

    fn encode_pairs(pairs: &[(Option<&str>, Option<&str>)]) -> Vec<u8> {
        let mut w = WireWriter::with_capacity(64);
        w.write_i32(pairs.len() as i32);
        for (id, name) in pairs {
            w.write_opt_str(*id);
            w.write_opt_str(*name);
        }
        w.into_vec()
    }

    #[test]
    fn parses_typical_blocked_channels_and_serializes_exact_format() {
        let raw = include_bytes!("../../fixtures/blocked_channels_typical.txt");
        let parsed = parse_blocked_channels_data(raw).unwrap();
        let pairs = read_pairs(&parsed).unwrap();

        assert_eq!(pairs.len(), 6);
        assert_eq!(pairs[0], (None, Some("Dave's Garage".to_owned())));
        assert_eq!(pairs[1], (Some("UClegacy".to_owned()), Some("Legacy Channel".to_owned())));
        assert_eq!(pairs[2], (Some("UCaaa".to_owned()), Some("News".to_owned())));
        assert_eq!(pairs[3], (Some("UCbbb".to_owned()), Some("News".to_owned())));
        assert_eq!(pairs[4], (Some("UCdup".to_owned()), Some("Old Name".to_owned())));
        assert_eq!(pairs[5], (None, Some("Tech Talk".to_owned())));

        let serialized = String::from_utf8(serialize_blocked_channels_data(&parsed).unwrap()).unwrap();
        assert_eq!(
            serialized,
            "null&vi;Dave's Garage%AR%UClegacy&vi;Legacy Channel%AR%UCaaa&vi;News%AR%UCbbb&vi;News%AR%UCdup&vi;Old Name%AR%null&vi;Tech Talk%OB%null"
        );

        let empty_serialized =
            String::from_utf8(serialize_blocked_channels_data(&encode_pairs(&[])).unwrap()).unwrap();
        assert_eq!(empty_serialized, " %OB%null");
    }

    #[test]
    fn bulk_filter_matches_blocked_channel_data_semantics() {
        let index = build_index(&[
            (Some("UCaaa".to_owned()), Some("News".to_owned())),
            (Some("UCbbb".to_owned()), Some("News".to_owned())),
            (None, Some("Dave's Garage \u{00A0} 840K \u{00A0} 2mo ago".to_owned())),
            (None, Some("Tech Talk \u{2022} 12K \u{2022} 1d ago".to_owned())),
        ]);

        assert!(is_blocked_in_index(&index, Some("UCaaa"), Some("News Daily")));
        assert!(is_blocked_in_index(&index, Some("UCbbb"), Some("News")));
        assert!(!is_blocked_in_index(&index, Some("UCccc"), Some("News")));
        assert!(is_blocked_in_index(&index, None, Some("news")));
        assert!(is_blocked_in_index(&index, None, Some("Dave's Garage \u{00A0} 900K")));
        assert!(is_blocked_in_index(&index, Some("UCany"), Some("tech talk \u{2022} 99K")));
        assert!(!is_blocked_in_index(&index, None, None));
        assert!(!is_blocked_in_index(&index, None, Some("Dave's Workshop")));
    }

    #[test]
    fn normalize_preserves_lone_delimiter_trim_behavior() {
        assert_eq!(normalize_channel_name("\u{00A0} 840K"), "\u{00A0} 840K");
        assert_eq!(normalize_channel_name("  Author \u{00A0} 1M  "), "Author");
        assert_eq!(normalize_channel_name("  Author \u{2022} 1M  "), "Author");
    }

    #[test]
    fn collapses_no_id_entry_replaced_by_same_name_with_id() {
        let raw = b"null&vi;News%AR%UC1&vi;News%OB%null";
        let parsed = parse_blocked_channels_data(raw).unwrap();
        let pairs = read_pairs(&parsed).unwrap();
        assert_eq!(pairs, vec![(Some("UC1".to_owned()), Some("News".to_owned()))]);
    }
}
