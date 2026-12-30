package com.liskovsoft.smartyoutubetv2.rustcore.model;

import androidx.annotation.Nullable;

public final class RustDeArrowData {
    @Nullable
    public final String videoId;
    @Nullable
    public final String title;
    @Nullable
    public final String thumbnailUrl;

    public RustDeArrowData(@Nullable String videoId, @Nullable String title, @Nullable String thumbnailUrl) {
        this.videoId = videoId;
        this.title = title;
        this.thumbnailUrl = thumbnailUrl;
    }
}
