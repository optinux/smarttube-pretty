package com.liskovsoft.smartyoutubetv2.common.misc.hybrid;

import androidx.annotation.Nullable;

import com.liskovsoft.mediaserviceinterfaces.data.MediaFormat;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.mediaserviceinterfaces.data.MediaSubtitle;
import com.liskovsoft.sharedutils.okhttp.OkHttpManager;
import com.liskovsoft.smartyoutubetv2.rustcore.RustCoreBridge;
import com.liskovsoft.smartyoutubetv2.rustcore.RustFormatBuildersCodec;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustOtfSegment;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import okhttp3.Response;

/**
 * Strangler Fig adapter for {@code YouTubeMPDBuilder}: keeps OTF HTTP fetches in Android OkHttp
 * and offloads MPD sorting, filtering, live timeline math, and XML generation to Rust.
 */
public final class HybridMpdBuilder {
    interface OtfByteFetcher {
        @Nullable
        byte[] fetch(String url);
    }

    private final MediaItemFormatInfo mFormatInfo;
    private final OtfByteFetcher mOtfFetcher;
    @Nullable
    private String mLimitVideoCodec;
    @Nullable
    private String mLimitAudioCodec;
    private boolean mOtfFetched;
    @Nullable
    private List<RustOtfSegment> mCachedOtfSegments;

    public HybridMpdBuilder(MediaItemFormatInfo formatInfo) {
        this(formatInfo, HybridMpdBuilder::fetchWithOkHttp);
    }

    HybridMpdBuilder(MediaItemFormatInfo formatInfo, OtfByteFetcher otfFetcher) {
        mFormatInfo = formatInfo;
        mOtfFetcher = otfFetcher;
    }

    public HybridMpdBuilder limitVideoCodec(@Nullable String codec) {
        mLimitVideoCodec = codec;
        return this;
    }

    public HybridMpdBuilder limitAudioCodec(@Nullable String codec) {
        mLimitAudioCodec = codec;
        return this;
    }

    @Nullable
    public byte[] buildBytes() {
        if (mFormatInfo == null || !RustCoreBridge.isAvailable()) {
            return null;
        }
        try {
            byte[] payload = encodeInput();
            return RustCoreBridge.buildMpdXml(payload);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    @Nullable
    public InputStream build() {
        byte[] xml = buildBytes();
        return xml != null ? new ByteArrayInputStream(xml) : null;
    }

    @Nullable
    private List<RustOtfSegment> getOtfSegments(@Nullable String otfInitUrl) {
        if (otfInitUrl == null) {
            return null;
        }
        if (!mOtfFetched) {
            mOtfFetched = true;
            byte[] bytes = mOtfFetcher.fetch(otfInitUrl);
            if (bytes != null) {
                mCachedOtfSegments = RustCoreBridge.parseOtfSegments(bytes);
            }
        }
        return mCachedOtfSegments;
    }

    private byte[] encodeInput() throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(2048);
        DataOutputStream out = new DataOutputStream(baos);

        boolean containsDash = mFormatInfo.containsDashFormats();
        out.writeBoolean(containsDash);
        RustFormatBuildersCodec.writeOptString(out, mFormatInfo.getLengthSeconds());
        out.writeLong(mFormatInfo.getMediaDurationMs());
        out.writeBoolean(mFormatInfo.isLive());
        out.writeInt(mFormatInfo.getSegmentDurationUs());
        out.writeInt(mFormatInfo.getStartSegmentNum());
        out.writeLong(mFormatInfo.getStartSegmentTimeUs());
        RustFormatBuildersCodec.writeOptString(out, mLimitVideoCodec);
        RustFormatBuildersCodec.writeOptString(out, mLimitAudioCodec);

        List<MediaFormat> adaptiveFormats = containsDash ? mFormatInfo.getAdaptiveFormats() : null;
        if (adaptiveFormats == null) {
            out.writeInt(0);
        } else {
            out.writeInt(adaptiveFormats.size());
            for (MediaFormat fmt : adaptiveFormats) {
                RustFormatBuildersCodec.writeOptString(out, fmt != null ? fmt.getUrl() : null);
                RustFormatBuildersCodec.writeOptString(out, fmt != null ? fmt.getMimeType() : null);
                RustFormatBuildersCodec.writeOptString(out, fmt != null ? fmt.getITag() : null);
                RustFormatBuildersCodec.writeOptString(out, fmt != null ? fmt.getBitrate() : null);
                out.writeInt(fmt != null ? fmt.getWidth() : 0);
                out.writeInt(fmt != null ? fmt.getHeight() : 0);
                RustFormatBuildersCodec.writeOptString(out, fmt != null ? fmt.getFps() : null);
                RustFormatBuildersCodec.writeOptString(out, fmt != null ? fmt.getLanguage() : null);
                RustFormatBuildersCodec.writeOptString(out, fmt != null ? fmt.getClen() : null);
                out.writeBoolean(fmt != null && fmt.isDrc());
                out.writeBoolean(fmt != null && fmt.isVb());
                RustFormatBuildersCodec.writeOptString(out, fmt != null ? fmt.getIndex() : null);
                RustFormatBuildersCodec.writeOptString(out, fmt != null ? fmt.getInit() : null);
                RustFormatBuildersCodec.writeOptString(out, fmt != null ? fmt.getSourceUrl() : null);
                out.writeInt(fmt != null ? fmt.getTargetDurationSec() : 0);
                boolean isOtf = fmt != null && fmt.isOtf();
                out.writeBoolean(isOtf);
                String otfInitUrl = fmt != null ? fmt.getOtfInitUrl() : null;
                RustFormatBuildersCodec.writeOptString(out, otfInitUrl);
                RustFormatBuildersCodec.writeOptString(out, fmt != null ? fmt.getOtfTemplateUrl() : null);
                List<RustOtfSegment> otfSegments = isOtf ? getOtfSegments(otfInitUrl) : null;
                if (otfSegments == null) {
                    out.writeInt(-1);
                } else {
                    out.writeInt(otfSegments.size());
                    for (RustOtfSegment seg : otfSegments) {
                        RustFormatBuildersCodec.writeOptString(out, seg.duration);
                        RustFormatBuildersCodec.writeOptString(out, seg.repeatCount);
                    }
                }
                RustFormatBuildersCodec.writeOptStringList(out, fmt != null ? fmt.getSegmentUrlList() : null);
                RustFormatBuildersCodec.writeOptStringList(out, fmt != null ? fmt.getGlobalSegmentList() : null);
            }
        }

        List<MediaSubtitle> subtitles = containsDash ? mFormatInfo.getSubtitles() : null;
        if (subtitles == null) {
            out.writeInt(0);
        } else {
            out.writeInt(subtitles.size());
            for (MediaSubtitle sub : subtitles) {
                RustFormatBuildersCodec.writeOptString(out, sub != null ? sub.getMimeType() : null);
                RustFormatBuildersCodec.writeOptString(out, sub != null ? sub.getCodecs() : null);
                RustFormatBuildersCodec.writeOptString(out, sub != null ? sub.getName() : null);
                RustFormatBuildersCodec.writeOptString(out, sub != null ? sub.getLanguageCode() : null);
                RustFormatBuildersCodec.writeOptString(out, sub != null ? sub.getBaseUrl() : null);
            }
        }

        out.flush();
        return baos.toByteArray();
    }

    @Nullable
    private static byte[] fetchWithOkHttp(String url) {
        try (Response response = OkHttpManager.instance().doGetRequest(url)) {
            if (response != null && response.body() != null) {
                return response.body().bytes();
            }
        } catch (IOException | RuntimeException ignored) {
        }
        return null;
    }
}
