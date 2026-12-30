package com.liskovsoft.smartyoutubetv2.common.misc.hybrid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.liskovsoft.mediaserviceinterfaces.data.MediaFormat;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemStoryboard;
import com.liskovsoft.mediaserviceinterfaces.data.MediaSubtitle;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.mylogger.TestNoopLogger;
import com.liskovsoft.smartyoutubetv2.rustcore.RustCoreBridge;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustDashManifestPlan;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustDashManifestPlan.AdaptationSetPlan;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustDashManifestPlan.RepresentationPlan;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustOtfSegment;
import com.liskovsoft.youtubeapi.formatbuilders.mpdbuilder.MediaFormatComparator;
import com.liskovsoft.youtubeapi.formatbuilders.mpdbuilder.YouTubeOtfSegmentParser;
import com.liskovsoft.youtubeapi.formatbuilders.storyboard.YouTubeStoryParser;
import com.liskovsoft.youtubeapi.formatbuilders.utils.ITagUtils;
import com.liskovsoft.youtubeapi.formatbuilders.utils.MediaFormatUtils;
import com.liskovsoft.youtubeapi.service.data.YouTubeMediaItemStoryboard;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicInteger;

import javax.xml.parsers.DocumentBuilderFactory;

/**
 * Pure JUnit 4 golden-fixture parity tests comparing Phase 4 Rust implementations against the
 * existing Java format-builder classes (no Robolectric).
 */
public class FormatBuildersParityTest {
    private static final String FIXTURES_DIR_PROP = "smarttube.rust.fixtures.dir";
    private static final long TIME_UNSET = Long.MIN_VALUE + 1;

    @Before
    public void setUp() throws Exception {
        TestNoopLogger.install();
        RustCoreBridge.setEnabled(true);
        ServiceManagerProvider.setRustDashManifestEnabled(true);
        assertTrue("Host Rust lib must load: " + RustCoreBridge.getLoadError(), RustCoreBridge.isAvailable());
    }

    @After
    public void tearDown() throws Exception {
        ServiceManagerProvider.setRustDashManifestEnabled(true);
        RustCoreBridge.setEnabled(true);
        TestNoopLogger.restore();
    }

    private static JsonElement parseJson(String json) {
        return new JsonParser().parse(json);
    }

    private static byte[] readFixtureBytes(String name) throws IOException {
        String dir = System.getProperty(FIXTURES_DIR_PROP);
        assertNotNull("Missing " + FIXTURES_DIR_PROP, dir);
        return Files.readAllBytes(new File(dir, name).toPath());
    }

    private static String readFixtureString(String name) throws IOException {
        return new String(readFixtureBytes(name), StandardCharsets.UTF_8);
    }

    @NullableStr
    private static String optStr(JsonObject obj, String key) {
        JsonElement el = obj.get(key);
        return el == null || el.isJsonNull() ? null : el.getAsString();
    }

    private @interface NullableStr {
    }

    private static int optInt(JsonObject obj, String key, int def) {
        JsonElement el = obj.get(key);
        return el == null || el.isJsonNull() ? def : el.getAsInt();
    }

    private static long optLong(JsonObject obj, String key, long def) {
        JsonElement el = obj.get(key);
        return el == null || el.isJsonNull() ? def : el.getAsLong();
    }

    private static boolean optBool(JsonObject obj, String key) {
        JsonElement el = obj.get(key);
        return el != null && !el.isJsonNull() && el.getAsBoolean();
    }

    private static List<String> optStrList(JsonObject obj, String key) {
        JsonElement el = obj.get(key);
        if (el == null || el.isJsonNull()) {
            return null;
        }
        JsonArray arr = el.getAsJsonArray();
        List<String> list = new ArrayList<>(arr.size());
        for (JsonElement item : arr) {
            list.add(item.getAsString());
        }
        return list;
    }

    private static MediaFormat makeFormat(JsonObject obj) {
        final String url = optStr(obj, "url");
        final String mimeType = optStr(obj, "mimeType");
        final String itag = optStr(obj, "itag");
        final String clen = optStr(obj, "clen");
        final String bitrate = optStr(obj, "bitrate");
        final int width = optInt(obj, "width", 0);
        final int height = optInt(obj, "height", 0);
        final String fps = optStr(obj, "fps");
        final String language = optStr(obj, "language");
        final String qualityLabel = optStr(obj, "qualityLabel");
        final boolean isDrc = optBool(obj, "isDrc");
        final boolean isVb = optBool(obj, "isVb");
        final String lmt = optStr(obj, "lmt");
        final String index = optStr(obj, "index");
        final String init = optStr(obj, "init");
        final String sourceUrl = optStr(obj, "sourceUrl");
        final int targetDurationSec = optInt(obj, "targetDurationSec", 0);
        final int approxDurationMs = optInt(obj, "approxDurationMs", 0);
        final boolean isOtf = optBool(obj, "isOtf");
        final String otfInitUrl = optStr(obj, "otfInitUrl");
        final String otfTemplateUrl = optStr(obj, "otfTemplateUrl");
        final List<String> segmentUrlList = optStrList(obj, "segmentUrlList");
        final List<String> globalSegmentList = optStrList(obj, "globalSegmentList");

        return new MediaFormat() {
            @Override public int getFormatType() { return FORMAT_TYPE_DASH; }
            @Override public String getUrl() { return url; }
            @Override public String getMimeType() { return mimeType; }
            @Override public String getITag() { return itag; }
            @Override public boolean isDrc() { return isDrc; }
            @Override public boolean isVb() { return isVb; }
            @Override public String getClen() { return clen; }
            @Override public String getBitrate() { return bitrate; }
            @Override public String getProjectionType() { return null; }
            @Override public String getXtags() { return null; }
            @Override public String getAudioTrackId() { return null; }
            @Override public int getWidth() { return width; }
            @Override public int getHeight() { return height; }
            @Override public String getIndex() { return index; }
            @Override public String getInit() { return init; }
            @Override public String getFps() { return fps; }
            @Override public String getLmt() { return lmt; }
            @Override public String getQualityLabel() { return qualityLabel; }
            @Override public String getFormat() { return null; }
            @Override public boolean isOtf() { return isOtf; }
            @Override public String getOtfInitUrl() { return otfInitUrl; }
            @Override public String getOtfTemplateUrl() { return otfTemplateUrl; }
            @Override public String getLanguage() { return language; }
            @Override public int getTargetDurationSec() { return targetDurationSec; }
            @Override public int getMaxDvrDurationSec() { return 0; }
            @Override public int getApproxDurationMs() { return approxDurationMs; }
            @Override public String getQuality() { return null; }
            @Override public String getSignature() { return null; }
            @Override public String getAudioSamplingRate() { return null; }
            @Override public String getSourceUrl() { return sourceUrl; }
            @Override public List<String> getSegmentUrlList() { return segmentUrlList; }
            @Override public List<String> getGlobalSegmentList() { return globalSegmentList; }
            @Override public int compareTo(MediaFormat o) { return ITagUtils.compare(itag, o.getITag()); }
        };
    }

    private static MediaSubtitle makeSubtitle(JsonObject obj) {
        final String vssId = optStr(obj, "vssId");
        final String mimeType = optStr(obj, "mimeType");
        final String codecs = optStr(obj, "codecs");
        final String name = optStr(obj, "name");
        final String languageCode = optStr(obj, "languageCode");
        final String baseUrl = optStr(obj, "baseUrl");

        return new MediaSubtitle() {
            @Override public String getBaseUrl() { return baseUrl; }
            @Override public boolean isTranslatable() { return false; }
            @Override public String getLanguageCode() { return languageCode; }
            @Override public String getVssId() { return vssId; }
            @Override public String getName() { return name; }
            @Override public String getMimeType() { return mimeType; }
            @Override public String getCodecs() { return codecs; }
            @Override public String getType() { return null; }
        };
    }

    private static MediaItemFormatInfo makeFormatInfo(JsonObject doc, boolean overrideNoApproxDuration) {
        List<MediaFormat> formats = new ArrayList<>();
        for (JsonElement el : doc.getAsJsonArray("adaptiveFormats")) {
            JsonObject obj = el.getAsJsonObject();
            if (overrideNoApproxDuration) {
                obj = obj.deepCopy();
                obj.addProperty("approxDurationMs", 0);
            }
            formats.add(makeFormat(obj));
        }
        return makeFormatInfo(doc, formats);
    }

    private static MediaItemFormatInfo makeFormatInfo(JsonObject doc, List<MediaFormat> formats) {
        List<MediaSubtitle> subtitles = new ArrayList<>();
        if (doc.has("subtitles") && !doc.get("subtitles").isJsonNull()) {
            for (JsonElement el : doc.getAsJsonArray("subtitles")) {
                subtitles.add(makeSubtitle(el.getAsJsonObject()));
            }
        }
        final String videoId = optStr(doc, "videoId");
        final String lengthSeconds = optStr(doc, "lengthSeconds");
        final String visitorCookie = optStr(doc, "visitorCookie");
        final boolean isLive = optBool(doc, "isLive");
        final int segmentDurationUs = optInt(doc, "segmentDurationUs", 0);
        final int startSegmentNum = optInt(doc, "startSegmentNum", 0);
        final long startSegmentTimeUs = optLong(doc, "startSegmentTimeUs", -1L);

        return (MediaItemFormatInfo) Proxy.newProxyInstance(
                MediaItemFormatInfo.class.getClassLoader(),
                new Class<?>[]{MediaItemFormatInfo.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getAdaptiveFormats": return formats;
                        case "getSubtitles": return subtitles;
                        case "getVideoId": return videoId;
                        case "getLengthSeconds": return lengthSeconds;
                        case "getMediaDurationMs": return MediaItemFormatInfo.getMediaDurationMs(formats, lengthSeconds);
                        case "getVisitorCookie": return visitorCookie;
                        case "isLive": return isLive;
                        case "getSegmentDurationUs": return segmentDurationUs;
                        case "getStartSegmentNum": return startSegmentNum;
                        case "getStartSegmentTimeUs": return startSegmentTimeUs;
                        case "containsDashFormats": return true;
                        default:
                            Class<?> ret = method.getReturnType();
                            if (ret == boolean.class) return false;
                            if (ret == int.class) return 0;
                            if (ret == long.class) return 0L;
                            if (ret == float.class) return 0f;
                            return null;
                    }
                }
        );
    }

    @Test
    public void dashManifestPlanMatchesJavaUtilsAndDashManifestParser2Rules() throws IOException {
        JsonObject vodDoc = parseJson(readFixtureString("dash_vod_typical.json")).getAsJsonObject();
        MediaItemFormatInfo vodInfo = makeFormatInfo(vodDoc, false);

        // Compute Java reference buckets exactly as DashManifestParser2 does.
        MediaFormatComparator comp = new MediaFormatComparator();
        Set<MediaFormat> mp4V = new TreeSet<>(comp);
        Set<MediaFormat> webmV = new TreeSet<>(comp);
        Map<String, Set<MediaFormat>> mp4A = new LinkedHashMap<>();
        Map<String, Set<MediaFormat>> webmA = new LinkedHashMap<>();
        for (MediaFormat f : vodInfo.getAdaptiveFormats()) {
            if (!MediaFormatUtils.checkMediaUrl(f) || !MediaFormatUtils.isDash(f)) {
                continue;
            }
            String mime = MediaFormatUtils.extractMimeType(f);
            if (mime == null) continue;
            switch (mime) {
                case MediaFormatUtils.MIME_MP4_VIDEO: mp4V.add(f); break;
                case MediaFormatUtils.MIME_WEBM_VIDEO: webmV.add(f); break;
                case MediaFormatUtils.MIME_MP4_AUDIO:
                    mp4A.computeIfAbsent(f.getLanguage() == null ? "default" : f.getLanguage(), k -> new TreeSet<>(comp)).add(f);
                    break;
                case MediaFormatUtils.MIME_WEBM_AUDIO:
                    webmA.computeIfAbsent(f.getLanguage() == null ? "default" : f.getLanguage(), k -> new TreeSet<>(comp)).add(f);
                    break;
            }
        }

        RustDashManifestPlan vodPlan = HybridDashManifestBuilder.plan(vodInfo);
        assertNotNull(vodPlan);
        assertEquals(Helpers.parseLong(vodInfo.getLengthSeconds()) * 1_000L, vodPlan.durationMs);
        assertEquals(vodInfo.getVisitorCookie(), vodPlan.visitorCookie);
        assertEquals(vodInfo.getVideoId(), vodPlan.periodId);

        List<Set<MediaFormat>> expectedBuckets = new ArrayList<>();
        expectedBuckets.add(mp4V);
        expectedBuckets.add(webmV);
        expectedBuckets.addAll(mp4A.values());
        expectedBuckets.addAll(webmA.values());
        assertEquals(expectedBuckets.size() + vodInfo.getSubtitles().size(), vodPlan.adaptationSets.size());

        int expectedId = 0;
        for (int i = 0; i < expectedBuckets.size(); i++) {
            AdaptationSetPlan setPlan = vodPlan.adaptationSets.get(i);
            assertEquals(expectedId++, setPlan.id);
            List<MediaFormat> expectedList = new ArrayList<>(expectedBuckets.get(i));
            assertEquals(expectedList.size(), setPlan.representations.size());
            for (int j = 0; j < expectedList.size(); j++) {
                MediaFormat javaFmt = expectedList.get(j);
                RepresentationPlan rustRep = setPlan.representations.get(j);
                assertEquals(javaFmt.getITag(), rustRep.id);
                assertEquals(MediaFormatUtils.extractMimeType(javaFmt), rustRep.containerMime);
                assertEquals(MediaFormatUtils.extractCodecs(javaFmt), rustRep.codecs);
                assertEquals(Integer.parseInt(ITagUtils.getAudioRateByTag(javaFmt.getITag())), rustRep.audioSamplingRate);
                assertEquals(Helpers.parseLong(javaFmt.getLmt()), rustRep.lastModified);
                assertEquals(javaFmt.isDrc(), rustRep.isDrc);
                assertEquals(javaFmt.isVb(), rustRep.isVb);
            }
        }
        // Subtitle adaptation sets increment mId by 2 in DashManifestParser2.
        assertEquals(expectedId, vodPlan.adaptationSets.get(expectedBuckets.size()).id);
        assertEquals(expectedId + 2, vodPlan.adaptationSets.get(expectedBuckets.size() + 1).id);

        // Live fixture check
        JsonObject liveRoot = parseJson(readFixtureString("dash_live_typical.json")).getAsJsonObject();
        RustDashManifestPlan livePlan = HybridDashManifestBuilder.plan(
                makeFormatInfo(liveRoot.getAsJsonObject("activeLive"), false)
        );
        assertNotNull(livePlan);
        assertEquals(TIME_UNSET, livePlan.durationMs);
        RepresentationPlan liveRep = livePlan.adaptationSets.get(0).representations.get(0);
        assertEquals(RustDashManifestPlan.SEGMENT_LIVE_TEMPLATE, liveRep.segmentKind);
        assertEquals(5_000_000L * 1234L, liveRep.offsetUnits);
        assertEquals((48 * 3600) / 5, liveRep.segmentCount);
        assertEquals("https://example.com/live?live=1&itag=299&sq=$Number$", liveRep.mediaTemplateUrl);

        // SegmentList fixture check
        JsonObject segDoc = parseJson(readFixtureString("dash_segment_list.json")).getAsJsonObject();
        RustDashManifestPlan segPlan = HybridDashManifestBuilder.plan(makeFormatInfo(segDoc, false));
        assertNotNull(segPlan);
        assertEquals(2, segPlan.adaptationSets.size());
        // Both globalSegmentList items preserved in order; DashManifestParser2 only builds SegmentList when segmentUrlList != null
        assertEquals(2, segPlan.adaptationSets.get(0).representations.size());
        assertEquals(RustDashManifestPlan.SEGMENT_EMPTY, segPlan.adaptationSets.get(0).representations.get(0).segmentKind);
        assertNull(segPlan.adaptationSets.get(0).representations.get(0).timeline);
        assertEquals(Arrays.asList("sq/1", "sq/2", "sq/3"), segPlan.adaptationSets.get(1).representations.get(0).segmentUrls);
    }

    @Test
    public void mpdBuilderProducesValidXmlMatchingYouTubeMpdBuilderAndRoundTrips() throws Exception {
        JsonObject vodDoc = parseJson(readFixtureString("dash_vod_typical.json")).getAsJsonObject();
        byte[] vodXmlBytes = new HybridMpdBuilder(makeFormatInfo(vodDoc, false)).buildBytes();
        assertNotNull(vodXmlBytes);
        String vodXml = new String(vodXmlBytes, StandardCharsets.UTF_8);

        // Validate XML well-formedness via JDK DOM parser
        Document dom = DocumentBuilderFactory.newInstance()
                .newDocumentBuilder()
                .parse(new ByteArrayInputStream(vodXmlBytes));
        Element mpd = dom.getDocumentElement();
        assertEquals("MPD", mpd.getTagName());
        assertEquals("static", mpd.getAttribute("type"));
        assertEquals("PT1971.792S", mpd.getAttribute("mediaPresentationDuration"));
        assertTrue(vodXml.contains("id=\"140-vb-drc\""));
        assertFalse(vodXml.contains("yt:contentLength=\"0\""));

        // Verify subtitle post-incremented Representation IDs match YouTubeMPDBuilder
        NodeList adaptSets = mpd.getElementsByTagName("AdaptationSet");
        Element subSet0 = (Element) adaptSets.item(7);
        assertEquals("7", subSet0.getAttribute("id"));
        assertEquals("English", subSet0.getAttribute("lang"));
        Element subRep0 = (Element) subSet0.getElementsByTagName("Representation").item(0);
        assertEquals("8", subRep0.getAttribute("id"));

        // Round-trip through HybridMpdParser
        List<MediaFormat> roundTrip = HybridMpdParser.parse(vodXmlBytes);
        assertNotNull(roundTrip);
        MediaFormat rep251 = null;
        for (MediaFormat f : roundTrip) {
            if ("251".equals(f.getITag())) {
                rep251 = f;
                break;
            }
        }
        assertNotNull(rep251);
        assertEquals("https://example.com/audio?itag=251&a=1&b=2&c=3", rep251.getUrl());
        assertEquals("48000", rep251.getAudioSamplingRate());

        // Whole-seconds fallback when approxDurationMs is absent (getMediaDurationMs returns lengthSeconds * 1000 -> PT1972.000S)
        byte[] fallbackBytes = new HybridMpdBuilder(makeFormatInfo(vodDoc, true)).buildBytes();
        assertTrue(new String(fallbackBytes, StandardCharsets.UTF_8).contains("PT1972.000S"));

        // Codec filtering
        String filtered = new String(
                new HybridMpdBuilder(makeFormatInfo(vodDoc, false))
                        .limitVideoCodec("av01")
                        .limitAudioCodec("opus")
                        .buildBytes(),
                StandardCharsets.UTF_8
        );
        assertTrue(filtered.contains("id=\"399\""));
        assertFalse(filtered.contains("id=\"137\""));
        assertTrue(filtered.contains("id=\"251\""));
        assertFalse(filtered.contains("id=\"140\""));

        // Live startSegmentTimeUs vs fallback
        JsonObject liveRoot = parseJson(readFixtureString("dash_live_typical.json")).getAsJsonObject();
        String activeLiveXml = new String(
                new HybridMpdBuilder(makeFormatInfo(liveRoot.getAsJsonObject("activeLive"), false)).buildBytes(),
                StandardCharsets.UTF_8
        );
        assertTrue(activeLiveXml.contains("presentationTimeOffset=\"6170500000\""));
        String pastLiveXml = new String(
                new HybridMpdBuilder(makeFormatInfo(liveRoot.getAsJsonObject("pastLive"), false)).buildBytes(),
                StandardCharsets.UTF_8
        );
        assertTrue(pastLiveXml.contains("presentationTimeOffset=\"50000000\""));

        // OTF fetching + caching + unplayable OTF skip
        JsonObject otfFmtJson = parseJson(
                "{\"url\":\"https://example.com/otf\",\"mimeType\":\"video/mp4; codecs=\\\"avc1.640028\\\"\",\"itag\":\"137\",\"bitrate\":\"4000000\",\"width\":1920,\"height\":1080,\"fps\":\"30\",\"isOtf\":true,\"otfInitUrl\":\"https://example.com/init\",\"otfTemplateUrl\":\"https://example.com/seg/$Number$\"}"
        ).getAsJsonObject();
        JsonObject otfDoc = parseJson("{\"videoId\":\"OTF\",\"lengthSeconds\":\"120\",\"adaptiveFormats\":[],\"subtitles\":[]}").getAsJsonObject();
        byte[] otfPayload = readFixtureBytes("otf_header_typical.txt");
        AtomicInteger fetches = new AtomicInteger();
        String otfXml = new String(
                new HybridMpdBuilder(
                        makeFormatInfo(otfDoc, Collections.singletonList(makeFormat(otfFmtJson))),
                        url -> { fetches.incrementAndGet(); return otfPayload; }
                ).buildBytes(),
                StandardCharsets.UTF_8
        );
        assertEquals(1, fetches.get());
        assertTrue(otfXml.contains("<S t=\"0\" d=\"5120\" r=\"192\" />"));
        assertTrue(otfXml.contains("<S t=\"988160\" d=\"5700\" r=\"0\" />"));

        // Unplayable OTF format (null init response) is skipped cleanly
        String skippedOtfXml = new String(
                new HybridMpdBuilder(
                        makeFormatInfo(otfDoc, Collections.singletonList(makeFormat(otfFmtJson))),
                        url -> null
                ).buildBytes(),
                StandardCharsets.UTF_8
        );
        assertFalse(skippedOtfXml.contains("<Representation"));
    }

    @Test
    public void mpdParserMatchesExpectedFixtureFields() throws IOException {
        byte[] xml = readFixtureBytes("mpd_vod_sample.xml");
        List<MediaFormat> formats = HybridMpdParser.parse(new ByteArrayInputStream(xml));
        assertNotNull(formats);
        assertEquals(5, formats.size());

        assertEquals(Arrays.asList("5000", "5000", "4800"), formats.get(0).getGlobalSegmentList());
        assertEquals("137", formats.get(1).getITag());
        assertEquals("video/mp4;+codecs=\"avc1.640028\"", formats.get(1).getMimeType());
        assertEquals("105557711", formats.get(1).getClen());
        assertEquals("https://example.com/video?itag=137&sig=abc&x=1", formats.get(1).getUrl());
        assertEquals("741-2296", formats.get(1).getIndex());
        assertEquals("0-740", formats.get(1).getInit());

        assertEquals("315", formats.get(2).getITag());
        assertEquals("0-712", formats.get(2).getInit());
        assertEquals("range/0-712", formats.get(2).getSourceUrl());
        assertEquals(Arrays.asList("sq/1", "sq/2"), formats.get(2).getSegmentUrlList());

        assertEquals("313", formats.get(3).getITag());
        assertNull(formats.get(3).getInit());
        assertEquals("sq/0", formats.get(3).getSourceUrl());

        assertEquals("140", formats.get(4).getITag());
        assertEquals("44100", formats.get(4).getAudioSamplingRate());
        assertEquals("32000000", formats.get(4).getClen());
    }

    @Test
    public void otfParserMatchesJavaYouTubeOtfSegmentParser() throws IOException {
        for (String name : Arrays.asList("otf_header_typical.txt", "otf_header_edge.txt")) {
            String text = readFixtureString(name);
            List<YouTubeOtfSegmentParser.OtfSegment> javaSegs =
                    new YouTubeOtfSegmentParser(false).parse(new StringReader(text));
            List<RustOtfSegment> rustSegs =
                    RustCoreBridge.parseOtfSegments(text.getBytes(StandardCharsets.UTF_8));
            assertNotNull(name, javaSegs);
            assertNotNull(name, rustSegs);
            assertEquals(name, javaSegs.size(), rustSegs.size());
            for (int i = 0; i < javaSegs.size(); i++) {
                assertEquals(name + "[" + i + "].duration", javaSegs.get(i).getDuration(), rustSegs.get(i).duration);
                assertEquals(name + "[" + i + "].repeat", javaSegs.get(i).getRepeatCount(), rustSegs.get(i).repeatCount);
            }
        }

        String missing = "Content-Type: video/mp4\n\nno durations";
        assertNull(new YouTubeOtfSegmentParser(false).parse(new StringReader(missing)));
        assertNull(RustCoreBridge.parseOtfSegments(missing.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    public void storyboardParserMatchesJavaYouTubeStoryParserAndWrapper() throws IOException {
        JsonArray cases = parseJson(readFixtureString("storyboard_specs.json")).getAsJsonArray();
        for (JsonElement el : cases) {
            JsonObject c = el.getAsJsonObject();
            String name = c.get("name").getAsString();
            String spec = c.get("spec").getAsString();
            int segDurUs = c.get("segmentDurationUs").getAsInt();
            int startNum = c.get("startSegmentNum").getAsInt();
            boolean valid = c.get("valid").getAsBoolean();

            MediaItemStoryboard javaSb = null;
            try {
                YouTubeStoryParser parser = YouTubeStoryParser.from(spec);
                parser.setSegmentDurationUs(segDurUs);
                parser.setStartSegmentNum(startNum);
                javaSb = YouTubeMediaItemStoryboard.from(parser.extractStory());
            } catch (NumberFormatException ignored) {
                javaSb = null;
            }
            MediaItemStoryboard rustSb = HybridStoryboard.parse(spec, segDurUs, startNum);

            if (!valid) {
                assertNull("java " + name, javaSb);
                assertNull("rust " + name, rustSb);
                continue;
            }

            assertNotNull("java " + name, javaSb);
            assertNotNull("rust " + name, rustSb);
            assertEquals(name + ".width", javaSb.getGroupSize().getWidth(), rustSb.getGroupSize().getWidth());
            assertEquals(name + ".height", javaSb.getGroupSize().getHeight(), rustSb.getGroupSize().getHeight());
            assertEquals(name + ".cols", javaSb.getGroupSize().getColCount(), rustSb.getGroupSize().getColCount());
            assertEquals(name + ".rows", javaSb.getGroupSize().getRowCount(), rustSb.getGroupSize().getRowCount());
            assertEquals(name + ".durEach", javaSb.getGroupSize().getDurationEachMS(), rustSb.getGroupSize().getDurationEachMS());
            assertEquals(name + ".startNum", javaSb.getGroupSize().getStartNum(), rustSb.getGroupSize().getStartNum());
            assertEquals(name + ".groupDur", javaSb.getGroupDurationMS(), rustSb.getGroupDurationMS());

            for (int imgNum = 0; imgNum <= 5; imgNum++) {
                assertEquals(name + ".url[" + imgNum + "]", javaSb.getGroupUrl(imgNum), rustSb.getGroupUrl(imgNum));
            }
        }
    }

    @Test
    public void featureFlagToggleBehavior() {
        boolean mediaBefore = ServiceManagerProvider.isRustMediaExtensionsEnabled();
        ServiceManagerProvider.setRustDashManifestEnabled(false);
        assertFalse(ServiceManagerProvider.isRustDashManifestEnabled());
        assertEquals(mediaBefore, ServiceManagerProvider.isRustMediaExtensionsEnabled());
        ServiceManagerProvider.setRustDashManifestEnabled(true);
        assertTrue(ServiceManagerProvider.isRustDashManifestEnabled());
    }
}
