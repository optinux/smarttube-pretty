use crate::format_common::{
    audio_rate_by_itag, extract_codecs, extract_mime_type, insert_sorted_dedup, is_dash_itag,
    is_live_url, parse_comparator_bitrate, MAX_DURATION_SEC, MIME_MP4_AUDIO, MIME_MP4_VIDEO,
    MIME_WEBM_AUDIO, MIME_WEBM_VIDEO, NULL_CONTENT_LENGTH, NULL_INDEX_RANGE,
};
use crate::wire::WireReader;

struct MpdFormatInput {
    url: Option<String>,
    raw_mime: Option<String>,
    itag: Option<String>,
    bitrate: Option<String>,
    width: i32,
    height: i32,
    fps: Option<String>,
    language: Option<String>,
    clen: Option<String>,
    is_drc: bool,
    is_vb: bool,
    index: Option<String>,
    init: Option<String>,
    source_url: Option<String>,
    target_duration_sec: i32,
    is_otf: bool,
    otf_init_url: Option<String>,
    otf_template_url: Option<String>,
    otf_segments: Option<Vec<(String, String)>>,
    segment_url_list: Option<Vec<String>>,
    global_segment_list: Option<Vec<String>>,
}

struct MpdSubtitleInput {
    mime_type: Option<String>,
    codecs: Option<String>,
    name: Option<String>,
    language_code: Option<String>,
    base_url: Option<String>,
}

struct MpdBuildInput {
    contains_dash_formats: bool,
    length_seconds: Option<String>,
    media_duration_ms: i64,
    is_live_flag: bool,
    segment_duration_us: i32,
    start_segment_num: i32,
    start_segment_time_us: i64,
    limit_video_codec: Option<String>,
    limit_audio_codec: Option<String>,
    formats: Vec<MpdFormatInput>,
    subtitles: Vec<MpdSubtitleInput>,
}

fn read_input(data: &[u8]) -> Option<MpdBuildInput> {
    let mut r = WireReader::new(data);
    let contains_dash_formats = r.read_bool()?;
    let length_seconds = r.read_opt_str()?;
    let media_duration_ms = r.read_i64()?;
    let is_live_flag = r.read_bool()?;
    let segment_duration_us = r.read_i32()?;
    let start_segment_num = r.read_i32()?;
    let start_segment_time_us = r.read_i64()?;
    let limit_video_codec = r.read_opt_str()?;
    let limit_audio_codec = r.read_opt_str()?;

    let format_count = r.read_i32()?;
    if !(0..=10_000).contains(&format_count) {
        return None;
    }
    let mut formats = Vec::with_capacity(format_count as usize);
    for _ in 0..format_count {
        let url = r.read_opt_str()?;
        let raw_mime = r.read_opt_str()?;
        let itag = r.read_opt_str()?;
        let bitrate = r.read_opt_str()?;
        let width = r.read_i32()?;
        let height = r.read_i32()?;
        let fps = r.read_opt_str()?;
        let language = r.read_opt_str()?;
        let clen = r.read_opt_str()?;
        let is_drc = r.read_bool()?;
        let is_vb = r.read_bool()?;
        let index = r.read_opt_str()?;
        let init = r.read_opt_str()?;
        let source_url = r.read_opt_str()?;
        let target_duration_sec = r.read_i32()?;
        let is_otf = r.read_bool()?;
        let otf_init_url = r.read_opt_str()?;
        let otf_template_url = r.read_opt_str()?;
        let otf_count = r.read_i32()?;
        let otf_segments = if otf_count < 0 {
            None
        } else {
            if otf_count > 50_000 {
                return None;
            }
            let mut segs = Vec::with_capacity(otf_count as usize);
            for _ in 0..otf_count {
                let dur = r.read_opt_str()?.unwrap_or_default();
                let rep = r.read_opt_str()?.unwrap_or_else(|| "0".to_owned());
                segs.push((dur, rep));
            }
            Some(segs)
        };
        let segment_url_list = r.read_opt_str_list()?;
        let global_segment_list = r.read_opt_str_list()?;
        formats.push(MpdFormatInput {
            url,
            raw_mime,
            itag,
            bitrate,
            width,
            height,
            fps,
            language,
            clen,
            is_drc,
            is_vb,
            index,
            init,
            source_url,
            target_duration_sec,
            is_otf,
            otf_init_url,
            otf_template_url,
            otf_segments,
            segment_url_list,
            global_segment_list,
        });
    }

    let subtitle_count = r.read_i32()?;
    if !(0..=10_000).contains(&subtitle_count) {
        return None;
    }
    let mut subtitles = Vec::with_capacity(subtitle_count as usize);
    for _ in 0..subtitle_count {
        subtitles.push(MpdSubtitleInput {
            mime_type: r.read_opt_str()?,
            codecs: r.read_opt_str()?,
            name: r.read_opt_str()?,
            language_code: r.read_opt_str()?,
            base_url: r.read_opt_str()?,
        });
    }

    Some(MpdBuildInput {
        contains_dash_formats,
        length_seconds,
        media_duration_ms,
        is_live_flag,
        segment_duration_us,
        start_segment_num,
        start_segment_time_us,
        limit_video_codec,
        limit_audio_codec,
        formats,
        subtitles,
    })
}

fn push_into_lang_bucket<'a>(
    buckets: &mut Vec<(String, Vec<&'a MpdFormatInput>)>,
    language: Option<&str>,
    fmt: &'a MpdFormatInput,
) {
    let key = language.unwrap_or("default");
    let pos = if let Some(idx) = buckets.iter().position(|(k, _)| k == key) {
        idx
    } else {
        buckets.push((key.to_owned(), Vec::new()));
        buckets.len() - 1
    };
    insert_sorted_dedup(
        &mut buckets[pos].1,
        fmt,
        |f| f.global_segment_list.is_some(),
        |f| f.height,
        |f| parse_comparator_bitrate(f.bitrate.as_deref()),
    );
}

fn push_escaped_attr(out: &mut String, value: &str) {
    for ch in value.chars() {
        match ch {
            '&' => out.push_str("&amp;"),
            '<' => out.push_str("&lt;"),
            '>' => out.push_str("&gt;"),
            '"' => out.push_str("&quot;"),
            _ => out.push(ch),
        }
    }
}

fn push_escaped_text(out: &mut String, value: &str) {
    for ch in value.chars() {
        match ch {
            '&' => out.push_str("&amp;"),
            '<' => out.push_str("&lt;"),
            '>' => out.push_str("&gt;"),
            _ => out.push(ch),
        }
    }
}

fn write_attr(out: &mut String, name: &str, value: Option<&str>) {
    if let Some(v) = value {
        out.push(' ');
        out.push_str(name);
        out.push_str("=\"");
        push_escaped_attr(out, v);
        out.push('"');
    }
}

fn is_video(fmt: &MpdFormatInput) -> bool {
    fmt.width > 0 && fmt.height > 0
}

fn is_audio(fmt: &MpdFormatInput) -> bool {
    fmt.raw_mime
        .as_deref()
        .is_some_and(|m| m.contains("audio"))
}

fn create_representation_id(fmt: &MpdFormatInput) -> String {
    let mut id = fmt.itag.clone().unwrap_or_default();
    if fmt.is_vb {
        id.push_str("-vb");
    }
    if fmt.is_drc {
        id.push_str("-drc");
    }
    id
}

fn write_group(
    out: &mut String,
    input: &MpdBuildInput,
    m_id: &mut i32,
    is_live_stream: bool,
    items: &[&MpdFormatInput],
) -> Option<()> {
    let filtered: Vec<&MpdFormatInput> = items
        .iter()
        .copied()
        .filter(|item| !(item.is_otf && item.otf_segments.is_none()))
        .collect();
    if filtered.is_empty() {
        return Some(());
    }

    let first = filtered[0];
    let set_id = (*m_id).to_string();
    *m_id += 1;
    let group_mime = extract_mime_type(first.raw_mime.as_deref(), first.global_segment_list.is_some());

    out.push_str("    <AdaptationSet");
    write_attr(out, "id", Some(&set_id));
    write_attr(out, "mimeType", group_mime);
    if let Some(lang) = first.language.as_deref() {
        write_attr(out, "lang", Some(lang));
    }
    write_attr(out, "subsegmentAlignment", Some("true"));
    out.push_str(">\n");
    out.push_str("      <Role schemeIdUri=\"urn:mpeg:DASH:role:2011\" value=\"main\" />\n");

    for item in filtered {
        if let Some(limit_v) = input.limit_video_codec.as_deref() {
            if is_video(item)
                && !item
                    .raw_mime
                    .as_deref()
                    .is_some_and(|m| m.contains(limit_v))
            {
                continue;
            }
        }
        if let Some(limit_a) = input.limit_audio_codec.as_deref() {
            if is_audio(item)
                && !item
                    .raw_mime
                    .as_deref()
                    .is_some_and(|m| m.contains(limit_a))
            {
                continue;
            }
        }

        if let Some(globals) = item.global_segment_list.as_deref() {
            out.push_str("      <SegmentList startNumber=\"0\" timescale=\"1000\">\n");
            out.push_str("        <SegmentTimeline>\n");
            for seg in globals {
                out.push_str("          <S");
                write_attr(out, "d", Some(seg.as_str()));
                out.push_str(" />\n");
            }
            out.push_str("        </SegmentTimeline>\n");
            out.push_str("      </SegmentList>\n");
            continue;
        }

        let rep_id = create_representation_id(item);
        let codecs = extract_codecs(item.raw_mime.as_deref());
        out.push_str("      <Representation");
        write_attr(out, "id", Some(&rep_id));
        write_attr(out, "codecs", codecs);
        write_attr(out, "startWithSAP", Some("1"));
        write_attr(out, "bandwidth", item.bitrate.as_deref());

        if is_video(item) {
            let w_s = item.width.to_string();
            let h_s = item.height.to_string();
            write_attr(out, "width", Some(&w_s));
            write_attr(out, "height", Some(&h_s));
            write_attr(out, "maxPlayoutRate", Some("1"));
            write_attr(out, "frameRate", item.fps.as_deref());
        } else {
            let rate = item
                .itag
                .as_deref()
                .map(audio_rate_by_itag)
                .unwrap_or("44100");
            write_attr(out, "audioSamplingRate", Some(rate));
        }
        out.push_str(">\n");

        if item.is_otf {
            if let Some(segs) = item.otf_segments.as_deref() {
                if !segs.is_empty() {
                    out.push_str("        <SegmentTemplate");
                    write_attr(out, "timescale", Some("1000"));
                    write_attr(out, "media", item.otf_template_url.as_deref());
                    write_attr(out, "initialization", item.otf_init_url.as_deref());
                    write_attr(out, "startNumber", Some("1"));
                    out.push_str(">\n");
                    out.push_str("          <SegmentTimeline>\n");
                    let mut total_time: i64 = 0;
                    for (dur_str, rep_str) in segs {
                        let t_str = total_time.to_string();
                        out.push_str("            <S");
                        write_attr(out, "t", Some(&t_str));
                        write_attr(out, "d", Some(dur_str.as_str()));
                        write_attr(out, "r", Some(rep_str.as_str()));
                        out.push_str(" />\n");
                        let dur_val = dur_str.parse::<i64>().ok()?;
                        let rep_val = rep_str.parse::<i64>().ok()?.saturating_add(1);
                        total_time = total_time.saturating_add(rep_val.saturating_mul(dur_val));
                    }
                    out.push_str("          </SegmentTimeline>\n");
                    out.push_str("        </SegmentTemplate>\n");
                }
            }
        } else {
            out.push_str("        <BaseURL");
            if let Some(clen) = item.clen.as_deref() {
                if clen != NULL_CONTENT_LENGTH {
                    write_attr(out, "yt:contentLength", Some(clen));
                }
            }
            out.push('>');
            if let Some(url) = item.url.as_deref() {
                push_escaped_text(out, url);
            }
            out.push_str("</BaseURL>\n");
        }

        if is_live_stream {
            let units_per_second: i64 = 1_000_000;
            let mut seg_dur_us = input.segment_duration_us;
            if seg_dur_us <= 0 {
                seg_dur_us = item.target_duration_sec.wrapping_mul(1_000_000);
            }
            if seg_dur_us <= 0 {
                return None;
            }
            let mut length_sec = input
                .length_seconds
                .as_deref()
                .and_then(|s| s.parse::<i32>().ok())
                .unwrap_or(0);
            if input.is_live_flag || length_sec <= 0 {
                length_sec = MAX_DURATION_SEC;
            }
            let seg_dur_units = seg_dur_us as i64;
            let seg_count = ((length_sec as f64) * (units_per_second as f64)
                / (seg_dur_units as f64))
                .ceil() as i32;
            let offset_units = if input.start_segment_time_us >= 0 {
                input.start_segment_time_us
            } else {
                seg_dur_units * (input.start_segment_num as i64)
            };
            let seg_dur_str = seg_dur_units.to_string();
            let offset_str = offset_units.to_string();
            let start_num_str = input.start_segment_num.to_string();
            let media_url = format!("{}&sq=$Number$", item.url.as_deref().unwrap_or(""));
            let seg_count_str = seg_count.to_string();

            out.push_str("        <SegmentTemplate");
            write_attr(out, "duration", Some(&seg_dur_str));
            write_attr(out, "timescale", Some("1000000"));
            write_attr(out, "media", Some(&media_url));
            write_attr(out, "startNumber", Some(&start_num_str));
            write_attr(out, "presentationTimeOffset", Some(&offset_str));
            out.push_str(">\n");
            out.push_str("          <SegmentTimeline>\n");
            out.push_str("            <S");
            write_attr(out, "t", Some(&offset_str));
            write_attr(out, "d", Some(&seg_dur_str));
            write_attr(out, "r", Some(&seg_count_str));
            out.push_str(" />\n");
            out.push_str("          </SegmentTimeline>\n");
            out.push_str("        </SegmentTemplate>\n");
        } else if let Some(seg_urls) = item.segment_url_list.as_deref() {
            out.push_str("        <SegmentList>\n");
            if let Some(src_url) = item.source_url.as_deref() {
                out.push_str("          <Initialization");
                write_attr(out, "sourceURL", Some(src_url));
                out.push_str(" />\n");
            }
            for seg_url in seg_urls {
                out.push_str("          <SegmentURL");
                write_attr(out, "media", Some(seg_url.as_str()));
                out.push_str(" />\n");
            }
            out.push_str("        </SegmentList>\n");
        } else if let Some(index_range) = item.index.as_deref() {
            if index_range != NULL_INDEX_RANGE {
                out.push_str("        <SegmentBase");
                write_attr(out, "indexRange", Some(index_range));
                write_attr(out, "indexRangeExact", Some("true"));
                out.push_str(">\n");
                out.push_str("          <Initialization");
                write_attr(out, "range", item.init.as_deref());
                out.push_str(" />\n");
                out.push_str("        </SegmentBase>\n");
            }
        }

        out.push_str("      </Representation>\n");
    }

    out.push_str("    </AdaptationSet>\n");
    Some(())
}

/// Builds a DASH MPD XML UTF-8 buffer with exact `YouTubeMPDBuilder` parity.
pub fn build_mpd_xml(input_bytes: &[u8]) -> Option<Vec<u8>> {
    let input = read_input(input_bytes)?;
    if !input.contains_dash_formats {
        return None;
    }
    let length_seconds = input.length_seconds.as_deref()?;

    let mut mp4_videos: Vec<&MpdFormatInput> = Vec::new();
    let mut webm_videos: Vec<&MpdFormatInput> = Vec::new();
    let mut mp4_audios: Vec<(String, Vec<&MpdFormatInput>)> = Vec::new();
    let mut webm_audios: Vec<(String, Vec<&MpdFormatInput>)> = Vec::new();

    for fmt in &input.formats {
        if fmt.url.is_none() {
            continue;
        }
        let has_global = fmt.global_segment_list.is_some();
        if !is_dash_itag(fmt.itag.as_deref(), has_global) {
            continue;
        }
        let mime = match extract_mime_type(fmt.raw_mime.as_deref(), has_global) {
            Some(m) => m,
            None => continue,
        };
        match mime {
            MIME_MP4_VIDEO => insert_sorted_dedup(
                &mut mp4_videos,
                fmt,
                |f| f.global_segment_list.is_some(),
                |f| f.height,
                |f| parse_comparator_bitrate(f.bitrate.as_deref()),
            ),
            MIME_WEBM_VIDEO => insert_sorted_dedup(
                &mut webm_videos,
                fmt,
                |f| f.global_segment_list.is_some(),
                |f| f.height,
                |f| parse_comparator_bitrate(f.bitrate.as_deref()),
            ),
            MIME_MP4_AUDIO => push_into_lang_bucket(&mut mp4_audios, fmt.language.as_deref(), fmt),
            MIME_WEBM_AUDIO => push_into_lang_bucket(&mut webm_audios, fmt.language.as_deref(), fmt),
            _ => {}
        }
    }

    let is_live_stream = mp4_videos
        .first()
        .or_else(|| webm_videos.first())
        .and_then(|f| f.url.as_deref())
        .is_some_and(is_live_url);

    let duration_param = if input.media_duration_ms > 0 {
        format!(
            "PT{}.{:03}S",
            input.media_duration_ms / 1_000,
            input.media_duration_ms % 1_000
        )
    } else {
        format!("PT{}S", length_seconds)
    };

    let mut out = String::with_capacity(4096);
    out.push_str("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n");
    out.push_str("<MPD xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\"");
    out.push_str(" xmlns=\"urn:mpeg:DASH:schema:MPD:2011\"");
    out.push_str(" xmlns:yt=\"http://youtube.com/yt/2012/10/10\"");
    out.push_str(" xsi:schemaLocation=\"urn:mpeg:DASH:schema:MPD:2011 DASH-MPD.xsd\"");
    out.push_str(" minBufferTime=\"PT1.500S\"");
    out.push_str(" profiles=\"urn:mpeg:dash:profile:isoff-on-demand:2011\"");

    if is_live_stream {
        out.push_str(" type=\"dynamic\" minimumUpdatePeriod=\"P100Y\">\n");
        out.push_str("  <Period start=\"PT0S\">\n");
    } else {
        out.push_str(" type=\"static\"");
        write_attr(&mut out, "mediaPresentationDuration", Some(&duration_param));
        out.push_str(">\n");
        out.push_str("  <Period");
        write_attr(&mut out, "duration", Some(&duration_param));
        out.push_str(">\n");
    }

    let mut m_id = 0i32;
    if !mp4_videos.is_empty() {
        write_group(&mut out, &input, &mut m_id, is_live_stream, &mp4_videos)?;
    }
    if !webm_videos.is_empty() {
        write_group(&mut out, &input, &mut m_id, is_live_stream, &webm_videos)?;
    }
    for (_, formats) in &mp4_audios {
        write_group(&mut out, &input, &mut m_id, is_live_stream, formats)?;
    }
    for (_, formats) in &webm_audios {
        write_group(&mut out, &input, &mut m_id, is_live_stream, formats)?;
    }

    for sub in &input.subtitles {
        let set_id = m_id.to_string();
        // YouTubeMPDBuilder increments mId in writeMediaListPrologue(sub) and uses post-incremented mId for Representation id!
        m_id += 1;
        let rep_id = m_id.to_string();
        let lang = sub.name.as_deref().or(sub.language_code.as_deref());

        out.push_str("    <AdaptationSet");
        write_attr(&mut out, "id", Some(&set_id));
        write_attr(&mut out, "mimeType", sub.mime_type.as_deref());
        write_attr(&mut out, "lang", lang);
        out.push_str(">\n");
        out.push_str("      <Role schemeIdUri=\"urn:mpeg:DASH:role:2011\" value=\"subtitle\" />\n");
        out.push_str("      <Representation");
        write_attr(&mut out, "id", Some(&rep_id));
        write_attr(&mut out, "bandwidth", Some("268"));
        write_attr(&mut out, "codecs", sub.codecs.as_deref());
        out.push_str(">\n");
        out.push_str("        <BaseURL>");
        if let Some(url) = sub.base_url.as_deref() {
            push_escaped_text(&mut out, url);
        }
        out.push_str("</BaseURL>\n");
        out.push_str("      </Representation>\n");
        out.push_str("    </AdaptationSet>\n");
    }

    out.push_str("  </Period>\n");
    out.push_str("</MPD>\n");
    Some(out.into_bytes())
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::mpd_parser::parse_mpd_xml;
    use crate::wire::WireWriter;

    fn encode_mpd_input(
        doc: &serde_json::Value,
        media_duration_ms: i64,
        limit_video: Option<&str>,
        limit_audio: Option<&str>,
    ) -> Vec<u8> {
        let mut w = WireWriter::with_capacity(2048);
        w.write_bool(true);
        w.write_opt_str(doc["lengthSeconds"].as_str());
        w.write_i64(media_duration_ms);
        w.write_bool(doc["isLive"].as_bool().unwrap_or(false));
        w.write_i32(doc["segmentDurationUs"].as_i64().unwrap_or(0) as i32);
        w.write_i32(doc["startSegmentNum"].as_i64().unwrap_or(0) as i32);
        w.write_i64(doc["startSegmentTimeUs"].as_i64().unwrap_or(-1));
        w.write_opt_str(limit_video);
        w.write_opt_str(limit_audio);

        let formats = doc["adaptiveFormats"].as_array().unwrap();
        w.write_i32(formats.len() as i32);
        for f in formats {
            w.write_opt_str(f["url"].as_str());
            w.write_opt_str(f["mimeType"].as_str());
            w.write_opt_str(f["itag"].as_str());
            w.write_opt_str(f["bitrate"].as_str());
            w.write_i32(f["width"].as_i64().unwrap_or(0) as i32);
            w.write_i32(f["height"].as_i64().unwrap_or(0) as i32);
            w.write_opt_str(f["fps"].as_str());
            w.write_opt_str(f["language"].as_str());
            w.write_opt_str(f["clen"].as_str());
            w.write_bool(f["isDrc"].as_bool().unwrap_or(false));
            w.write_bool(f["isVb"].as_bool().unwrap_or(false));
            w.write_opt_str(f["index"].as_str());
            w.write_opt_str(f["init"].as_str());
            w.write_opt_str(f["sourceUrl"].as_str());
            w.write_i32(f["targetDurationSec"].as_i64().unwrap_or(0) as i32);
            w.write_bool(f["isOtf"].as_bool().unwrap_or(false));
            w.write_opt_str(f["otfInitUrl"].as_str());
            w.write_opt_str(f["otfTemplateUrl"].as_str());
            w.write_i32(-1); // no OTF segments
            let seg_urls = f["segmentUrlList"].as_array().map(|arr| {
                arr.iter()
                    .filter_map(|v| v.as_str().map(str::to_owned))
                    .collect::<Vec<_>>()
            });
            w.write_opt_str_list(seg_urls.as_deref());
            let global_segs = f["globalSegmentList"].as_array().map(|arr| {
                arr.iter()
                    .filter_map(|v| v.as_str().map(str::to_owned))
                    .collect::<Vec<_>>()
            });
            w.write_opt_str_list(global_segs.as_deref());
        }

        let subs = doc["subtitles"].as_array().unwrap();
        w.write_i32(subs.len() as i32);
        for s in subs {
            w.write_opt_str(s["mimeType"].as_str());
            w.write_opt_str(s["codecs"].as_str());
            w.write_opt_str(s["name"].as_str());
            w.write_opt_str(s["languageCode"].as_str());
            w.write_opt_str(s["baseUrl"].as_str());
        }
        w.into_vec()
    }

    #[test]
    fn builds_vod_mpd_xml_with_exact_parity_and_roundtrips() {
        let doc: serde_json::Value =
            serde_json::from_str(include_str!("../../fixtures/dash_vod_typical.json")).unwrap();
        let bytes = build_mpd_xml(&encode_mpd_input(&doc, 1_971_792, None, None)).unwrap();
        let xml = String::from_utf8(bytes.clone()).unwrap();

        assert!(xml.contains("type=\"static\""));
        assert!(xml.contains("mediaPresentationDuration=\"PT1971.792S\""));
        assert!(xml.contains("id=\"140-vb-drc\""));
        assert!(xml.contains("yt:contentLength=\"105557711\""));
        assert!(!xml.contains("yt:contentLength=\"0\""));
        assert!(xml.contains("https://example.com/audio?itag=251&amp;a=1&amp;b=2&amp;c=3"));
        // Subtitle post-incremented Representation id: set 7 -> rep id="8", set 8 -> rep id="9"
        assert!(xml.contains("<AdaptationSet id=\"7\" mimeType=\"application/ttml+xml\" lang=\"English\">"));
        assert!(xml.contains("<Representation id=\"8\" bandwidth=\"268\" codecs=\"stpp\">"));
        assert!(xml.contains("<AdaptationSet id=\"8\" mimeType=\"text/vtt\" lang=\"de\">"));
        assert!(xml.contains("<Representation id=\"9\" bandwidth=\"268\" codecs=\"wvtt\">"));

        // Verify parse_mpd_xml round-trips the generated XML cleanly.
        let parsed = parse_mpd_xml(&bytes).unwrap();
        let rep137 = parsed.iter().find(|f| f.itag.as_deref() == Some("137")).unwrap();
        assert_eq!(rep137.clen.as_deref(), Some("105557711"));
        assert_eq!(rep137.index.as_deref(), Some("741-2296"));
        assert_eq!(rep137.init.as_deref(), Some("0-740"));
        assert_eq!(rep137.width, 1920);
        assert_eq!(rep137.height, 1080);
    }

    #[test]
    fn builds_live_mpd_using_start_segment_time_us_and_fallback() {
        let doc: serde_json::Value =
            serde_json::from_str(include_str!("../../fixtures/dash_live_typical.json")).unwrap();
        let active = String::from_utf8(
            build_mpd_xml(&encode_mpd_input(&doc["activeLive"], -1, None, None)).unwrap(),
        )
        .unwrap();
        assert!(active.contains("type=\"dynamic\" minimumUpdatePeriod=\"P100Y\""));
        assert!(active.contains("<Period start=\"PT0S\">"));
        assert!(active.contains("presentationTimeOffset=\"6170500000\""));
        assert!(active.contains("<S t=\"6170500000\" d=\"5000000\" r=\"34560\" />"));

        let past = String::from_utf8(
            build_mpd_xml(&encode_mpd_input(&doc["pastLive"], -1, None, None)).unwrap(),
        )
        .unwrap();
        assert!(past.contains("presentationTimeOffset=\"50000000\""));
        assert!(past.contains("<S t=\"50000000\" d=\"5000000\" r=\"720\" />"));
    }

    #[test]
    fn builds_codec_limited_and_fallback_duration_mpd() {
        let doc: serde_json::Value =
            serde_json::from_str(include_str!("../../fixtures/dash_vod_typical.json")).unwrap();
        let xml = String::from_utf8(
            build_mpd_xml(&encode_mpd_input(&doc, -1, Some("av01"), Some("opus"))).unwrap(),
        )
        .unwrap();
        assert!(xml.contains("mediaPresentationDuration=\"PT1972S\""));
        assert!(xml.contains("id=\"399\""));
        assert!(!xml.contains("id=\"137\""));
        assert!(xml.contains("id=\"251\""));
        assert!(!xml.contains("id=\"140\""));
    }
}
