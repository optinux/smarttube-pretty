package com.liskovsoft.smartyoutubetv2.rustcore;

import androidx.annotation.Nullable;

import com.liskovsoft.smartyoutubetv2.rustcore.model.RustCacheResult;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustDeArrowData;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustDislikeData;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustSponsorSegment;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;

/**
 * Decodes big-endian length-prefixed buffers emitted by {@code rust-core/smarttube-core/src/wire.rs}.
 */
public final class RustMediaExtensionsCodec {
    private static final int CACHE_MISS = 0;
    private static final int CACHE_NEGATIVE_HIT = 1;
    private static final int CACHE_HIT = 2;
    private static final Charset UTF_8 = Charset.forName("UTF-8");

    private RustMediaExtensionsCodec() {
    }

    @Nullable
    public static List<RustSponsorSegment> decodeSponsorSegments(@Nullable byte[] raw) {
        if (raw == null || raw.length < 4) {
            return null;
        }
        ByteBuffer buf = ByteBuffer.wrap(raw).order(ByteOrder.BIG_ENDIAN);
        return readSponsorSegments(buf);
    }

    public static RustCacheResult<List<RustSponsorSegment>> decodeSponsorCacheResult(@Nullable byte[] raw) {
        if (raw == null || raw.length < 1) {
            return RustCacheResult.miss();
        }
        ByteBuffer buf = ByteBuffer.wrap(raw).order(ByteOrder.BIG_ENDIAN);
        int status = buf.get() & 0xFF;
        if (status == CACHE_NEGATIVE_HIT) {
            return RustCacheResult.negativeHit();
        }
        if (status != CACHE_HIT) {
            return RustCacheResult.miss();
        }
        List<RustSponsorSegment> segments = readSponsorSegments(buf);
        return segments != null ? RustCacheResult.hit(segments) : RustCacheResult.miss();
    }

    @Nullable
    public static RustDeArrowData decodeDeArrow(@Nullable byte[] raw) {
        if (raw == null || raw.length < 12) {
            return null;
        }
        ByteBuffer buf = ByteBuffer.wrap(raw).order(ByteOrder.BIG_ENDIAN);
        return readDeArrow(buf);
    }

    public static RustCacheResult<RustDeArrowData> decodeDeArrowCacheResult(@Nullable byte[] raw) {
        if (raw == null || raw.length < 1) {
            return RustCacheResult.miss();
        }
        ByteBuffer buf = ByteBuffer.wrap(raw).order(ByteOrder.BIG_ENDIAN);
        int status = buf.get() & 0xFF;
        if (status == CACHE_NEGATIVE_HIT) {
            return RustCacheResult.negativeHit();
        }
        if (status != CACHE_HIT) {
            return RustCacheResult.miss();
        }
        RustDeArrowData data = readDeArrow(buf);
        return data != null ? RustCacheResult.hit(data) : RustCacheResult.miss();
    }

    @Nullable
    public static RustDislikeData decodeDislike(@Nullable byte[] raw) {
        if (raw == null || raw.length < 20) {
            return null;
        }
        ByteBuffer buf = ByteBuffer.wrap(raw).order(ByteOrder.BIG_ENDIAN);
        return readDislike(buf);
    }

    public static RustCacheResult<RustDislikeData> decodeDislikeCacheResult(@Nullable byte[] raw) {
        if (raw == null || raw.length < 1) {
            return RustCacheResult.miss();
        }
        ByteBuffer buf = ByteBuffer.wrap(raw).order(ByteOrder.BIG_ENDIAN);
        int status = buf.get() & 0xFF;
        if (status == CACHE_NEGATIVE_HIT) {
            return RustCacheResult.negativeHit();
        }
        if (status != CACHE_HIT) {
            return RustCacheResult.miss();
        }
        RustDislikeData data = readDislike(buf);
        return data != null ? RustCacheResult.hit(data) : RustCacheResult.miss();
    }

    @Nullable
    private static List<RustSponsorSegment> readSponsorSegments(ByteBuffer buf) {
        if (buf.remaining() < 4) {
            return null;
        }
        int count = buf.getInt();
        if (count <= 0) {
            return null;
        }
        List<RustSponsorSegment> result = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            if (buf.remaining() < 16) {
                return null;
            }
            long startMs = buf.getLong();
            long endMs = buf.getLong();
            StringResult category = readOptStringResult(buf);
            StringResult action = readOptStringResult(buf);
            if (category == null || action == null) {
                return null;
            }
            result.add(new RustSponsorSegment(startMs, endMs, category.value, action.value));
        }
        return result;
    }

    @Nullable
    private static RustDeArrowData readDeArrow(ByteBuffer buf) {
        StringResult videoId = readOptStringResult(buf);
        StringResult title = readOptStringResult(buf);
        StringResult thumbnailUrl = readOptStringResult(buf);
        if (videoId == null || title == null || thumbnailUrl == null) {
            return null;
        }
        return new RustDeArrowData(videoId.value, title.value, thumbnailUrl.value);
    }

    @Nullable
    private static RustDislikeData readDislike(ByteBuffer buf) {
        StringResult videoId = readOptStringResult(buf);
        StringResult likeCount = readOptStringResult(buf);
        StringResult dislikeCount = readOptStringResult(buf);
        if (videoId == null || likeCount == null || dislikeCount == null || buf.remaining() < 8) {
            return null;
        }
        long viewCount = buf.getLong();
        return new RustDislikeData(videoId.value, likeCount.value, dislikeCount.value, viewCount);
    }

    private static final class StringResult {
        @Nullable
        final String value;

        StringResult(@Nullable String value) {
            this.value = value;
        }
    }

    @Nullable
    private static StringResult readOptStringResult(ByteBuffer buf) {
        if (buf.remaining() < 4) {
            return null;
        }
        int len = buf.getInt();
        if (len < 0) {
            return new StringResult(null);
        }
        if (len > buf.remaining()) {
            return null;
        }
        if (len == 0) {
            return new StringResult("");
        }
        String value = new String(buf.array(), buf.arrayOffset() + buf.position(), len, UTF_8);
        buf.position(buf.position() + len);
        return new StringResult(value);
    }
}
