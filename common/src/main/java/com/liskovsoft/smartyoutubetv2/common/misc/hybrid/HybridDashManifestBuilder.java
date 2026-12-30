package com.liskovsoft.smartyoutubetv2.common.misc.hybrid;

import androidx.annotation.Nullable;

import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.Format;
import com.google.android.exoplayer2.source.dash.manifest.AdaptationSet;
import com.google.android.exoplayer2.source.dash.manifest.DashManifest;
import com.google.android.exoplayer2.source.dash.manifest.Period;
import com.google.android.exoplayer2.source.dash.manifest.RangedUri;
import com.google.android.exoplayer2.source.dash.manifest.Representation;
import com.google.android.exoplayer2.source.dash.manifest.SegmentBase;
import com.google.android.exoplayer2.source.dash.manifest.SegmentBase.SegmentList;
import com.google.android.exoplayer2.source.dash.manifest.SegmentBase.SegmentTemplate;
import com.google.android.exoplayer2.source.dash.manifest.SegmentBase.SegmentTimelineElement;
import com.google.android.exoplayer2.source.dash.manifest.SegmentBase.SingleSegmentBase;
import com.google.android.exoplayer2.source.dash.manifest.UrlTemplate;
import com.liskovsoft.mediaserviceinterfaces.data.MediaFormat;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.mediaserviceinterfaces.data.MediaSubtitle;
import com.liskovsoft.smartyoutubetv2.rustcore.RustCoreBridge;
import com.liskovsoft.smartyoutubetv2.rustcore.RustFormatBuildersCodec;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustDashManifestPlan;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustDashManifestPlan.AdaptationSetPlan;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustDashManifestPlan.RepresentationPlan;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustDashManifestPlan.TimelineEntry;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Strangler Fig adapter for ExoPlayer's {@code DashManifestParser2}: offloads format filtering,
 * sorting/deduplication, MIME/codec resolution, byte-range parsing, and live segment timeline math
 * to Rust, then materializes ExoPlayer manifest objects via public constructors.
 */
public final class HybridDashManifestBuilder {
    private static final long MIN_BUFFER_TIME_MS = 1_500L;

    private HybridDashManifestBuilder() {
    }

    @Nullable
    static RustDashManifestPlan plan(@Nullable MediaItemFormatInfo formatInfo) {
        if (formatInfo == null || !RustCoreBridge.isAvailable()) {
            return null;
        }
        List<MediaFormat> adaptiveFormats = formatInfo.getAdaptiveFormats();
        if (adaptiveFormats == null) {
            return null;
        }
        try {
            byte[] payload = encodePlanInput(formatInfo, adaptiveFormats);
            return RustCoreBridge.planDashManifest(payload);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    @Nullable
    public static DashManifest build(@Nullable MediaItemFormatInfo formatInfo) {
        RustDashManifestPlan plan = plan(formatInfo);
        if (plan == null) {
            return null;
        }
        try {
            List<AdaptationSet> adaptationSets = new ArrayList<>(plan.adaptationSets.size());
            for (AdaptationSetPlan setPlan : plan.adaptationSets) {
                List<Representation> reps = new ArrayList<>(setPlan.representations.size());
                for (RepresentationPlan repPlan : setPlan.representations) {
                    reps.add(buildRepresentation(repPlan));
                }
                adaptationSets.add(new AdaptationSet(
                        setPlan.id,
                        toExoTrackType(setPlan.trackKind),
                        reps,
                        new ArrayList<>(),
                        new ArrayList<>()
                ));
            }
            List<Period> periods = new ArrayList<>(1);
            periods.add(new Period(plan.periodId, 0L, adaptationSets));
            return new DashManifest(
                    C.TIME_UNSET,
                    plan.durationMs,
                    MIN_BUFFER_TIME_MS,
                    false,
                    C.TIME_UNSET,
                    C.TIME_UNSET,
                    C.TIME_UNSET,
                    C.TIME_UNSET,
                    null,
                    null,
                    null,
                    plan.visitorCookie,
                    periods
            );
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static Representation buildRepresentation(RepresentationPlan rep) {
        int roleFlags = rep.isSubtitle ? C.ROLE_FLAG_SUBTITLE : C.ROLE_FLAG_MAIN;
        int selectionFlags = rep.isSubtitle ? 0 : C.SELECTION_FLAG_DEFAULT;
        Format format = buildFormat(rep, roleFlags, selectionFlags);
        SegmentBase segmentBase = buildSegmentBase(rep);
        return Representation.newInstance(
                Representation.REVISION_ID_DEFAULT,
                format,
                rep.baseUrl,
                segmentBase,
                new ArrayList<>()
        );
    }

    private static Format buildFormat(RepresentationPlan rep, int roleFlags, int selectionFlags) {
        if (rep.sampleMime != null) {
            if (rep.trackKind == RustDashManifestPlan.TRACK_TYPE_VIDEO) {
                return Format.createVideoContainerFormat(
                        rep.id,
                        rep.label,
                        rep.containerMime,
                        rep.sampleMime,
                        rep.codecs,
                        null,
                        rep.bandwidth,
                        rep.width,
                        rep.height,
                        rep.frameRate,
                        null,
                        selectionFlags,
                        roleFlags,
                        rep.lastModified
                );
            } else if (rep.trackKind == RustDashManifestPlan.TRACK_TYPE_AUDIO) {
                return Format.createAudioContainerFormat(
                        rep.id,
                        rep.label,
                        rep.containerMime,
                        rep.sampleMime,
                        rep.codecs,
                        null,
                        rep.bandwidth,
                        Format.NO_VALUE,
                        rep.audioSamplingRate,
                        null,
                        selectionFlags,
                        roleFlags,
                        rep.language,
                        rep.isDrc,
                        rep.isVb,
                        rep.lastModified
                );
            } else if (rep.trackKind == RustDashManifestPlan.TRACK_TYPE_TEXT) {
                return Format.createTextContainerFormat(
                        rep.id,
                        rep.label,
                        rep.containerMime,
                        rep.sampleMime,
                        rep.codecs,
                        rep.bandwidth,
                        selectionFlags,
                        roleFlags,
                        rep.language,
                        Format.NO_VALUE
                );
            }
        }
        return Format.createContainerFormat(
                rep.id,
                rep.label,
                rep.containerMime,
                rep.sampleMime,
                rep.codecs,
                rep.bandwidth,
                selectionFlags,
                roleFlags,
                rep.language
        );
    }

    private static SegmentBase buildSegmentBase(RepresentationPlan rep) {
        switch (rep.segmentKind) {
            case RustDashManifestPlan.SEGMENT_SINGLE: {
                RangedUri init = new RangedUri(rep.initSourceUrl, rep.initStart, rep.initLength);
                return new SingleSegmentBase(init, 1_000L, 0L, rep.indexStart, rep.indexLength);
            }
            case RustDashManifestPlan.SEGMENT_LIST: {
                RangedUri init = new RangedUri(rep.initSourceUrl, rep.initStart, rep.initLength);
                List<SegmentTimelineElement> timeline = new ArrayList<>();
                if (rep.timeline != null) {
                    for (TimelineEntry entry : rep.timeline) {
                        timeline.add(new SegmentTimelineElement(entry.startTime, entry.duration));
                    }
                }
                List<RangedUri> segments = new ArrayList<>();
                if (rep.segmentUrls != null) {
                    for (String segUrl : rep.segmentUrls) {
                        segments.add(new RangedUri(segUrl, 0L, C.LENGTH_UNSET));
                    }
                }
                return new SegmentList(init, 1L, 0L, 1L, C.TIME_UNSET, timeline, segments);
            }
            case RustDashManifestPlan.SEGMENT_LIVE_TEMPLATE: {
                RangedUri init = new RangedUri(rep.initSourceUrl, rep.initStart, rep.initLength);
                int count = 1 + rep.segmentCount;
                List<SegmentTimelineElement> timeline = new ArrayList<>(Math.max(count, 0));
                long elapsed = rep.offsetUnits;
                for (int i = 0; i < count; i++) {
                    timeline.add(new SegmentTimelineElement(elapsed, rep.segmentDurationUnits));
                    elapsed += rep.segmentDurationUnits;
                }
                UrlTemplate mediaTemplate = UrlTemplate.compile(rep.mediaTemplateUrl);
                return new SegmentTemplate(
                        init,
                        rep.timescale,
                        rep.offsetUnits,
                        rep.startNumber,
                        C.INDEX_UNSET,
                        rep.segmentDurationUnits,
                        timeline,
                        null,
                        mediaTemplate
                );
            }
            default:
                return new SingleSegmentBase();
        }
    }

    private static int toExoTrackType(int trackKind) {
        switch (trackKind) {
            case RustDashManifestPlan.TRACK_TYPE_AUDIO:
                return C.TRACK_TYPE_AUDIO;
            case RustDashManifestPlan.TRACK_TYPE_VIDEO:
                return C.TRACK_TYPE_VIDEO;
            case RustDashManifestPlan.TRACK_TYPE_TEXT:
                return C.TRACK_TYPE_TEXT;
            default:
                return C.TRACK_TYPE_UNKNOWN;
        }
    }

    private static byte[] encodePlanInput(MediaItemFormatInfo formatInfo, List<MediaFormat> adaptiveFormats) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(2048);
        DataOutputStream out = new DataOutputStream(baos);

        RustFormatBuildersCodec.writeOptString(out, formatInfo.getVideoId());
        RustFormatBuildersCodec.writeOptString(out, formatInfo.getLengthSeconds());
        RustFormatBuildersCodec.writeOptString(out, formatInfo.getVisitorCookie());
        out.writeBoolean(formatInfo.isLive());
        out.writeInt(formatInfo.getSegmentDurationUs());
        out.writeInt(formatInfo.getStartSegmentNum());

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
            RustFormatBuildersCodec.writeOptString(out, fmt != null ? fmt.getQualityLabel() : null);
            out.writeBoolean(fmt != null && fmt.isDrc());
            out.writeBoolean(fmt != null && fmt.isVb());
            RustFormatBuildersCodec.writeOptString(out, fmt != null ? fmt.getLmt() : null);
            RustFormatBuildersCodec.writeOptString(out, fmt != null ? fmt.getIndex() : null);
            RustFormatBuildersCodec.writeOptString(out, fmt != null ? fmt.getInit() : null);
            RustFormatBuildersCodec.writeOptString(out, fmt != null ? fmt.getSourceUrl() : null);
            out.writeInt(fmt != null ? fmt.getTargetDurationSec() : 0);
            RustFormatBuildersCodec.writeOptStringList(out, fmt != null ? fmt.getSegmentUrlList() : null);
            RustFormatBuildersCodec.writeOptStringList(out, fmt != null ? fmt.getGlobalSegmentList() : null);
        }

        List<MediaSubtitle> subtitles = formatInfo.getSubtitles();
        if (subtitles == null) {
            out.writeInt(0);
        } else {
            out.writeInt(subtitles.size());
            for (MediaSubtitle sub : subtitles) {
                RustFormatBuildersCodec.writeOptString(out, sub != null ? sub.getVssId() : null);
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
}
