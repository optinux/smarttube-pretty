package com.liskovsoft.smartyoutubetv2.rustcore;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.liskovsoft.smartyoutubetv2.rustcore.model.RustBlockedChannel;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustRssItem;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustVideoStateSnapshot;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Host-JVM JNI tests exercising Phase 5 RSS, video-state persistence, and bulk channel filter APIs.
 */
public class RustPhase5BridgeTest {
    private static final String FIXTURES_DIR_PROP = "smarttube.rust.fixtures.dir";

    @Before
    public void setUp() {
        RustCoreBridge.setEnabled(true);
        assertTrue("RustCoreBridge must load host lib: " + RustCoreBridge.getLoadError(), RustCoreBridge.isAvailable());
    }

    @After
    public void tearDown() throws IOException {
        RustCoreBridge.setEnabled(true);
        RustCoreBridge.syncBlockedChannels(RustPersistenceCodec.encodeChannelPairs(Collections.emptyList()));
    }

    private static byte[] readFixture(String name) throws IOException {
        String dir = System.getProperty(FIXTURES_DIR_PROP);
        assertNotNull("Missing " + FIXTURES_DIR_PROP, dir);
        return Files.readAllBytes(new File(dir, name).toPath());
    }

    @Test
    public void rssParserDecodesFixtureAndRejectsInvalidXml() throws IOException {
        List<RustRssItem> items = RustCoreBridge.parseRssFeed(readFixture("rss_feed_typical.xml"));
        assertNotNull(items);
        assertEquals(3, items.size());
        assertEquals("vid001", items.get(0).videoId);
        assertEquals("Rock & Roll \"Live\"", items.get(0).title);
        assertEquals(123_456, items.get(0).viewCount);
        assertEquals(1_662_939_578_000L, items.get(0).publishedDateMs);
        assertEquals(-1, items.get(2).viewCount);
        assertNull(RustCoreBridge.parseRssFeed("<feed><entry>".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    public void videoStateCodecParsesFixtureAndHandlesDisabledFlag() throws IOException {
        byte[] raw = readFixture("video_state_typical.txt");
        RustVideoStateSnapshot snapshot = RustCoreBridge.parseVideoStateData(raw);
        assertNotNull(snapshot);
        assertTrue(snapshot.isHistoryBroken);
        assertEquals(4, snapshot.entries.size());
        assertEquals("vid001", snapshot.entries.get(0).videoId);
        assertNull(snapshot.entries.get(0).channelGroupId);
        assertEquals("dQw4w9WgXcQ", snapshot.entries.get(3).videoId);

        RustCoreBridge.setEnabled(false);
        assertNull(RustCoreBridge.parseVideoStateData(raw));
        assertNull(RustCoreBridge.parseVideoStateData(raw, 10));
        assertNull(RustCoreBridge.parseRssFeed(readFixture("rss_feed_typical.xml")));
    }

    @Test
    public void videoStateCodecBoundedDeduplicatesAndCapsEntries() {
        String raw = "one&sf;10&sf;100&sf;1.0&si;two&sf;20&sf;100&sf;1.0&si;three&sf;30&sf;100&sf;1.0&si;one&sf;40&sf;100&sf;1.0%OB%true";
        RustVideoStateSnapshot snapshot =
                RustCoreBridge.parseVideoStateData(raw.getBytes(StandardCharsets.UTF_8), 2);
        assertNotNull(snapshot);
        assertTrue(snapshot.isHistoryBroken);
        assertEquals(2, snapshot.entries.size());
        assertEquals("three", snapshot.entries.get(0).videoId);
        assertEquals("one", snapshot.entries.get(1).videoId);
        assertEquals(40, snapshot.entries.get(1).positionMs);
    }

    @Test
    public void blockedChannelsParseSerializeSyncAndFilterBatch() throws IOException {
        List<RustBlockedChannel> channels =
                RustCoreBridge.parseBlockedChannelsData(readFixture("blocked_channels_typical.txt"));
        assertNotNull(channels);
        assertEquals(6, channels.size());

        byte[] serialized = RustCoreBridge.serializeBlockedChannelsData(
                RustPersistenceCodec.encodeChannelPairs(channels)
        );
        assertNotNull(serialized);
        assertEquals(
                "null&vi;Dave's Garage%AR%UClegacy&vi;Legacy Channel%AR%UCaaa&vi;News%AR%UCbbb&vi;News%AR%UCdup&vi;Old Name%AR%null&vi;Tech Talk%OB%null",
                new String(serialized, StandardCharsets.UTF_8)
        );

        RustCoreBridge.syncBlockedChannels(RustPersistenceCodec.encodeChannelPairs(channels));
        byte[] mask = RustCoreBridge.filterBlockedChannels(RustPersistenceCodec.encodeChannelPairs(Arrays.asList(
                new RustBlockedChannel("UCaaa", "Renamed"),
                new RustBlockedChannel("UCother", "News"),
                new RustBlockedChannel(null, "Dave's Garage \u00A0 999K"),
                new RustBlockedChannel("UCany", "tech talk \u2022 1M"),
                new RustBlockedChannel(null, null)
        )));
        assertArrayEquals(new byte[]{1, 0, 1, 1, 0}, mask);
    }
}
