package com.liskovsoft.smartyoutubetv2.rustcore.model;

import androidx.annotation.Nullable;

public final class RustDislikeData {
    @Nullable
    public final String videoId;
    @Nullable
    public final String likeCount;
    @Nullable
    public final String dislikeCount;
    public final long viewCount;

    public RustDislikeData(@Nullable String videoId, @Nullable String likeCount, @Nullable String dislikeCount, long viewCount) {
        this.videoId = videoId;
        this.likeCount = likeCount;
        this.dislikeCount = dislikeCount;
        this.viewCount = viewCount;
    }
}
