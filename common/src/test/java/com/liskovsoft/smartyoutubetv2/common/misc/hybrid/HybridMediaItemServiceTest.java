package com.liskovsoft.smartyoutubetv2.common.misc.hybrid;

import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.mediaserviceinterfaces.data.DeArrowData;
import com.liskovsoft.mediaserviceinterfaces.data.DislikeData;
import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import com.liskovsoft.smartyoutubetv2.rustcore.RustCoreBridge;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import io.reactivex.android.plugins.RxAndroidPlugins;
import io.reactivex.schedulers.Schedulers;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class HybridMediaItemServiceTest {
    private static byte[] readFixture(String name) throws IOException {
        String dir = System.getProperty("smarttube.rust.fixtures.dir");
        File file = new File(dir != null ? dir : "../rust-core/fixtures", name);
        return Files.readAllBytes(file.toPath());
    }

    private MediaItemService newStubDelegate(AtomicInteger delegateCalls) {
        return (MediaItemService) Proxy.newProxyInstance(
                MediaItemService.class.getClassLoader(),
                new Class<?>[]{MediaItemService.class},
                (proxy, method, args) -> {
                    delegateCalls.incrementAndGet();
                    return null;
                }
        );
    }

    @Before
    public void setUp() {
        RxAndroidPlugins.setInitMainThreadSchedulerHandler(c -> Schedulers.trampoline());
        RxAndroidPlugins.setMainThreadSchedulerHandler(s -> Schedulers.trampoline());
        RustCoreBridge.setEnabled(true);
        ServiceManagerProvider.setRustMediaExtensionsEnabled(true);
        assertTrue("Expected Rust core to load: " + RustCoreBridge.getLoadError(),
                RustCoreBridge.isAvailable());
        RustCoreBridge.clearMediaExtensionsCache();
    }

    @After
    public void tearDown() {
        RustCoreBridge.setEnabled(true);
        ServiceManagerProvider.setRustMediaExtensionsEnabled(true);
        RustCoreBridge.clearMediaExtensionsCache();
        RxAndroidPlugins.reset();
    }

    @Test
    public void sponsorBlockCachesHitsNegativeHitsCanonicalKeysAndExpires() throws Exception {
        byte[] typical = readFixture("sponsorblock_typical.json");
        AtomicInteger delegateCalls = new AtomicInteger();
        AtomicInteger httpCalls = new AtomicInteger();
        AtomicReference<String> lastUrl = new AtomicReference<>();
        AtomicReference<HybridMediaItemService.HttpFetchResult> nextResponse =
                new AtomicReference<>(new HybridMediaItemService.HttpFetchResult(200, typical, false));
        AtomicLong clock = new AtomicLong(1_000L);
        AtomicBoolean altServer = new AtomicBoolean(false);

        HybridMediaItemService service = new HybridMediaItemService(
                newStubDelegate(delegateCalls),
                url -> {
                    httpCalls.incrementAndGet();
                    lastUrl.set(url);
                    return nextResponse.get();
                },
                clock::get,
                altServer::get,
                () -> '.'
        );

        Set<String> catsA = new LinkedHashSet<>(Arrays.asList("sponsor", "intro"));
        Set<String> catsB = new LinkedHashSet<>(Arrays.asList("intro", "sponsor"));

        List<SponsorSegment> first = service.getSponsorSegments("vid1", catsA);
        assertNotNull(first);
        assertEquals(9, first.size());
        assertEquals(1, httpCalls.get());
        assertTrue(lastUrl.get().startsWith("https://sponsor.ajay.app/api/skipSegments?"));
        assertTrue(lastUrl.get().contains("videoID=vid1"));

        // Different Set iteration order hits same canonical cache key
        List<SponsorSegment> second = service.getSponsorSegments("vid1", catsB);
        assertNotNull(second);
        assertEquals(9, second.size());
        assertEquals(1, httpCalls.get());

        // Alt server uses a distinct cache key and endpoint
        altServer.set(true);
        List<SponsorSegment> alt = service.getSponsorSegments("vid1", catsA);
        assertNotNull(alt);
        assertEquals(2, httpCalls.get());
        assertTrue(lastUrl.get().startsWith("https://api.sponsor.ajay.app/api/skipSegments?"));

        // Different category set uses a distinct cache key
        altServer.set(false);
        nextResponse.set(new HybridMediaItemService.HttpFetchResult(404, null, false));
        assertNull(service.getSponsorSegments("vid1", new HashSet<>(Collections.singletonList("outro"))));
        assertEquals(3, httpCalls.get());
        // Negative hit is cached
        assertNull(service.getSponsorSegments("vid1", new HashSet<>(Collections.singletonList("outro"))));
        assertEquals(3, httpCalls.get());

        // Expire positive TTL (15 min)
        nextResponse.set(new HybridMediaItemService.HttpFetchResult(200, typical, false));
        clock.addAndGet(15 * 60 * 1_000L);
        assertNotNull(service.getSponsorSegments("vid1", catsA));
        assertEquals(4, httpCalls.get());

        // Manual cache clear forces re-fetch
        RustCoreBridge.clearMediaExtensionsCache();
        assertNotNull(service.getSponsorSegments("vid1", catsA));
        assertEquals(5, httpCalls.get());
        assertEquals(0, delegateCalls.get());
    }

    @Test
    public void deArrowAndRydCachePositiveAndNegativeAndSkipServerErrors() throws Exception {
        byte[] deArrowJson = readFixture("dearrow_typical.json");
        byte[] rydJson = readFixture("ryd_typical.json");
        AtomicInteger delegateCalls = new AtomicInteger();
        AtomicInteger httpCalls = new AtomicInteger();
        AtomicReference<HybridMediaItemService.HttpFetchResult> nextResponse = new AtomicReference<>();
        AtomicLong clock = new AtomicLong(5_000L);

        HybridMediaItemService service = new HybridMediaItemService(
                newStubDelegate(delegateCalls),
                url -> {
                    httpCalls.incrementAndGet();
                    return nextResponse.get();
                },
                clock::get,
                () -> false,
                () -> '.'
        );

        // DeArrow positive cache
        nextResponse.set(new HybridMediaItemService.HttpFetchResult(200, deArrowJson, false));
        DeArrowData d1 = service.getDeArrowDataObserve("vidD").blockingFirst();
        DeArrowData d2 = service.getDeArrowDataObserve("vidD").blockingFirst();
        assertEquals("How To Fix Bugs", d1.getTitle());
        assertEquals("How To Fix Bugs", d2.getTitle());
        assertEquals(1, httpCalls.get());

        // DeArrow 404 negative cache (fromCallable emits error on null, matching YouTubeMediaItemService)
        nextResponse.set(new HybridMediaItemService.HttpFetchResult(404, null, false));
        assertTrue(service.getDeArrowDataObserve("vidMissing").onErrorResumeNext(io.reactivex.Observable.empty()).toList().blockingGet().isEmpty());
        assertTrue(service.getDeArrowDataObserve("vidMissing").onErrorResumeNext(io.reactivex.Observable.empty()).toList().blockingGet().isEmpty());
        assertEquals(2, httpCalls.get());
        // Batch DeArrow skips nulls cleanly
        assertTrue(service.getDeArrowDataObserve(Collections.singletonList("vidMissing")).toList().blockingGet().isEmpty());
        assertEquals(2, httpCalls.get());

        // RYD 500 error MUST NOT be cached
        nextResponse.set(new HybridMediaItemService.HttpFetchResult(500, null, false));
        assertNull(service.getDislikeData("vidR"));
        assertEquals(3, httpCalls.get());

        // RYD positive cache
        nextResponse.set(new HybridMediaItemService.HttpFetchResult(200, rydJson, false));
        DislikeData r1 = service.getDislikeData("vidR");
        DislikeData r2 = service.getDislikeData("vidR");
        assertNotNull(r1);
        assertNotNull(r2);
        assertEquals("1.2M", r1.getLikeCount());
        assertEquals("45.7K", r1.getDislikeCount());
        assertEquals(9_876_543_210L, r1.getViewCount());
        assertEquals(4, httpCalls.get());

        // Network error MUST NOT be cached
        nextResponse.set(new HybridMediaItemService.HttpFetchResult(0, null, true));
        assertNull(service.getDislikeData("vidErr"));
        assertNull(service.getDislikeData("vidErr"));
        assertEquals(6, httpCalls.get());
        assertEquals(0, delegateCalls.get());
    }

    @Test
    public void disablingFeatureFlagRoutesDirectlyToDelegate() {
        AtomicInteger delegateCalls = new AtomicInteger();
        AtomicInteger httpCalls = new AtomicInteger();

        HybridMediaItemService service = new HybridMediaItemService(
                newStubDelegate(delegateCalls),
                url -> {
                    httpCalls.incrementAndGet();
                    return new HybridMediaItemService.HttpFetchResult(500, null, false);
                },
                System::currentTimeMillis,
                () -> false,
                () -> '.'
        );

        ServiceManagerProvider.setRustMediaExtensionsEnabled(false);
        assertNull(service.getSponsorSegments("vid1"));
        assertNull(service.getSponsorSegments("vid1", Collections.singleton("sponsor")));
        assertNull(service.getSponsorSegmentsObserve("vid1"));
        assertNull(service.getDeArrowDataObserve("vid1"));
        assertNull(service.getDeArrowDataObserve(Collections.singletonList("vid1")));
        assertNull(service.getDislikeDataObserve("vid1"));

        assertEquals(0, httpCalls.get());
        assertEquals(6, delegateCalls.get());
    }

    @Test
    public void deArrowBatchAbortsImmediatelyOnNetworkError() {
        AtomicInteger delegateCalls = new AtomicInteger();
        AtomicInteger httpCalls = new AtomicInteger();

        HybridMediaItemService service = new HybridMediaItemService(
                newStubDelegate(delegateCalls),
                url -> {
                    httpCalls.incrementAndGet();
                    return new HybridMediaItemService.HttpFetchResult(0, null, true);
                },
                System::currentTimeMillis,
                () -> false,
                () -> '.'
        );

        List<DeArrowData> results = service
                .getDeArrowDataObserve(Arrays.asList("v1", "v2", "v3", "v4"))
                .toList()
                .blockingGet();

        assertTrue(results.isEmpty());
        assertEquals("Batch must abort after first networkError instead of stalling", 1, httpCalls.get());
        assertEquals(0, delegateCalls.get());
    }
}
