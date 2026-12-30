package com.liskovsoft.smartyoutubetv2.rustcore;

import com.liskovsoft.smartyoutubetv2.rustcore.model.RustCacheResult;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustDeArrowData;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustDislikeData;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustSponsorSegment;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class RustMediaExtensionsBridgeTest {
    private static byte[] readFixture(String name) throws IOException {
        String dir = System.getProperty("smarttube.rust.fixtures.dir");
        File file = new File(dir != null ? dir : "../rust-core/fixtures", name);
        return Files.readAllBytes(file.toPath());
    }

    @Before
    public void setUp() {
        RustCoreBridge.setEnabled(true);
        assertTrue("Expected native library to load: " + RustCoreBridge.getLoadError(),
                RustCoreBridge.isAvailable());
        RustCoreBridge.clearMediaExtensionsCache();
    }

    @After
    public void tearDown() {
        RustCoreBridge.setEnabled(true);
        RustCoreBridge.clearMediaExtensionsCache();
    }

    @Test
    public void sponsorBlockParseAndCacheWorkEndToEnd() throws Exception {
        byte[] typical = readFixture("sponsorblock_typical.json");
        List<RustSponsorSegment> segments = RustCoreBridge.parseSponsorSegments(typical);
        assertNotNull(segments);
        assertEquals(9, segments.size());
        assertEquals("sponsor", segments.get(0).category);
        assertEquals("skip", segments.get(0).action);
        assertEquals((long) (12.345f * 1_000), segments.get(0).startMs);
        assertEquals((long) (45.678f * 1_000), segments.get(0).endMs);
        assertEquals("music_offtopic", segments.get(5).category);
        assertEquals("mute", segments.get(5).action);

        assertNull(RustCoreBridge.parseSponsorSegments(readFixture("sponsorblock_edge_cases.json")));

        List<RustSponsorSegment> sparse = RustCoreBridge.parseSponsorSegments(readFixture("sponsorblock_sparse.json"));
        assertNotNull(sparse);
        assertEquals(2, sparse.size());
        assertNull(sparse.get(0).action);
        assertEquals("intro", sparse.get(1).category);

        assertEquals(RustCacheResult.Status.MISS, RustCoreBridge.sponsorCacheLookup("k1", 100).status);
        assertNotNull(RustCoreBridge.sponsorCachePutJson("k1", typical, 100));
        RustCacheResult<List<RustSponsorSegment>> hit = RustCoreBridge.sponsorCacheLookup("k1", 1_000);
        assertEquals(RustCacheResult.Status.HIT, hit.status);
        assertNotNull(hit.value);
        assertEquals(9, hit.value.size());

        // Expire positive TTL (15 min)
        assertEquals(RustCacheResult.Status.MISS, RustCoreBridge.sponsorCacheLookup("k1", 100 + 15 * 60 * 1_000L).status);

        // Negative cache (5 min TTL)
        RustCoreBridge.sponsorCachePutEmpty("k_empty", 200);
        assertEquals(RustCacheResult.Status.NEGATIVE_HIT, RustCoreBridge.sponsorCacheLookup("k_empty", 300).status);
        assertEquals(RustCacheResult.Status.MISS, RustCoreBridge.sponsorCacheLookup("k_empty", 200 + 5 * 60 * 1_000L).status);

        RustCoreBridge.sponsorCachePutJson("k2", typical, 100);
        RustCoreBridge.clearMediaExtensionsCache();
        assertEquals(RustCacheResult.Status.MISS, RustCoreBridge.sponsorCacheLookup("k2", 101).status);
    }

    @Test
    public void matchSponsorSegmentsHandlesChainingSpeedAndDialogBreak() {
        long[] starts = {10_000, 12_000, 32_000, 34_000, 50_000, 52_000};
        long[] ends = {30_000, 20_000, 40_000, 45_000, 60_000, 62_000};
        byte[] skip = {1, 1, 1, 0, 0, 1};

        assertArrayEquals(new int[]{0, 2}, RustCoreBridge.matchSponsorSegments(11_000, 1.0f, false, starts, ends, skip));
        assertArrayEquals(new int[]{1}, RustCoreBridge.matchSponsorSegments(13_000, 1.0f, false, starts, ends, skip));
        assertArrayEquals(new int[]{0, 2}, RustCoreBridge.matchSponsorSegments(13_000, 2.0f, false, starts, ends, skip));
        assertArrayEquals(new int[]{0, 2}, RustCoreBridge.matchSponsorSegments(25_000, 1.0f, true, starts, ends, skip));
        assertArrayEquals(new int[]{3}, RustCoreBridge.matchSponsorSegments(41_000, 1.0f, true, starts, ends, skip));
        assertArrayEquals(new int[]{4}, RustCoreBridge.matchSponsorSegments(52_500, 1.0f, true, starts, ends, skip));
        assertNull(RustCoreBridge.matchSponsorSegments(99_000, 1.0f, true, starts, ends, skip));
    }

    @Test
    public void deArrowParseAndCacheWorkEndToEnd() throws Exception {
        byte[] typical = readFixture("dearrow_typical.json");
        RustDeArrowData dto = RustCoreBridge.parseDeArrow("vid1", typical);
        assertNotNull(dto);
        assertEquals("vid1", dto.videoId);
        assertEquals("How To Fix Bugs", dto.title);
        assertEquals("https://dearrow-thumb.ajay.app/api/v1/getThumbnail?videoID=vid1&time=12.5", dto.thumbnailUrl);

        RustDeArrowData edge = RustCoreBridge.parseDeArrow("edge1", readFixture("dearrow_edge_cases.json"));
        assertNotNull(edge);
        assertNull(edge.title);
        assertEquals("https://dearrow-thumb.ajay.app/api/v1/getThumbnail?videoID=edge1&time=42.0", edge.thumbnailUrl);

        RustDeArrowData nullTs = RustCoreBridge.parseDeArrow("nullts", readFixture("dearrow_null_timestamp.json"));
        assertNotNull(nullTs);
        assertEquals("Clean Title Without Flag", nullTs.title);
        assertEquals("https://dearrow-thumb.ajay.app/api/v1/getThumbnail?videoID=nullts&time=null", nullTs.thumbnailUrl);

        assertEquals(RustCacheResult.Status.MISS, RustCoreBridge.deArrowCacheLookup("vid1", 10).status);
        assertNotNull(RustCoreBridge.deArrowCachePutJson("vid1", typical, 10));
        RustCacheResult<RustDeArrowData> hit = RustCoreBridge.deArrowCacheLookup("vid1", 100);
        assertEquals(RustCacheResult.Status.HIT, hit.status);
        assertNotNull(hit.value);
        assertEquals("How To Fix Bugs", hit.value.title);
    }

    @Test
    public void rydParsePrettyCountAndCacheWorkEndToEnd() throws Exception {
        byte[] typical = readFixture("ryd_typical.json");
        RustDislikeData dto = RustCoreBridge.parseDislikeData(typical, '.');
        assertNotNull(dto);
        assertEquals("0e3GPea1Tyg", dto.videoId);
        assertEquals("1.2M", dto.likeCount);
        assertEquals("45.7K", dto.dislikeCount);
        assertEquals(9_876_543_210L, dto.viewCount);

        RustDislikeData edge = RustCoreBridge.parseDislikeData(readFixture("ryd_edge_cases.json"), '.');
        assertNotNull(edge);
        assertNull(edge.likeCount);
        assertNull(edge.dislikeCount);
        assertEquals(0L, edge.viewCount);

        assertEquals("1,2M", RustCoreBridge.prettyCount(1_234_567L, ','));
        assertEquals("1.2M", RustCoreBridge.prettyCount(1_234_567L, '.'));

        assertEquals(RustCacheResult.Status.MISS, RustCoreBridge.rydCacheLookup("vid1|.", 10).status);
        assertNotNull(RustCoreBridge.rydCachePutJson("vid1|.", typical, '.', 10));
        RustCacheResult<RustDislikeData> hit = RustCoreBridge.rydCacheLookup("vid1|.", 100);
        assertEquals(RustCacheResult.Status.HIT, hit.status);
        assertNotNull(hit.value);
        assertEquals("1.2M", hit.value.likeCount);

        RustCoreBridge.setEnabled(false);
        assertEquals(RustCacheResult.Status.MISS, RustCoreBridge.rydCacheLookup("vid1|.", 101).status);
        assertNull(RustCoreBridge.parseDislikeData(typical, '.'));
        assertNull(RustCoreBridge.prettyCount(1_000, '.'));
        assertNull(RustCoreBridge.parseDeArrow("vid1", readFixture("dearrow_typical.json")));
        assertNull(RustCoreBridge.parseSponsorSegments(readFixture("sponsorblock_typical.json")));
    }
}
