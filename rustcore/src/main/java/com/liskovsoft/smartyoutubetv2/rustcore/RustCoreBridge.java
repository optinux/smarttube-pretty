package com.liskovsoft.smartyoutubetv2.rustcore;

import android.os.Build;

import androidx.annotation.Nullable;

import com.liskovsoft.smartyoutubetv2.rustcore.model.RustBlockedChannel;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustCacheResult;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustDashManifestPlan;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustDeArrowData;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustDislikeData;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustMpdMediaFormat;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustOtfSegment;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustRssItem;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustSponsorSegment;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustStoryboard;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustVideoStateSnapshot;

import java.io.File;
import java.util.List;

/**
 * Thin JNI entry point to {@code libsmarttube_core.so}.
 *
 * <p>On Android API &lt; 21 or when the native library cannot be loaded, all methods
 * fail soft and return {@code null} / {@link RustCacheResult#miss()} (and {@link #isAvailable()}
 * returns {@code false}) so callers can seamlessly fall back to the original Java implementation.
 */
public final class RustCoreBridge {
    public static final int MIN_SUPPORTED_API = 21;
    private static final String LIB_NAME = "smarttube_core";
    private static final String HOST_LIB_DIR_PROP = "smarttube.rust.lib.dir";

    private static volatile boolean sEnabled = BuildConfig.RUST_CORE_ENABLED;
    private static volatile boolean sLoadAttempted;
    private static volatile boolean sLoaded;
    private static volatile String sLoadError;

    private RustCoreBridge() {
    }

    public static boolean isEnabled() {
        return sEnabled;
    }

    public static void setEnabled(boolean enabled) {
        sEnabled = enabled;
    }

    public static boolean isAvailable() {
        return sEnabled && ensureLoaded();
    }

    @Nullable
    public static String getLoadError() {
        return sLoadError;
    }

    @Nullable
    public static String getVersion() {
        if (!isAvailable()) {
            return null;
        }
        return nativeGetVersion();
    }

    @Nullable
    public static String healthCheck() {
        if (!isAvailable()) {
            return null;
        }
        return nativeHealthCheck();
    }

    @Nullable
    public static Integer ping(int value) {
        if (!isAvailable()) {
            return null;
        }
        return nativePing(value);
    }

    @Nullable
    public static List<RustSponsorSegment> parseSponsorSegments(@Nullable byte[] json) {
        if (json == null || !isAvailable()) {
            return null;
        }
        return RustMediaExtensionsCodec.decodeSponsorSegments(nativeParseSponsorSegments(json));
    }

    public static RustCacheResult<List<RustSponsorSegment>> sponsorCacheLookup(@Nullable String key, long nowMs) {
        if (key == null || !isAvailable()) {
            return RustCacheResult.miss();
        }
        return RustMediaExtensionsCodec.decodeSponsorCacheResult(nativeSponsorCacheLookup(key, nowMs));
    }

    @Nullable
    public static List<RustSponsorSegment> sponsorCachePutJson(@Nullable String key, @Nullable byte[] json, long nowMs) {
        if (key == null || json == null || !isAvailable()) {
            return null;
        }
        return RustMediaExtensionsCodec.decodeSponsorSegments(nativeSponsorCachePutJson(key, json, nowMs));
    }

    public static void sponsorCachePutEmpty(@Nullable String key, long nowMs) {
        if (key == null || !isAvailable()) {
            return;
        }
        nativeSponsorCachePutEmpty(key, nowMs);
    }

    @Nullable
    public static int[] matchSponsorSegments(
            long positionMs,
            float speed,
            boolean fullMatch,
            long[] startsMs,
            long[] endsMs,
            byte[] isSkipAction
    ) {
        if (!isAvailable() || startsMs == null || endsMs == null || isSkipAction == null) {
            return null;
        }
        return nativeMatchSponsorSegments(positionMs, speed, fullMatch, startsMs, endsMs, isSkipAction);
    }

    @Nullable
    public static RustDeArrowData parseDeArrow(@Nullable String videoId, @Nullable byte[] json) {
        if (videoId == null || json == null || !isAvailable()) {
            return null;
        }
        return RustMediaExtensionsCodec.decodeDeArrow(nativeParseDeArrow(videoId, json));
    }

    public static RustCacheResult<RustDeArrowData> deArrowCacheLookup(@Nullable String videoId, long nowMs) {
        if (videoId == null || !isAvailable()) {
            return RustCacheResult.miss();
        }
        return RustMediaExtensionsCodec.decodeDeArrowCacheResult(nativeDeArrowCacheLookup(videoId, nowMs));
    }

    @Nullable
    public static RustDeArrowData deArrowCachePutJson(@Nullable String videoId, @Nullable byte[] json, long nowMs) {
        if (videoId == null || json == null || !isAvailable()) {
            return null;
        }
        return RustMediaExtensionsCodec.decodeDeArrow(nativeDeArrowCachePutJson(videoId, json, nowMs));
    }

    public static void deArrowCachePutEmpty(@Nullable String videoId, long nowMs) {
        if (videoId == null || !isAvailable()) {
            return;
        }
        nativeDeArrowCachePutEmpty(videoId, nowMs);
    }

    @Nullable
    public static RustDislikeData parseDislikeData(@Nullable byte[] json, char decimalSep) {
        if (json == null || !isAvailable()) {
            return null;
        }
        return RustMediaExtensionsCodec.decodeDislike(nativeParseDislikeData(json, decimalSep));
    }

    public static RustCacheResult<RustDislikeData> rydCacheLookup(@Nullable String key, long nowMs) {
        if (key == null || !isAvailable()) {
            return RustCacheResult.miss();
        }
        return RustMediaExtensionsCodec.decodeDislikeCacheResult(nativeRydCacheLookup(key, nowMs));
    }

    @Nullable
    public static RustDislikeData rydCachePutJson(@Nullable String key, @Nullable byte[] json, char decimalSep, long nowMs) {
        if (key == null || json == null || !isAvailable()) {
            return null;
        }
        return RustMediaExtensionsCodec.decodeDislike(nativeRydCachePutJson(key, json, decimalSep, nowMs));
    }

    public static void rydCachePutEmpty(@Nullable String key, long nowMs) {
        if (key == null || !isAvailable()) {
            return;
        }
        nativeRydCachePutEmpty(key, nowMs);
    }

    @Nullable
    public static String prettyCount(long numValue, char decimalSep) {
        if (!isAvailable()) {
            return null;
        }
        return nativePrettyCount(numValue, decimalSep);
    }

    public static void clearMediaExtensionsCache() {
        if (!isAvailable()) {
            return;
        }
        nativeClearMediaExtensionsCache();
    }

    @Nullable
    public static RustDashManifestPlan planDashManifest(@Nullable byte[] inputPayload) {
        if (inputPayload == null || !isAvailable()) {
            return null;
        }
        return RustFormatBuildersCodec.decodeDashManifestPlan(nativePlanDashManifest(inputPayload));
    }

    @Nullable
    public static byte[] buildMpdXml(@Nullable byte[] inputPayload) {
        if (inputPayload == null || !isAvailable()) {
            return null;
        }
        return nativeBuildMpdXml(inputPayload);
    }

    @Nullable
    public static List<RustMpdMediaFormat> parseMpdXml(@Nullable byte[] mpdXml) {
        if (mpdXml == null || !isAvailable()) {
            return null;
        }
        return RustFormatBuildersCodec.decodeMpdFormats(nativeParseMpdXml(mpdXml));
    }

    @Nullable
    public static List<RustOtfSegment> parseOtfSegments(@Nullable byte[] responseBytes) {
        if (responseBytes == null || !isAvailable()) {
            return null;
        }
        return RustFormatBuildersCodec.decodeOtfSegments(nativeParseOtfSegments(responseBytes));
    }

    @Nullable
    public static RustStoryboard parseStoryboardSpec(
            @Nullable String spec,
            int segmentDurationUs,
            int startSegmentNum
    ) {
        if (spec == null || !isAvailable()) {
            return null;
        }
        return RustFormatBuildersCodec.decodeStoryboard(
                nativeParseStoryboardSpec(spec, segmentDurationUs, startSegmentNum)
        );
    }

    @Nullable
    public static List<RustRssItem> parseRssFeed(@Nullable byte[] xml) {
        if (xml == null || !isAvailable()) {
            return null;
        }
        return RustPersistenceCodec.decodeRssItems(nativeParseRssFeed(xml));
    }

    @Nullable
    public static RustVideoStateSnapshot parseVideoStateData(@Nullable byte[] rawUtf8) {
        if (rawUtf8 == null || !isAvailable()) {
            return null;
        }
        return RustPersistenceCodec.decodeVideoStateSnapshot(nativeParseVideoStateData(rawUtf8));
    }

    @Nullable
    public static RustVideoStateSnapshot parseVideoStateData(@Nullable byte[] rawUtf8, int maxEntries) {
        if (rawUtf8 == null || !isAvailable()) {
            return null;
        }
        if (maxEntries <= 0) {
            return RustPersistenceCodec.decodeVideoStateSnapshot(nativeParseVideoStateData(rawUtf8));
        }
        return RustPersistenceCodec.decodeVideoStateSnapshot(
                nativeParseVideoStateDataBounded(rawUtf8, maxEntries)
        );
    }

    @Nullable
    public static byte[] serializeVideoStateData(@Nullable byte[] inputPayload) {
        if (inputPayload == null || !isAvailable()) {
            return null;
        }
        return nativeSerializeVideoStateData(inputPayload);
    }

    public static void syncBlockedChannels(@Nullable byte[] inputPayload) {
        if (inputPayload == null || !isAvailable()) {
            return;
        }
        nativeSyncBlockedChannels(inputPayload);
    }

    @Nullable
    public static byte[] filterBlockedChannels(@Nullable byte[] inputPayload) {
        if (inputPayload == null || !isAvailable()) {
            return null;
        }
        return nativeFilterBlockedChannels(inputPayload);
    }

    @Nullable
    public static List<RustBlockedChannel> parseBlockedChannelsData(@Nullable byte[] rawUtf8) {
        if (rawUtf8 == null || !isAvailable()) {
            return null;
        }
        return RustPersistenceCodec.decodeBlockedChannels(nativeParseBlockedChannelsData(rawUtf8));
    }

    @Nullable
    public static byte[] serializeBlockedChannelsData(@Nullable byte[] inputPayload) {
        if (inputPayload == null || !isAvailable()) {
            return null;
        }
        return nativeSerializeBlockedChannelsData(inputPayload);
    }

    private static boolean ensureLoaded() {
        if (sLoadAttempted) {
            return sLoaded;
        }
        synchronized (RustCoreBridge.class) {
            if (sLoadAttempted) {
                return sLoaded;
            }

            try {
                int sdkInt = getAndroidSdkInt();
                if (sdkInt > 0 && sdkInt < MIN_SUPPORTED_API) {
                    sLoadError = "Android API " + sdkInt + " < " + MIN_SUPPORTED_API;
                    sLoaded = false;
                    return false;
                }

                try {
                    String hostLibDir = System.getProperty(HOST_LIB_DIR_PROP);
                    if (hostLibDir != null && !hostLibDir.isEmpty()) {
                        File libFile = new File(hostLibDir, System.mapLibraryName(LIB_NAME));
                        System.load(libFile.getAbsolutePath());
                    } else {
                        System.loadLibrary(LIB_NAME);
                    }
                    sLoaded = true;
                    sLoadError = null;
                } catch (LinkageError | SecurityException e) {
                    sLoaded = false;
                    sLoadError = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                }
                return sLoaded;
            } finally {
                // Publish sLoadAttempted only after sLoaded and sLoadError are written so concurrent
                // callers block on the monitor instead of observing an incomplete load as disabled.
                sLoadAttempted = true;
            }
        }
    }

    private static int getAndroidSdkInt() {
        try {
            return Build.VERSION.SDK_INT;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static native String nativeGetVersion();

    private static native String nativeHealthCheck();

    private static native int nativePing(int value);

    private static native byte[] nativeParseSponsorSegments(byte[] json);

    private static native byte[] nativeSponsorCacheLookup(String key, long nowMs);

    private static native byte[] nativeSponsorCachePutJson(String key, byte[] json, long nowMs);

    private static native void nativeSponsorCachePutEmpty(String key, long nowMs);

    private static native int[] nativeMatchSponsorSegments(
            long positionMs,
            float speed,
            boolean fullMatch,
            long[] startsMs,
            long[] endsMs,
            byte[] isSkipAction
    );

    private static native byte[] nativeParseDeArrow(String videoId, byte[] json);

    private static native byte[] nativeDeArrowCacheLookup(String videoId, long nowMs);

    private static native byte[] nativeDeArrowCachePutJson(String videoId, byte[] json, long nowMs);

    private static native void nativeDeArrowCachePutEmpty(String videoId, long nowMs);

    private static native byte[] nativeParseDislikeData(byte[] json, char decimalSep);

    private static native byte[] nativeRydCacheLookup(String key, long nowMs);

    private static native byte[] nativeRydCachePutJson(String key, byte[] json, char decimalSep, long nowMs);

    private static native void nativeRydCachePutEmpty(String key, long nowMs);

    private static native String nativePrettyCount(long numValue, char decimalSep);

    private static native void nativeClearMediaExtensionsCache();

    private static native byte[] nativePlanDashManifest(byte[] inputPayload);

    private static native byte[] nativeBuildMpdXml(byte[] inputPayload);

    private static native byte[] nativeParseMpdXml(byte[] mpdXml);

    private static native byte[] nativeParseOtfSegments(byte[] responseBytes);

    private static native byte[] nativeParseStoryboardSpec(String spec, int segmentDurationUs, int startSegmentNum);

    private static native byte[] nativeParseRssFeed(byte[] xml);

    private static native byte[] nativeParseVideoStateData(byte[] rawUtf8);

    private static native byte[] nativeParseVideoStateDataBounded(byte[] rawUtf8, int maxEntries);

    private static native byte[] nativeSerializeVideoStateData(byte[] inputPayload);

    private static native void nativeSyncBlockedChannels(byte[] inputPayload);

    private static native byte[] nativeFilterBlockedChannels(byte[] inputPayload);

    private static native byte[] nativeParseBlockedChannelsData(byte[] rawUtf8);

    private static native byte[] nativeSerializeBlockedChannelsData(byte[] inputPayload);
}
