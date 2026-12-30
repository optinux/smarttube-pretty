package com.liskovsoft.smartyoutubetv2.rustcore.model;

import androidx.annotation.Nullable;

/**
 * Immutable video state entry decoded by Rust {@code video_state::parse_state_updater_data}.
 */
public final class RustVideoStateEntry {
    public final boolean hasFullVideo;
    public final int id;
    @Nullable
    public final String category;
    @Nullable
    public final String title;
    @Nullable
    public final String videoId;
    @Nullable
    public final String playlistId;
    @Nullable
    public final String channelId;
    @Nullable
    public final String bgImageUrl;
    @Nullable
    public final String cardImageUrl;
    @Nullable
    public final String playlistParams;
    public final int sectionId;
    @Nullable
    public final String reloadPageKey;
    public final int itemType;
    @Nullable
    public final String secondTitle;
    @Nullable
    public final String previewUrl;
    public final float percentWatched;
    @Nullable
    public final String metadataTitle;
    @Nullable
    public final String metadataSecondTitle;
    @Nullable
    public final String badge;
    public final boolean isLive;
    @Nullable
    public final String channelGroupId;
    @Nullable
    public final String searchQuery;
    public final long positionMs;
    public final long durationMs;
    public final float speed;

    public RustVideoStateEntry(
            boolean hasFullVideo,
            int id,
            @Nullable String category,
            @Nullable String title,
            @Nullable String videoId,
            @Nullable String playlistId,
            @Nullable String channelId,
            @Nullable String bgImageUrl,
            @Nullable String cardImageUrl,
            @Nullable String playlistParams,
            int sectionId,
            @Nullable String reloadPageKey,
            int itemType,
            @Nullable String secondTitle,
            @Nullable String previewUrl,
            float percentWatched,
            @Nullable String metadataTitle,
            @Nullable String metadataSecondTitle,
            @Nullable String badge,
            boolean isLive,
            @Nullable String channelGroupId,
            @Nullable String searchQuery,
            long positionMs,
            long durationMs,
            float speed
    ) {
        this.hasFullVideo = hasFullVideo;
        this.id = id;
        this.category = category;
        this.title = title;
        this.videoId = videoId;
        this.playlistId = playlistId;
        this.channelId = channelId;
        this.bgImageUrl = bgImageUrl;
        this.cardImageUrl = cardImageUrl;
        this.playlistParams = playlistParams;
        this.sectionId = sectionId;
        this.reloadPageKey = reloadPageKey;
        this.itemType = itemType;
        this.secondTitle = secondTitle;
        this.previewUrl = previewUrl;
        this.percentWatched = percentWatched;
        this.metadataTitle = metadataTitle;
        this.metadataSecondTitle = metadataSecondTitle;
        this.badge = badge;
        this.isLive = isLive;
        this.channelGroupId = channelGroupId;
        this.searchQuery = searchQuery;
        this.positionMs = positionMs;
        this.durationMs = durationMs;
        this.speed = speed;
    }
}
