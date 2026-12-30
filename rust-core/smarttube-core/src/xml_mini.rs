pub(crate) enum XmlToken<'a> {
    StartTag {
        name: &'a str,
        attrs: Vec<(&'a str, String)>,
        self_closing: bool,
    },
    EndTag {
        name: &'a str,
    },
    Text(String),
}

pub(crate) fn decode_entities(raw: &str) -> String {
    if !raw.contains('&') {
        return raw.to_owned();
    }
    let mut out = String::with_capacity(raw.len());
    let mut rest = raw;
    while let Some(amp) = rest.find('&') {
        out.push_str(&rest[..amp]);
        rest = &rest[amp + 1..];
        if let Some(semi) = rest.find(';') {
            let entity = &rest[..semi];
            let decoded = match entity {
                "amp" => Some('&'),
                "lt" => Some('<'),
                "gt" => Some('>'),
                "quot" => Some('"'),
                "apos" => Some('\''),
                _ if entity.starts_with("#x") || entity.starts_with("#X") => {
                    u32::from_str_radix(&entity[2..], 16)
                        .ok()
                        .and_then(char::from_u32)
                }
                _ if entity.starts_with('#') => {
                    entity[1..].parse::<u32>().ok().and_then(char::from_u32)
                }
                _ => None,
            };
            if let Some(ch) = decoded {
                out.push(ch);
                rest = &rest[semi + 1..];
            } else {
                out.push('&');
            }
        } else {
            out.push('&');
        }
    }
    out.push_str(rest);
    out
}

fn is_name_char(b: u8) -> bool {
    !b.is_ascii_whitespace() && !matches!(b, b'=' | b'>' | b'/' | b'<' | b'"' | b'\'')
}

pub(crate) fn tokenize_xml(input: &str) -> Option<Vec<XmlToken<'_>>> {
    let input = input.strip_prefix('\u{feff}').unwrap_or(input);
    let bytes = input.as_bytes();
    let mut pos = 0usize;
    let mut tokens = Vec::new();

    while pos < bytes.len() {
        if bytes[pos] == b'<' {
            if input[pos..].starts_with("<!--") {
                let end = input[pos + 4..].find("-->")?;
                pos = pos + 4 + end + 3;
                continue;
            }
            if input[pos..].starts_with("<?") {
                let end = input[pos + 2..].find("?>")?;
                pos = pos + 2 + end + 2;
                continue;
            }
            if input[pos..].starts_with("<![CDATA[") {
                let end = input[pos + 9..].find("]]>")?;
                tokens.push(XmlToken::Text(input[pos + 9..pos + 9 + end].to_owned()));
                pos = pos + 9 + end + 3;
                continue;
            }
            pos += 1;
            if pos >= bytes.len() {
                return None;
            }
            if bytes[pos] == b'/' {
                pos += 1;
                while pos < bytes.len() && bytes[pos].is_ascii_whitespace() {
                    pos += 1;
                }
                let start = pos;
                while pos < bytes.len() && is_name_char(bytes[pos]) {
                    pos += 1;
                }
                let name = &input[start..pos];
                while pos < bytes.len() && bytes[pos].is_ascii_whitespace() {
                    pos += 1;
                }
                if pos >= bytes.len() || bytes[pos] != b'>' {
                    return None;
                }
                pos += 1;
                tokens.push(XmlToken::EndTag { name });
                continue;
            }

            let name_start = pos;
            while pos < bytes.len() && is_name_char(bytes[pos]) {
                pos += 1;
            }
            if pos == name_start {
                return None;
            }
            let name = &input[name_start..pos];
            let mut attrs = Vec::new();
            let mut self_closing = false;

            loop {
                while pos < bytes.len() && bytes[pos].is_ascii_whitespace() {
                    pos += 1;
                }
                if pos >= bytes.len() {
                    return None;
                }
                if bytes[pos] == b'>' {
                    pos += 1;
                    break;
                }
                if bytes[pos] == b'/' {
                    pos += 1;
                    if pos >= bytes.len() || bytes[pos] != b'>' {
                        return None;
                    }
                    pos += 1;
                    self_closing = true;
                    break;
                }

                let attr_start = pos;
                while pos < bytes.len() && is_name_char(bytes[pos]) {
                    pos += 1;
                }
                if pos == attr_start {
                    return None;
                }
                let attr_name = &input[attr_start..pos];
                while pos < bytes.len() && bytes[pos].is_ascii_whitespace() {
                    pos += 1;
                }
                if pos >= bytes.len() || bytes[pos] != b'=' {
                    return None;
                }
                pos += 1;
                while pos < bytes.len() && bytes[pos].is_ascii_whitespace() {
                    pos += 1;
                }
                if pos >= bytes.len() {
                    return None;
                }
                let quote = bytes[pos];
                if quote != b'"' && quote != b'\'' {
                    return None;
                }
                pos += 1;
                let val_start = pos;
                while pos < bytes.len() && bytes[pos] != quote {
                    pos += 1;
                }
                if pos >= bytes.len() {
                    return None;
                }
                let val = decode_entities(&input[val_start..pos]);
                pos += 1;
                attrs.push((attr_name, val));
            }

            tokens.push(XmlToken::StartTag {
                name,
                attrs,
                self_closing,
            });
        } else {
            let start = pos;
            while pos < bytes.len() && bytes[pos] != b'<' {
                pos += 1;
            }
            tokens.push(XmlToken::Text(decode_entities(&input[start..pos])));
        }
    }

    Some(tokens)
}

pub(crate) fn find_attr<'a>(attrs: &'a [(&'a str, String)], name: &str) -> Option<&'a str> {
    attrs
        .iter()
        .find(|(k, _)| *k == name)
        .map(|(_, v)| v.as_str())
}

pub(crate) struct Cursor<'a> {
    tokens: &'a [XmlToken<'a>],
    idx: usize,
}

impl<'a> Cursor<'a> {
    pub(crate) fn new(tokens: &'a [XmlToken<'a>]) -> Self {
        Self { tokens, idx: 0 }
    }

    pub(crate) fn next(&mut self) -> Option<&'a XmlToken<'a>> {
        let tok = self.tokens.get(self.idx)?;
        self.idx += 1;
        Some(tok)
    }

    pub(crate) fn skip_element(&mut self, self_closing: bool) -> Option<()> {
        if self_closing {
            return Some(());
        }
        let mut depth = 1usize;
        while depth > 0 {
            match self.next()? {
                XmlToken::StartTag {
                    self_closing: false,
                    ..
                } => depth += 1,
                XmlToken::EndTag { .. } => depth -= 1,
                _ => {}
            }
        }
        Some(())
    }
}
