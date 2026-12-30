package com.liskovsoft.smartyoutubetv2.common.misc.hybrid;

import com.google.gson.Gson;
import com.jayway.jsonpath.Configuration;
import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.ParseContext;
import com.jayway.jsonpath.spi.json.GsonJsonProvider;
import com.jayway.jsonpath.spi.mapper.GsonMappingProvider;
import com.liskovsoft.googlecommon.common.converters.jsonpath.typeadapter.JsonPathTypeAdapter;
import com.liskovsoft.googlecommon.common.helpers.ServiceHelper;
import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import com.liskovsoft.sharedutils.mylogger.TestNoopLogger;
import com.liskovsoft.smartyoutubetv2.common.prefs.SponsorBlockData;
import com.liskovsoft.smartyoutubetv2.rustcore.RustCoreBridge;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustDeArrowData;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustDislikeData;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustSponsorSegment;
import com.liskovsoft.youtubeapi.block.data.SegmentList;
import com.liskovsoft.youtubeapi.service.data.YouTubeSponsorSegment;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.DecimalFormatSymbols;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * Golden-fixture parity tests comparing the original Java/Gson/JsonPath logic directly
 * against the Rust core implementation via JNI.
 */
public class MediaExtensionsParityTest {
    private static final String DEARROW_THUMB_URL = "https://dearrow-thumb.ajay.app/api/v1/getThumbnail";

    private static class RefBranding {
        List<RefTitle> titles;
        List<RefThumbnail> thumbnails;
    }

    private static class RefTitle {
        String title;
        Boolean original;
    }

    private static class RefThumbnail {
        Float timestamp;
        Boolean original;
    }

    private static class RefDislikes {
        String id;
        Integer likes;
        Integer dislikes;
        Long viewCount;
    }

    private static final class FakeSegment implements SponsorSegment {
        final long startMs;
        final long endMs;
        final String category;
        final String action;

        FakeSegment(long startMs, long endMs, String category, String action) {
            this.startMs = startMs;
            this.endMs = endMs;
            this.category = category;
            this.action = action;
        }

        @Override
        public long getStartMs() {
            return startMs;
        }

        @Override
        public long getEndMs() {
            return endMs;
        }

        @Override
        public String getCategory() {
            return category;
        }

        @Override
        public String getAction() {
            return action;
        }
    }

    private static byte[] readFixture(String name) throws IOException {
        String dir = System.getProperty("smarttube.rust.fixtures.dir");
        File file = new File(dir != null ? dir : "../rust-core/fixtures", name);
        return Files.readAllBytes(file.toPath());
    }

    @Before
    public void setUp() throws Exception {
        TestNoopLogger.install();
        RustCoreBridge.setEnabled(true);
        ServiceManagerProvider.setRustMediaExtensionsEnabled(true);
        assertTrue("Expected Rust core to load: " + RustCoreBridge.getLoadError(),
                RustCoreBridge.isAvailable());
    }

    @After
    public void tearDown() throws Exception {
        TestNoopLogger.restore();
        RustCoreBridge.setEnabled(true);
        ServiceManagerProvider.setRustMediaExtensionsEnabled(true);
    }

    @Test
    public void sponsorBlockParsingMatchesOriginalJsonPathAdapter() throws Exception {
        Configuration conf = Configuration.builder()
                .mappingProvider(new GsonMappingProvider())
                .jsonProvider(new GsonJsonProvider())
                .build();
        ParseContext parser = JsonPath.using(conf);
        JsonPathTypeAdapter<SegmentList> adapter = new JsonPathTypeAdapter<>(parser, SegmentList.class);

        String[] fixtures = {
                "sponsorblock_typical.json",
                "sponsorblock_edge_cases.json",
                "sponsorblock_sparse.json"
        };

        for (String fixture : fixtures) {
            byte[] json = readFixture(fixture);
            SegmentList javaList = adapter.read(new ByteArrayInputStream(json));
            List<SponsorSegment> expected = YouTubeSponsorSegment.from(javaList);
            List<RustSponsorSegment> actual = RustCoreBridge.parseSponsorSegments(json);

            if (expected == null || expected.isEmpty()) {
                assertNull("Expected null for fixture " + fixture, actual);
                continue;
            }
            assertNotNull("Expected non-null for fixture " + fixture, actual);
            assertEquals("Size mismatch for " + fixture, expected.size(), actual.size());

            for (int i = 0; i < expected.size(); i++) {
                SponsorSegment e = expected.get(i);
                RustSponsorSegment a = actual.get(i);
                assertEquals(fixture + "[" + i + "].startMs", e.getStartMs(), a.startMs);
                assertEquals(fixture + "[" + i + "].endMs", e.getEndMs(), a.endMs);
                assertEquals(fixture + "[" + i + "].category", e.getCategory(), a.category);
                assertEquals(fixture + "[" + i + "].action", e.getAction(), a.action);
            }
        }
    }

    @Test
    public void rydPrettyCountMatchesServiceHelperAcrossBoundaries() {
        char sep = DecimalFormatSymbols.getInstance().getDecimalSeparator();
        long[] values = {
                1L, 42L, 999L, 1_000L, 1_049L, 1_050L, 1_150L, 1_250L,
                1_450L, 1_550L, 1_949L, 1_950L, 1_999L, 9_999L,
                999_949L, 999_950L, 1_000_000L, 1_234_567L,
                1_999_999L, 1_000_000_000L, Integer.MAX_VALUE
        };

        for (long v : values) {
            assertEquals("prettyCount mismatch for " + v,
                    ServiceHelper.prettyCount(v),
                    RustCoreBridge.prettyCount(v, sep));
        }
    }

    @Test
    public void rydJsonParsingMatchesReferenceGson() throws Exception {
        char sep = DecimalFormatSymbols.getInstance().getDecimalSeparator();
        Gson gson = new Gson();
        String[] fixtures = {"ryd_typical.json", "ryd_edge_cases.json"};

        for (String fixture : fixtures) {
            byte[] json = readFixture(fixture);
            RefDislikes ref = gson.fromJson(new String(json, StandardCharsets.UTF_8), RefDislikes.class);
            String expectedLikes = ref.likes != null && ref.likes > 0 ? ServiceHelper.prettyCount(ref.likes) : null;
            String expectedDislikes = ref.dislikes != null && ref.dislikes > 0 ? ServiceHelper.prettyCount(ref.dislikes) : null;
            long expectedViews = ref.viewCount != null ? ref.viewCount : 0L;

            RustDislikeData actual = RustCoreBridge.parseDislikeData(json, sep);
            assertNotNull(fixture, actual);
            assertEquals(fixture + ".videoId", ref.id, actual.videoId);
            assertEquals(fixture + ".likeCount", expectedLikes, actual.likeCount);
            assertEquals(fixture + ".dislikeCount", expectedDislikes, actual.dislikeCount);
            assertEquals(fixture + ".viewCount", expectedViews, actual.viewCount);
        }
    }

    @Test
    public void deArrowJsonParsingMatchesReferenceKotlinLogic() throws Exception {
        Gson gson = new Gson();
        String[] fixtures = {
                "dearrow_typical.json",
                "dearrow_edge_cases.json",
                "dearrow_null_timestamp.json"
        };

        for (String fixture : fixtures) {
            String videoId = "vid-" + fixture;
            byte[] json = readFixture(fixture);
            RefBranding ref = gson.fromJson(new String(json, StandardCharsets.UTF_8), RefBranding.class);

            String expectedTitle = null;
            if (ref.titles != null) {
                for (RefTitle t : ref.titles) {
                    if (t != null && !(t.original != null && t.original)) {
                        expectedTitle = t.title != null ? t.title.replace(">", "") : null;
                        break;
                    }
                }
            }
            String expectedThumb = null;
            if (ref.thumbnails != null) {
                for (RefThumbnail th : ref.thumbnails) {
                    if (th != null && !(th.original != null && th.original)) {
                        expectedThumb = DEARROW_THUMB_URL + "?videoID=" + videoId + "&time=" + th.timestamp;
                        break;
                    }
                }
            }

            RustDeArrowData actual = RustCoreBridge.parseDeArrow(videoId, json);
            assertNotNull(fixture, actual);
            assertEquals(fixture + ".videoId", videoId, actual.videoId);
            assertEquals(fixture + ".title", expectedTitle, actual.title);
            assertEquals(fixture + ".thumbnailUrl", expectedThumb, actual.thumbnailUrl);
        }
    }

    @Test
    public void sponsorSegmentMatchingMatchesOriginalJavaImplementation() {
        List<SponsorSegment> segments = Arrays.asList(
                new FakeSegment(0, 500, "intro", "skip"),               // very short segment
                new FakeSegment(10_000, 30_000, "sponsor", "skip"),
                new FakeSegment(12_000, 20_000, "selfpromo", "skip"),   // overlapping
                new FakeSegment(33_000, 40_000, "outro", "skip"),       // exactly 3000ms gap
                new FakeSegment(43_001, 50_000, "filler", "skip"),      // 3001ms gap (does not chain)
                new FakeSegment(60_000, 70_000, "interaction", "skip"), // configured as dialog
                new FakeSegment(62_000, 68_000, "sponsor", "skip")
        );

        SponsorSegmentMatcher.ActionLookup actions = category -> {
            if ("interaction".equals(category)) {
                return SponsorBlockData.ACTION_SHOW_DIALOG;
            }
            if ("selfpromo".equals(category)) {
                return SponsorBlockData.ACTION_SKIP_WITH_TOAST;
            }
            return SponsorBlockData.ACTION_SKIP_ONLY;
        };

        long[] positions = {0L, 499L, 500L, 501L, 9_999L, 10_000L, 11_000L, 12_000L, 13_000L, 25_000L, 33_000L, 43_001L, 60_500L, 62_500L, 90_000L};
        float[] speeds = {0.5f, 1.0f, 1.5f, 2.0f};
        boolean[] fullMatches = {false, true};

        for (long pos : positions) {
            for (float speed : speeds) {
                for (boolean fullMatch : fullMatches) {
                    List<SponsorSegment> expected = SponsorSegmentMatcher.findMatchedSegmentsJava(pos, speed, segments, fullMatch, actions);
                    List<SponsorSegment> actual = SponsorSegmentMatcher.findMatchedSegmentsRust(pos, speed, segments, fullMatch, actions);
                    String ctx = "pos=" + pos + " speed=" + speed + " fullMatch=" + fullMatch;
                    if (expected == null) {
                        assertNull(ctx, actual);
                    } else {
                        assertNotNull(ctx, actual);
                        assertEquals(ctx + " size", expected.size(), actual.size());
                        for (int i = 0; i < expected.size(); i++) {
                            assertSame(ctx + " identity[" + i + "]", expected.get(i), actual.get(i));
                        }
                    }
                }
            }
        }

        // Empty & null segments
        assertNull(SponsorSegmentMatcher.findMatchedSegments(0, 1.0f, Collections.emptyList(), false, actions));
        assertNull(SponsorSegmentMatcher.findMatchedSegments(0, 1.0f, null, true, actions));
    }
}
