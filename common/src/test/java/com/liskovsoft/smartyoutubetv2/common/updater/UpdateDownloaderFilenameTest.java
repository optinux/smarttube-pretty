package com.liskovsoft.smartyoutubetv2.common.updater;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class UpdateDownloaderFilenameTest {

    @Test
    public void usesSmartTubePrettyPrefix() {
        assertEquals("SmartTubePretty-v", UpdateDownloader.APK_FILE_PREFIX);
    }

    @Test
    public void recognizesCurrentAndLegacyPrefixes() {
        assertTrue(UpdateDownloader.isUpdateApkPrefix("SmartTubePretty-v24970001.apk"));
        assertTrue(UpdateDownloader.isUpdateApkPrefix("SmartTubePretty-v24970001.apk.part"));
        assertTrue(UpdateDownloader.isUpdateApkPrefix("SmartTube-Pretty-v24970000.apk"));
        assertTrue(UpdateDownloader.isUpdateApkPrefix("SmartTube-Pretty-v24970000.apk.part"));

        assertFalse(UpdateDownloader.isUpdateApkPrefix("SmartTube-v24970000.apk"));
        assertFalse(UpdateDownloader.isUpdateApkPrefix("other.apk"));
        assertFalse(UpdateDownloader.isUpdateApkPrefix(""));
        assertFalse(UpdateDownloader.isUpdateApkPrefix(null));
    }

    @Test
    public void parsesVersionCodeForCurrentAndLegacyApkNames() {
        assertEquals(24970001L, UpdateDownloader.parseApkVersionCode("SmartTubePretty-v24970001.apk"));
        assertEquals(24970000L, UpdateDownloader.parseApkVersionCode("SmartTube-Pretty-v24970000.apk"));

        assertEquals(-1L, UpdateDownloader.parseApkVersionCode("SmartTubePretty-v24970001.apk.part"));
        assertEquals(-1L, UpdateDownloader.parseApkVersionCode("SmartTube-Pretty-v24970000.apk.part"));
        assertEquals(-1L, UpdateDownloader.parseApkVersionCode("SmartTubePretty-vabc.apk"));
        assertEquals(-1L, UpdateDownloader.parseApkVersionCode("SmartTube-Pretty-vabc.apk"));
        assertEquals(-1L, UpdateDownloader.parseApkVersionCode("SmartTubePretty-v.apk"));
        assertEquals(-1L, UpdateDownloader.parseApkVersionCode("SmartTube-v24970000.apk"));
        assertEquals(-1L, UpdateDownloader.parseApkVersionCode(null));
    }
}
