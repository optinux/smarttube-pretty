package com.liskovsoft.smartyoutubetv2.rustcore.model;

import androidx.annotation.Nullable;

/**
 * Immutable RSS video entry parsed by Rust {@code rss_parser::parse_rss_feed}.
 */
public final class RustRssItem {
    @Nullable
    public final String videoId;
    @Nullable
    public final String channelId;
    @Nullable
    public final String title;
    @Nullable
    public final String author;
    @Nullable
    public final String description;
    @Nullable
    public final String cardImageUrl;
    public final long publishedDateMs;
    public final long updatedDateMs;
    public final int viewCount;

    public RustRssItem(
            @Nullable String videoId,
            @Nullable String channelId,
            @Nullable String title,
            @Nullable String author,
            @Nullable String description,
            @Nullable String cardImageUrl,
            long publishedDateMs,
            long updatedDateMs,
            int viewCount
    ) {
        this.videoId = videoId;
        this.channelId = channelId;
        this.title = title;
        this.author = author;
        this.description = description;
        this.cardImageUrl = cardImageUrl;
        this.publishedDateMs = publishedDateMs;
        this.updatedDateMs = updatedDateMs;
        this.viewCount = viewCount;
    }
}
