use std::cmp::Ordering;

pub const MIME_WEBM_AUDIO: &str = "audio/webm";
pub const MIME_WEBM_VIDEO: &str = "video/webm";
pub const MIME_MP4_AUDIO: &str = "audio/mp4";
pub const MIME_MP4_VIDEO: &str = "video/mp4";

pub const TRACK_TYPE_UNKNOWN: u8 = 0;
pub const TRACK_TYPE_AUDIO: u8 = 1;
pub const TRACK_TYPE_VIDEO: u8 = 2;
pub const TRACK_TYPE_TEXT: u8 = 3;

pub const NULL_INDEX_RANGE: &str = "0-0";
pub const NULL_CONTENT_LENGTH: &str = "0";
pub const MAX_DURATION_SEC: i32 = 48 * 60 * 60;
pub const TIME_UNSET: i64 = i64::MIN + 1;
pub const LENGTH_UNSET: i64 = -1;

/// Matches Java `Helpers.isInteger(s)`: `^[-+]?\d+$` (ASCII digits).
pub fn is_java_integer(s: &str) -> bool {
    let bytes = s.as_bytes();
    if bytes.is_empty() {
        return false;
    }
    let start = if matches!(bytes[0], b'-' | b'+') { 1 } else { 0 };
    if start >= bytes.len() {
        return false;
    }
    bytes[start..].iter().all(|b| b.is_ascii_digit())
}

/// Matches Java `Helpers.isNumeric(s)`: `^[-+]?\d*\.?\d+$` (ASCII digits).
pub fn is_java_numeric(s: &str) -> bool {
    let bytes = s.as_bytes();
    if bytes.is_empty() {
        return false;
    }
    let mut i = if matches!(bytes[0], b'-' | b'+') { 1 } else { 0 };
    if i >= bytes.len() {
        return false;
    }
    let mut digits_before = 0usize;
    while i < bytes.len() && bytes[i].is_ascii_digit() {
        digits_before += 1;
        i += 1;
    }
    let mut digits_after = 0usize;
    if i < bytes.len() && bytes[i] == b'.' {
        i += 1;
        while i < bytes.len() && bytes[i].is_ascii_digit() {
            digits_after += 1;
            i += 1;
        }
        return i == bytes.len() && digits_after > 0;
    }
    i == bytes.len() && digits_before > 0
}

pub fn parse_java_int(s: Option<&str>, default: i32) -> i32 {
    match s {
        Some(v) if is_java_integer(v) => v.parse::<i32>().unwrap_or(default),
        _ => default,
    }
}

pub fn parse_java_long(s: Option<&str>, default: i64) -> i64 {
    match s {
        Some(v) if is_java_integer(v) => v.parse::<i64>().unwrap_or(default),
        _ => default,
    }
}

pub fn parse_java_float(s: Option<&str>, default: f32) -> f32 {
    match s {
        Some(v) if is_java_numeric(v) => v.parse::<f32>().unwrap_or(default),
        _ => default,
    }
}

/// Matches Java `String.split(delim)` (no limit argument): drops trailing empty strings,
/// preserving at least one `[""]` element when the input is empty (or all delimiters).
pub fn java_split<'a>(s: &'a str, delim: char) -> Vec<&'a str> {
    let mut parts: Vec<&'a str> = s.split(delim).collect();
    while parts.len() > 1 && parts.last() == Some(&"") {
        parts.pop();
    }
    parts
}

/// Matches Java `Helpers.split(data, delim)`:
/// - `data.trim().isEmpty()` -> empty vec
/// - else `data.split(Pattern.quote(delim))` dropping ALL trailing empty strings.
pub fn java_split_str<'a>(s: &'a str, delim: &str) -> Vec<&'a str> {
    if java_trim(s).is_empty() {
        return Vec::new();
    }
    let mut parts: Vec<&'a str> = s.split(delim).collect();
    while parts.last() == Some(&"") {
        parts.pop();
    }
    parts
}

/// Matches Java `String.trim()`: strips only characters `<= '\u{0020}'`, preserving NBSP (`\u{00A0}`).
pub fn java_trim(s: &str) -> &str {
    s.trim_matches(|c: char| c <= '\u{0020}')
}

/// Matches Java `Helpers.parseStr(str)`: returns `None` for `None` or `"null"`.
pub fn parse_helpers_str(s: Option<&str>) -> Option<&str> {
    match s {
        Some("null") | None => None,
        Some(v) => Some(v),
    }
}

/// Matches Java `Boolean.parseBoolean(str)`.
pub fn parse_java_bool(s: Option<&str>) -> bool {
    matches!(s, Some(v) if v.eq_ignore_ascii_case("true"))
}

/// Formats `f32` matching Java `Float.toString` for finite/special values.
pub fn format_java_float(v: f32) -> String {
    if v.is_nan() {
        "NaN".to_owned()
    } else if v.is_infinite() {
        if v.is_sign_negative() {
            "-Infinity".to_owned()
        } else {
            "Infinity".to_owned()
        }
    } else if v == 0.0 {
        if v.is_sign_negative() {
            "-0.0".to_owned()
        } else {
            "0.0".to_owned()
        }
    } else if v.fract() == 0.0 && v.abs() < 1e7_f32 {
        format!("{:.1}", v)
    } else {
        format!("{}", v)
    }
}

/// Matches `MediaFormatUtils.isDash(format)` and `Helpers.isDash(itag)`.
pub fn is_dash_itag(itag: Option<&str>, has_global_segment_list: bool) -> bool {
    let itag = match itag {
        Some(v) => v,
        None => return false,
    };
    if has_global_segment_list {
        return true;
    }
    if !is_java_numeric(itag) {
        return false;
    }
    match itag.parse::<i32>() {
        Ok(id) => id > 50,
        Err(_) => false,
    }
}

/// Matches Java `Pattern.compile(".*codecs=\"(.*)\"")` with `matcher.find()`.
pub fn extract_codecs(raw_mime: Option<&str>) -> Option<&str> {
    let mime = raw_mime?;
    let marker = "codecs=\"";
    let start = mime.rfind(marker)? + marker.len();
    let end_rel = mime[start..].rfind('"')?;
    Some(&mime[start..start + end_rel])
}

/// Matches `MediaFormatUtils.extractMimeType(format)`.
pub fn extract_mime_type(raw_mime: Option<&str>, has_global_segment_list: bool) -> Option<&str> {
    if has_global_segment_list {
        return raw_mime;
    }
    let codecs = extract_codecs(raw_mime)?;
    if codecs.starts_with("vorbis") || codecs.starts_with("opus") {
        Some(MIME_WEBM_AUDIO)
    } else if codecs.starts_with("vp9") || codecs.starts_with("vp09") {
        Some(MIME_WEBM_VIDEO)
    } else if codecs.starts_with("mp4a")
        || codecs.starts_with("ec-3")
        || codecs.starts_with("ac-3")
    {
        Some(MIME_MP4_AUDIO)
    } else if codecs.starts_with("avc") || codecs.starts_with("av01") {
        Some(MIME_MP4_VIDEO)
    } else {
        None
    }
}

/// Matches `MediaFormatUtils.isLiveMedia(url)`.
pub fn is_live_url(url: &str) -> bool {
    url.contains("live=1") || url.contains("yt_live_broadcast")
}

/// Matches `ITagUtils.getAudioRateByTag(iTag)`.
pub fn audio_rate_by_itag(itag: &str) -> &'static str {
    match itag {
        "139" => "22050",
        "249" | "250" | "251" => "48000",
        "140" | "171" => "44100",
        _ => "44100",
    }
}

/// Inserts into a bucket replicating `TreeSet<>(new MediaFormatComparator())`:
/// - Non-global items are kept sorted descending by `(height, numeric bitrate)`.
/// - Duplicate `(height, numeric bitrate)` non-global items are dropped (keeping the first).
/// - Items with `global_segment_list != None` always compare `1` and are appended in order.
pub fn insert_sorted_dedup<T>(
    bucket: &mut Vec<T>,
    item: T,
    has_global: impl Fn(&T) -> bool,
    height: impl Fn(&T) -> i32,
    bitrate: impl Fn(&T) -> i32,
) {
    if has_global(&item) {
        bucket.push(item);
        return;
    }

    let item_h = height(&item);
    let item_b = bitrate(&item);

    let mut insert_idx = bucket.len();
    for (idx, existing) in bucket.iter().enumerate() {
        // MediaFormatComparator returns +1 whenever either operand has global_segment_list,
        // so regular formats are routed after existing global-segment items in TreeSet order.
        if has_global(existing) {
            continue;
        }
        let cmp = match existing.height_cmp(&height, item_h) {
            Ordering::Equal => item_b.cmp(&bitrate(existing)),
            other => other,
        };
        match cmp {
            // Item is strictly better (higher height, or equal height & higher bitrate).
            Ordering::Greater => {
                insert_idx = idx;
                break;
            }
            // Equal height and bitrate: Java TreeSet drops duplicate and keeps first.
            Ordering::Equal => return,
            Ordering::Less => continue,
        }
    }
    bucket.insert(insert_idx, item);
}

trait HeightCmpHelper {
    fn height_cmp(&self, height: &impl Fn(&Self) -> i32, item_h: i32) -> Ordering;
}

impl<T> HeightCmpHelper for T {
    fn height_cmp(&self, height: &impl Fn(&Self) -> i32, item_h: i32) -> Ordering {
        item_h.cmp(&height(self))
    }
}

/// Matches `DashManifestParser2.parseRangedUrl(urlText, rangeText)` for start/length parsing.
/// Returns `None` on malformed numbers so callers can fall back safely.
pub fn parse_range(range_text: Option<&str>) -> Option<(i64, i64)> {
    let text = match range_text {
        Some(t) => t,
        None => return Some((0, LENGTH_UNSET)),
    };
    let parts = java_split(text, '-');
    let start = parts.first()?.parse::<i64>().ok()?;
    let length = if parts.len() == 2 {
        let end = parts[1].parse::<i64>().ok()?;
        end.checked_sub(start)?.checked_add(1)?
    } else {
        LENGTH_UNSET
    };
    Some((start, length))
}

/// Matches `DashManifestParser2.parseSegmentBase` indexRange parsing.
pub fn parse_index_range(index_range: &str) -> Option<(i64, i64)> {
    let parts = java_split(index_range, '-');
    if parts.len() < 2 {
        return None;
    }
    let start = parts[0].parse::<i64>().ok()?;
    let end = parts[1].parse::<i64>().ok()?;
    let length = end.checked_sub(start)?.checked_add(1)?;
    Some((start, length))
}

/// Helper to compare Java `Helpers.parseInt(bitrate, 0)` used by `MediaFormatComparator`.
pub fn parse_comparator_bitrate(bitrate: Option<&str>) -> i32 {
    match bitrate {
        Some(b) if is_java_numeric(b) => b.parse::<i32>().unwrap_or(0),
        _ => 0,
    }
}

fn get_top_level_type(mime_type: &str) -> Option<&str> {
    let slash = mime_type.find('/')?;
    Some(&mime_type[..slash])
}

pub fn is_audio_mime(mime_type: &str) -> bool {
    get_top_level_type(mime_type) == Some("audio")
}

pub fn is_video_mime(mime_type: &str) -> bool {
    get_top_level_type(mime_type) == Some("video")
}

pub fn is_text_mime(mime_type: &str) -> bool {
    get_top_level_type(mime_type) == Some("text")
}

pub fn mime_type_is_raw_text(mime_type: &str) -> bool {
    is_text_mime(mime_type)
        || mime_type == "application/ttml+xml"
        || mime_type == "application/x-mp4-vtt"
        || mime_type == "application/cea-708"
        || mime_type == "application/cea-608"
}

fn mime_from_mp4_object_type(object_type: u8) -> Option<&'static str> {
    match object_type {
        0x20 => Some("video/mp4v-es"),
        0x21 => Some("video/avc"),
        0x23 => Some("video/hevc"),
        0x60..=0x65 => Some("video/mpeg2"),
        0x6A => Some("video/mpeg"),
        0x69 | 0x6B => Some("audio/mpeg"),
        0xA3 => Some("video/wvc1"),
        0xB1 => Some("video/x-vnd.on2.vp9"),
        0x40 | 0x66..=0x68 => Some("audio/mp4a-latm"),
        0xA5 => Some("audio/ac3"),
        0xA6 => Some("audio/eac3"),
        0xA9 | 0xAC => Some("audio/vnd.dts"),
        0xAA | 0xAB => Some("audio/vnd.dts.hd"),
        0xAD => Some("audio/opus"),
        0xAE => Some("audio/ac4"),
        _ => None,
    }
}

fn get_media_mime_type(codec: &str) -> Option<&'static str> {
    let lower = codec.trim().to_ascii_lowercase();
    if lower.starts_with("avc1") || lower.starts_with("avc3") {
        Some("video/avc")
    } else if lower.starts_with("hev1") || lower.starts_with("hvc1") {
        Some("video/hevc")
    } else if lower.starts_with("dvav")
        || lower.starts_with("dva1")
        || lower.starts_with("dvhe")
        || lower.starts_with("dvh1")
    {
        Some("video/dolby-vision")
    } else if lower.starts_with("av01") {
        Some("video/av01")
    } else if lower.starts_with("vp9") || lower.starts_with("vp09") {
        Some("video/x-vnd.on2.vp9")
    } else if lower.starts_with("vp8") || lower.starts_with("vp08") {
        Some("video/x-vnd.on2.vp8")
    } else if lower.starts_with("mp4a") {
        let mut resolved = None;
        if let Some(rest) = lower.strip_prefix("mp4a.") {
            if let Some(prefix) = rest.as_bytes().get(..2) {
                if let Ok(hex) = std::str::from_utf8(prefix) {
                    if let Ok(obj_type) = u8::from_str_radix(hex, 16) {
                        resolved = mime_from_mp4_object_type(obj_type);
                    }
                }
            }
        }
        Some(resolved.unwrap_or("audio/mp4a-latm"))
    } else if lower.starts_with("ac-3") || lower.starts_with("dac3") {
        Some("audio/ac3")
    } else if lower.starts_with("ec-3") || lower.starts_with("dec3") {
        Some("audio/eac3")
    } else if lower.starts_with("ec+3") {
        Some("audio/eac3-joc")
    } else if lower.starts_with("ac-4") || lower.starts_with("dac4") {
        Some("audio/ac4")
    } else if lower.starts_with("dtsc") || lower.starts_with("dtse") {
        Some("audio/vnd.dts")
    } else if lower.starts_with("dtsh") || lower.starts_with("dtsl") {
        Some("audio/vnd.dts.hd")
    } else if lower.starts_with("opus") {
        Some("audio/opus")
    } else if lower.starts_with("vorbis") {
        Some("audio/vorbis")
    } else if lower.starts_with("flac") {
        Some("audio/flac")
    } else {
        None
    }
}

/// Matches `DashManifestParser2.getSampleMimeType(containerMimeType, codecs)`.
pub fn derive_sample_mime_type<'a>(
    container_mime: Option<&'a str>,
    codecs: Option<&str>,
) -> Option<&'a str> {
    let container = container_mime?;
    if is_audio_mime(container) {
        let codecs = codecs?;
        for codec in codecs.split(',') {
            if let Some(mime) = get_media_mime_type(codec) {
                if is_audio_mime(mime) {
                    return Some(mime);
                }
            }
        }
        None
    } else if is_video_mime(container) {
        let codecs = codecs?;
        for codec in codecs.split(',') {
            if let Some(mime) = get_media_mime_type(codec) {
                if is_video_mime(mime) {
                    return Some(mime);
                }
            }
        }
        None
    } else if mime_type_is_raw_text(container) {
        Some(container)
    } else if container == "application/mp4" {
        let codecs = codecs?;
        if codecs.starts_with("stpp") {
            Some("application/ttml+xml")
        } else if codecs.starts_with("wvtt") {
            Some("application/x-mp4-vtt")
        } else {
            None
        }
    } else if container == "application/x-rawcc" {
        let codecs = codecs?;
        if codecs.contains("cea708") {
            Some("application/cea-708")
        } else if codecs.contains("eia608") || codecs.contains("cea608") {
            Some("application/cea-608")
        } else {
            None
        }
    } else {
        None
    }
}

/// Matches `DashManifestParser2.getContentType(format)`.
pub fn derive_track_kind(sample_mime: Option<&str>) -> u8 {
    let mime = match sample_mime {
        Some(m) if !m.is_empty() => m,
        _ => return TRACK_TYPE_UNKNOWN,
    };
    if is_video_mime(mime) {
        TRACK_TYPE_VIDEO
    } else if is_audio_mime(mime) {
        TRACK_TYPE_AUDIO
    } else if mime_type_is_raw_text(mime) {
        TRACK_TYPE_TEXT
    } else {
        TRACK_TYPE_UNKNOWN
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn mp4a_multibyte_utf8_does_not_panic() {
        assert_eq!(get_media_mime_type("mp4a.€"), Some("audio/mp4a-latm"));
        assert_eq!(get_media_mime_type("mp4a.40.2"), Some("audio/mp4a-latm"));
        assert_eq!(get_media_mime_type("mp4a.a5"), Some("audio/ac3"));
    }

    #[test]
    fn insert_sorted_dedup_keeps_existing_global_before_regular() {
        #[derive(Debug, PartialEq)]
        struct Item {
            id: &'static str,
            global: bool,
            h: i32,
            b: i32,
        }
        let mut bucket = Vec::new();
        for item in [
            Item { id: "G1", global: true, h: 0, b: 0 },
            Item { id: "A", global: false, h: 720, b: 1000 },
            Item { id: "B", global: false, h: 1080, b: 2000 },
            Item { id: "G2", global: true, h: 0, b: 0 },
        ] {
            insert_sorted_dedup(&mut bucket, item, |i| i.global, |i| i.h, |i| i.b);
        }
        let ids: Vec<&str> = bucket.into_iter().map(|i| i.id).collect();
        assert_eq!(ids, vec!["G1", "B", "A", "G2"]);
    }
}
