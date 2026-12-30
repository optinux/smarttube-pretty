package com.liskovsoft.smartyoutubetv2.rustcore;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.liskovsoft.smartyoutubetv2.rustcore.model.RustDashManifestPlan;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustMpdMediaFormat;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustOtfSegment;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustStoryboard;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Host-JVM JNI tests exercising Phase 4 Rust format builders and parsers against the real library.
 */
public class RustFormatBuildersBridgeTest {
    private static final String FIXTURES_DIR_PROP = "smarttube.rust.fixtures.dir";

    @Before
    public void setUp() {
        RustCoreBridge.setEnabled(true);
        assertTrue("RustCoreBridge must load host lib: " + RustCoreBridge.getLoadError(), RustCoreBridge.isAvailable());
    }

    @After
    public void tearDown() {
        RustCoreBridge.setEnabled(true);
    }

    private static byte[] readFixture(String name) throws IOException {
        String dir = System.getProperty(FIXTURES_DIR_PROP);
        assertNotNull("Missing " + FIXTURES_DIR_PROP, dir);
        return Files.readAllBytes(new File(dir, name).toPath());
    }

    @Test
    public void storyboardSpecParsesRegularLiveAndMalformed() {
        RustStoryboard regular = RustCoreBridge.parseStoryboardSpec(
                "https://i.ytimg.com/sb/Pk2oW4SDDxY/storyboard3_L$L/$N.jpg|48#27#100#10#10#0#default#vpw4l5h3xmm2AkCT6nMZbvFIyJw|80#45#90#10#10#2000#M$M#hCWDvBSbgeV52mPYmOHjgdLFI1o|160#90#90#5#5#2000#M$M#ys1MKEnwYXA1QAcFiugAA_cZ81Q",
                0,
                0
        );
        assertNotNull(regular);
        assertEquals(160, regular.width);
        assertEquals(90, regular.height);
        assertEquals(5, regular.cols);
        assertEquals(5, regular.rows);
        assertEquals(50_000, regular.groupDurationMs);
        assertEquals(
                "https://i.ytimg.com/sb/Pk2oW4SDDxY/storyboard3_L2/M0.jpg?sigh=ys1MKEnwYXA1QAcFiugAA_cZ81Q",
                regular.formatGroupUrl(0)
        );

        RustStoryboard live = RustCoreBridge.parseStoryboardSpec(
                "https://i.ytimg.com/sb/CFsd4UxzpLo/storyboard_live_90_3x3_b1/M$M.jpg?rs=AOn4CLAa9egpicnNt15TtgKW270vNRy5Bw#159#90#3#3",
                5_000_000,
                42
        );
        assertNotNull(live);
        assertEquals(45_000, live.groupDurationMs);
        assertEquals(
                "https://i.ytimg.com/sb/CFsd4UxzpLo/storyboard_live_90_3x3_b1/M43.jpg?rs=AOn4CLAa9egpicnNt15TtgKW270vNRy5Bw",
                live.formatGroupUrl(1)
        );

        assertNull(RustCoreBridge.parseStoryboardSpec("bad#1#2", 0, 0));
        assertNull(RustCoreBridge.parseStoryboardSpec(null, 0, 0));
    }

    @Test
    public void otfSegmentsParseTypicalEdgeAndMissing() throws IOException {
        List<RustOtfSegment> typical = RustCoreBridge.parseOtfSegments(readFixture("otf_header_typical.txt"));
        assertNotNull(typical);
        assertEquals(2, typical.size());
        assertEquals("5120", typical.get(0).duration);
        assertEquals("192", typical.get(0).repeatCount);
        assertEquals("5700", typical.get(1).duration);
        assertEquals("0", typical.get(1).repeatCount);

        List<RustOtfSegment> edge = RustCoreBridge.parseOtfSegments(readFixture("otf_header_edge.txt"));
        assertNotNull(edge);
        assertEquals(4, edge.size());
        assertEquals("5000", edge.get(3).duration);

        assertNull(RustCoreBridge.parseOtfSegments("no header".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    public void mpdXmlParserDecodesSampleAndRejectsMalformed() throws IOException {
        List<RustMpdMediaFormat> formats = RustCoreBridge.parseMpdXml(readFixture("mpd_vod_sample.xml"));
        assertNotNull(formats);
        assertEquals(5, formats.size());
        assertEquals(Arrays.asList("5000", "5000", "4800"), formats.get(0).globalSegmentList);
        assertEquals("137", formats.get(1).itag);
        assertEquals("https://example.com/video?itag=137&sig=abc&x=1", formats.get(1).url);
        assertEquals("0-712", formats.get(2).init);
        assertNull(formats.get(3).init);
        assertEquals("140", formats.get(4).itag);

        assertNull(RustCoreBridge.parseMpdXml("<Bad/>".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    public void mpdBuilderAndDashPlannerRoundTripAndRespectDisableFlag() throws IOException {
        ByteArrayOutputStream mpdOut = new ByteArrayOutputStream();
        DataOutputStream md = new DataOutputStream(mpdOut);
        md.writeBoolean(true);
        RustFormatBuildersCodec.writeOptString(md, "120");
        md.writeLong(119_850L);
        md.writeBoolean(false);
        md.writeInt(0);
        md.writeInt(0);
        md.writeLong(-1L);
        RustFormatBuildersCodec.writeOptString(md, null);
        RustFormatBuildersCodec.writeOptString(md, null);
        md.writeInt(1);
        RustFormatBuildersCodec.writeOptString(md, "https://example.com/v?a=1&b=2");
        RustFormatBuildersCodec.writeOptString(md, "video/mp4; codecs=\"avc1.640028\"");
        RustFormatBuildersCodec.writeOptString(md, "137");
        RustFormatBuildersCodec.writeOptString(md, "4500000");
        md.writeInt(1920);
        md.writeInt(1080);
        RustFormatBuildersCodec.writeOptString(md, "30");
        RustFormatBuildersCodec.writeOptString(md, null);
        RustFormatBuildersCodec.writeOptString(md, "9999");
        md.writeBoolean(false);
        md.writeBoolean(true);
        RustFormatBuildersCodec.writeOptString(md, "741-2296");
        RustFormatBuildersCodec.writeOptString(md, "0-740");
        RustFormatBuildersCodec.writeOptString(md, null);
        md.writeInt(0);
        md.writeBoolean(false);
        RustFormatBuildersCodec.writeOptString(md, null);
        RustFormatBuildersCodec.writeOptString(md, null);
        md.writeInt(-1);
        RustFormatBuildersCodec.writeOptStringList(md, null);
        RustFormatBuildersCodec.writeOptStringList(md, null);
        md.writeInt(0);

        byte[] xml = RustCoreBridge.buildMpdXml(mpdOut.toByteArray());
        assertNotNull(xml);
        String xmlStr = new String(xml, StandardCharsets.UTF_8);
        assertTrue(xmlStr.contains("PT119.850S"));
        assertTrue(xmlStr.contains("id=\"137-vb\""));
        List<RustMpdMediaFormat> roundTrip = RustCoreBridge.parseMpdXml(xml);
        assertNotNull(roundTrip);
        assertEquals(1, roundTrip.size());
        assertEquals("https://example.com/v?a=1&b=2", roundTrip.get(0).url);

        ByteArrayOutputStream planOut = new ByteArrayOutputStream();
        DataOutputStream pd = new DataOutputStream(planOut);
        RustFormatBuildersCodec.writeOptString(pd, "VID1");
        RustFormatBuildersCodec.writeOptString(pd, "120");
        RustFormatBuildersCodec.writeOptString(pd, "ck");
        pd.writeBoolean(false);
        pd.writeInt(0);
        pd.writeInt(0);
        pd.writeInt(1);
        RustFormatBuildersCodec.writeOptString(pd, "https://example.com/v");
        RustFormatBuildersCodec.writeOptString(pd, "video/mp4; codecs=\"avc1.640028\"");
        RustFormatBuildersCodec.writeOptString(pd, "137");
        RustFormatBuildersCodec.writeOptString(pd, "4500000");
        pd.writeInt(1920);
        pd.writeInt(1080);
        RustFormatBuildersCodec.writeOptString(pd, "30");
        RustFormatBuildersCodec.writeOptString(pd, null);
        RustFormatBuildersCodec.writeOptString(pd, "1080p");
        pd.writeBoolean(false);
        pd.writeBoolean(false);
        RustFormatBuildersCodec.writeOptString(pd, "12345");
        RustFormatBuildersCodec.writeOptString(pd, "741-2296");
        RustFormatBuildersCodec.writeOptString(pd, "0-740");
        RustFormatBuildersCodec.writeOptString(pd, null);
        pd.writeInt(0);
        RustFormatBuildersCodec.writeOptStringList(pd, null);
        RustFormatBuildersCodec.writeOptStringList(pd, null);
        pd.writeInt(0);

        RustDashManifestPlan plan = RustCoreBridge.planDashManifest(planOut.toByteArray());
        assertNotNull(plan);
        assertEquals(120_000L, plan.durationMs);
        assertEquals("ck", plan.visitorCookie);
        assertEquals(1, plan.adaptationSets.size());
        assertEquals(RustDashManifestPlan.TRACK_TYPE_VIDEO, plan.adaptationSets.get(0).trackKind);

        RustCoreBridge.setEnabled(false);
        assertNull(RustCoreBridge.planDashManifest(planOut.toByteArray()));
        assertNull(RustCoreBridge.buildMpdXml(mpdOut.toByteArray()));
        assertNull(RustCoreBridge.parseMpdXml(xml));
        assertNull(RustCoreBridge.parseOtfSegments(readFixture("otf_header_typical.txt")));
        assertNull(RustCoreBridge.parseStoryboardSpec("x#1#2#3#4", 1000, 0));
    }
}
