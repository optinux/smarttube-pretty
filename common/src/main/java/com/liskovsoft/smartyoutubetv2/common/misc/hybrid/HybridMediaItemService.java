package com.liskovsoft.smartyoutubetv2.common.misc.hybrid;

import androidx.annotation.Nullable;

import com.liskovsoft.googlecommon.common.helpers.ServiceHelper;
import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.mediaserviceinterfaces.data.DeArrowData;
import com.liskovsoft.mediaserviceinterfaces.data.DislikeData;
import com.liskovsoft.mediaserviceinterfaces.data.FeedbackEndpoint;
import com.liskovsoft.mediaserviceinterfaces.data.FeedbackReasons;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemStoryboard;
import com.liskovsoft.mediaserviceinterfaces.data.PlaylistInfo;
import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.okhttp.OkHttpManager;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.smartyoutubetv2.rustcore.RustCoreBridge;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustCacheResult;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustDeArrowData;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustDislikeData;
import com.liskovsoft.smartyoutubetv2.rustcore.model.RustSponsorSegment;

import java.io.IOException;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import io.reactivex.Observable;
import okhttp3.HttpUrl;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * {@link MediaItemService} decorator that offloads SponsorBlock, DeArrow, and Return YouTube Dislike
 * JSON parsing and bounded TTL/LRU caching to Rust while keeping HTTP I/O inside Android OkHttp.
 */
public final class HybridMediaItemService implements MediaItemService {
    private static final String TAG = HybridMediaItemService.class.getSimpleName();
    private static final String SPONSOR_URL = "https://sponsor.ajay.app/api/skipSegments";
    private static final String SPONSOR_URL_ALT = "https://api.sponsor.ajay.app/api/skipSegments";
    private static final String DEARROW_BRANDING_URL = "https://sponsor.ajay.app/api/branding";
    private static final String RYD_VOTES_URL = "https://returnyoutubedislikeapi.com/votes";

    interface HttpByteFetcher {
        HttpFetchResult fetch(String url);
    }

    interface Clock {
        long nowMs();
    }

    interface AltServerProvider {
        boolean isAltServerEnabled();
    }

    interface DecimalSeparatorProvider {
        char getDecimalSeparator();
    }

    static final class HttpFetchResult {
        final int statusCode;
        @Nullable
        final byte[] body;
        final boolean networkError;

        HttpFetchResult(int statusCode, @Nullable byte[] body, boolean networkError) {
            this.statusCode = statusCode;
            this.body = body;
            this.networkError = networkError;
        }
    }

    private final MediaItemService mDelegate;
    private final HttpByteFetcher mFetcher;
    private final Clock mClock;
    private final AltServerProvider mAltServerProvider;
    private final DecimalSeparatorProvider mDecimalSepProvider;

    public HybridMediaItemService(MediaItemService delegate) {
        this(
                delegate,
                HybridMediaItemService::fetchWithOkHttp,
                System::currentTimeMillis,
                () -> GlobalPreferences.isInitialized() && GlobalPreferences.sInstance.isContentBlockAltServerEnabled(),
                () -> DecimalFormatSymbols.getInstance().getDecimalSeparator()
        );
    }

    HybridMediaItemService(
            MediaItemService delegate,
            HttpByteFetcher fetcher,
            Clock clock,
            AltServerProvider altServerProvider,
            DecimalSeparatorProvider decimalSepProvider
    ) {
        mDelegate = delegate;
        mFetcher = fetcher;
        mClock = clock;
        mAltServerProvider = altServerProvider;
        mDecimalSepProvider = decimalSepProvider;
    }

    private static boolean useRust() {
        return ServiceManagerProvider.isRustMediaExtensionsEnabled() && RustCoreBridge.isAvailable();
    }

    private static HttpFetchResult fetchWithOkHttp(String url) {
        Request request = new Request.Builder().url(url).get().build();
        try (Response response = OkHttpManager.instance().getClient().newCall(request).execute()) {
            int code = response.code();
            if (response.isSuccessful()) {
                ResponseBody body = response.body();
                return new HttpFetchResult(code, body != null ? body.bytes() : null, false);
            }
            return new HttpFetchResult(code, null, false);
        } catch (IOException e) {
            Log.d(TAG, "HTTP fetch failed for %s: %s", url, e.getMessage());
            return new HttpFetchResult(0, null, true);
        }
    }

    static String buildSponsorCacheKey(boolean altServer, String videoId, @Nullable Set<String> categories) {
        StringBuilder sb = new StringBuilder();
        sb.append(altServer ? "1|" : "0|").append(videoId).append('|');
        if (categories != null && !categories.isEmpty()) {
            TreeSet<String> sorted = new TreeSet<>(categories);
            boolean first = true;
            for (String category : sorted) {
                if (!first) {
                    sb.append(',');
                }
                sb.append(category);
                first = false;
            }
        }
        return sb.toString();
    }

    @Nullable
    private static String buildSponsorUrl(boolean altServer, String videoId, @Nullable Set<String> categories) {
        HttpUrl base = HttpUrl.parse(altServer ? SPONSOR_URL_ALT : SPONSOR_URL);
        if (base == null) {
            return null;
        }
        HttpUrl.Builder builder = base.newBuilder().addQueryParameter("videoID", videoId);
        if (categories != null && !categories.isEmpty()) {
            builder.addEncodedQueryParameter("categories", ServiceHelper.toJsonArrayString(categories));
        }
        return builder.build().toString();
    }

    @Nullable
    private static String buildQueryUrl(String baseUrl, String paramName, String value) {
        HttpUrl base = HttpUrl.parse(baseUrl);
        if (base == null) {
            return null;
        }
        return base.newBuilder().addQueryParameter(paramName, value).build().toString();
    }

    @Nullable
    private static List<SponsorSegment> wrapSponsorSegments(@Nullable List<RustSponsorSegment> segments) {
        if (segments == null || segments.isEmpty()) {
            return null;
        }
        List<SponsorSegment> result = new ArrayList<>(segments.size());
        for (RustSponsorSegment seg : segments) {
            result.add(new SponsorSegmentAdapter(seg));
        }
        return result;
    }

    private static final class SponsorSegmentAdapter implements SponsorSegment {
        private final RustSponsorSegment mSeg;

        SponsorSegmentAdapter(RustSponsorSegment seg) {
            mSeg = seg;
        }

        @Override
        public long getStartMs() {
            return mSeg.startMs;
        }

        @Override
        public long getEndMs() {
            return mSeg.endMs;
        }

        @Override
        public String getCategory() {
            return mSeg.category;
        }

        @Override
        public String getAction() {
            return mSeg.action;
        }
    }

    private static final class DeArrowDataAdapter implements DeArrowData {
        private final RustDeArrowData mData;

        DeArrowDataAdapter(RustDeArrowData data) {
            mData = data;
        }

        @Override
        public String getVideoId() {
            return mData.videoId;
        }

        @Override
        public String getTitle() {
            return mData.title;
        }

        @Override
        public String getThumbnailUrl() {
            return mData.thumbnailUrl;
        }
    }

    private static final class DislikeDataAdapter implements DislikeData {
        private final RustDislikeData mData;

        DislikeDataAdapter(RustDislikeData data) {
            mData = data;
        }

        @Override
        public String getVideoId() {
            return mData.videoId;
        }

        @Override
        public String getLikeCount() {
            return mData.likeCount;
        }

        @Override
        public String getDislikeCount() {
            return mData.dislikeCount;
        }

        @Override
        public long getViewCount() {
            return mData.viewCount;
        }
    }

    private static final class DeArrowFetchOutcome {
        @Nullable
        final DeArrowData data;
        final boolean networkError;

        DeArrowFetchOutcome(@Nullable DeArrowData data, boolean networkError) {
            this.data = data;
            this.networkError = networkError;
        }
    }

    private DeArrowFetchOutcome fetchDeArrowData(@Nullable String videoId) {
        if (videoId == null) {
            return new DeArrowFetchOutcome(null, false);
        }
        long lookupNowMs = mClock.nowMs();
        RustCacheResult<RustDeArrowData> cached = RustCoreBridge.deArrowCacheLookup(videoId, lookupNowMs);
        if (cached.status == RustCacheResult.Status.HIT && cached.value != null) {
            return new DeArrowFetchOutcome(new DeArrowDataAdapter(cached.value), false);
        }
        if (cached.status == RustCacheResult.Status.NEGATIVE_HIT) {
            return new DeArrowFetchOutcome(null, false);
        }

        String url = buildQueryUrl(DEARROW_BRANDING_URL, "videoID", videoId);
        if (url == null) {
            return new DeArrowFetchOutcome(null, false);
        }
        HttpFetchResult response = mFetcher.fetch(url);
        if (response.networkError) {
            return new DeArrowFetchOutcome(null, true);
        }
        long storeNowMs = mClock.nowMs();
        if (response.statusCode == 404 || response.statusCode == 204) {
            RustCoreBridge.deArrowCachePutEmpty(videoId, storeNowMs);
            return new DeArrowFetchOutcome(null, false);
        }
        if (response.statusCode >= 200 && response.statusCode < 300) {
            if (response.body == null || response.body.length == 0) {
                RustCoreBridge.deArrowCachePutEmpty(videoId, storeNowMs);
                return new DeArrowFetchOutcome(null, false);
            }
            RustDeArrowData parsed = RustCoreBridge.deArrowCachePutJson(videoId, response.body, storeNowMs);
            return new DeArrowFetchOutcome(parsed != null ? new DeArrowDataAdapter(parsed) : null, false);
        }
        return new DeArrowFetchOutcome(null, false);
    }

    @Nullable
    private DeArrowData getDeArrowData(@Nullable String videoId) {
        return fetchDeArrowData(videoId).data;
    }

    @Nullable
    DislikeData getDislikeData(@Nullable String videoId) {
        if (videoId == null) {
            return null;
        }
        char decimalSep = mDecimalSepProvider.getDecimalSeparator();
        String cacheKey = videoId + "|" + decimalSep;
        long nowMs = mClock.nowMs();

        RustCacheResult<RustDislikeData> cached = RustCoreBridge.rydCacheLookup(cacheKey, nowMs);
        if (cached.status == RustCacheResult.Status.HIT && cached.value != null) {
            return new DislikeDataAdapter(cached.value);
        }
        if (cached.status == RustCacheResult.Status.NEGATIVE_HIT) {
            return null;
        }

        String url = buildQueryUrl(RYD_VOTES_URL, "videoId", videoId);
        if (url == null) {
            return null;
        }
        HttpFetchResult response = mFetcher.fetch(url);
        if (response.networkError) {
            return null;
        }
        long storeNowMs = mClock.nowMs();
        if (response.statusCode == 404 || response.statusCode == 204) {
            RustCoreBridge.rydCachePutEmpty(cacheKey, storeNowMs);
            return null;
        }
        if (response.statusCode >= 200 && response.statusCode < 300) {
            if (response.body == null || response.body.length == 0) {
                RustCoreBridge.rydCachePutEmpty(cacheKey, storeNowMs);
                return null;
            }
            RustDislikeData parsed = RustCoreBridge.rydCachePutJson(cacheKey, response.body, decimalSep, storeNowMs);
            return parsed != null ? new DislikeDataAdapter(parsed) : null;
        }
        return null;
    }

    @Override
    public List<SponsorSegment> getSponsorSegments(String videoId) {
        return getSponsorSegments(videoId, null);
    }

    @Override
    public List<SponsorSegment> getSponsorSegments(String videoId, Set<String> categories) {
        if (!useRust()) {
            return categories != null && !categories.isEmpty()
                    ? mDelegate.getSponsorSegments(videoId, categories)
                    : mDelegate.getSponsorSegments(videoId);
        }
        if (videoId == null) {
            return null;
        }

        boolean altServer = mAltServerProvider.isAltServerEnabled();
        String cacheKey = buildSponsorCacheKey(altServer, videoId, categories);
        long nowMs = mClock.nowMs();

        RustCacheResult<List<RustSponsorSegment>> cached = RustCoreBridge.sponsorCacheLookup(cacheKey, nowMs);
        if (cached.status == RustCacheResult.Status.HIT) {
            return wrapSponsorSegments(cached.value);
        }
        if (cached.status == RustCacheResult.Status.NEGATIVE_HIT) {
            return null;
        }

        String url = buildSponsorUrl(altServer, videoId, categories);
        if (url == null) {
            return null;
        }
        HttpFetchResult response = mFetcher.fetch(url);
        if (response.networkError) {
            return null;
        }
        long storeNowMs = mClock.nowMs();
        if (response.statusCode == 404 || response.statusCode == 204) {
            RustCoreBridge.sponsorCachePutEmpty(cacheKey, storeNowMs);
            return null;
        }
        if (response.statusCode >= 200 && response.statusCode < 300) {
            if (response.body == null || response.body.length == 0) {
                RustCoreBridge.sponsorCachePutEmpty(cacheKey, storeNowMs);
                return null;
            }
            return wrapSponsorSegments(RustCoreBridge.sponsorCachePutJson(cacheKey, response.body, storeNowMs));
        }
        return null;
    }

    @Override
    public Observable<List<SponsorSegment>> getSponsorSegmentsObserve(String videoId) {
        if (!useRust()) {
            return mDelegate.getSponsorSegmentsObserve(videoId);
        }
        return RxHelper.fromCallable(() -> getSponsorSegments(videoId));
    }

    @Override
    public Observable<List<SponsorSegment>> getSponsorSegmentsObserve(String videoId, Set<String> categories) {
        if (!useRust()) {
            return mDelegate.getSponsorSegmentsObserve(videoId, categories);
        }
        return RxHelper.fromCallable(() -> getSponsorSegments(videoId, categories));
    }

    @Override
    public Observable<DeArrowData> getDeArrowDataObserve(String videoId) {
        if (!useRust()) {
            return mDelegate.getDeArrowDataObserve(videoId);
        }
        return RxHelper.fromCallable(() -> getDeArrowData(videoId));
    }

    @Override
    public Observable<DeArrowData> getDeArrowDataObserve(List<String> videoIds) {
        if (!useRust()) {
            return mDelegate.getDeArrowDataObserve(videoIds);
        }
        return RxHelper.create(emitter -> {
            if (videoIds != null) {
                for (String videoId : videoIds) {
                    if (emitter.isDisposed()) {
                        break;
                    }
                    DeArrowFetchOutcome outcome = fetchDeArrowData(videoId);
                    if (outcome.networkError) {
                        // Fail fast on network/timeout errors instead of serially stalling the entire batch.
                        break;
                    }
                    if (outcome.data != null) {
                        emitter.onNext(outcome.data);
                    }
                }
            }
            emitter.onComplete();
        });
    }

    @Override
    public Observable<DislikeData> getDislikeDataObserve(String videoId) {
        if (!useRust()) {
            return mDelegate.getDislikeDataObserve(videoId);
        }
        return RxHelper.fromCallable(() -> getDislikeData(videoId));
    }

    // ---- Pure delegation for all non-Candidate-2 MediaItemService methods ----

    @Override
    public MediaItemFormatInfo getFormatInfo(MediaItem item) {
        return mDelegate.getFormatInfo(item);
    }

    @Override
    public MediaItemFormatInfo getFormatInfo(String videoId) {
        return mDelegate.getFormatInfo(videoId);
    }

    @Override
    public MediaItemFormatInfo getFormatInfo(String videoId, String clickTrackingParams) {
        return mDelegate.getFormatInfo(videoId, clickTrackingParams);
    }

    @Override
    public MediaItemStoryboard getStoryboard(MediaItem item) {
        return mDelegate.getStoryboard(item);
    }

    @Override
    public MediaItemStoryboard getStoryboard(String videoId) {
        return mDelegate.getStoryboard(videoId);
    }

    @Override
    public MediaItemMetadata getMetadata(MediaItem item) {
        return mDelegate.getMetadata(item);
    }

    @Override
    public MediaItemMetadata getMetadata(String videoId) {
        return mDelegate.getMetadata(videoId);
    }

    @Override
    public MediaItemMetadata getMetadata(String videoId, String playlistId, int playlistIndex, String playlistParams) {
        return mDelegate.getMetadata(videoId, playlistId, playlistIndex, playlistParams);
    }

    @Override
    public void updateHistoryPosition(MediaItem item, float positionSec) {
        mDelegate.updateHistoryPosition(item, positionSec);
    }

    @Override
    public void updateHistoryPosition(String videoId, float positionSec) {
        mDelegate.updateHistoryPosition(videoId, positionSec);
    }

    @Override
    public void setLike(MediaItem item) {
        mDelegate.setLike(item);
    }

    @Override
    public void removeLike(MediaItem item) {
        mDelegate.removeLike(item);
    }

    @Override
    public void setDislike(MediaItem item) {
        mDelegate.setDislike(item);
    }

    @Override
    public void removeDislike(MediaItem item) {
        mDelegate.removeDislike(item);
    }

    @Override
    public void subscribe(MediaItem item) {
        mDelegate.subscribe(item);
    }

    @Override
    public void subscribe(String channelId) {
        mDelegate.subscribe(channelId);
    }

    @Override
    public void unsubscribe(MediaItem item) {
        mDelegate.unsubscribe(item);
    }

    @Override
    public void unsubscribe(String channelId) {
        mDelegate.unsubscribe(channelId);
    }

    @Override
    public void markAsNotInterested(String feedbackToken) {
        mDelegate.markAsNotInterested(feedbackToken);
    }

    @Override
    public FeedbackReasons getFeedbackReasons(String feedbackToken) {
        return mDelegate.getFeedbackReasons(feedbackToken);
    }

    @Override
    public List<String> getFeedbackTokens(FeedbackEndpoint endpoint) {
        return mDelegate.getFeedbackTokens(endpoint);
    }

    @Override
    public List<PlaylistInfo> getPlaylistsInfo(String videoId) {
        return mDelegate.getPlaylistsInfo(videoId);
    }

    @Override
    public void removeFromPlaylist(String playlistId, String videoId) {
        mDelegate.removeFromPlaylist(playlistId, videoId);
    }

    @Override
    public void renamePlaylist(String playlistId, String newName) {
        mDelegate.renamePlaylist(playlistId, newName);
    }

    @Override
    public void setPlaylistOrder(String playlistId, int playlistOrder) {
        mDelegate.setPlaylistOrder(playlistId, playlistOrder);
    }

    @Override
    public void removePlaylist(String playlistId) {
        mDelegate.removePlaylist(playlistId);
    }

    @Override
    public Observable<MediaItemFormatInfo> getFormatInfoObserve(MediaItem item) {
        return mDelegate.getFormatInfoObserve(item);
    }

    @Override
    public Observable<MediaItemFormatInfo> getFormatInfoObserve(String videoId) {
        return mDelegate.getFormatInfoObserve(videoId);
    }

    @Override
    public Observable<MediaItemFormatInfo> getFormatInfoObserve(String videoId, String clickTrackingParams) {
        return mDelegate.getFormatInfoObserve(videoId, clickTrackingParams);
    }

    @Override
    public Observable<MediaItemStoryboard> getStoryboardObserve(MediaItem item) {
        return mDelegate.getStoryboardObserve(item);
    }

    @Override
    public Observable<MediaItemStoryboard> getStoryboardObserve(String videoId) {
        return mDelegate.getStoryboardObserve(videoId);
    }

    @Override
    public Observable<MediaItemMetadata> getMetadataObserve(MediaItem item) {
        return mDelegate.getMetadataObserve(item);
    }

    @Override
    public Observable<MediaItemMetadata> getMetadataObserve(String videoId) {
        return mDelegate.getMetadataObserve(videoId);
    }

    @Override
    public Observable<MediaItemMetadata> getMetadataObserve(String videoId, String playlistId, int playlistIndex, String playlistParams) {
        return mDelegate.getMetadataObserve(videoId, playlistId, playlistIndex, playlistParams);
    }

    @Override
    public Observable<Void> updateHistoryPositionObserve(MediaItem item, float positionSec) {
        return mDelegate.updateHistoryPositionObserve(item, positionSec);
    }

    @Override
    public Observable<Void> updateHistoryPositionObserve(String videoId, float positionSec) {
        return mDelegate.updateHistoryPositionObserve(videoId, positionSec);
    }

    @Override
    public Observable<Void> subscribeObserve(MediaItem item) {
        return mDelegate.subscribeObserve(item);
    }

    @Override
    public Observable<Void> subscribeObserve(String channelId) {
        return mDelegate.subscribeObserve(channelId);
    }

    @Override
    public Observable<Void> unsubscribeObserve(MediaItem item) {
        return mDelegate.unsubscribeObserve(item);
    }

    @Override
    public Observable<Void> unsubscribeObserve(String channelId) {
        return mDelegate.unsubscribeObserve(channelId);
    }

    @Override
    public Observable<Void> markAsNotInterestedObserve(String feedbackToken) {
        return mDelegate.markAsNotInterestedObserve(feedbackToken);
    }

    @Override
    public Observable<FeedbackReasons> getFeedbackReasonsObserve(String feedbackToken) {
        return mDelegate.getFeedbackReasonsObserve(feedbackToken);
    }

    @Override
    public Observable<List<String>> getFeedbackTokensObserve(FeedbackEndpoint endpoint) {
        return mDelegate.getFeedbackTokensObserve(endpoint);
    }

    @Override
    public Observable<Void> setLikeObserve(MediaItem item) {
        return mDelegate.setLikeObserve(item);
    }

    @Override
    public Observable<Void> removeLikeObserve(MediaItem item) {
        return mDelegate.removeLikeObserve(item);
    }

    @Override
    public Observable<Void> setDislikeObserve(MediaItem item) {
        return mDelegate.setDislikeObserve(item);
    }

    @Override
    public Observable<Void> removeDislikeObserve(MediaItem item) {
        return mDelegate.removeDislikeObserve(item);
    }

    @Override
    public Observable<List<PlaylistInfo>> getPlaylistsInfoObserve(String videoId) {
        return mDelegate.getPlaylistsInfoObserve(videoId);
    }

    @Override
    public Observable<Void> addToPlaylistObserve(String playlistId, String videoId) {
        return mDelegate.addToPlaylistObserve(playlistId, videoId);
    }

    @Override
    public Observable<Void> addToPlaylistObserve(String playlistId, MediaItem item) {
        return mDelegate.addToPlaylistObserve(playlistId, item);
    }

    @Override
    public Observable<Void> removeFromPlaylistObserve(String playlistId, String videoId) {
        return mDelegate.removeFromPlaylistObserve(playlistId, videoId);
    }

    @Override
    public Observable<Void> renamePlaylistObserve(String playlistId, String newName) {
        return mDelegate.renamePlaylistObserve(playlistId, newName);
    }

    @Override
    public Observable<Void> setPlaylistOrderObserve(String playlistId, int playlistOrder) {
        return mDelegate.setPlaylistOrderObserve(playlistId, playlistOrder);
    }

    @Override
    public Observable<Void> savePlaylistObserve(String playlistId) {
        return mDelegate.savePlaylistObserve(playlistId);
    }

    @Override
    public Observable<Void> savePlaylistObserve(MediaItem item) {
        return mDelegate.savePlaylistObserve(item);
    }

    @Override
    public Observable<Void> removePlaylistObserve(String playlistId) {
        return mDelegate.removePlaylistObserve(playlistId);
    }

    @Override
    public Observable<Void> createPlaylistObserve(String playlistName, String videoId) {
        return mDelegate.createPlaylistObserve(playlistName, videoId);
    }

    @Override
    public Observable<Void> createPlaylistObserve(String playlistName, MediaItem item) {
        return mDelegate.createPlaylistObserve(playlistName, item);
    }

    @Override
    public Observable<String> getUnlocalizedTitleObserve(String videoId) {
        return mDelegate.getUnlocalizedTitleObserve(videoId);
    }
}
