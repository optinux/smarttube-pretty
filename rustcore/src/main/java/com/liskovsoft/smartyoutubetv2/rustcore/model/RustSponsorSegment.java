package com.liskovsoft.smartyoutubetv2.rustcore.model;

import androidx.annotation.Nullable;

public final class RustSponsorSegment {
    public final long startMs;
    public final long endMs;
    @Nullable
    public final String category;
    @Nullable
    public final String action;

    public RustSponsorSegment(long startMs, long endMs, @Nullable String category, @Nullable String action) {
        this.startMs = startMs;
        this.endMs = endMs;
        this.category = category;
        this.action = action;
    }
}
