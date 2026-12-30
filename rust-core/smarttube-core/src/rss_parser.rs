use crate::format_common::parse_java_int;
use crate::wire::WireWriter;
use crate::xml_mini::{find_attr, tokenize_xml, Cursor, XmlToken};

#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct ParsedRssItem {
    pub video_id: Option<String>,
    pub channel_id: Option<String>,
    pub title: Option<String>,
    pub author: Option<String>,
    pub description: Option<String>,
    pub card_image_url: Option<String>,
    pub published_date_ms: i64,
    pub updated_date_ms: i64,
    pub view_count: i32,
}

fn is_leap_year(year: i64) -> bool {
    (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)
}

fn days_in_month(year: i64, month: u32) -> u32 {
    match month {
        1 | 3 | 5 | 7 | 8 | 10 | 12 => 31,
        4 | 6 | 9 | 11 => 30,
        2 => if is_leap_year(year) { 29 } else { 28 },
        _ => 0,
    }
}

/// Howard Hinnant's `days_from_civil`: days since 1970-01-01.
fn days_from_civil(year: i64, month: u32, day: u32) -> i64 {
    let y = year - if month <= 2 { 1 } else { 0 };
    let era = if y >= 0 { y } else { y - 399 } / 400;
    let yoe = (y - era * 400) as u64;
    let m = month as u64;
    let d = day as u64;
    let doy = (153 * (if m > 2 { m - 3 } else { m + 9 }) + 2) / 5 + d - 1;
    let doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
    era * 146_097 + (doe as i64) - 719_468
}

fn parse_ascii_digits(s: &str) -> Option<u32> {
    if s.is_empty() || !s.bytes().all(|b| b.is_ascii_digit()) {
        return None;
    }
    s.parse::<u32>().ok()
}

/// Parses ISO-8601 UTC/offset timestamps (e.g. `2022-09-11T23:39:38+00:00`, `2024-02-29T12:30:00+02:00`,
/// `2023-01-16T08:00:00Z`, `2023-01-15`) matching `DateHelper.toUnixTimeMs`. Returns `0` on invalid input.
pub fn parse_iso8601_utc_ms(ts: &str) -> i64 {
    if !ts.is_ascii() || ts.len() < 10 {
        return 0;
    }
    let bytes = ts.as_bytes();
    if bytes[4] != b'-' || bytes[7] != b'-' {
        return 0;
    }
    let year = match parse_ascii_digits(&ts[0..4]) {
        Some(v) => v as i64,
        None => return 0,
    };
    let month = match parse_ascii_digits(&ts[5..7]) {
        Some(v) if (1..=12).contains(&v) => v,
        _ => return 0,
    };
    let day = match parse_ascii_digits(&ts[8..10]) {
        Some(v) if v >= 1 && v <= days_in_month(year, month) => v,
        _ => return 0,
    };

    let days = days_from_civil(year, month, day);
    if ts.len() == 10 {
        return days * 86_400_000;
    }
    if bytes[10] != b'T' || ts.len() < 19 || bytes[13] != b':' || bytes[16] != b':' {
        return 0;
    }
    let hour = match parse_ascii_digits(&ts[11..13]) {
        Some(v) if v <= 23 => v as i64,
        _ => return 0,
    };
    let minute = match parse_ascii_digits(&ts[14..16]) {
        Some(v) if v <= 59 => v as i64,
        _ => return 0,
    };
    let second = match parse_ascii_digits(&ts[17..19]) {
        Some(v) if v <= 59 => v as i64,
        _ => return 0,
    };

    let mut rest = &ts[19..];
    let mut millis = 0i64;
    if let Some(after_dot) = rest.strip_prefix('.') {
        let digits_len = after_dot
            .bytes()
            .take_while(|b| b.is_ascii_digit())
            .count();
        if digits_len == 0 {
            return 0;
        }
        let frac = &after_dot[..digits_len];
        let mut ms_val = 0i64;
        for i in 0..3 {
            let d = frac.as_bytes().get(i).map(|b| (b - b'0') as i64).unwrap_or(0);
            ms_val = ms_val * 10 + d;
        }
        millis = ms_val;
        rest = &after_dot[digits_len..];
    }

    let offset_seconds: i64 = if rest.is_empty() || rest == "Z" || rest == "z" {
        0
    } else if rest.starts_with('+') || rest.starts_with('-') {
        let sign = if rest.starts_with('+') { 1i64 } else { -1i64 };
        let tz = &rest[1..];
        let (oh, om) = if tz.len() == 2 {
            (parse_ascii_digits(tz), Some(0))
        } else if tz.len() == 4 {
            (parse_ascii_digits(&tz[0..2]), parse_ascii_digits(&tz[2..4]))
        } else if tz.len() == 5 && tz.as_bytes()[2] == b':' {
            (parse_ascii_digits(&tz[0..2]), parse_ascii_digits(&tz[3..5]))
        } else {
            return 0;
        };
        match (oh, om) {
            (Some(h), Some(m)) if h <= 23 && m <= 59 => sign * ((h as i64) * 3600 + (m as i64) * 60),
            _ => return 0,
        }
    } else {
        return 0;
    };

    let local_sec = days * 86_400 + hour * 3600 + minute * 60 + second;
    (local_sec - offset_seconds) * 1000 + millis
}

fn read_text_element(cursor: &mut Cursor<'_>, tag: &str, self_closing: bool) -> Option<String> {
    if self_closing {
        return Some(String::new());
    }
    let mut text = String::new();
    loop {
        match cursor.next()? {
            XmlToken::Text(t) => text.push_str(t),
            XmlToken::EndTag { name } if *name == tag => break,
            XmlToken::StartTag { self_closing, .. } => cursor.skip_element(*self_closing)?,
            XmlToken::EndTag { .. } => return None,
        }
    }
    Some(text)
}

fn read_community(cursor: &mut Cursor<'_>, self_closing: bool, item: &mut ParsedRssItem) -> Option<()> {
    if self_closing {
        return Some(());
    }
    loop {
        match cursor.next()? {
            XmlToken::StartTag {
                name,
                attrs,
                self_closing,
            } => {
                if *name == "media:statistics" {
                    item.view_count = parse_java_int(find_attr(attrs, "views"), -1);
                }
                cursor.skip_element(*self_closing)?;
            }
            XmlToken::EndTag { name } if *name == "media:community" => break,
            XmlToken::Text(_) => {}
            XmlToken::EndTag { .. } => return None,
        }
    }
    Some(())
}

fn read_media_group(cursor: &mut Cursor<'_>, self_closing: bool, item: &mut ParsedRssItem) -> Option<()> {
    if self_closing {
        return Some(());
    }
    loop {
        match cursor.next()? {
            XmlToken::StartTag {
                name,
                attrs,
                self_closing,
            } => match *name {
                "media:thumbnail" => {
                    item.card_image_url = find_attr(attrs, "url").map(str::to_owned);
                    cursor.skip_element(*self_closing)?;
                }
                "media:description" => {
                    item.description = Some(read_text_element(cursor, "media:description", *self_closing)?);
                }
                "media:community" => {
                    read_community(cursor, *self_closing, item)?;
                }
                _ => cursor.skip_element(*self_closing)?,
            },
            XmlToken::EndTag { name } if *name == "media:group" => break,
            XmlToken::Text(_) => {}
            XmlToken::EndTag { .. } => return None,
        }
    }
    Some(())
}

fn read_author(cursor: &mut Cursor<'_>, self_closing: bool, item: &mut ParsedRssItem) -> Option<()> {
    if self_closing {
        return Some(());
    }
    loop {
        match cursor.next()? {
            XmlToken::StartTag {
                name,
                self_closing,
                ..
            } => {
                if *name == "name" {
                    item.author = Some(read_text_element(cursor, "name", *self_closing)?);
                } else {
                    cursor.skip_element(*self_closing)?;
                }
            }
            XmlToken::EndTag { name } if *name == "author" => break,
            XmlToken::Text(_) => {}
            XmlToken::EndTag { .. } => return None,
        }
    }
    Some(())
}

fn read_entry(cursor: &mut Cursor<'_>, self_closing: bool) -> Option<ParsedRssItem> {
    let mut item = ParsedRssItem::default();
    if self_closing {
        return Some(item);
    }
    loop {
        match cursor.next()? {
            XmlToken::StartTag {
                name,
                self_closing,
                ..
            } => match *name {
                "yt:videoId" => {
                    item.video_id = Some(read_text_element(cursor, "yt:videoId", *self_closing)?);
                }
                "yt:channelId" => {
                    item.channel_id = Some(read_text_element(cursor, "yt:channelId", *self_closing)?);
                }
                "title" => {
                    item.title = Some(read_text_element(cursor, "title", *self_closing)?);
                }
                "published" => {
                    let raw = read_text_element(cursor, "published", *self_closing)?;
                    item.published_date_ms = parse_iso8601_utc_ms(&raw);
                }
                "updated" => {
                    let raw = read_text_element(cursor, "updated", *self_closing)?;
                    item.updated_date_ms = parse_iso8601_utc_ms(&raw);
                }
                "media:group" => {
                    read_media_group(cursor, *self_closing, &mut item)?;
                }
                "author" => {
                    read_author(cursor, *self_closing, &mut item)?;
                }
                _ => cursor.skip_element(*self_closing)?,
            },
            XmlToken::EndTag { name } if *name == "entry" => break,
            XmlToken::Text(_) => {}
            XmlToken::EndTag { .. } => return None,
        }
    }
    Some(item)
}

/// Parses a YouTube Atom RSS feed matching `YouTubeRssParser` semantics.
pub fn parse_rss_feed(xml_bytes: &[u8]) -> Option<Vec<ParsedRssItem>> {
    let xml = std::str::from_utf8(xml_bytes).ok()?;
    let tokens = tokenize_xml(xml)?;
    let mut cursor = Cursor::new(&tokens);

    loop {
        match cursor.next()? {
            XmlToken::StartTag { self_closing, .. } => {
                if *self_closing {
                    return Some(Vec::new());
                }
                break;
            }
            XmlToken::Text(t) if t.trim().is_empty() => continue,
            _ => return None,
        }
    }

    let mut items = Vec::new();
    loop {
        match cursor.next()? {
            XmlToken::StartTag {
                name,
                self_closing,
                ..
            } => {
                if *name == "entry" {
                    items.push(read_entry(&mut cursor, *self_closing)?);
                } else {
                    cursor.skip_element(*self_closing)?;
                }
            }
            XmlToken::EndTag { .. } => break,
            XmlToken::Text(_) => {}
        }
    }
    Some(items)
}

pub fn encode_rss_items(items: &[ParsedRssItem]) -> Vec<u8> {
    let mut w = WireWriter::with_capacity(32 + items.len() * 128);
    w.write_u32(items.len() as u32);
    for item in items {
        w.write_opt_str(item.video_id.as_deref());
        w.write_opt_str(item.channel_id.as_deref());
        w.write_opt_str(item.title.as_deref());
        w.write_opt_str(item.author.as_deref());
        w.write_opt_str(item.description.as_deref());
        w.write_opt_str(item.card_image_url.as_deref());
        w.write_i64(item.published_date_ms);
        w.write_i64(item.updated_date_ms);
        w.write_i32(item.view_count);
    }
    w.into_vec()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_typical_rss_feed_and_dates() {
        let xml = include_bytes!("../../fixtures/rss_feed_typical.xml");
        let items = parse_rss_feed(xml).unwrap();
        assert_eq!(items.len(), 3);

        assert_eq!(items[0].video_id.as_deref(), Some("vid001"));
        assert_eq!(items[0].channel_id.as_deref(), Some("UCchannel1"));
        assert_eq!(items[0].title.as_deref(), Some("Rock & Roll \"Live\""));
        assert_eq!(items[0].author.as_deref(), Some("Test Channel"));
        assert_eq!(items[0].description.as_deref(), Some("Line 1 & Line 2"));
        assert_eq!(
            items[0].card_image_url.as_deref(),
            Some("https://i.ytimg.com/vi/vid001/hqdefault.jpg")
        );
        assert_eq!(items[0].published_date_ms, 1_662_939_578_000);
        assert_eq!(items[0].updated_date_ms, 1_662_945_300_000);
        assert_eq!(items[0].view_count, 123_456);

        // Leap day 2024-02-29T12:30:00+02:00 == 2024-02-29T10:30:00Z
        assert_eq!(items[1].published_date_ms, 1_709_202_600_000);
        // 2024-03-01T00:00:00-05:00 == 2024-03-01T05:00:00Z
        assert_eq!(items[1].updated_date_ms, 1_709_269_200_000);
        assert_eq!(items[1].description.as_deref(), Some(""));
        assert_eq!(items[1].view_count, 0);

        // Short date 2023-01-15 == 2023-01-15T00:00:00Z
        assert_eq!(items[2].published_date_ms, 1_673_740_800_000);
        assert_eq!(items[2].updated_date_ms, 1_673_856_000_000);
        assert_eq!(items[2].view_count, -1);
        assert_eq!(items[2].author, None);
    }

    #[test]
    fn rejects_invalid_xml_and_bad_dates() {
        assert!(parse_rss_feed(b"").is_none());
        assert!(parse_rss_feed(b"<feed><entry>").is_none());
        assert_eq!(parse_iso8601_utc_ms(""), 0);
        assert_eq!(parse_iso8601_utc_ms("2023-02-29"), 0);
        assert_eq!(parse_iso8601_utc_ms("not-a-date"), 0);
        assert_eq!(parse_iso8601_utc_ms("€€€€-01-01T00:00:00Z"), 0);
        assert_eq!(parse_iso8601_utc_ms("2024-01-01T00:00:00+€€:00"), 0);
    }
}
