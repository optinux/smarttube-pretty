package com.liskovsoft.smartyoutubetv2.rustcore;

import androidx.annotation.Nullable;

import com.liskovsoft.smartyoutubetv2.rustcore.model.RustBlockedChannel;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustRssItem;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustVideoStateEntry;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustVideoStateSnapshot;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;

/**
 * Encodes/decodes big-endian wire buffers for Phase 5 RSS, video state, and channel filter modules.
 */
public final class RustPersistenceCodec {
    private static final int MAX_ITEMS = 50_000;
    private static final Charset UTF_8 = Charset.forName("UTF-8");

    private RustPersistenceCodec() {
    }

    public static byte[] encodeChannelPairs(List<RustBlockedChannel> pairs) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(8 + pairs.size() * 32);
        DataOutputStream out = new DataOutputStream(baos);
        out.writeInt(pairs.size());
        for (RustBlockedChannel ch : pairs) {
            RustFormatBuildersCodec.writeOptString(out, ch != null ? ch.channelId : null);
            RustFormatBuildersCodec.writeOptString(out, ch != null ? ch.channelName : null);
        }
        out.flush();
        return baos.toByteArray();
    }

    @Nullable
    static List<RustRssItem> decodeRssItems(@Nullable byte[] raw) {
        if (raw == null || raw.length < 4) {
            return null;
        }
        ByteBuffer buf = ByteBuffer.wrap(raw).order(ByteOrder.BIG_ENDIAN);
        int count = buf.getInt();
        if (count < 0 || count > MAX_ITEMS) {
            return null;
        }
        List<RustRssItem> items = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            StringResult videoId = readOptStringResult(buf);
            StringResult channelId = readOptStringResult(buf);
            StringResult title = readOptStringResult(buf);
            StringResult author = readOptStringResult(buf);
            StringResult description = readOptStringResult(buf);
            StringResult cardImageUrl = readOptStringResult(buf);
            if (videoId == null || channelId == null || title == null
                    || author == null || description == null || cardImageUrl == null
                    || buf.remaining() < 20) {
                return null;
            }
            long publishedMs = buf.getLong();
            long updatedMs = buf.getLong();
            int viewCount = buf.getInt();
            items.add(new RustRssItem(
                    videoId.value,
                    channelId.value,
                    title.value,
                    author.value,
                    description.value,
                    cardImageUrl.value,
                    publishedMs,
                    updatedMs,
                    viewCount
            ));
        }
        return items;
    }

    @Nullable
    static RustVideoStateSnapshot decodeVideoStateSnapshot(@Nullable byte[] raw) {
        if (raw == null || raw.length < 5) {
            return null;
        }
        ByteBuffer buf = ByteBuffer.wrap(raw).order(ByteOrder.BIG_ENDIAN);
        boolean isHistoryBroken = buf.get() != 0;
        int count = buf.getInt();
        if (count < 0 || count > MAX_ITEMS) {
            return null;
        }
        List<RustVideoStateEntry> entries = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            if (buf.remaining() < 5) {
                return null;
            }
            boolean hasFullVideo = buf.get() != 0;
            int id = buf.getInt();
            StringResult category = readOptStringResult(buf);
            StringResult title = readOptStringResult(buf);
            StringResult videoId = readOptStringResult(buf);
            StringResult playlistId = readOptStringResult(buf);
            StringResult channelId = readOptStringResult(buf);
            StringResult bgImageUrl = readOptStringResult(buf);
            StringResult cardImageUrl = readOptStringResult(buf);
            StringResult playlistParams = readOptStringResult(buf);
            if (category == null || title == null || videoId == null || playlistId == null
                    || channelId == null || bgImageUrl == null || cardImageUrl == null
                    || playlistParams == null || buf.remaining() < 4) {
                return null;
            }
            int sectionId = buf.getInt();
            StringResult reloadPageKey = readOptStringResult(buf);
            if (reloadPageKey == null || buf.remaining() < 4) {
                return null;
            }
            int itemType = buf.getInt();
            StringResult secondTitle = readOptStringResult(buf);
            StringResult previewUrl = readOptStringResult(buf);
            if (secondTitle == null || previewUrl == null || buf.remaining() < 4) {
                return null;
            }
            float percentWatched = buf.getFloat();
            StringResult metadataTitle = readOptStringResult(buf);
            StringResult metadataSecondTitle = readOptStringResult(buf);
            StringResult badge = readOptStringResult(buf);
            if (metadataTitle == null || metadataSecondTitle == null || badge == null || buf.remaining() < 1) {
                return null;
            }
            boolean isLive = buf.get() != 0;
            StringResult channelGroupId = readOptStringResult(buf);
            StringResult searchQuery = readOptStringResult(buf);
            if (channelGroupId == null || searchQuery == null || buf.remaining() < 20) {
                return null;
            }
            long positionMs = buf.getLong();
            long durationMs = buf.getLong();
            float speed = buf.getFloat();
            entries.add(new RustVideoStateEntry(
                    hasFullVideo,
                    id,
                    category.value,
                    title.value,
                    videoId.value,
                    playlistId.value,
                    channelId.value,
                    bgImageUrl.value,
                    cardImageUrl.value,
                    playlistParams.value,
                    sectionId,
                    reloadPageKey.value,
                    itemType,
                    secondTitle.value,
                    previewUrl.value,
                    percentWatched,
                    metadataTitle.value,
                    metadataSecondTitle.value,
                    badge.value,
                    isLive,
                    channelGroupId.value,
                    searchQuery.value,
                    positionMs,
                    durationMs,
                    speed
            ));
        }
        return new RustVideoStateSnapshot(isHistoryBroken, entries);
    }

    @Nullable
    static List<RustBlockedChannel> decodeBlockedChannels(@Nullable byte[] raw) {
        if (raw == null || raw.length < 4) {
            return null;
        }
        ByteBuffer buf = ByteBuffer.wrap(raw).order(ByteOrder.BIG_ENDIAN);
        int count = buf.getInt();
        if (count < 0 || count > MAX_ITEMS) {
            return null;
        }
        List<RustBlockedChannel> result = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            StringResult id = readOptStringResult(buf);
            StringResult name = readOptStringResult(buf);
            if (id == null || name == null) {
                return null;
            }
            result.add(new RustBlockedChannel(id.value, name.value));
        }
        return result;
    }

    private static final class StringResult {
        @Nullable
        final String value;

        StringResult(@Nullable String value) {
            this.value = value;
        }
    }

    @Nullable
    private static StringResult readOptStringResult(ByteBuffer buf) {
        if (buf.remaining() < 4) {
            return null;
        }
        int len = buf.getInt();
        if (len < 0) {
            return new StringResult(null);
        }
        if (len > buf.remaining()) {
            return null;
        }
        if (len == 0) {
            return new StringResult("");
        }
        String value = new String(buf.array(), buf.arrayOffset() + buf.position(), len, UTF_8);
        buf.position(buf.position() + len);
        return new StringResult(value);
    }
}
