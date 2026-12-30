package com.liskovsoft.smartyoutubetv2.rustcore;

import org.junit.After;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class RustCoreBridgeTest {
    @After
    public void tearDown() {
        RustCoreBridge.setEnabled(true);
    }

    @Test
    public void bridgeLoadsAndReportsVersionAndHealthCheck() {
        assertTrue("Expected native library to load, error: " + RustCoreBridge.getLoadError(),
                RustCoreBridge.isAvailable());
        assertNull(RustCoreBridge.getLoadError());
        assertEquals("0.1.0", RustCoreBridge.getVersion());
        assertEquals("smarttube-core/0.1.0 (abi=1)", RustCoreBridge.healthCheck());
    }

    @Test
    public void pingRoundTripsAndWraps() {
        assertEquals(Integer.valueOf(42), RustCoreBridge.ping(41));
        assertEquals(Integer.valueOf(1), RustCoreBridge.ping(0));
        assertEquals(Integer.valueOf(0), RustCoreBridge.ping(-1));
        assertEquals(Integer.valueOf(Integer.MIN_VALUE), RustCoreBridge.ping(Integer.MAX_VALUE));
    }

    @Test
    public void disablingBridgeFallsBackCleanly() {
        RustCoreBridge.setEnabled(false);
        assertFalse(RustCoreBridge.isAvailable());
        assertNull(RustCoreBridge.getVersion());
        assertNull(RustCoreBridge.healthCheck());
        assertNull(RustCoreBridge.ping(1));
    }
}
