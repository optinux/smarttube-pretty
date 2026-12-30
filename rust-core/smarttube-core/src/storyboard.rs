use crate::format_common::java_split;
use crate::wire::WireWriter;

const MIN_WIDTH: i32 = 4;

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ParsedStoryboard {
    pub width: i32,
    pub height: i32,
    pub cols: i32,
    pub rows: i32,
    pub duration_each_ms: i32,
    pub start_num: i32,
    pub group_duration_ms: i32,
    pub url_template: String,
    pub signature: Option<String>,
}

impl ParsedStoryboard {
    pub fn format_group_url(&self, img_num: i32) -> String {
        let mut link = self
            .url_template
            .replace("$M", &(img_num.wrapping_add(self.start_num)).to_string());
        if let Some(sig) = self.signature.as_deref() {
            if link.contains('?') {
                link.push('&');
            } else {
                link.push('?');
            }
            link.push_str("sigh=");
            link.push_str(sig);
        }
        link
    }
}

struct SizeSpec {
    width: i32,
    height: i32,
    cols: i32,
    rows: i32,
    duration_each_ms: i32,
    start_num: i32,
    image_name: Option<String>,
    signature: Option<String>,
}

/// Parses regular (`|`) and live (`#`) YouTube storyboard specs with exact `YouTubeStoryParser` parity.
pub fn parse_storyboard_spec(
    spec: &str,
    segment_duration_us: i32,
    start_segment_num: i32,
) -> Option<ParsedStoryboard> {
    let sections = java_split(spec, '|');
    let (base_url, sizes) = if sections.len() == 1 {
        let parts = java_split(sections[0], '#');
        if parts.len() != 5 {
            return None;
        }
        let size = SizeSpec {
            width: parts[1].parse::<i32>().ok()?,
            height: parts[2].parse::<i32>().ok()?,
            cols: parts[3].parse::<i32>().ok()?,
            rows: parts[4].parse::<i32>().ok()?,
            duration_each_ms: segment_duration_us / 1_000,
            start_num: start_segment_num,
            image_name: None,
            signature: None,
        };
        (parts[0], vec![size])
    } else {
        let base_url = sections[0];
        let mut sizes = Vec::with_capacity(sections.len() - 1);
        for section in &sections[1..] {
            let parts = java_split(section, '#');
            if parts.len() != 8 {
                return None;
            }
            sizes.push(SizeSpec {
                width: parts[0].parse::<i32>().ok()?,
                height: parts[1].parse::<i32>().ok()?,
                // parts[2] is quality (parsed as int in Java to reject malformed specs)
                cols: {
                    let _quality = parts[2].parse::<i32>().ok()?;
                    parts[3].parse::<i32>().ok()?
                },
                rows: parts[4].parse::<i32>().ok()?,
                duration_each_ms: parts[5].parse::<i32>().ok()?,
                start_num: 0,
                image_name: Some(parts[6].to_owned()),
                signature: Some(parts[7].to_owned()),
            });
        }
        if sizes.is_empty() {
            return None;
        }
        (base_url, sizes)
    };

    let best_idx = choose_best_size_idx(&sizes);
    let best = &sizes[best_idx];

    let mut url_template = base_url
        .replace('\\', "")
        .replace("$L", &best_idx.to_string());
    if let Some(image_name) = best.image_name.as_deref() {
        url_template = url_template.replace("$N", image_name);
    }

    let group_duration_ms = best
        .rows
        .saturating_mul(best.cols)
        .saturating_mul(best.duration_each_ms);

    Some(ParsedStoryboard {
        width: best.width,
        height: best.height,
        cols: best.cols,
        rows: best.rows,
        duration_each_ms: best.duration_each_ms,
        start_num: best.start_num,
        group_duration_ms,
        url_template,
        signature: best.signature.clone(),
    })
}

fn choose_best_size_idx(sizes: &[SizeSpec]) -> usize {
    let mut widest = 0i32;
    let mut widest_idx: Option<usize> = None;

    for (idx, size) in sizes.iter().enumerate() {
        let is_better = widest < size.width
            || (widest == size.width
                && widest_idx.map_or(false, |wi| sizes[wi].cols < size.cols));
        if is_better && size.cols >= MIN_WIDTH {
            widest = size.width;
            widest_idx = Some(idx);
        }
    }

    widest_idx.unwrap_or(0)
}

pub fn encode_storyboard(sb: &ParsedStoryboard) -> Vec<u8> {
    let mut w = WireWriter::with_capacity(128);
    w.write_i32(sb.width);
    w.write_i32(sb.height);
    w.write_i32(sb.cols);
    w.write_i32(sb.rows);
    w.write_i32(sb.duration_each_ms);
    w.write_i32(sb.start_num);
    w.write_i32(sb.group_duration_ms);
    w.write_opt_str(Some(&sb.url_template));
    w.write_opt_str(sb.signature.as_deref());
    w.into_vec()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn matches_storyboard_fixture_specs() {
        let fixtures: Vec<serde_json::Value> =
            serde_json::from_str(include_str!("../../fixtures/storyboard_specs.json")).unwrap();

        for case in fixtures {
            let name = case["name"].as_str().unwrap();
            let spec = case["spec"].as_str().unwrap();
            let seg_dur = case["segmentDurationUs"].as_i64().unwrap() as i32;
            let start_num = case["startSegmentNum"].as_i64().unwrap() as i32;
            let valid = case["valid"].as_bool().unwrap();

            let parsed = parse_storyboard_spec(spec, seg_dur, start_num);
            assert_eq!(parsed.is_some(), valid, "case={}", name);

            if name == "regular_3_level" {
                let sb = parsed.unwrap();
                assert_eq!(sb.width, 160);
                assert_eq!(sb.height, 90);
                assert_eq!(sb.cols, 5);
                assert_eq!(sb.rows, 5);
                assert_eq!(sb.duration_each_ms, 2000);
                assert_eq!(sb.group_duration_ms, 50_000);
                assert_eq!(
                    sb.format_group_url(0),
                    "https://i.ytimg.com/sb/Pk2oW4SDDxY/storyboard3_L2/M0.jpg?sigh=ys1MKEnwYXA1QAcFiugAA_cZ81Q"
                );
            } else if name == "escaped_slash_with_query" {
                let sb = parsed.unwrap();
                assert_eq!(
                    sb.format_group_url(3),
                    "https://i.ytimg.com/sb/abc/storyboard3_L1/M3.jpg?sqp=123&sigh=sig1"
                );
            } else if name == "live_3x3" {
                let sb = parsed.unwrap();
                assert_eq!(sb.width, 159);
                assert_eq!(sb.cols, 3);
                assert_eq!(sb.duration_each_ms, 5000);
                assert_eq!(sb.start_num, 42);
                assert_eq!(sb.group_duration_ms, 45_000);
                assert_eq!(
                    sb.format_group_url(1),
                    "https://i.ytimg.com/sb/CFsd4UxzpLo/storyboard_live_90_3x3_b1/M43.jpg?rs=AOn4CLAa9egpicnNt15TtgKW270vNRy5Bw"
                );
            } else if name == "tie_break_cols" {
                let sb = parsed.unwrap();
                assert_eq!(sb.cols, 6);
                assert_eq!(sb.signature.as_deref(), Some("sigB"));
            } else if name == "fallback_cols_lt_4" {
                let sb = parsed.unwrap();
                assert_eq!(sb.width, 48);
                assert_eq!(sb.signature.as_deref(), Some("sig0"));
            }
        }
    }
}
