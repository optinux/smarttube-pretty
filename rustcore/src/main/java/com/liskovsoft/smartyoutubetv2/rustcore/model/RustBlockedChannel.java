package com.liskovsoft.smartyoutubetv2.rustcore.model;

import androidx.annotation.Nullable;

/**
 * Immutable blocked channel entry used by Rust {@code channel_filter}.
 */
public final class RustBlockedChannel {
    @Nullable
    public final String channelId;
    @Nullable
    public final String channelName;

    public RustBlockedChannel(@Nullable String channelId, @Nullable String channelName) {
        this.channelId = channelId;
        this.channelName = channelName;
    }
}
