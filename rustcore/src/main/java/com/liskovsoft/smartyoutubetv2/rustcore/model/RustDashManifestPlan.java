package com.liskovsoft.smartyoutubetv2.rustcore.model;

import androidx.annotation.Nullable;

import java.util.List;

/**
 * Immutable plan produced by Rust {@code dash_manifest::plan_dash_manifest}, mirroring
 * ExoPlayer's {@code DashManifestParser2} output structure without Android dependencies.
 */
public final class RustDashManifestPlan {
    public static final int TRACK_TYPE_UNKNOWN = 0;
    public static final int TRACK_TYPE_AUDIO = 1;
    public static final int TRACK_TYPE_VIDEO = 2;
    public static final int TRACK_TYPE_TEXT = 3;

    public static final int SEGMENT_EMPTY = 0;
    public static final int SEGMENT_SINGLE = 1;
    public static final int SEGMENT_LIST = 2;
    public static final int SEGMENT_LIVE_TEMPLATE = 3;

    public final long durationMs;
    @Nullable
    public final String visitorCookie;
    @Nullable
    public final String periodId;
    public final List<AdaptationSetPlan> adaptationSets;

    public RustDashManifestPlan(
            long durationMs,
            @Nullable String visitorCookie,
            @Nullable String periodId,
            List<AdaptationSetPlan> adaptationSets
    ) {
        this.durationMs = durationMs;
        this.visitorCookie = visitorCookie;
        this.periodId = periodId;
        this.adaptationSets = adaptationSets;
    }

    public static final class AdaptationSetPlan {
        public final int id;
        public final int trackKind;
        public final List<RepresentationPlan> representations;

        public AdaptationSetPlan(int id, int trackKind, List<RepresentationPlan> representations) {
            this.id = id;
            this.trackKind = trackKind;
            this.representations = representations;
        }
    }

    public static final class TimelineEntry {
        public final long startTime;
        public final long duration;

        public TimelineEntry(long startTime, long duration) {
            this.startTime = startTime;
            this.duration = duration;
        }
    }

    public static final class RepresentationPlan {
        @Nullable
        public final String id;
        @Nullable
        public final String label;
        @Nullable
        public final String containerMime;
        @Nullable
        public final String sampleMime;
        @Nullable
        public final String codecs;
        public final int trackKind;
        public final int bandwidth;
        public final int width;
        public final int height;
        public final float frameRate;
        public final int audioSamplingRate;
        @Nullable
        public final String language;
        public final boolean isDrc;
        public final boolean isVb;
        public final long lastModified;
        @Nullable
        public final String baseUrl;
        public final boolean isSubtitle;
        public final int segmentKind;
        @Nullable
        public final String initSourceUrl;
        public final long initStart;
        public final long initLength;
        public final long indexStart;
        public final long indexLength;
        @Nullable
        public final List<TimelineEntry> timeline;
        @Nullable
        public final List<String> segmentUrls;
        public final long timescale;
        public final long offsetUnits;
        public final long startNumber;
        public final long segmentDurationUnits;
        public final int segmentCount;
        @Nullable
        public final String mediaTemplateUrl;

        public RepresentationPlan(
                @Nullable String id,
                @Nullable String label,
                @Nullable String containerMime,
                @Nullable String sampleMime,
                @Nullable String codecs,
                int trackKind,
                int bandwidth,
                int width,
                int height,
                float frameRate,
                int audioSamplingRate,
                @Nullable String language,
                boolean isDrc,
                boolean isVb,
                long lastModified,
                @Nullable String baseUrl,
                boolean isSubtitle,
                int segmentKind,
                @Nullable String initSourceUrl,
                long initStart,
                long initLength,
                long indexStart,
                long indexLength,
                @Nullable List<TimelineEntry> timeline,
                @Nullable List<String> segmentUrls,
                long timescale,
                long offsetUnits,
                long startNumber,
                long segmentDurationUnits,
                int segmentCount,
                @Nullable String mediaTemplateUrl
        ) {
            this.id = id;
            this.label = label;
            this.containerMime = containerMime;
            this.sampleMime = sampleMime;
            this.codecs = codecs;
            this.trackKind = trackKind;
            this.bandwidth = bandwidth;
            this.width = width;
            this.height = height;
            this.frameRate = frameRate;
            this.audioSamplingRate = audioSamplingRate;
            this.language = language;
            this.isDrc = isDrc;
            this.isVb = isVb;
            this.lastModified = lastModified;
            this.baseUrl = baseUrl;
            this.isSubtitle = isSubtitle;
            this.segmentKind = segmentKind;
            this.initSourceUrl = initSourceUrl;
            this.initStart = initStart;
            this.initLength = initLength;
            this.indexStart = indexStart;
            this.indexLength = indexLength;
            this.timeline = timeline;
            this.segmentUrls = segmentUrls;
            this.timescale = timescale;
            this.offsetUnits = offsetUnits;
            this.startNumber = startNumber;
            this.segmentDurationUnits = segmentDurationUnits;
            this.segmentCount = segmentCount;
            this.mediaTemplateUrl = mediaTemplateUrl;
        }
    }
}
