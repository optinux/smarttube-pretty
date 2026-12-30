pub const CACHE_MISS: u8 = 0;
pub const CACHE_NEGATIVE_HIT: u8 = 1;
pub const CACHE_HIT: u8 = 2;

pub struct WireWriter {
    buf: Vec<u8>,
}

impl WireWriter {
    pub fn with_capacity(capacity: usize) -> Self {
        Self {
            buf: Vec::with_capacity(capacity),
        }
    }

    pub fn write_u8(&mut self, value: u8) {
        self.buf.push(value);
    }

    pub fn write_bool(&mut self, value: bool) {
        self.buf.push(if value { 1 } else { 0 });
    }

    pub fn write_i32(&mut self, value: i32) {
        self.buf.extend_from_slice(&value.to_be_bytes());
    }

    pub fn write_u32(&mut self, value: u32) {
        self.buf.extend_from_slice(&value.to_be_bytes());
    }

    pub fn write_i64(&mut self, value: i64) {
        self.buf.extend_from_slice(&value.to_be_bytes());
    }

    pub fn write_f32(&mut self, value: f32) {
        self.buf.extend_from_slice(&value.to_be_bytes());
    }

    pub fn write_opt_str(&mut self, value: Option<&str>) {
        match value {
            Some(s) => {
                let bytes = s.as_bytes();
                self.buf.extend_from_slice(&(bytes.len() as i32).to_be_bytes());
                self.buf.extend_from_slice(bytes);
            }
            None => {
                self.buf.extend_from_slice(&(-1i32).to_be_bytes());
            }
        }
    }

    pub fn write_opt_str_list(&mut self, value: Option<&[String]>) {
        match value {
            Some(items) => {
                self.write_i32(items.len() as i32);
                for item in items {
                    self.write_opt_str(Some(item.as_str()));
                }
            }
            None => self.write_i32(-1),
        }
    }

    pub fn write_bytes(&mut self, bytes: &[u8]) {
        self.buf.extend_from_slice(bytes);
    }

    pub fn into_vec(self) -> Vec<u8> {
        self.buf
    }
}

pub struct WireReader<'a> {
    data: &'a [u8],
    pos: usize,
}

impl<'a> WireReader<'a> {
    pub fn new(data: &'a [u8]) -> Self {
        Self { data, pos: 0 }
    }

    fn take(&mut self, len: usize) -> Option<&'a [u8]> {
        let end = self.pos.checked_add(len)?;
        if end > self.data.len() {
            return None;
        }
        let slice = &self.data[self.pos..end];
        self.pos = end;
        Some(slice)
    }

    pub fn read_u8(&mut self) -> Option<u8> {
        Some(self.take(1)?[0])
    }

    pub fn read_bool(&mut self) -> Option<bool> {
        Some(self.read_u8()? != 0)
    }

    pub fn read_i32(&mut self) -> Option<i32> {
        let bytes: [u8; 4] = self.take(4)?.try_into().ok()?;
        Some(i32::from_be_bytes(bytes))
    }

    pub fn read_u32(&mut self) -> Option<u32> {
        let bytes: [u8; 4] = self.take(4)?.try_into().ok()?;
        Some(u32::from_be_bytes(bytes))
    }

    pub fn read_i64(&mut self) -> Option<i64> {
        let bytes: [u8; 8] = self.take(8)?.try_into().ok()?;
        Some(i64::from_be_bytes(bytes))
    }

    pub fn read_f32(&mut self) -> Option<f32> {
        let bytes: [u8; 4] = self.take(4)?.try_into().ok()?;
        Some(f32::from_be_bytes(bytes))
    }

    pub fn read_opt_str(&mut self) -> Option<Option<String>> {
        let len = self.read_i32()?;
        if len < 0 {
            return Some(None);
        }
        let len = len as usize;
        let bytes = self.take(len)?;
        let s = std::str::from_utf8(bytes).ok()?;
        Some(Some(s.to_owned()))
    }

    pub fn read_opt_str_list(&mut self) -> Option<Option<Vec<String>>> {
        let count = self.read_i32()?;
        if count < 0 {
            return Some(None);
        }
        let count = count as usize;
        // Guard against absurd counts from corrupt input.
        if count > self.data.len().saturating_sub(self.pos) / 4 {
            return None;
        }
        let mut items = Vec::with_capacity(count);
        for _ in 0..count {
            items.push(self.read_opt_str()?.unwrap_or_default());
        }
        Some(Some(items))
    }
}

pub fn encode_cache_hit(payload: &[u8]) -> Vec<u8> {
    let mut writer = WireWriter::with_capacity(1 + payload.len());
    writer.write_u8(CACHE_HIT);
    writer.write_bytes(payload);
    writer.into_vec()
}
