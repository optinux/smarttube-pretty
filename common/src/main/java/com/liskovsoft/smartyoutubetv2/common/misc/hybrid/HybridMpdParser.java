package com.liskovsoft.smartyoutubetv2.common.misc.hybrid;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.liskovsoft.mediaserviceinterfaces.data.MediaFormat;
import com.liskovsoft.smartyoutubetv2.rustcore.RustCoreBridge;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustMpdMediaFormat;
import com.liskovsoft.youtubeapi.formatbuilders.utils.ITagUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Strangler Fig adapter for {@code YouTubeMPDParser}: parses DASH MPD XML bytes/streams in Rust
 * and exposes immutable {@link MediaFormat} instances matching {@code YouTubeMediaFormat}.
 */
public final class HybridMpdParser {
    private static final int READ_BUFFER_SIZE = 4096;

    private HybridMpdParser() {
    }

    @Nullable
    public static List<MediaFormat> parse(@Nullable byte[] mpdXml) {
        if (mpdXml == null || !RustCoreBridge.isAvailable()) {
            return null;
        }
        List<RustMpdMediaFormat> parsed = RustCoreBridge.parseMpdXml(mpdXml);
        if (parsed == null) {
            return null;
        }
        List<MediaFormat> result = new ArrayList<>(parsed.size());
        for (RustMpdMediaFormat fmt : parsed) {
            result.add(new ParsedMediaFormatAdapter(fmt));
        }
        return result;
    }

    @Nullable
    public static List<MediaFormat> parse(@Nullable InputStream stream) {
        if (stream == null || !RustCoreBridge.isAvailable()) {
            return null;
        }
        try {
            return parse(readAllBytes(stream));
        } catch (IOException e) {
            return null;
        }
    }

    private static byte[] readAllBytes(InputStream stream) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(2048);
        byte[] buf = new byte[READ_BUFFER_SIZE];
        int read;
        while ((read = stream.read(buf)) != -1) {
            out.write(buf, 0, read);
        }
        return out.toByteArray();
    }

    private static final class ParsedMediaFormatAdapter implements MediaFormat {
        private final RustMpdMediaFormat mData;

        ParsedMediaFormatAdapter(RustMpdMediaFormat data) {
            mData = data;
        }

        @Override
        public int getFormatType() {
            return FORMAT_TYPE_DASH;
        }

        @Override
        public String getUrl() {
            return mData.url;
        }

        @Override
        public String getMimeType() {
            return mData.mimeType;
        }

        @Override
        public String getITag() {
            return mData.itag;
        }

        @Override
        public boolean isDrc() {
            return false;
        }

        @Override
        public boolean isVb() {
            return false;
        }

        @Override
        public String getClen() {
            return mData.clen;
        }

        @Override
        public String getBitrate() {
            return mData.bitrate;
        }

        @Override
        public String getProjectionType() {
            return null;
        }

        @Override
        public String getXtags() {
            return null;
        }

        @Override
        public String getAudioTrackId() {
            return null;
        }

        @Override
        public int getWidth() {
            return mData.width;
        }

        @Override
        public int getHeight() {
            return mData.height;
        }

        @Override
        public String getIndex() {
            return mData.index;
        }

        @Override
        public String getInit() {
            return mData.init;
        }

        @Override
        public String getFps() {
            return mData.fps;
        }

        @Override
        public String getLmt() {
            return null;
        }

        @Override
        public String getQualityLabel() {
            return null;
        }

        @Override
        public String getFormat() {
            return null;
        }

        @Override
        public boolean isOtf() {
            return false;
        }

        @Override
        public String getOtfInitUrl() {
            return null;
        }

        @Override
        public String getOtfTemplateUrl() {
            return null;
        }

        @Override
        public String getLanguage() {
            return null;
        }

        @Override
        public int getTargetDurationSec() {
            return 0;
        }

        @Override
        public int getMaxDvrDurationSec() {
            return 0;
        }

        @Override
        public int getApproxDurationMs() {
            return 0;
        }

        @Override
        public String getQuality() {
            return null;
        }

        @Override
        public String getSignature() {
            return null;
        }

        @Override
        public String getAudioSamplingRate() {
            return mData.audioSamplingRate;
        }

        @Override
        public String getSourceUrl() {
            return mData.sourceUrl;
        }

        @Override
        public List<String> getSegmentUrlList() {
            return mData.segmentUrlList != null ? Collections.unmodifiableList(mData.segmentUrlList) : null;
        }

        @Override
        public List<String> getGlobalSegmentList() {
            return mData.globalSegmentList != null ? Collections.unmodifiableList(mData.globalSegmentList) : null;
        }

        @Override
        public int compareTo(@NonNull MediaFormat other) {
            return ITagUtils.compare(getITag(), other.getITag());
        }
    }
}
