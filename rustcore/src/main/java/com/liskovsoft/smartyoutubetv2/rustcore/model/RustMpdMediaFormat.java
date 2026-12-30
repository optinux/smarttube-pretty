package com.liskovsoft.smartyoutubetv2.rustcore.model;

import androidx.annotation.Nullable;

import java.util.List;

/**
 * Immutable DASH media format parsed by Rust {@code mpd_parser::parse_mpd_xml}.
 */
public final class RustMpdMediaFormat {
    @Nullable
    public final String itag;
    @Nullable
    public final String mimeType;
    @Nullable
    public final String bitrate;
    @Nullable
    public final String fps;
    public final int width;
    public final int height;
    @Nullable
    public final String audioSamplingRate;
    @Nullable
    public final String url;
    @Nullable
    public final String clen;
    @Nullable
    public final String index;
    @Nullable
    public final String init;
    @Nullable
    public final String sourceUrl;
    @Nullable
    public final List<String> segmentUrlList;
    @Nullable
    public final List<String> globalSegmentList;

    public RustMpdMediaFormat(
            @Nullable String itag,
            @Nullable String mimeType,
            @Nullable String bitrate,
            @Nullable String fps,
            int width,
            int height,
            @Nullable String audioSamplingRate,
            @Nullable String url,
            @Nullable String clen,
            @Nullable String index,
            @Nullable String init,
            @Nullable String sourceUrl,
            @Nullable List<String> segmentUrlList,
            @Nullable List<String> globalSegmentList
    ) {
        this.itag = itag;
        this.mimeType = mimeType;
        this.bitrate = bitrate;
        this.fps = fps;
        this.width = width;
        this.height = height;
        this.audioSamplingRate = audioSamplingRate;
        this.url = url;
        this.clen = clen;
        this.index = index;
        this.init = init;
        this.sourceUrl = sourceUrl;
        this.segmentUrlList = segmentUrlList;
        this.globalSegmentList = globalSegmentList;
    }
}
