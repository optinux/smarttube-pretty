use crate::format_common::{
    audio_rate_by_itag, derive_sample_mime_type, derive_track_kind, extract_codecs,
    extract_mime_type, insert_sorted_dedup, is_dash_itag, is_live_url, parse_comparator_bitrate,
    parse_index_range, parse_java_float, parse_java_int, parse_java_long, parse_range,
    LENGTH_UNSET, MAX_DURATION_SEC, MIME_MP4_AUDIO, MIME_MP4_VIDEO, MIME_WEBM_AUDIO,
    MIME_WEBM_VIDEO, NULL_INDEX_RANGE, TIME_UNSET, TRACK_TYPE_UNKNOWN,
};
use crate::wire::{WireReader, WireWriter};

pub const SEGMENT_EMPTY: u8 = 0;
pub const SEGMENT_SINGLE: u8 = 1;
pub const SEGMENT_LIST: u8 = 2;
pub const SEGMENT_LIVE_TEMPLATE: u8 = 3;

struct MediaFormatInput {
    url: Option<String>,
    raw_mime: Option<String>,
    itag: Option<String>,
    bitrate: Option<String>,
    width: i32,
    height: i32,
    fps: Option<String>,
    language: Option<String>,
    quality_label: Option<String>,
    is_drc: bool,
    is_vb: bool,
    lmt: Option<String>,
    index: Option<String>,
    init: Option<String>,
    source_url: Option<String>,
    target_duration_sec: i32,
    segment_url_list: Option<Vec<String>>,
    global_segment_list: Option<Vec<String>>,
}

struct SubtitleInput {
    vss_id: Option<String>,
    mime_type: Option<String>,
    codecs: Option<String>,
    name: Option<String>,
    language_code: Option<String>,
    base_url: Option<String>,
}

struct DashPlanInput {
    video_id: Option<String>,
    length_seconds: Option<String>,
    visitor_cookie: Option<String>,
    is_live: bool,
    segment_duration_us: i32,
    start_segment_num: i32,
    formats: Vec<MediaFormatInput>,
    subtitles: Vec<SubtitleInput>,
}

fn read_input(data: &[u8]) -> Option<DashPlanInput> {
    let mut r = WireReader::new(data);
    let video_id = r.read_opt_str()?;
    let length_seconds = r.read_opt_str()?;
    let visitor_cookie = r.read_opt_str()?;
    let is_live = r.read_bool()?;
    let segment_duration_us = r.read_i32()?;
    let start_segment_num = r.read_i32()?;

    let format_count = r.read_i32()?;
    if !(0..=10_000).contains(&format_count) {
        return None;
    }
    let mut formats = Vec::with_capacity(format_count as usize);
    for _ in 0..format_count {
        formats.push(MediaFormatInput {
            url: r.read_opt_str()?,
            raw_mime: r.read_opt_str()?,
            itag: r.read_opt_str()?,
            bitrate: r.read_opt_str()?,
            width: r.read_i32()?,
            height: r.read_i32()?,
            fps: r.read_opt_str()?,
            language: r.read_opt_str()?,
            quality_label: r.read_opt_str()?,
            is_drc: r.read_bool()?,
            is_vb: r.read_bool()?,
            lmt: r.read_opt_str()?,
            index: r.read_opt_str()?,
            init: r.read_opt_str()?,
            source_url: r.read_opt_str()?,
            target_duration_sec: r.read_i32()?,
            segment_url_list: r.read_opt_str_list()?,
            global_segment_list: r.read_opt_str_list()?,
        });
    }

    let subtitle_count = r.read_i32()?;
    if !(0..=10_000).contains(&subtitle_count) {
        return None;
    }
    let mut subtitles = Vec::with_capacity(subtitle_count as usize);
    for _ in 0..subtitle_count {
        subtitles.push(SubtitleInput {
            vss_id: r.read_opt_str()?,
            mime_type: r.read_opt_str()?,
            codecs: r.read_opt_str()?,
            name: r.read_opt_str()?,
            language_code: r.read_opt_str()?,
            base_url: r.read_opt_str()?,
        });
    }

    Some(DashPlanInput {
        video_id,
        length_seconds,
        visitor_cookie,
        is_live,
        segment_duration_us,
        start_segment_num,
        formats,
        subtitles,
    })
}

fn push_into_lang_bucket<'a>(
    buckets: &mut Vec<(String, Vec<&'a MediaFormatInput>)>,
    language: Option<&str>,
    fmt: &'a MediaFormatInput,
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

enum SegmentPlan<'a> {
    Empty,
    Single {
        init_source_url: Option<&'a str>,
        init_start: i64,
        init_length: i64,
        index_start: i64,
        index_length: i64,
    },
    List {
        init_source_url: Option<&'a str>,
        init_start: i64,
        init_length: i64,
        timeline: Vec<(i64, i64)>,
        segment_urls: &'a [String],
    },
    LiveTemplate {
        init_source_url: Option<&'a str>,
        init_start: i64,
        init_length: i64,
        timescale: i64,
        offset_units: i64,
        start_number: i64,
        segment_duration_units: i64,
        segment_count: i32,
        media_template_url: String,
    },
}

struct RepresentationPlan<'a> {
    id: Option<&'a str>,
    label: Option<&'a str>,
    container_mime: Option<&'a str>,
    sample_mime: Option<&'a str>,
    codecs: Option<&'a str>,
    track_kind: u8,
    bandwidth: i32,
    width: i32,
    height: i32,
    frame_rate: f32,
    audio_sampling_rate: i32,
    language: Option<&'a str>,
    is_drc: bool,
    is_vb: bool,
    last_modified: i64,
    base_url: Option<&'a str>,
    is_subtitle: bool,
    segment: SegmentPlan<'a>,
}

struct AdaptationSetPlan<'a> {
    id: i32,
    track_kind: u8,
    representations: Vec<RepresentationPlan<'a>>,
}

fn build_media_rep<'a>(
    input: &DashPlanInput,
    fmt: &'a MediaFormatInput,
) -> Option<RepresentationPlan<'a>> {
    let url = fmt.url.as_deref()?;
    let container_mime = extract_mime_type(fmt.raw_mime.as_deref(), fmt.global_segment_list.is_some());
    let codecs = extract_codecs(fmt.raw_mime.as_deref());
    let sample_mime = derive_sample_mime_type(container_mime, codecs);
    let track_kind = derive_track_kind(sample_mime);
    let bandwidth = parse_java_int(fmt.bitrate.as_deref(), -1);
    let frame_rate = parse_java_float(fmt.fps.as_deref(), -1.0);
    let audio_sampling_rate = fmt
        .itag
        .as_deref()
        .map(audio_rate_by_itag)
        .and_then(|s| s.parse::<i32>().ok())
        .unwrap_or(-1);
    let last_modified = parse_java_long(fmt.lmt.as_deref(), -1);

    let segment = if is_live_url(url) {
        let units_per_second: i64 = 1_000_000;
        let mut seg_dur_us = input.segment_duration_us;
        if seg_dur_us <= 0 {
            seg_dur_us = fmt.target_duration_sec.wrapping_mul(1_000_000);
        }
        if seg_dur_us <= 0 {
            return None;
        }
        let mut length_sec = input
            .length_seconds
            .as_deref()
            .and_then(|s| s.parse::<i32>().ok())
            .unwrap_or(0);
        if input.is_live || length_sec <= 0 {
            length_sec = MAX_DURATION_SEC;
        }
        let seg_dur_units = seg_dur_us as i64;
        let seg_count = ((length_sec as f64) * (units_per_second as f64) / (seg_dur_units as f64))
            .ceil() as i32;
        let offset_units = seg_dur_units * (input.start_segment_num as i64);
        let (init_start, init_length) = parse_range(fmt.init.as_deref())?;
        SegmentPlan::LiveTemplate {
            init_source_url: fmt.source_url.as_deref(),
            init_start,
            init_length,
            timescale: units_per_second,
            offset_units,
            start_number: input.start_segment_num as i64,
            segment_duration_units: seg_dur_units,
            segment_count: seg_count,
            media_template_url: format!("{}&sq=$Number$", url),
        }
    } else if let Some(seg_urls) = fmt.segment_url_list.as_deref() {
        let (init_start, init_length) = parse_range(fmt.init.as_deref())?;
        let mut timeline = Vec::new();
        if let Some(globals) = fmt.global_segment_list.as_deref() {
            let mut elapsed: i64 = 0;
            for seg in globals {
                let dur = parse_java_long(Some(seg.as_str()), TIME_UNSET);
                timeline.push((elapsed, dur));
                elapsed = elapsed.wrapping_add(dur);
            }
        }
        SegmentPlan::List {
            init_source_url: fmt.source_url.as_deref(),
            init_start,
            init_length,
            timeline,
            segment_urls: seg_urls,
        }
    } else if let Some(index_range) = fmt.index.as_deref() {
        if index_range != NULL_INDEX_RANGE {
            let (index_start, index_length) = parse_index_range(index_range)?;
            let (init_start, init_length) = parse_range(fmt.init.as_deref())?;
            SegmentPlan::Single {
                init_source_url: fmt.source_url.as_deref(),
                init_start,
                init_length,
                index_start,
                index_length,
            }
        } else {
            SegmentPlan::Empty
        }
    } else {
        SegmentPlan::Empty
    };

    Some(RepresentationPlan {
        id: fmt.itag.as_deref(),
        label: fmt.quality_label.as_deref(),
        container_mime,
        sample_mime,
        codecs,
        track_kind,
        bandwidth,
        width: fmt.width,
        height: fmt.height,
        frame_rate,
        audio_sampling_rate,
        language: fmt.language.as_deref(),
        is_drc: fmt.is_drc,
        is_vb: fmt.is_vb,
        last_modified,
        base_url: Some(url),
        is_subtitle: false,
        segment,
    })
}

fn build_sub_rep<'a>(sub: &'a SubtitleInput) -> RepresentationPlan<'a> {
    let container_mime = sub.mime_type.as_deref();
    let codecs = sub.codecs.as_deref();
    let sample_mime = derive_sample_mime_type(container_mime, codecs);
    let track_kind = derive_track_kind(sample_mime);
    let language = sub.name.as_deref().or(sub.language_code.as_deref());

    RepresentationPlan {
        id: sub.vss_id.as_deref(),
        label: None,
        container_mime,
        sample_mime,
        codecs,
        track_kind,
        bandwidth: 268,
        width: -1,
        height: -1,
        frame_rate: -1.0,
        audio_sampling_rate: -1,
        language,
        is_drc: false,
        is_vb: false,
        last_modified: -1,
        base_url: sub.base_url.as_deref(),
        is_subtitle: true,
        segment: SegmentPlan::Empty,
    }
}

fn build_media_adaptation_set<'a>(
    input: &DashPlanInput,
    id: i32,
    items: &[&'a MediaFormatInput],
) -> Option<AdaptationSetPlan<'a>> {
    let mut reps = Vec::with_capacity(items.len());
    let mut content_type = TRACK_TYPE_UNKNOWN;
    for fmt in items {
        let rep = build_media_rep(input, fmt)?;
        if content_type == TRACK_TYPE_UNKNOWN {
            content_type = rep.track_kind;
        }
        reps.push(rep);
    }
    Some(AdaptationSetPlan {
        id,
        track_kind: content_type,
        representations: reps,
    })
}

fn write_plan(
    duration_ms: i64,
    visitor_cookie: Option<&str>,
    period_id: Option<&str>,
    adaptation_sets: &[AdaptationSetPlan<'_>],
) -> Vec<u8> {
    let mut w = WireWriter::with_capacity(1024);
    w.write_i64(duration_ms);
    w.write_opt_str(visitor_cookie);
    w.write_opt_str(period_id);
    w.write_i32(adaptation_sets.len() as i32);

    for set in adaptation_sets {
        w.write_i32(set.id);
        w.write_u8(set.track_kind);
        w.write_i32(set.representations.len() as i32);
        for rep in &set.representations {
            w.write_opt_str(rep.id);
            w.write_opt_str(rep.label);
            w.write_opt_str(rep.container_mime);
            w.write_opt_str(rep.sample_mime);
            w.write_opt_str(rep.codecs);
            w.write_u8(rep.track_kind);
            w.write_i32(rep.bandwidth);
            w.write_i32(rep.width);
            w.write_i32(rep.height);
            w.write_f32(rep.frame_rate);
            w.write_i32(rep.audio_sampling_rate);
            w.write_opt_str(rep.language);
            w.write_bool(rep.is_drc);
            w.write_bool(rep.is_vb);
            w.write_i64(rep.last_modified);
            w.write_opt_str(rep.base_url);
            w.write_bool(rep.is_subtitle);

            match &rep.segment {
                SegmentPlan::Empty => {
                    w.write_u8(SEGMENT_EMPTY);
                }
                SegmentPlan::Single {
                    init_source_url,
                    init_start,
                    init_length,
                    index_start,
                    index_length,
                } => {
                    w.write_u8(SEGMENT_SINGLE);
                    w.write_opt_str(*init_source_url);
                    w.write_i64(*init_start);
                    w.write_i64(*init_length);
                    w.write_i64(*index_start);
                    w.write_i64(*index_length);
                }
                SegmentPlan::List {
                    init_source_url,
                    init_start,
                    init_length,
                    timeline,
                    segment_urls,
                } => {
                    w.write_u8(SEGMENT_LIST);
                    w.write_opt_str(*init_source_url);
                    w.write_i64(*init_start);
                    w.write_i64(*init_length);
                    w.write_i32(timeline.len() as i32);
                    for (start_time, dur) in timeline {
                        w.write_i64(*start_time);
                        w.write_i64(*dur);
                    }
                    w.write_i32(segment_urls.len() as i32);
                    for u in *segment_urls {
                        w.write_opt_str(Some(u.as_str()));
                    }
                }
                SegmentPlan::LiveTemplate {
                    init_source_url,
                    init_start,
                    init_length,
                    timescale,
                    offset_units,
                    start_number,
                    segment_duration_units,
                    segment_count,
                    media_template_url,
                } => {
                    w.write_u8(SEGMENT_LIVE_TEMPLATE);
                    w.write_opt_str(*init_source_url);
                    w.write_i64(*init_start);
                    w.write_i64(*init_length);
                    w.write_i64(*timescale);
                    w.write_i64(*offset_units);
                    w.write_i64(*start_number);
                    w.write_i64(*segment_duration_units);
                    w.write_i32(*segment_count);
                    w.write_opt_str(Some(media_template_url.as_str()));
                }
            }
        }
    }

    w.into_vec()
}

/// Plans an ExoPlayer `DashManifest` with exact `DashManifestParser2` parity.
pub fn plan_dash_manifest(input_bytes: &[u8]) -> Option<Vec<u8>> {
    let input = read_input(input_bytes)?;

    let len_seconds = parse_java_long(input.length_seconds.as_deref(), -1);
    let duration_ms = if len_seconds > 0 {
        len_seconds.saturating_mul(1_000)
    } else {
        TIME_UNSET
    };

    let mut mp4_videos: Vec<&MediaFormatInput> = Vec::new();
    let mut webm_videos: Vec<&MediaFormatInput> = Vec::new();
    let mut mp4_audios: Vec<(String, Vec<&MediaFormatInput>)> = Vec::new();
    let mut webm_audios: Vec<(String, Vec<&MediaFormatInput>)> = Vec::new();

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

    let mut next_id = 0i32;
    let mut adaptation_sets = Vec::new();

    if !mp4_videos.is_empty() {
        let id = next_id;
        next_id += 1;
        adaptation_sets.push(build_media_adaptation_set(&input, id, &mp4_videos)?);
    }
    if !webm_videos.is_empty() {
        let id = next_id;
        next_id += 1;
        adaptation_sets.push(build_media_adaptation_set(&input, id, &webm_videos)?);
    }
    for (_, formats) in &mp4_audios {
        let id = next_id;
        next_id += 1;
        adaptation_sets.push(build_media_adaptation_set(&input, id, formats)?);
    }
    for (_, formats) in &webm_audios {
        let id = next_id;
        next_id += 1;
        adaptation_sets.push(build_media_adaptation_set(&input, id, formats)?);
    }
    for sub in &input.subtitles {
        // DashManifestParser2 increments mId once in parseAdaptationSet and once in parseRepresentation.
        let id = next_id;
        next_id += 2;
        let rep = build_sub_rep(sub);
        let track_kind = rep.track_kind;
        adaptation_sets.push(AdaptationSetPlan {
            id,
            track_kind,
            representations: vec![rep],
        });
    }

    // Ensure LENGTH_UNSET constant is referenced if unused by other branches.
    let _ = LENGTH_UNSET;

    Some(write_plan(
        duration_ms,
        input.visitor_cookie.as_deref(),
        input.video_id.as_deref(),
        &adaptation_sets,
    ))
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::format_common::{TRACK_TYPE_AUDIO, TRACK_TYPE_TEXT, TRACK_TYPE_VIDEO};

    fn encode_fixture_json(doc: &serde_json::Value) -> Vec<u8> {
        let mut w = WireWriter::with_capacity(1024);
        w.write_opt_str(doc["videoId"].as_str());
        w.write_opt_str(doc["lengthSeconds"].as_str());
        w.write_opt_str(doc["visitorCookie"].as_str());
        w.write_bool(doc["isLive"].as_bool().unwrap_or(false));
        w.write_i32(doc["segmentDurationUs"].as_i64().unwrap_or(0) as i32);
        w.write_i32(doc["startSegmentNum"].as_i64().unwrap_or(0) as i32);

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
            w.write_opt_str(f["qualityLabel"].as_str());
            w.write_bool(f["isDrc"].as_bool().unwrap_or(false));
            w.write_bool(f["isVb"].as_bool().unwrap_or(false));
            w.write_opt_str(f["lmt"].as_str());
            w.write_opt_str(f["index"].as_str());
            w.write_opt_str(f["init"].as_str());
            w.write_opt_str(f["sourceUrl"].as_str());
            w.write_i32(f["targetDurationSec"].as_i64().unwrap_or(0) as i32);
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
            w.write_opt_str(s["vssId"].as_str());
            w.write_opt_str(s["mimeType"].as_str());
            w.write_opt_str(s["codecs"].as_str());
            w.write_opt_str(s["name"].as_str());
            w.write_opt_str(s["languageCode"].as_str());
            w.write_opt_str(s["baseUrl"].as_str());
        }
        w.into_vec()
    }

    #[test]
    fn plans_vod_fixture_with_dedup_and_subtitle_id_parity() {
        let json: serde_json::Value =
            serde_json::from_str(include_str!("../../fixtures/dash_vod_typical.json")).unwrap();
        let out = plan_dash_manifest(&encode_fixture_json(&json)).unwrap();
        let mut r = WireReader::new(&out);

        assert_eq!(r.read_i64().unwrap(), 1_972_000);
        assert_eq!(
            r.read_opt_str().unwrap().as_deref(),
            Some("VISITOR_INFO1_LIVE=test_cookie_123")
        );
        assert_eq!(r.read_opt_str().unwrap().as_deref(), Some("dQw4w9WgXcQ"));

        // mp4v, webmv, mp4a(default, en, de), webma(en, de), sub1, sub2 => 9 sets
        let set_count = r.read_i32().unwrap();
        assert_eq!(set_count, 9);

        // Set 0: MP4 video (3 items: 137, 399, 136; duplicate 299 dropped!)
        assert_eq!(r.read_i32().unwrap(), 0);
        assert_eq!(r.read_u8().unwrap(), TRACK_TYPE_VIDEO);
        assert_eq!(r.read_i32().unwrap(), 3);
        // Rep 0: itag 137
        assert_eq!(r.read_opt_str().unwrap().as_deref(), Some("137"));
        let _ = r.read_opt_str().unwrap(); // label
        assert_eq!(r.read_opt_str().unwrap().as_deref(), Some("video/mp4"));
        assert_eq!(r.read_opt_str().unwrap().as_deref(), Some("video/avc"));
        assert_eq!(r.read_opt_str().unwrap().as_deref(), Some("avc1.640028"));
        assert_eq!(r.read_u8().unwrap(), TRACK_TYPE_VIDEO);
        assert_eq!(r.read_i32().unwrap(), 4_500_000);
        assert_eq!(r.read_i32().unwrap(), 1920);
        assert_eq!(r.read_i32().unwrap(), 1080);
        assert_eq!(r.read_f32().unwrap(), 30.0);
        assert_eq!(r.read_i32().unwrap(), 44_100);
        assert_eq!(r.read_opt_str().unwrap(), None); // language
        assert!(!r.read_bool().unwrap()); // drc
        assert!(!r.read_bool().unwrap()); // vb
        assert_eq!(r.read_i64().unwrap(), 1_699_999_999_000);
        assert!(r.read_opt_str().unwrap().is_some()); // base url
        assert!(!r.read_bool().unwrap()); // is_subtitle
        assert_eq!(r.read_u8().unwrap(), SEGMENT_SINGLE);
        assert_eq!(r.read_opt_str().unwrap(), None); // init sourceUrl
        assert_eq!(r.read_i64().unwrap(), 0);
        assert_eq!(r.read_i64().unwrap(), 741);
        assert_eq!(r.read_i64().unwrap(), 741);
        assert_eq!(r.read_i64().unwrap(), 1556);

        // Rep 1: 399 (av01, index 0-0 -> EMPTY)
        assert_eq!(r.read_opt_str().unwrap().as_deref(), Some("399"));
        let _ = r.read_opt_str().unwrap(); // label
        let _ = r.read_opt_str().unwrap(); // container_mime
        assert_eq!(r.read_opt_str().unwrap().as_deref(), Some("video/av01"));
        let _ = r.read_opt_str().unwrap(); // codecs
        let _ = r.read_u8().unwrap();
        assert_eq!(r.read_i32().unwrap(), 3_200_000);
        let _ = r.read_i32().unwrap();
        let _ = r.read_i32().unwrap();
        let _ = r.read_f32().unwrap();
        let _ = r.read_i32().unwrap();
        let _ = r.read_opt_str().unwrap();
        let _ = r.read_bool().unwrap();
        let _ = r.read_bool().unwrap();
        let _ = r.read_i64().unwrap();
        let _ = r.read_opt_str().unwrap();
        let _ = r.read_bool().unwrap();
        assert_eq!(r.read_u8().unwrap(), SEGMENT_EMPTY);

        // Rep 2: 136 (bad lmt -> -1)
        assert_eq!(r.read_opt_str().unwrap().as_deref(), Some("136"));
        let _ = r.read_opt_str().unwrap();
        let _ = r.read_opt_str().unwrap();
        let _ = r.read_opt_str().unwrap();
        let _ = r.read_opt_str().unwrap();
        let _ = r.read_u8().unwrap();
        let _ = r.read_i32().unwrap();
        let _ = r.read_i32().unwrap();
        let _ = r.read_i32().unwrap();
        let _ = r.read_f32().unwrap();
        let _ = r.read_i32().unwrap();
        let _ = r.read_opt_str().unwrap();
        let _ = r.read_bool().unwrap();
        let _ = r.read_bool().unwrap();
        assert_eq!(r.read_i64().unwrap(), -1);
        let _ = r.read_opt_str().unwrap();
        let _ = r.read_bool().unwrap();
        assert_eq!(r.read_u8().unwrap(), SEGMENT_SINGLE);
        let _ = r.read_opt_str().unwrap();
        let _ = r.read_i64().unwrap();
        let _ = r.read_i64().unwrap();
        let _ = r.read_i64().unwrap();
        let _ = r.read_i64().unwrap();

        // Skip sets 1..7, check subtitle set IDs: set 7 -> id=7, set 8 -> id=9
        let mut ids = Vec::new();
        let mut kinds = Vec::new();
        for _ in 1..set_count {
            ids.push(r.read_i32().unwrap());
            kinds.push(r.read_u8().unwrap());
            let rc = r.read_i32().unwrap();
            for _ in 0..rc {
                for _ in 0..5 {
                    let _ = r.read_opt_str().unwrap();
                }
                let _ = r.read_u8().unwrap();
                let _ = r.read_i32().unwrap();
                let _ = r.read_i32().unwrap();
                let _ = r.read_i32().unwrap();
                let _ = r.read_f32().unwrap();
                let _ = r.read_i32().unwrap();
                let _ = r.read_opt_str().unwrap();
                let _ = r.read_bool().unwrap();
                let _ = r.read_bool().unwrap();
                let _ = r.read_i64().unwrap();
                let _ = r.read_opt_str().unwrap();
                let _ = r.read_bool().unwrap();
                let sk = r.read_u8().unwrap();
                assert_eq!(sk, if ids.len() >= 7 { SEGMENT_EMPTY } else { SEGMENT_SINGLE });
                if sk == SEGMENT_SINGLE {
                    let _ = r.read_opt_str().unwrap();
                    let _ = r.read_i64().unwrap();
                    let _ = r.read_i64().unwrap();
                    let _ = r.read_i64().unwrap();
                    let _ = r.read_i64().unwrap();
                }
            }
        }
        assert_eq!(ids, vec![1, 2, 3, 4, 5, 6, 7, 9]);
        assert_eq!(
            kinds,
            vec![
                TRACK_TYPE_VIDEO,
                TRACK_TYPE_AUDIO,
                TRACK_TYPE_AUDIO,
                TRACK_TYPE_AUDIO,
                TRACK_TYPE_AUDIO,
                TRACK_TYPE_AUDIO,
                TRACK_TYPE_TEXT,
                TRACK_TYPE_TEXT
            ]
        );
    }

    #[test]
    fn plans_live_fixture_with_segment_template() {
        let doc: serde_json::Value =
            serde_json::from_str(include_str!("../../fixtures/dash_live_typical.json")).unwrap();
        let out = plan_dash_manifest(&encode_fixture_json(&doc["activeLive"])).unwrap();
        let mut r = WireReader::new(&out);

        assert_eq!(r.read_i64().unwrap(), TIME_UNSET);
        assert_eq!(r.read_opt_str().unwrap(), None);
        assert_eq!(r.read_opt_str().unwrap().as_deref(), Some("LIVE123"));
        assert_eq!(r.read_i32().unwrap(), 2);

        // Set 0: video 299
        assert_eq!(r.read_i32().unwrap(), 0);
        assert_eq!(r.read_u8().unwrap(), TRACK_TYPE_VIDEO);
        assert_eq!(r.read_i32().unwrap(), 1);
        for _ in 0..5 {
            let _ = r.read_opt_str().unwrap();
        }
        let _ = r.read_u8().unwrap();
        let _ = r.read_i32().unwrap();
        let _ = r.read_i32().unwrap();
        let _ = r.read_i32().unwrap();
        let _ = r.read_f32().unwrap();
        let _ = r.read_i32().unwrap();
        let _ = r.read_opt_str().unwrap();
        let _ = r.read_bool().unwrap();
        let _ = r.read_bool().unwrap();
        let _ = r.read_i64().unwrap();
        let _ = r.read_opt_str().unwrap();
        let _ = r.read_bool().unwrap();
        assert_eq!(r.read_u8().unwrap(), SEGMENT_LIVE_TEMPLATE);
        let _ = r.read_opt_str().unwrap();
        assert_eq!(r.read_i64().unwrap(), 0);
        assert_eq!(r.read_i64().unwrap(), 741);
        assert_eq!(r.read_i64().unwrap(), 1_000_000);
        // DashManifestParser2 ignores startSegmentTimeUs and uses segDur * startSegNum.
        assert_eq!(r.read_i64().unwrap(), 5_000_000i64 * 1234i64);
        assert_eq!(r.read_i64().unwrap(), 1234);
        assert_eq!(r.read_i64().unwrap(), 5_000_000);
        assert_eq!(r.read_i32().unwrap(), (48 * 3600) / 5);
        assert_eq!(
            r.read_opt_str().unwrap().as_deref(),
            Some("https://example.com/live?live=1&itag=299&sq=$Number$")
        );
    }

    #[test]
    fn handles_truncated_input_without_panic() {
        assert!(plan_dash_manifest(&[]).is_none());
        assert!(plan_dash_manifest(&[0, 0, 0, 5, b'a']).is_none());
    }
}
