package com.liskovsoft.smartyoutubetv2.common.misc.hybrid;

import androidx.annotation.Nullable;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.rustcore.RustCoreBridge;
import com.liskovsoft.smartyoutubetv2.rustcore.RustPersistenceCodec;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustBlockedChannel;

import java.io.IOException;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Strangler Fig adapter for {@code BlockedChannelData} persistence and bulk page filtering in
 * {@code VideoGroup.appendPage(...)}. Single-item lookups stay in Java's O(1) {@code HashSet}.
 */
public final class HybridChannelFilter {
    private static final Charset UTF_8 = Charset.forName("UTF-8");
    private HybridChannelFilter() {
    }

    public static void syncBlockedChannels(@Nullable List<RustBlockedChannel> channels) {
        if (!RustCoreBridge.isAvailable()) {
            return;
        }
        try {
            List<RustBlockedChannel> safe = channels != null ? channels : Collections.emptyList();
            RustCoreBridge.syncBlockedChannels(RustPersistenceCodec.encodeChannelPairs(safe));
        } catch (IOException | RuntimeException ignored) {
        }
    }

    @Nullable
    public static byte[] filterBlockedChannels(@Nullable List<RustBlockedChannel> candidates) {
        if (candidates == null || !RustCoreBridge.isAvailable()) {
            return null;
        }
        try {
            return RustCoreBridge.filterBlockedChannels(RustPersistenceCodec.encodeChannelPairs(candidates));
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    @Nullable
    public static byte[] filterBlockedVideos(@Nullable List<Video> videos) {
        if (videos == null || !RustCoreBridge.isAvailable()) {
            return null;
        }
        List<RustBlockedChannel> candidates = new ArrayList<>(videos.size());
        for (Video video : videos) {
            if (video == null || video.isChapter) {
                candidates.add(new RustBlockedChannel(null, null));
            } else {
                candidates.add(new RustBlockedChannel(video.channelId, video.getAuthor()));
            }
        }
        return filterBlockedChannels(candidates);
    }

    @Nullable
    public static List<RustBlockedChannel> parseBlockedChannelsData(@Nullable String data) {
        if (!RustCoreBridge.isAvailable()) {
            return null;
        }
        if (data == null) {
            return Collections.emptyList();
        }
        return RustCoreBridge.parseBlockedChannelsData(data.getBytes(UTF_8));
    }

    @Nullable
    public static String serializeBlockedChannelsData(@Nullable List<RustBlockedChannel> channels) {
        if (channels == null || !RustCoreBridge.isAvailable()) {
            return null;
        }
        try {
            byte[] encoded = RustCoreBridge.serializeBlockedChannelsData(
                    RustPersistenceCodec.encodeChannelPairs(channels)
            );
            return encoded != null ? new String(encoded, UTF_8) : null;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }
}
