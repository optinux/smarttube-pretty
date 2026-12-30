use crate::wire::WireWriter;

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct OtfSegment {
    pub duration: String,
    pub repeat_count: String,
}

const SEGMENT_PREFIX: &str = "Segment-Durations-Ms: ";

/// Matches `YouTubeOtfSegmentParser.parseInt(Reader)` + `splitToSegments(String)`.
pub fn parse_otf_segments(bytes: &[u8]) -> Option<Vec<OtfSegment>> {
    let text = String::from_utf8_lossy(bytes);
    for raw_line in text.lines() {
        let line = raw_line.strip_suffix('\r').unwrap_or(raw_line);
        if let Some(rest) = line.strip_prefix(SEGMENT_PREFIX) {
            return Some(split_to_segments(rest));
        }
    }
    None
}

fn split_to_segments(raw: &str) -> Vec<OtfSegment> {
    let mut list = Vec::new();
    for item in raw.split(',') {
        let mut digits = extract_digit_runs(item);
        if let Some(duration) = digits.next() {
            let repeat_count = digits.next().unwrap_or_else(|| "0".to_owned());
            list.push(OtfSegment {
                duration,
                repeat_count,
            });
        }
    }
    list
}

fn extract_digit_runs(input: &str) -> impl Iterator<Item = String> + '_ {
    let bytes = input.as_bytes();
    let mut pos = 0usize;
    std::iter::from_fn(move || {
        while pos < bytes.len() && !bytes[pos].is_ascii_digit() {
            pos += 1;
        }
        if pos >= bytes.len() {
            return None;
        }
        let start = pos;
        while pos < bytes.len() && bytes[pos].is_ascii_digit() {
            pos += 1;
        }
        Some(input[start..pos].to_owned())
    })
}

pub fn encode_otf_segments(segments: &[OtfSegment]) -> Vec<u8> {
    let mut w = WireWriter::with_capacity(4 + segments.len() * 16);
    w.write_u32(segments.len() as u32);
    for seg in segments {
        w.write_opt_str(Some(&seg.duration));
        w.write_opt_str(Some(&seg.repeat_count));
    }
    w.into_vec()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_typical_otf_header() {
        let bytes = include_bytes!("../../fixtures/otf_header_typical.txt");
        let segs = parse_otf_segments(bytes).unwrap();
        assert_eq!(
            segs,
            vec![
                OtfSegment {
                    duration: "5120".to_owned(),
                    repeat_count: "192".to_owned()
                },
                OtfSegment {
                    duration: "5700".to_owned(),
                    repeat_count: "0".to_owned()
                },
            ]
        );
    }

    #[test]
    fn parses_edge_and_crlf_otf_headers() {
        let bytes = include_bytes!("../../fixtures/otf_header_edge.txt");
        let segs = parse_otf_segments(bytes).unwrap();
        assert_eq!(
            segs,
            vec![
                OtfSegment {
                    duration: "5120".to_owned(),
                    repeat_count: "10".to_owned()
                },
                OtfSegment {
                    duration: "2560".to_owned(),
                    repeat_count: "2".to_owned()
                },
                OtfSegment {
                    duration: "1200".to_owned(),
                    repeat_count: "0".to_owned()
                },
                OtfSegment {
                    duration: "5000".to_owned(),
                    repeat_count: "0".to_owned()
                },
            ]
        );

        let crlf = b"Header: 1\r\nSegment-Durations-Ms: 5000\r\n";
        assert_eq!(
            parse_otf_segments(crlf).unwrap(),
            vec![OtfSegment {
                duration: "5000".to_owned(),
                repeat_count: "0".to_owned()
            }]
        );
    }

    #[test]
    fn returns_none_when_header_missing() {
        assert!(parse_otf_segments(b"Content-Type: video/mp4\n\nno segment line").is_none());
        assert!(parse_otf_segments(b"").is_none());
    }
}
