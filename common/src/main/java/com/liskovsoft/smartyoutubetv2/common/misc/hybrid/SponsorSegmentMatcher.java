package com.liskovsoft.smartyoutubetv2.common.misc.hybrid;

import androidx.annotation.Nullable;

import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import com.liskovsoft.smartyoutubetv2.common.prefs.SponsorBlockData;
import com.liskovsoft.smartyoutubetv2.rustcore.RustCoreBridge;

import java.util.ArrayList;
import java.util.List;

/**
 * Matches active SponsorBlock segments against playback position, delegating to Rust when
 * enabled and available, and falling back to the original Java logic otherwise.
 */
public final class SponsorSegmentMatcher {
    private static final int RUST_THRESHOLD = 64;

    public interface ActionLookup {
        int getAction(String category);
    }

    private SponsorSegmentMatcher() {
    }

    @Nullable
    public static List<SponsorSegment> findMatchedSegments(
            long positionMs,
            float speed,
            @Nullable List<SponsorSegment> segments,
            boolean fullMatch,
            SponsorBlockData sponsorBlockData
    ) {
        return findMatchedSegments(positionMs, speed, segments, fullMatch, sponsorBlockData::getAction);
    }

    @Nullable
    public static List<SponsorSegment> findMatchedSegments(
            long positionMs,
            float speed,
            @Nullable List<SponsorSegment> segments,
            boolean fullMatch,
            ActionLookup actionLookup
    ) {
        if (segments == null || segments.isEmpty()) {
            return null;
        }

        // Avoid per-second main-thread array/JNI allocations for typical small segment lists.
        if (segments.size() >= RUST_THRESHOLD
                && ServiceManagerProvider.isRustMediaExtensionsEnabled()
                && RustCoreBridge.isAvailable()) {
            return findMatchedSegmentsRust(positionMs, speed, segments, fullMatch, actionLookup);
        }

        return findMatchedSegmentsJava(positionMs, speed, segments, fullMatch, actionLookup);
    }

    @Nullable
    static List<SponsorSegment> findMatchedSegmentsRust(
            long positionMs,
            float speed,
            List<SponsorSegment> segments,
            boolean fullMatch,
            ActionLookup actionLookup
    ) {
        int size = segments.size();
        long[] startsMs = new long[size];
        long[] endsMs = new long[size];
        byte[] isSkipAction = new byte[size];

        for (int i = 0; i < size; i++) {
            SponsorSegment seg = segments.get(i);
            startsMs[i] = seg.getStartMs();
            endsMs[i] = seg.getEndMs();
            int action = actionLookup.getAction(seg.getCategory());
            isSkipAction[i] = isSkipAction(action) ? (byte) 1 : (byte) 0;
        }

        int[] indices = RustCoreBridge.matchSponsorSegments(positionMs, speed, fullMatch, startsMs, endsMs, isSkipAction);
        if (indices == null) {
            return RustCoreBridge.isAvailable()
                    ? null
                    : findMatchedSegmentsJava(positionMs, speed, segments, fullMatch, actionLookup);
        }
        if (indices.length == 0) {
            return null;
        }

        List<SponsorSegment> matched = new ArrayList<>(indices.length);
        for (int idx : indices) {
            if (idx >= 0 && idx < size) {
                matched.add(segments.get(idx));
            }
        }
        return matched.isEmpty() ? null : matched;
    }

    @Nullable
    static List<SponsorSegment> findMatchedSegmentsJava(
            long positionMs,
            float speed,
            @Nullable List<SponsorSegment> segments,
            boolean fullMatch,
            ActionLookup actionLookup
    ) {
        if (segments == null) {
            return null;
        }

        List<SponsorSegment> foundSegment = null;

        for (SponsorSegment segment : segments) {
            int action = actionLookup.getAction(segment.getCategory());
            boolean isSkip = isSkipAction(action);
            if (foundSegment == null) {
                if (isPositionInsideSegment(positionMs, speed, segment, fullMatch)) {
                    foundSegment = new ArrayList<>();
                    foundSegment.add(segment);

                    // Action grouping aren't supported for dialogs
                    if (!isSkip) {
                        break;
                    }
                }
            } else {
                SponsorSegment lastSegment = foundSegment.get(foundSegment.size() - 1);
                if (isSkip && isPositionInsideSegment(lastSegment.getEndMs() + 3_000, speed, segment, fullMatch)) {
                    foundSegment.add(segment);
                }
            }
        }

        return foundSegment;
    }

    private static boolean isSkipAction(int action) {
        return action == SponsorBlockData.ACTION_SKIP_ONLY || action == SponsorBlockData.ACTION_SKIP_WITH_TOAST;
    }

    private static boolean isPositionInsideSegment(long positionMs, float speed, SponsorSegment segment, boolean fullMatch) {
        if (fullMatch) {
            return positionMs >= segment.getStartMs() && positionMs <= segment.getEndMs();
        } else {
            long windowSizeMs = (long) (2_000 * speed);
            return positionMs >= segment.getStartMs() && positionMs <= Math.min(segment.getStartMs() + windowSizeMs, segment.getEndMs());
        }
    }
}
