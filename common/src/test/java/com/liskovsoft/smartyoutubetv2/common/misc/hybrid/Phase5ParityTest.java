package com.liskovsoft.smartyoutubetv2.common.misc.hybrid;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.sharedutils.helpers.DateHelper;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.mylogger.TestNoopLogger;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
import com.liskovsoft.smartyoutubetv2.rustcore.RustCoreBridge;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustBlockedChannel;
import com.liskovsoft.youtubeapi.service.data.YouTubeMediaItem;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Pure JUnit 4 golden-fixture parity tests for Phase 5 (VideoStateService serialization,
 * BlockedChannelData persistence & bulk filtering, and RSS Atom feed parsing).
 */
public class Phase5ParityTest {
    private static final String FIXTURES_DIR_PROP = "smarttube.rust.fixtures.dir";

    @Before
    public void setUp() throws Exception {
        TestNoopLogger.install();
        RustCoreBridge.setEnabled(true);
        ServiceManagerProvider.setRustPersistenceEnabled(true);
        ServiceManagerProvider.setRustChannelFilterEnabled(true);
        assertTrue("Host Rust lib must load: " + RustCoreBridge.getLoadError(), RustCoreBridge.isAvailable());
    }

    @After
    public void tearDown() throws Exception {
        HybridChannelFilter.syncBlockedChannels(Collections.emptyList());
        ServiceManagerProvider.setRustPersistenceEnabled(true);
        ServiceManagerProvider.setRustChannelFilterEnabled(true);
        RustCoreBridge.setEnabled(true);
        TestNoopLogger.restore();
    }

    private static byte[] readFixtureBytes(String name) throws IOException {
        String dir = System.getProperty(FIXTURES_DIR_PROP);
        assertNotNull("Missing " + FIXTURES_DIR_PROP, dir);
        return Files.readAllBytes(new File(dir, name).toPath());
    }

    private static String readFixtureString(String name) throws IOException {
        return new String(readFixtureBytes(name), StandardCharsets.UTF_8);
    }

    private static String serializeJavaStates(List<VideoStateService.State> states, boolean isHistoryBroken) {
        StringBuilder sb = new StringBuilder();
        for (VideoStateService.State state : states) {
            if (sb.length() != 0) {
                sb.append("&si;");
            }
            sb.append(state);
        }
        String data = sb.toString();
        return isHistoryBroken ? Helpers.mergeData(data.isEmpty() ? " " : data, true) : data;
    }

    @Test
    public void videoStateCodecMatchesJavaStateAndVideoSerializationByteForByte() throws IOException {
        String raw = readFixtureString("video_state_typical.txt");

        // Java reference decode
        String[] outer = Helpers.splitData(raw);
        String statesBlob = Helpers.parseStr(outer, 0);
        boolean javaBroken = Helpers.parseBoolean(outer, 1);
        List<VideoStateService.State> javaStates = new ArrayList<>();
        if (statesBlob != null) {
            for (String spec : Helpers.split(statesBlob, "&si;")) {
                VideoStateService.State st = VideoStateService.State.from(spec);
                if (st != null) {
                    javaStates.add(st);
                }
            }
        }

        // Rust decode
        HybridVideoStateCodec.DecodedVideoStates decoded = HybridVideoStateCodec.decodeStateUpdaterData(raw);
        assertNotNull(decoded);
        assertEquals(javaBroken, decoded.isHistoryBroken);
        assertEquals(javaStates.size(), decoded.states.size());

        for (int i = 0; i < javaStates.size(); i++) {
            VideoStateService.State js = javaStates.get(i);
            VideoStateService.State rs = decoded.states.get(i);
            assertEquals("pos[" + i + "]", js.positionMs, rs.positionMs);
            assertEquals("dur[" + i + "]", js.durationMs, rs.durationMs);
            assertEquals("speed[" + i + "]", js.speed, rs.speed, 0f);
            assertEquals("video.toString[" + i + "]", js.video.toString(), rs.video.toString());
            assertEquals("state.toString[" + i + "]", js.toString(), rs.toString());
        }

        // Byte-for-byte serialization parity
        assertEquals(
                serializeJavaStates(javaStates, true),
                HybridVideoStateCodec.encodeStateUpdaterData(decoded.states, true)
        );
        assertEquals(
                serializeJavaStates(javaStates, false),
                HybridVideoStateCodec.encodeStateUpdaterData(decoded.states, false)
        );
        assertEquals(
                serializeJavaStates(Collections.emptyList(), false),
                HybridVideoStateCodec.encodeStateUpdaterData(Collections.emptyList(), false)
        );
        assertEquals(
                serializeJavaStates(Collections.emptyList(), true),
                HybridVideoStateCodec.encodeStateUpdaterData(Collections.emptyList(), true)
        );
    }

    @Test
    public void boundedVideoStateDecodeMatchesJavaLruMapAndPreservesMix() {
        Video video = new Video();
        video.videoId = "one";
        Video mix = new Video();
        mix.videoId = "one";
        mix.badge = "Mix";
        mix.playlistId = "RDxxx";
        Video two = new Video();
        two.videoId = "two";

        String data = Helpers.merge("&si;",
                new VideoStateService.State(video, 10, 100),
                new VideoStateService.State(mix, 20, 100),
                new VideoStateService.State(two, 30, 100),
                new VideoStateService.State(video, 40, 100));
        String raw = Helpers.mergeData(data, true);

        HybridVideoStateCodec.DecodedVideoStates decoded =
                HybridVideoStateCodec.decodeStateUpdaterData(raw, 301);
        assertNotNull(decoded);
        assertTrue(decoded.isHistoryBroken);
        assertEquals(3, decoded.states.size());
        assertTrue(decoded.states.get(0).video.isMix());
        assertEquals("two", decoded.states.get(1).video.videoId);
        assertFalse(decoded.states.get(2).video.isMix());
        assertEquals(40, decoded.states.get(2).positionMs);

        // Capacity cap evicts eldest entries in recency order
        StringBuilder overflow = new StringBuilder();
        for (int i = 0; i < 350; i++) {
            Video v = new Video();
            v.videoId = "video" + i;
            if (overflow.length() > 0) {
                overflow.append("&si;");
            }
            overflow.append(new VideoStateService.State(v, i, 1000));
        }
        HybridVideoStateCodec.DecodedVideoStates capped =
                HybridVideoStateCodec.decodeStateUpdaterData(overflow.toString(), 301);
        assertNotNull(capped);
        assertFalse(capped.isHistoryBroken);
        assertEquals(301, capped.states.size());
        assertEquals(49, capped.states.get(0).positionMs);
        assertEquals(349, capped.states.get(300).positionMs);
    }

    private static String normalizeNameJava(String name) {
        if (name == null) return null;
        String result = name.split("\u00A0|\u2022", 2)[0].trim();
        return result.isEmpty() ? name.trim() : result;
    }

    private static boolean matchesJava(String[] existing, String id, String name) {
        if (id != null && existing[0] != null) {
            return id.equals(existing[0]);
        }
        return name != null && name.equalsIgnoreCase(existing[1]);
    }

    @Test
    public void blockedChannelsPersistenceAndBulkFilterMatchBlockedChannelDataRules() throws IOException {
        String raw = readFixtureString("blocked_channels_typical.txt");

        // Java reference parse mirroring BlockedChannelData.restoreState()
        String[] split = Helpers.splitData(raw);
        TreeSet<String[]> javaSet = new TreeSet<>((a, b) -> {
            int cmp = Helpers.compareToIgnoreCase(a[1], b[1]);
            return cmp != 0 ? cmp : String.valueOf(a[0]).compareTo(String.valueOf(b[0]));
        });
        for (String[] ch : Helpers.parseList(split, 0, s -> {
            String[] p = Helpers.splitObj(s);
            if (p == null || p.length != 2) return null;
            return new String[]{Helpers.parseStr(p[0]), normalizeNameJava(Helpers.parseStr(p[1]))};
        })) {
            javaSet.removeIf(e -> matchesJava(e, ch[0], ch[1]));
            javaSet.add(ch);
        }
        Map<String, String> legacy = Helpers.parseMap(split, 1, Helpers::parseStr, Helpers::parseStr);
        for (Map.Entry<String, String> entry : legacy.entrySet()) {
            String[] ch = new String[]{entry.getKey(), normalizeNameJava(entry.getValue())};
            boolean exists = false;
            for (String[] e : javaSet) {
                if (matchesJava(e, ch[0], ch[1])) {
                    exists = true;
                    break;
                }
            }
            if (!exists) {
                javaSet.add(ch);
            }
        }

        List<RustBlockedChannel> rustChannels = HybridChannelFilter.parseBlockedChannelsData(raw);
        assertNotNull(rustChannels);
        assertEquals(javaSet.size(), rustChannels.size());
        int idx = 0;
        for (String[] j : javaSet) {
            assertEquals("id[" + idx + "]", j[0], rustChannels.get(idx).channelId);
            assertEquals("name[" + idx + "]", j[1], rustChannels.get(idx).channelName);
            idx++;
        }

        // Byte-for-byte persistence format parity including empty list (" %OB%null")
        List<String> mergedItems = new ArrayList<>();
        for (String[] j : javaSet) {
            mergedItems.add(Helpers.mergeObj(j[0], j[1]));
        }
        assertEquals(
                Helpers.mergeData(mergedItems, null),
                HybridChannelFilter.serializeBlockedChannelsData(rustChannels)
        );
        assertEquals(
                Helpers.mergeData(Collections.emptyList(), null),
                HybridChannelFilter.serializeBlockedChannelsData(Collections.emptyList())
        );

        // Mirror all 5 BlockedChannelDataTest cases in one bulk JNI filter call
        HybridChannelFilter.syncBlockedChannels(Arrays.asList(
                new RustBlockedChannel("UCaaa", "News"),
                new RustBlockedChannel("UCbbb", "News"),
                new RustBlockedChannel(null, "Home Channel"),
                new RustBlockedChannel(null, "Dave's Garage \u00A0 840K \u00A0 2mo ago"),
                new RustBlockedChannel(null, "Tech Talk \u2022 12K \u2022 1d ago")
        ));
        byte[] mask = HybridChannelFilter.filterBlockedChannels(Arrays.asList(
                new RustBlockedChannel("UCaaa", "News"),
                new RustBlockedChannel("UCbbb", "News"),
                new RustBlockedChannel("UCccc", "News"),
                new RustBlockedChannel("UCaaa", "News Daily"),
                new RustBlockedChannel(null, "home channel"),
                new RustBlockedChannel("UCx", "HOME CHANNEL"),
                new RustBlockedChannel(null, "Dave's Garage \u00A0 841K \u00A0 3mo ago"),
                new RustBlockedChannel(null, "Dave's Workshop"),
                new RustBlockedChannel(null, "Tech Talk \u2022 99K \u2022 5d ago"),
                new RustBlockedChannel(null, null)
        ));
        assertArrayEquals(new byte[]{1, 1, 0, 1, 1, 1, 1, 0, 1, 0}, mask);
    }

    @Test
    public void rssParserMatchesExpectedFieldsAndDateHelperTimestamps() throws IOException {
        List<MediaItem> items = HybridRssParser.parse(
                readFixtureBytes("rss_feed_typical.xml"),
                (author, views, date) -> (author != null ? author : "") + " • " + views + " • " + date
        );
        assertNotNull(items);
        assertEquals(3, items.size());

        YouTubeMediaItem e0 = (YouTubeMediaItem) items.get(0);
        assertEquals("vid001", e0.getVideoId());
        assertEquals("UCchannel1", e0.getChannelId());
        assertEquals("Rock & Roll \"Live\"", e0.getTitle());
        assertEquals("Test Channel", e0.getAuthor());
        assertEquals("Line 1 & Line 2", e0.getDescription());
        assertEquals("https://i.ytimg.com/vi/vid001/hqdefault.jpg", e0.getCardImageUrl());
        assertEquals(DateHelper.toUnixTimeMs("2022-09-11T23:39:38+00:00"), e0.getPublishedDate());
        assertEquals(DateHelper.toUnixTimeMs("2022-09-12T01:15:00+00:00"), e0.getUpdatedDate());
        assertEquals(123_456, e0.getViewCount());
        assertNotNull(e0.getSecondTitle());

        YouTubeMediaItem e1 = (YouTubeMediaItem) items.get(1);
        assertEquals(
                OffsetDateTime.parse("2024-02-29T12:30:00+02:00").toInstant().toEpochMilli(),
                e1.getPublishedDate()
        );
        assertEquals(
                OffsetDateTime.parse("2024-03-01T00:00:00-05:00").toInstant().toEpochMilli(),
                e1.getUpdatedDate()
        );
        assertEquals("", e1.getDescription());
        assertEquals(0, e1.getViewCount());

        YouTubeMediaItem e2 = (YouTubeMediaItem) items.get(2);
        assertEquals(DateHelper.toUnixTimeMs("2023-01-15"), e2.getPublishedDate());
        assertEquals(
                OffsetDateTime.parse("2023-01-16T08:00:00Z").toInstant().toEpochMilli(),
                e2.getUpdatedDate()
        );
        assertEquals(-1, e2.getViewCount());
    }

    @Test
    public void featureFlagToggleBehavior() {
        boolean mediaBefore = ServiceManagerProvider.isRustMediaExtensionsEnabled();
        boolean dashBefore = ServiceManagerProvider.isRustDashManifestEnabled();

        ServiceManagerProvider.setRustPersistenceEnabled(false);
        ServiceManagerProvider.setRustChannelFilterEnabled(false);
        assertFalse(ServiceManagerProvider.isRustPersistenceEnabled());
        assertFalse(ServiceManagerProvider.isRustChannelFilterEnabled());
        assertEquals(mediaBefore, ServiceManagerProvider.isRustMediaExtensionsEnabled());
        assertEquals(dashBefore, ServiceManagerProvider.isRustDashManifestEnabled());

        ServiceManagerProvider.setRustPersistenceEnabled(true);
        ServiceManagerProvider.setRustChannelFilterEnabled(true);
        assertTrue(ServiceManagerProvider.isRustPersistenceEnabled());
        assertTrue(ServiceManagerProvider.isRustChannelFilterEnabled());
    }
}
