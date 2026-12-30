package com.liskovsoft.smartyoutubetv2.rustcore;

import androidx.annotation.Nullable;

import com.liskovsoft.smartyoutubetv2.rustcore.model.RustDashManifestPlan;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustDashManifestPlan.AdaptationSetPlan;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustDashManifestPlan.RepresentationPlan;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustDashManifestPlan.TimelineEntry;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustMpdMediaFormat;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustOtfSegment;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustStoryboard;

import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;

/**
 * Encodes/decodes big-endian wire buffers for Phase 4 Rust format builders and parsers.
 */
public final class RustFormatBuildersCodec {
    private static final int MAX_LIST_ITEMS = 50_000;
    private static final Charset UTF_8 = Charset.forName("UTF-8");

    private RustFormatBuildersCodec() {
    }

    public static void writeOptString(DataOutputStream out, @Nullable String value) throws IOException {
        if (value == null) {
            out.writeInt(-1);
        } else {
            byte[] bytes = value.getBytes(UTF_8);
            out.writeInt(bytes.length);
            if (bytes.length > 0) {
                out.write(bytes);
            }
        }
    }

    public static void writeOptStringList(DataOutputStream out, @Nullable List<String> values) throws IOException {
        if (values == null) {
            out.writeInt(-1);
        } else {
            out.writeInt(values.size());
            for (String item : values) {
                writeOptString(out, item);
            }
        }
    }

    @Nullable
    static RustDashManifestPlan decodeDashManifestPlan(@Nullable byte[] raw) {
        if (raw == null || raw.length < 20) {
            return null;
        }
        ByteBuffer buf = ByteBuffer.wrap(raw).order(ByteOrder.BIG_ENDIAN);
        long durationMs = buf.getLong();
        StringResult cookie = readOptStringResult(buf);
        StringResult periodId = readOptStringResult(buf);
        if (cookie == null || periodId == null || buf.remaining() < 4) {
            return null;
        }
        int setCount = buf.getInt();
        if (setCount < 0 || setCount > MAX_LIST_ITEMS) {
            return null;
        }
        List<AdaptationSetPlan> sets = new ArrayList<>(setCount);
        for (int i = 0; i < setCount; i++) {
            if (buf.remaining() < 9) {
                return null;
            }
            int setId = buf.getInt();
            int setTrackKind = buf.get() & 0xFF;
            int repCount = buf.getInt();
            if (repCount < 0 || repCount > MAX_LIST_ITEMS) {
                return null;
            }
            List<RepresentationPlan> reps = new ArrayList<>(repCount);
            for (int j = 0; j < repCount; j++) {
                RepresentationPlan rep = readRepresentation(buf);
                if (rep == null) {
                    return null;
                }
                reps.add(rep);
            }
            sets.add(new AdaptationSetPlan(setId, setTrackKind, reps));
        }
        return new RustDashManifestPlan(durationMs, cookie.value, periodId.value, sets);
    }

    @Nullable
    private static RepresentationPlan readRepresentation(ByteBuffer buf) {
        StringResult id = readOptStringResult(buf);
        StringResult label = readOptStringResult(buf);
        StringResult containerMime = readOptStringResult(buf);
        StringResult sampleMime = readOptStringResult(buf);
        StringResult codecs = readOptStringResult(buf);
        if (id == null || label == null || containerMime == null || sampleMime == null || codecs == null) {
            return null;
        }
        if (buf.remaining() < 1 + 4 + 4 + 4 + 4 + 4) {
            return null;
        }
        int trackKind = buf.get() & 0xFF;
        int bandwidth = buf.getInt();
        int width = buf.getInt();
        int height = buf.getInt();
        float frameRate = buf.getFloat();
        int audioSamplingRate = buf.getInt();
        StringResult language = readOptStringResult(buf);
        if (language == null || buf.remaining() < 1 + 1 + 8) {
            return null;
        }
        boolean isDrc = buf.get() != 0;
        boolean isVb = buf.get() != 0;
        long lastModified = buf.getLong();
        StringResult baseUrl = readOptStringResult(buf);
        if (baseUrl == null || buf.remaining() < 2) {
            return null;
        }
        boolean isSubtitle = buf.get() != 0;
        int segmentKind = buf.get() & 0xFF;

        String initSourceUrl = null;
        long initStart = 0;
        long initLength = -1;
        long indexStart = 0;
        long indexLength = 0;
        List<TimelineEntry> timeline = null;
        List<String> segmentUrls = null;
        long timescale = 1;
        long offsetUnits = 0;
        long startNumber = 1;
        long segmentDurationUnits = 0;
        int segmentCount = 0;
        String mediaTemplateUrl = null;

        if (segmentKind == RustDashManifestPlan.SEGMENT_SINGLE) {
            StringResult src = readOptStringResult(buf);
            if (src == null || buf.remaining() < 32) {
                return null;
            }
            initSourceUrl = src.value;
            initStart = buf.getLong();
            initLength = buf.getLong();
            indexStart = buf.getLong();
            indexLength = buf.getLong();
        } else if (segmentKind == RustDashManifestPlan.SEGMENT_LIST) {
            StringResult src = readOptStringResult(buf);
            if (src == null || buf.remaining() < 20) {
                return null;
            }
            initSourceUrl = src.value;
            initStart = buf.getLong();
            initLength = buf.getLong();
            int timelineCount = buf.getInt();
            if (timelineCount < 0 || timelineCount > MAX_LIST_ITEMS || buf.remaining() < timelineCount * 16L) {
                return null;
            }
            timeline = new ArrayList<>(timelineCount);
            for (int k = 0; k < timelineCount; k++) {
                timeline.add(new TimelineEntry(buf.getLong(), buf.getLong()));
            }
            if (buf.remaining() < 4) {
                return null;
            }
            int urlCount = buf.getInt();
            if (urlCount < 0 || urlCount > MAX_LIST_ITEMS) {
                return null;
            }
            segmentUrls = new ArrayList<>(urlCount);
            for (int k = 0; k < urlCount; k++) {
                StringResult u = readOptStringResult(buf);
                if (u == null) {
                    return null;
                }
                segmentUrls.add(u.value != null ? u.value : "");
            }
        } else if (segmentKind == RustDashManifestPlan.SEGMENT_LIVE_TEMPLATE) {
            StringResult src = readOptStringResult(buf);
            if (src == null || buf.remaining() < 8 + 8 + 8 + 8 + 8 + 8 + 4) {
                return null;
            }
            initSourceUrl = src.value;
            initStart = buf.getLong();
            initLength = buf.getLong();
            timescale = buf.getLong();
            offsetUnits = buf.getLong();
            startNumber = buf.getLong();
            segmentDurationUnits = buf.getLong();
            segmentCount = buf.getInt();
            StringResult tpl = readOptStringResult(buf);
            if (tpl == null) {
                return null;
            }
            mediaTemplateUrl = tpl.value;
        } else if (segmentKind != RustDashManifestPlan.SEGMENT_EMPTY) {
            return null;
        }

        return new RepresentationPlan(
                id.value,
                label.value,
                containerMime.value,
                sampleMime.value,
                codecs.value,
                trackKind,
                bandwidth,
                width,
                height,
                frameRate,
                audioSamplingRate,
                language.value,
                isDrc,
                isVb,
                lastModified,
                baseUrl.value,
                isSubtitle,
                segmentKind,
                initSourceUrl,
                initStart,
                initLength,
                indexStart,
                indexLength,
                timeline,
                segmentUrls,
                timescale,
                offsetUnits,
                startNumber,
                segmentDurationUnits,
                segmentCount,
                mediaTemplateUrl
        );
    }

    @Nullable
    static List<RustMpdMediaFormat> decodeMpdFormats(@Nullable byte[] raw) {
        if (raw == null || raw.length < 4) {
            return null;
        }
        ByteBuffer buf = ByteBuffer.wrap(raw).order(ByteOrder.BIG_ENDIAN);
        int count = buf.getInt();
        if (count < 0 || count > MAX_LIST_ITEMS) {
            return null;
        }
        List<RustMpdMediaFormat> result = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            StringResult itag = readOptStringResult(buf);
            StringResult mimeType = readOptStringResult(buf);
            StringResult bitrate = readOptStringResult(buf);
            StringResult fps = readOptStringResult(buf);
            if (itag == null || mimeType == null || bitrate == null || fps == null || buf.remaining() < 8) {
                return null;
            }
            int width = buf.getInt();
            int height = buf.getInt();
            StringResult audioRate = readOptStringResult(buf);
            StringResult url = readOptStringResult(buf);
            StringResult clen = readOptStringResult(buf);
            StringResult index = readOptStringResult(buf);
            StringResult init = readOptStringResult(buf);
            StringResult sourceUrl = readOptStringResult(buf);
            StringListResult segUrls = readOptStringListResult(buf);
            StringListResult globalSegs = readOptStringListResult(buf);
            if (audioRate == null || url == null || clen == null || index == null
                    || init == null || sourceUrl == null || segUrls == null || globalSegs == null) {
                return null;
            }
            result.add(new RustMpdMediaFormat(
                    itag.value,
                    mimeType.value,
                    bitrate.value,
                    fps.value,
                    width,
                    height,
                    audioRate.value,
                    url.value,
                    clen.value,
                    index.value,
                    init.value,
                    sourceUrl.value,
                    segUrls.value,
                    globalSegs.value
            ));
        }
        return result;
    }

    @Nullable
    static List<RustOtfSegment> decodeOtfSegments(@Nullable byte[] raw) {
        if (raw == null || raw.length < 4) {
            return null;
        }
        ByteBuffer buf = ByteBuffer.wrap(raw).order(ByteOrder.BIG_ENDIAN);
        int count = buf.getInt();
        if (count < 0 || count > MAX_LIST_ITEMS) {
            return null;
        }
        List<RustOtfSegment> result = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            StringResult duration = readOptStringResult(buf);
            StringResult repeatCount = readOptStringResult(buf);
            if (duration == null || repeatCount == null) {
                return null;
            }
            result.add(new RustOtfSegment(
                    duration.value != null ? duration.value : "0",
                    repeatCount.value != null ? repeatCount.value : "0"
            ));
        }
        return result;
    }

    @Nullable
    static RustStoryboard decodeStoryboard(@Nullable byte[] raw) {
        if (raw == null || raw.length < 28) {
            return null;
        }
        ByteBuffer buf = ByteBuffer.wrap(raw).order(ByteOrder.BIG_ENDIAN);
        int width = buf.getInt();
        int height = buf.getInt();
        int cols = buf.getInt();
        int rows = buf.getInt();
        int durationEachMs = buf.getInt();
        int startNum = buf.getInt();
        int groupDurationMs = buf.getInt();
        StringResult urlTemplate = readOptStringResult(buf);
        StringResult signature = readOptStringResult(buf);
        if (urlTemplate == null || urlTemplate.value == null || signature == null) {
            return null;
        }
        return new RustStoryboard(
                width,
                height,
                cols,
                rows,
                durationEachMs,
                startNum,
                groupDurationMs,
                urlTemplate.value,
                signature.value
        );
    }

    private static final class StringResult {
        @Nullable
        final String value;

        StringResult(@Nullable String value) {
            this.value = value;
        }
    }

    private static final class StringListResult {
        @Nullable
        final List<String> value;

        StringListResult(@Nullable List<String> value) {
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

    @Nullable
    private static StringListResult readOptStringListResult(ByteBuffer buf) {
        if (buf.remaining() < 4) {
            return null;
        }
        int count = buf.getInt();
        if (count < 0) {
            return new StringListResult(null);
        }
        if (count > MAX_LIST_ITEMS || count > buf.remaining() / 4) {
            return null;
        }
        List<String> items = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            StringResult item = readOptStringResult(buf);
            if (item == null) {
                return null;
            }
            items.add(item.value != null ? item.value : "");
        }
        return new StringListResult(items);
    }
}
