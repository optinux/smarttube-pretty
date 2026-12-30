package com.liskovsoft.smartyoutubetv2.common.misc.hybrid;

import androidx.annotation.Nullable;

import com.liskovsoft.mediaserviceinterfaces.data.MediaItemStoryboard;
import com.liskovsoft.smartyoutubetv2.rustcore.RustCoreBridge;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustStoryboard;

/**
 * {@link MediaItemStoryboard} adapter backed by Rust {@code storyboard::parse_storyboard_spec}.
 */
public final class HybridStoryboard implements MediaItemStoryboard {
    private final RustStoryboard mStoryboard;
    private final Size mSize;

    private HybridStoryboard(RustStoryboard storyboard) {
        mStoryboard = storyboard;
        mSize = new Size(storyboard);
    }

    @Nullable
    public static MediaItemStoryboard parse(@Nullable String spec, int segmentDurationUs, int startSegmentNum) {
        if (spec == null || !RustCoreBridge.isAvailable()) {
            return null;
        }
        RustStoryboard parsed = RustCoreBridge.parseStoryboardSpec(spec, segmentDurationUs, startSegmentNum);
        return parsed != null ? new HybridStoryboard(parsed) : null;
    }

    @Override
    public int getGroupDurationMS() {
        return mStoryboard.groupDurationMs;
    }

    @Override
    public MediaItemStoryboard.Size getGroupSize() {
        return mSize;
    }

    @Override
    public String getGroupUrl(int imgNum) {
        return mStoryboard.formatGroupUrl(imgNum);
    }

    private static final class Size implements MediaItemStoryboard.Size {
        private final RustStoryboard mSb;

        Size(RustStoryboard sb) {
            mSb = sb;
        }

        @Override
        public int getDurationEachMS() {
            return mSb.durationEachMs;
        }

        @Override
        public int getStartNum() {
            return mSb.startNum;
        }

        @Override
        public int getWidth() {
            return mSb.width;
        }

        @Override
        public int getHeight() {
            return mSb.height;
        }

        @Override
        public int getRowCount() {
            return mSb.rows;
        }

        @Override
        public int getColCount() {
            return mSb.cols;
        }
    }
}
