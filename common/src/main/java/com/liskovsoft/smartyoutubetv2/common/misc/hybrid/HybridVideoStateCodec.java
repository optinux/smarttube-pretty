package com.liskovsoft.smartyoutubetv2.common.misc.hybrid;

import androidx.annotation.Nullable;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
import com.liskovsoft.smartyoutubetv2.rustcore.RustCoreBridge;
import com.liskovsoft.smartyoutubetv2.rustcore.RustFormatBuildersCodec;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustVideoStateEntry;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustVideoStateSnapshot;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;

/**
 * Strangler Fig adapter offloading {@code VideoStateService} persistence parsing and serialization
 * to Rust while keeping exact wire compatibility with {@code %OB%}, {@code &si;}, {@code &sf;},
 * and {@code &vi;} delimiters.
 */
public final class HybridVideoStateCodec {
    private static final Charset UTF_8 = Charset.forName("UTF-8");
    public static final class DecodedVideoStates {
        public final boolean isHistoryBroken;
        public final List<VideoStateService.State> states;

        DecodedVideoStates(boolean isHistoryBroken, List<VideoStateService.State> states) {
            this.isHistoryBroken = isHistoryBroken;
            this.states = states;
        }
    }

    private HybridVideoStateCodec() {
    }

    @Nullable
    public static DecodedVideoStates decodeStateUpdaterData(@Nullable String data) {
        return decodeStateUpdaterData(data, 0);
    }

    @Nullable
    public static DecodedVideoStates decodeStateUpdaterData(@Nullable String data, int maxEntries) {
        if (!RustCoreBridge.isAvailable()) {
            return null;
        }
        if (data == null) {
            return new DecodedVideoStates(false, new ArrayList<>());
        }
        RustVideoStateSnapshot snapshot =
                RustCoreBridge.parseVideoStateData(data.getBytes(UTF_8), maxEntries);
        if (snapshot == null) {
            return null;
        }
        List<VideoStateService.State> states = new ArrayList<>(snapshot.entries.size());
        for (RustVideoStateEntry entry : snapshot.entries) {
            Video video;
            if (entry.hasFullVideo) {
                video = Video.fromDeserialized(
                        entry.id,
                        entry.category,
                        entry.title,
                        entry.videoId,
                        entry.playlistId,
                        entry.channelId,
                        entry.bgImageUrl,
                        entry.cardImageUrl,
                        entry.playlistParams,
                        entry.sectionId,
                        entry.reloadPageKey,
                        entry.itemType,
                        entry.secondTitle,
                        entry.previewUrl,
                        entry.percentWatched,
                        entry.metadataTitle,
                        entry.metadataSecondTitle,
                        entry.badge,
                        entry.isLive,
                        entry.channelGroupId,
                        entry.searchQuery
                );
            } else {
                video = new Video();
                video.videoId = entry.videoId;
                video.percentWatched = entry.percentWatched;
            }
            states.add(new VideoStateService.State(video, entry.positionMs, entry.durationMs, entry.speed));
        }
        return new DecodedVideoStates(snapshot.isHistoryBroken, states);
    }

    @Nullable
    public static String encodeStateUpdaterData(@Nullable List<VideoStateService.State> states, boolean isHistoryBroken) {
        if (states == null || !RustCoreBridge.isAvailable()) {
            return null;
        }
        try {
            // Snapshot once so concurrent CopyOnWriteArrayList writes cannot mismatch count vs records.
            VideoStateService.State[] snapshot = states.toArray(new VideoStateService.State[0]);
            ByteArrayOutputStream baos = new ByteArrayOutputStream(32 + snapshot.length * 192);
            DataOutputStream out = new DataOutputStream(baos);
            out.writeBoolean(isHistoryBroken);
            out.writeInt(snapshot.length);
            for (VideoStateService.State state : snapshot) {
                Video v = state != null ? state.video : null;
                boolean hasVideo = v != null;
                out.writeBoolean(hasVideo);
                if (hasVideo) {
                    out.writeInt(v.id);
                    RustFormatBuildersCodec.writeOptString(out, v.category);
                    RustFormatBuildersCodec.writeOptString(out, v.title);
                    RustFormatBuildersCodec.writeOptString(out, v.videoId);
                    RustFormatBuildersCodec.writeOptString(out, v.playlistId);
                    RustFormatBuildersCodec.writeOptString(out, v.channelId);
                    RustFormatBuildersCodec.writeOptString(out, v.bgImageUrl);
                    RustFormatBuildersCodec.writeOptString(out, v.cardImageUrl);
                    RustFormatBuildersCodec.writeOptString(out, v.playlistParams);
                    out.writeInt(v.sectionId);
                    RustFormatBuildersCodec.writeOptString(out, v.getReloadPageKey());
                    out.writeInt(v.itemType);
                    RustFormatBuildersCodec.writeOptString(out, v.secondTitle != null ? v.secondTitle.toString() : null);
                    RustFormatBuildersCodec.writeOptString(out, v.previewUrl);
                    out.writeFloat(v.percentWatched);
                    RustFormatBuildersCodec.writeOptString(out, v.getRawMetadataTitle());
                    CharSequence metaSecond = v.getRawMetadataSecondTitle();
                    RustFormatBuildersCodec.writeOptString(out, metaSecond != null ? metaSecond.toString() : null);
                    RustFormatBuildersCodec.writeOptString(out, v.badge);
                    out.writeBoolean(v.isLive);
                    RustFormatBuildersCodec.writeOptString(out, v.channelGroupId);
                    RustFormatBuildersCodec.writeOptString(out, v.searchQuery);
                }
                out.writeLong(state != null ? state.positionMs : 0L);
                out.writeLong(state != null ? state.durationMs : 0L);
                out.writeFloat(state != null ? state.speed : 0f);
            }
            out.flush();
            byte[] encoded = RustCoreBridge.serializeVideoStateData(baos.toByteArray());
            return encoded != null ? new String(encoded, UTF_8) : null;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }
}
