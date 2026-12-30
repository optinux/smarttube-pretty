package com.liskovsoft.smartyoutubetv2.common.misc.hybrid;

import androidx.annotation.Nullable;

import com.liskovsoft.googlecommon.common.helpers.ServiceHelper;
import com.liskovsoft.googlecommon.common.helpers.YouTubeHelper;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.sharedutils.helpers.DateHelper;
import com.liskovsoft.smartyoutubetv2.rustcore.RustCoreBridge;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustRssItem;
import com.liskovsoft.youtubeapi.service.data.YouTubeMediaItem;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Strangler Fig adapter for {@code YouTubeRssParser}: parses YouTube Atom RSS XML bytes/streams
 * in Rust and builds {@link YouTubeMediaItem} instances with formatted subtitle metadata.
 */
public final class HybridRssParser {
    private static final int READ_BUFFER_SIZE = 4096;

    interface SecondTitleFormatter {
        CharSequence format(String author, String views, String publishedDate);
    }

    private HybridRssParser() {
    }

    @Nullable
    public static List<MediaItem> parse(@Nullable byte[] xmlBytes) {
        return parse(xmlBytes, YouTubeHelper::createInfo);
    }

    @Nullable
    static List<MediaItem> parse(@Nullable byte[] xmlBytes, SecondTitleFormatter formatter) {
        if (xmlBytes == null || !RustCoreBridge.isAvailable()) {
            return null;
        }
        List<RustRssItem> parsed = RustCoreBridge.parseRssFeed(xmlBytes);
        if (parsed == null) {
            return null;
        }
        List<MediaItem> items = new ArrayList<>(parsed.size());
        for (RustRssItem entry : parsed) {
            YouTubeMediaItem item = new YouTubeMediaItem();
            item.setVideoId(entry.videoId);
            item.setChannelId(entry.channelId);
            item.setTitle(entry.title);
            item.setAuthor(entry.author);
            item.setDescription(entry.description);
            item.setCardImageUrl(entry.cardImageUrl);
            item.setPublishedDate(entry.publishedDateMs);
            item.setUpdatedDate(entry.updatedDateMs);
            item.setViewCount(entry.viewCount);
            item.setSecondTitle(formatter.format(
                    item.getAuthor(),
                    ServiceHelper.prettyCount(item.getViewCount()),
                    DateHelper.toShortDate(item.getPublishedDate(), true, true, false)
            ));
            items.add(item);
        }
        return items;
    }

    @Nullable
    public static List<MediaItem> parse(@Nullable InputStream stream) {
        if (stream == null || !RustCoreBridge.isAvailable()) {
            return null;
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream(4096);
            byte[] buf = new byte[READ_BUFFER_SIZE];
            int read;
            while ((read = stream.read(buf)) != -1) {
                out.write(buf, 0, read);
            }
            return parse(out.toByteArray());
        } catch (IOException e) {
            return null;
        }
    }
}
