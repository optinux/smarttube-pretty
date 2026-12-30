pub mod cache;
pub mod channel_filter;
pub mod dash_manifest;
pub mod dearrow;
pub mod format_common;
mod jni_bridge;
pub mod mpd_builder;
pub mod mpd_parser;
pub mod otf;
pub mod rss_parser;
pub mod ryd;
pub mod sponsorblock;
pub mod storyboard;
pub mod video_state;
pub mod wire;
pub(crate) mod xml_mini;

pub const CORE_VERSION: &str = env!("CARGO_PKG_VERSION");
pub const ABI_PROTOCOL_VERSION: u32 = 1;

pub fn core_version() -> &'static str {
    CORE_VERSION
}

pub fn health_check() -> String {
    format!("smarttube-core/{} (abi={})", CORE_VERSION, ABI_PROTOCOL_VERSION)
}

pub fn ping(value: i32) -> i32 {
    value.wrapping_add(1)
}

pub fn clear_media_extensions_cache() {
    sponsorblock::clear_cache();
    dearrow::clear_cache();
    ryd::clear_cache();
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn core_version_matches_cargo_pkg_version() {
        assert_eq!(core_version(), "0.1.0");
    }

    #[test]
    fn health_check_includes_version_and_abi() {
        assert_eq!(health_check(), "smarttube-core/0.1.0 (abi=1)");
    }

    #[test]
    fn ping_wraps_cleanly() {
        assert_eq!(ping(0), 1);
        assert_eq!(ping(-1), 0);
        assert_eq!(ping(41), 42);
        assert_eq!(ping(i32::MAX), i32::MIN);
    }
}
