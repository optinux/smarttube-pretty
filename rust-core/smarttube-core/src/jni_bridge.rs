use jni::objects::{JByteArray, JClass, JLongArray, JString};
use jni::sys::{jboolean, jbyteArray, jchar, jfloat, jint, jintArray, jlong, jstring};
use jni::JNIEnv;

use crate::{
    channel_filter, clear_media_extensions_cache, core_version, dash_manifest, dearrow,
    health_check, mpd_builder, mpd_parser, otf, ping, rss_parser, ryd, sponsorblock, storyboard,
    video_state,
};

fn to_jstring(env: JNIEnv<'_>, value: &str) -> jstring {
    match env.new_string(value) {
        Ok(s) => s.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

fn to_jbytearray(env: JNIEnv<'_>, bytes: &[u8]) -> jbyteArray {
    match env.byte_array_from_slice(bytes) {
        Ok(arr) => arr.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

fn read_string(env: &mut JNIEnv<'_>, input: &JString<'_>) -> Option<String> {
    if input.is_null() {
        return None;
    }
    env.get_string(input).ok().map(Into::into)
}

fn read_bytes(env: &JNIEnv<'_>, input: &JByteArray<'_>) -> Option<Vec<u8>> {
    if input.is_null() {
        return None;
    }
    env.convert_byte_array(input).ok()
}

fn read_longs(env: &JNIEnv<'_>, input: &JLongArray<'_>) -> Option<Vec<i64>> {
    if input.is_null() {
        return None;
    }
    let raw_len = env.get_array_length(input).ok()?;
    if raw_len < 0 {
        return None;
    }
    let len = raw_len as usize;
    let mut out = vec![0i64; len];
    if len > 0 {
        env.get_long_array_region(input, 0, &mut out).ok()?;
    }
    Some(out)
}

fn to_decimal_sep(raw: jchar) -> char {
    char::from_u32(raw as u32).unwrap_or('.')
}

fn to_now_ms(raw: jlong) -> u64 {
    if raw < 0 {
        0
    } else {
        raw as u64
    }
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativeGetVersion<
    'local,
>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
) -> jstring {
    to_jstring(env, core_version())
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativeHealthCheck<
    'local,
>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
) -> jstring {
    let status = health_check();
    to_jstring(env, &status)
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativePing<
    'local,
>(
    _env: JNIEnv<'local>,
    _class: JClass<'local>,
    value: jint,
) -> jint {
    ping(value)
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativeParseSponsorSegments<
    'local,
>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    json: JByteArray<'local>,
) -> jbyteArray {
    let bytes = match read_bytes(&env, &json) {
        Some(b) => b,
        None => return std::ptr::null_mut(),
    };
    match sponsorblock::parse_segments_json(&bytes) {
        Some(segments) => to_jbytearray(env, &sponsorblock::encode_segments(&segments)),
        None => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativeSponsorCacheLookup<
    'local,
>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    key: JString<'local>,
    now_ms: jlong,
) -> jbyteArray {
    let key = match read_string(&mut env, &key) {
        Some(k) => k,
        None => return std::ptr::null_mut(),
    };
    let encoded = sponsorblock::cache_lookup(&key, to_now_ms(now_ms));
    to_jbytearray(env, &encoded)
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativeSponsorCachePutJson<
    'local,
>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    key: JString<'local>,
    json: JByteArray<'local>,
    now_ms: jlong,
) -> jbyteArray {
    let key = match read_string(&mut env, &key) {
        Some(k) => k,
        None => return std::ptr::null_mut(),
    };
    let bytes = match read_bytes(&env, &json) {
        Some(b) => b,
        None => return std::ptr::null_mut(),
    };
    match sponsorblock::cache_put_json(key, &bytes, to_now_ms(now_ms)) {
        Some(encoded) => to_jbytearray(env, &encoded),
        None => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativeSponsorCachePutEmpty<
    'local,
>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    key: JString<'local>,
    now_ms: jlong,
) {
    if let Some(key) = read_string(&mut env, &key) {
        sponsorblock::cache_put_empty(key, to_now_ms(now_ms));
    }
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativeMatchSponsorSegments<
    'local,
>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    position_ms: jlong,
    speed: jfloat,
    full_match: jboolean,
    starts_ms: JLongArray<'local>,
    ends_ms: JLongArray<'local>,
    is_skip_action: JByteArray<'local>,
) -> jintArray {
    let starts = match read_longs(&env, &starts_ms) {
        Some(v) => v,
        None => return std::ptr::null_mut(),
    };
    let ends = match read_longs(&env, &ends_ms) {
        Some(v) => v,
        None => return std::ptr::null_mut(),
    };
    let skip = match read_bytes(&env, &is_skip_action) {
        Some(v) => v,
        None => return std::ptr::null_mut(),
    };

    let matched = sponsorblock::match_segments(
        position_ms,
        speed,
        full_match != 0,
        &starts,
        &ends,
        &skip,
    );
    if matched.is_empty() {
        return std::ptr::null_mut();
    }

    match env.new_int_array(matched.len() as i32) {
        Ok(arr) => {
            if env.set_int_array_region(&arr, 0, &matched).is_ok() {
                arr.into_raw()
            } else {
                std::ptr::null_mut()
            }
        }
        Err(_) => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativeParseDeArrow<
    'local,
>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    video_id: JString<'local>,
    json: JByteArray<'local>,
) -> jbyteArray {
    let video_id = match read_string(&mut env, &video_id) {
        Some(v) => v,
        None => return std::ptr::null_mut(),
    };
    let bytes = match read_bytes(&env, &json) {
        Some(b) => b,
        None => return std::ptr::null_mut(),
    };
    match dearrow::parse_dearrow_json(&video_id, &bytes) {
        Some(dto) => to_jbytearray(env, &dearrow::encode_dearrow(&dto)),
        None => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativeDeArrowCacheLookup<
    'local,
>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    video_id: JString<'local>,
    now_ms: jlong,
) -> jbyteArray {
    let video_id = match read_string(&mut env, &video_id) {
        Some(v) => v,
        None => return std::ptr::null_mut(),
    };
    let encoded = dearrow::cache_lookup(&video_id, to_now_ms(now_ms));
    to_jbytearray(env, &encoded)
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativeDeArrowCachePutJson<
    'local,
>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    video_id: JString<'local>,
    json: JByteArray<'local>,
    now_ms: jlong,
) -> jbyteArray {
    let video_id = match read_string(&mut env, &video_id) {
        Some(v) => v,
        None => return std::ptr::null_mut(),
    };
    let bytes = match read_bytes(&env, &json) {
        Some(b) => b,
        None => return std::ptr::null_mut(),
    };
    match dearrow::cache_put_json(&video_id, &bytes, to_now_ms(now_ms)) {
        Some(encoded) => to_jbytearray(env, &encoded),
        None => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativeDeArrowCachePutEmpty<
    'local,
>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    video_id: JString<'local>,
    now_ms: jlong,
) {
    if let Some(video_id) = read_string(&mut env, &video_id) {
        dearrow::cache_put_empty(video_id, to_now_ms(now_ms));
    }
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativeParseDislikeData<
    'local,
>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    json: JByteArray<'local>,
    decimal_sep: jchar,
) -> jbyteArray {
    let bytes = match read_bytes(&env, &json) {
        Some(b) => b,
        None => return std::ptr::null_mut(),
    };
    match ryd::parse_ryd_json(&bytes, to_decimal_sep(decimal_sep)) {
        Some(dto) => to_jbytearray(env, &ryd::encode_ryd(&dto)),
        None => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativeRydCacheLookup<
    'local,
>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    key: JString<'local>,
    now_ms: jlong,
) -> jbyteArray {
    let key = match read_string(&mut env, &key) {
        Some(k) => k,
        None => return std::ptr::null_mut(),
    };
    let encoded = ryd::cache_lookup(&key, to_now_ms(now_ms));
    to_jbytearray(env, &encoded)
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativeRydCachePutJson<
    'local,
>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    key: JString<'local>,
    json: JByteArray<'local>,
    decimal_sep: jchar,
    now_ms: jlong,
) -> jbyteArray {
    let key = match read_string(&mut env, &key) {
        Some(k) => k,
        None => return std::ptr::null_mut(),
    };
    let bytes = match read_bytes(&env, &json) {
        Some(b) => b,
        None => return std::ptr::null_mut(),
    };
    match ryd::cache_put_json(key, &bytes, to_decimal_sep(decimal_sep), to_now_ms(now_ms)) {
        Some(encoded) => to_jbytearray(env, &encoded),
        None => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativeRydCachePutEmpty<
    'local,
>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    key: JString<'local>,
    now_ms: jlong,
) {
    if let Some(key) = read_string(&mut env, &key) {
        ryd::cache_put_empty(key, to_now_ms(now_ms));
    }
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativePrettyCount<
    'local,
>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    num_value: jlong,
    decimal_sep: jchar,
) -> jstring {
    let formatted = ryd::pretty_count(num_value, to_decimal_sep(decimal_sep));
    to_jstring(env, &formatted)
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativeClearMediaExtensionsCache<
    'local,
>(
    _env: JNIEnv<'local>,
    _class: JClass<'local>,
) {
    clear_media_extensions_cache();
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativePlanDashManifest<
    'local,
>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    input_payload: JByteArray<'local>,
) -> jbyteArray {
    let bytes = match read_bytes(&env, &input_payload) {
        Some(b) => b,
        None => return std::ptr::null_mut(),
    };
    match dash_manifest::plan_dash_manifest(&bytes) {
        Some(encoded) => to_jbytearray(env, &encoded),
        None => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativeBuildMpdXml<
    'local,
>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    input_payload: JByteArray<'local>,
) -> jbyteArray {
    let bytes = match read_bytes(&env, &input_payload) {
        Some(b) => b,
        None => return std::ptr::null_mut(),
    };
    match mpd_builder::build_mpd_xml(&bytes) {
        Some(xml) => to_jbytearray(env, &xml),
        None => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativeParseMpdXml<
    'local,
>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    mpd_xml: JByteArray<'local>,
) -> jbyteArray {
    let bytes = match read_bytes(&env, &mpd_xml) {
        Some(b) => b,
        None => return std::ptr::null_mut(),
    };
    match mpd_parser::parse_mpd_xml(&bytes) {
        Some(formats) => to_jbytearray(env, &mpd_parser::encode_mpd_formats(&formats)),
        None => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativeParseOtfSegments<
    'local,
>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    response_bytes: JByteArray<'local>,
) -> jbyteArray {
    let bytes = match read_bytes(&env, &response_bytes) {
        Some(b) => b,
        None => return std::ptr::null_mut(),
    };
    match otf::parse_otf_segments(&bytes) {
        Some(segments) => to_jbytearray(env, &otf::encode_otf_segments(&segments)),
        None => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativeParseStoryboardSpec<
    'local,
>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    spec: JString<'local>,
    segment_duration_us: jint,
    start_segment_num: jint,
) -> jbyteArray {
    let spec = match read_string(&mut env, &spec) {
        Some(s) => s,
        None => return std::ptr::null_mut(),
    };
    match storyboard::parse_storyboard_spec(&spec, segment_duration_us, start_segment_num) {
        Some(sb) => to_jbytearray(env, &storyboard::encode_storyboard(&sb)),
        None => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativeParseRssFeed<
    'local,
>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    xml: JByteArray<'local>,
) -> jbyteArray {
    let bytes = match read_bytes(&env, &xml) {
        Some(b) => b,
        None => return std::ptr::null_mut(),
    };
    match rss_parser::parse_rss_feed(&bytes) {
        Some(items) => to_jbytearray(env, &rss_parser::encode_rss_items(&items)),
        None => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativeParseVideoStateData<
    'local,
>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    raw_utf8: JByteArray<'local>,
) -> jbyteArray {
    let bytes = match read_bytes(&env, &raw_utf8) {
        Some(b) => b,
        None => return std::ptr::null_mut(),
    };
    match video_state::parse_state_updater_data(&bytes) {
        Some(encoded) => to_jbytearray(env, &encoded),
        None => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativeParseVideoStateDataBounded<
    'local,
>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    raw_utf8: JByteArray<'local>,
    max_entries: jint,
) -> jbyteArray {
    let bytes = match read_bytes(&env, &raw_utf8) {
        Some(b) => b,
        None => return std::ptr::null_mut(),
    };
    let cap = if max_entries > 0 { max_entries as usize } else { 0 };
    match video_state::parse_state_updater_data_bounded(&bytes, cap) {
        Some(encoded) => to_jbytearray(env, &encoded),
        None => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativeSerializeVideoStateData<
    'local,
>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    input_payload: JByteArray<'local>,
) -> jbyteArray {
    let bytes = match read_bytes(&env, &input_payload) {
        Some(b) => b,
        None => return std::ptr::null_mut(),
    };
    match video_state::serialize_state_updater_data(&bytes) {
        Some(utf8) => to_jbytearray(env, &utf8),
        None => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativeSyncBlockedChannels<
    'local,
>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    input_payload: JByteArray<'local>,
) {
    if let Some(bytes) = read_bytes(&env, &input_payload) {
        let _ = channel_filter::sync_blocked_channels(&bytes);
    }
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativeFilterBlockedChannels<
    'local,
>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    input_payload: JByteArray<'local>,
) -> jbyteArray {
    let bytes = match read_bytes(&env, &input_payload) {
        Some(b) => b,
        None => return std::ptr::null_mut(),
    };
    match channel_filter::filter_blocked_channels(&bytes) {
        Some(mask) => to_jbytearray(env, &mask),
        None => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativeParseBlockedChannelsData<
    'local,
>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    raw_utf8: JByteArray<'local>,
) -> jbyteArray {
    let bytes = match read_bytes(&env, &raw_utf8) {
        Some(b) => b,
        None => return std::ptr::null_mut(),
    };
    match channel_filter::parse_blocked_channels_data(&bytes) {
        Some(encoded) => to_jbytearray(env, &encoded),
        None => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_com_liskovsoft_smartyoutubetv2_rustcore_RustCoreBridge_nativeSerializeBlockedChannelsData<
    'local,
>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    input_payload: JByteArray<'local>,
) -> jbyteArray {
    let bytes = match read_bytes(&env, &input_payload) {
        Some(b) => b,
        None => return std::ptr::null_mut(),
    };
    match channel_filter::serialize_blocked_channels_data(&bytes) {
        Some(utf8) => to_jbytearray(env, &utf8),
        None => std::ptr::null_mut(),
    }
}
