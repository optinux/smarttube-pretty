use crate::format_common::parse_java_int;
use crate::wire::WireWriter;
use crate::xml_mini::{find_attr, tokenize_xml, Cursor, XmlToken};

#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct ParsedMpdFormat {
    pub itag: Option<String>,
    pub mime_type: Option<String>,
    pub bitrate: Option<String>,
    pub fps: Option<String>,
    pub width: i32,
    pub height: i32,
    pub audio_sampling_rate: Option<String>,
    pub url: Option<String>,
    pub clen: Option<String>,
    pub index: Option<String>,
    pub init: Option<String>,
    pub source_url: Option<String>,
    pub segment_url_list: Option<Vec<String>>,
    pub global_segment_list: Option<Vec<String>>,
}

fn read_initialization(
    cursor: &mut Cursor<'_>,
    attrs: &[(&str, String)],
    self_closing: bool,
    item: &mut ParsedMpdFormat,
) -> Option<()> {
    let mut range = find_attr(attrs, "range").map(str::to_owned);
    let source_url = find_attr(attrs, "sourceURL").map(str::to_owned);
    if range.is_none() {
        if let Some(src) = source_url.as_deref() {
            let stripped = src.replace("range/", "");
            range = if stripped == src {
                None
            } else {
                Some(stripped)
            };
        }
    }
    item.init = range;
    item.source_url = source_url;
    cursor.skip_element(self_closing)
}

fn read_base_url(
    cursor: &mut Cursor<'_>,
    attrs: &[(&str, String)],
    self_closing: bool,
    item: &mut ParsedMpdFormat,
) -> Option<()> {
    item.clen = find_attr(attrs, "yt:contentLength").map(str::to_owned);
    if self_closing {
        item.url = Some(String::new());
        return Some(());
    }
    let mut url = String::new();
    loop {
        match cursor.next()? {
            XmlToken::Text(t) => url.push_str(t),
            XmlToken::EndTag { name } if *name == "BaseURL" => break,
            XmlToken::StartTag { self_closing, .. } => cursor.skip_element(*self_closing)?,
            XmlToken::EndTag { .. } => return None,
        }
    }
    item.url = Some(url);
    Some(())
}

fn read_segment_base(
    cursor: &mut Cursor<'_>,
    attrs: &[(&str, String)],
    self_closing: bool,
    item: &mut ParsedMpdFormat,
) -> Option<()> {
    item.index = find_attr(attrs, "indexRange").map(str::to_owned);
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
                if *name == "Initialization" {
                    read_initialization(cursor, attrs, *self_closing, item)?;
                } else {
                    cursor.skip_element(*self_closing)?;
                }
            }
            XmlToken::EndTag { name } if *name == "SegmentBase" => break,
            XmlToken::Text(_) => {}
            XmlToken::EndTag { .. } => return None,
        }
    }
    Some(())
}

fn read_segment_list(
    cursor: &mut Cursor<'_>,
    self_closing: bool,
    item: &mut ParsedMpdFormat,
) -> Option<()> {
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
                if *name == "Initialization" {
                    read_initialization(cursor, attrs, *self_closing, item)?;
                } else if *name == "SegmentURL" {
                    if let Some(media) = find_attr(attrs, "media") {
                        item.segment_url_list
                            .get_or_insert_with(Vec::new)
                            .push(media.to_owned());
                    }
                    cursor.skip_element(*self_closing)?;
                } else {
                    cursor.skip_element(*self_closing)?;
                }
            }
            XmlToken::EndTag { name } if *name == "SegmentList" => break,
            XmlToken::Text(_) => {}
            XmlToken::EndTag { .. } => return None,
        }
    }
    Some(())
}

fn read_special_segment_list(
    cursor: &mut Cursor<'_>,
    self_closing: bool,
    adapt_mime: Option<&str>,
) -> Option<ParsedMpdFormat> {
    let mut item = ParsedMpdFormat {
        mime_type: adapt_mime.map(str::to_owned),
        ..Default::default()
    };
    if self_closing {
        return Some(item);
    }
    loop {
        match cursor.next()? {
            XmlToken::StartTag {
                name,
                self_closing,
                ..
            } => {
                if *name == "SegmentTimeline" && !*self_closing {
                    loop {
                        match cursor.next()? {
                            XmlToken::StartTag {
                                name,
                                attrs,
                                self_closing,
                            } => {
                                if *name == "S" {
                                    if let Some(d) = find_attr(attrs, "d") {
                                        item.global_segment_list
                                            .get_or_insert_with(Vec::new)
                                            .push(d.to_owned());
                                    }
                                    cursor.skip_element(*self_closing)?;
                                } else {
                                    cursor.skip_element(*self_closing)?;
                                }
                            }
                            XmlToken::EndTag { name } if *name == "SegmentTimeline" => break,
                            XmlToken::Text(_) => {}
                            XmlToken::EndTag { .. } => return None,
                        }
                    }
                } else {
                    cursor.skip_element(*self_closing)?;
                }
            }
            XmlToken::EndTag { name } if *name == "SegmentList" => break,
            XmlToken::Text(_) => {}
            XmlToken::EndTag { .. } => return None,
        }
    }
    Some(item)
}

fn read_representation(
    cursor: &mut Cursor<'_>,
    attrs: &[(&str, String)],
    self_closing: bool,
    adapt_mime: Option<&str>,
) -> Option<ParsedMpdFormat> {
    let mut item = ParsedMpdFormat {
        itag: find_attr(attrs, "id").map(str::to_owned),
        ..Default::default()
    };
    let codecs = find_attr(attrs, "codecs").unwrap_or("null");
    let mime_prefix = adapt_mime.unwrap_or("null");
    item.mime_type = Some(format!("{};+codecs=\"{}\"", mime_prefix, codecs));
    item.bitrate = find_attr(attrs, "bandwidth").map(str::to_owned);

    if let Some(frame_rate) = find_attr(attrs, "frameRate") {
        item.fps = Some(frame_rate.to_owned());
        item.width = parse_java_int(find_attr(attrs, "width"), -1);
        item.height = parse_java_int(find_attr(attrs, "height"), -1);
    } else {
        item.audio_sampling_rate = find_attr(attrs, "audioSamplingRate").map(str::to_owned);
    }

    if self_closing {
        return Some(item);
    }
    loop {
        match cursor.next()? {
            XmlToken::StartTag {
                name,
                attrs,
                self_closing,
            } => {
                if *name == "BaseURL" {
                    read_base_url(cursor, attrs, *self_closing, &mut item)?;
                } else if *name == "SegmentBase" {
                    read_segment_base(cursor, attrs, *self_closing, &mut item)?;
                } else if *name == "SegmentList" {
                    read_segment_list(cursor, *self_closing, &mut item)?;
                } else {
                    cursor.skip_element(*self_closing)?;
                }
            }
            XmlToken::EndTag { name } if *name == "Representation" => break,
            XmlToken::Text(_) => {}
            XmlToken::EndTag { .. } => return None,
        }
    }
    Some(item)
}

fn read_adaptation_set(
    cursor: &mut Cursor<'_>,
    attrs: &[(&str, String)],
    self_closing: bool,
    out: &mut Vec<ParsedMpdFormat>,
) -> Option<()> {
    let adapt_mime = find_attr(attrs, "mimeType");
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
                if *name == "SegmentList" {
                    out.push(read_special_segment_list(cursor, *self_closing, adapt_mime)?);
                } else if *name == "Representation" {
                    out.push(read_representation(cursor, attrs, *self_closing, adapt_mime)?);
                } else {
                    cursor.skip_element(*self_closing)?;
                }
            }
            XmlToken::EndTag { name } if *name == "AdaptationSet" => break,
            XmlToken::Text(_) => {}
            XmlToken::EndTag { .. } => return None,
        }
    }
    Some(())
}

/// Parses a DASH MPD XML document with exact `YouTubeMPDParser` semantics.
pub fn parse_mpd_xml(xml_bytes: &[u8]) -> Option<Vec<ParsedMpdFormat>> {
    let xml = std::str::from_utf8(xml_bytes).ok()?;
    let tokens = tokenize_xml(xml)?;
    let mut cursor = Cursor::new(&tokens);

    // Find first start tag and require <MPD>.
    loop {
        match cursor.next()? {
            XmlToken::StartTag {
                name,
                self_closing,
                ..
            } => {
                if *name != "MPD" {
                    return None;
                }
                if *self_closing {
                    return Some(Vec::new());
                }
                break;
            }
            XmlToken::Text(t) if t.trim().is_empty() => continue,
            _ => return None,
        }
    }

    let mut formats = Vec::new();
    let mut depth = 1usize;
    while depth > 0 {
        match cursor.next()? {
            XmlToken::StartTag {
                name,
                attrs,
                self_closing,
            } => {
                if *name == "AdaptationSet" {
                    read_adaptation_set(&mut cursor, attrs, *self_closing, &mut formats)?;
                } else if !*self_closing {
                    depth += 1;
                }
            }
            XmlToken::EndTag { .. } => depth -= 1,
            XmlToken::Text(_) => {}
        }
    }

    Some(formats)
}

pub fn encode_mpd_formats(formats: &[ParsedMpdFormat]) -> Vec<u8> {
    let mut w = WireWriter::with_capacity(64 + formats.len() * 128);
    w.write_u32(formats.len() as u32);
    for f in formats {
        w.write_opt_str(f.itag.as_deref());
        w.write_opt_str(f.mime_type.as_deref());
        w.write_opt_str(f.bitrate.as_deref());
        w.write_opt_str(f.fps.as_deref());
        w.write_i32(f.width);
        w.write_i32(f.height);
        w.write_opt_str(f.audio_sampling_rate.as_deref());
        w.write_opt_str(f.url.as_deref());
        w.write_opt_str(f.clen.as_deref());
        w.write_opt_str(f.index.as_deref());
        w.write_opt_str(f.init.as_deref());
        w.write_opt_str(f.source_url.as_deref());
        w.write_opt_str_list(f.segment_url_list.as_deref());
        w.write_opt_str_list(f.global_segment_list.as_deref());
    }
    w.into_vec()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_mpd_vod_sample_xml() {
        let xml = include_bytes!("../../fixtures/mpd_vod_sample.xml");
        let formats = parse_mpd_xml(xml).unwrap();
        assert_eq!(formats.len(), 5);

        // Global segment list
        assert_eq!(formats[0].mime_type.as_deref(), Some("video/mp4"));
        assert_eq!(
            formats[0].global_segment_list.as_deref(),
            Some(&["5000".to_owned(), "5000".to_owned(), "4800".to_owned()][..])
        );

        // Video 137 with SegmentBase + yt:contentLength + unescaped &
        assert_eq!(formats[1].itag.as_deref(), Some("137"));
        assert_eq!(
            formats[1].mime_type.as_deref(),
            Some("video/mp4;+codecs=\"avc1.640028\"")
        );
        assert_eq!(formats[1].bitrate.as_deref(), Some("4500000"));
        assert_eq!(formats[1].fps.as_deref(), Some("30"));
        assert_eq!(formats[1].width, 1920);
        assert_eq!(formats[1].height, 1080);
        assert_eq!(formats[1].clen.as_deref(), Some("105557711"));
        assert_eq!(
            formats[1].url.as_deref(),
            Some("https://example.com/video?itag=137&sig=abc&x=1")
        );
        assert_eq!(formats[1].index.as_deref(), Some("741-2296"));
        assert_eq!(formats[1].init.as_deref(), Some("0-740"));

        // Video 315 with SegmentList sourceURL="range/0-712" -> init="0-712"
        assert_eq!(formats[2].itag.as_deref(), Some("315"));
        assert_eq!(formats[2].init.as_deref(), Some("0-712"));
        assert_eq!(formats[2].source_url.as_deref(), Some("range/0-712"));
        assert_eq!(
            formats[2].segment_url_list.as_deref(),
            Some(&["sq/1".to_owned(), "sq/2".to_owned()][..])
        );

        // Video 313 with sourceURL="sq/0" -> init=None
        assert_eq!(formats[3].itag.as_deref(), Some("313"));
        assert_eq!(formats[3].init, None);
        assert_eq!(formats[3].source_url.as_deref(), Some("sq/0"));

        // Audio 140
        assert_eq!(formats[4].itag.as_deref(), Some("140"));
        assert_eq!(formats[4].audio_sampling_rate.as_deref(), Some("44100"));
        assert_eq!(formats[4].clen.as_deref(), Some("32000000"));
        assert_eq!(
            formats[4].url.as_deref(),
            Some("https://example.com/audio?itag=140&lang=en")
        );
    }

    #[test]
    fn rejects_invalid_xml_without_panic() {
        assert!(parse_mpd_xml(b"").is_none());
        assert!(parse_mpd_xml(b"<NotMPD/>").is_none());
        assert!(parse_mpd_xml(b"<MPD><AdaptationSet>").is_none());
    }
}
