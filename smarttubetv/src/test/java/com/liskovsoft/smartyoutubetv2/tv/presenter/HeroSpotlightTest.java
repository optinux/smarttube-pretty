package com.liskovsoft.smartyoutubetv2.tv.presenter;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentHostCallback;
import androidx.leanback.widget.ArrayObjectAdapter;
import androidx.leanback.widget.BrowseFrameLayout;
import androidx.leanback.widget.ClassPresenterSelector;
import androidx.leanback.widget.HeaderItem;
import androidx.leanback.widget.ItemBridgeAdapter;
import androidx.leanback.widget.ListRow;
import androidx.leanback.widget.TitleViewAdapter;
import androidx.leanback.widget.VerticalGridView;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.exoplayer2.ui.PlayerView;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.ViewManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackFragment;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.browse.NavigateTitleView;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.m3e.M3ChipBarView.ChipItem;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.m3e.M3ClockView;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.shadows.ShadowNetworkCapabilities;
import org.robolectric.shadows.ShadowNetworkInfo;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class, qualifiers = "w960dp-h540dp-land-xhdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
public class HeroSpotlightTest {
    private static final int SCREEN_WIDTH_PX = 1920;
    private static final int SCREEN_HEIGHT_PX = 1080;

    private ActivityController<Activity> mActivityController;
    private Activity mActivity;

    @Before
    public void setUp() throws Exception {
        resetAllSingletons();
        resetAutoplayGuardCache();

        mActivityController = Robolectric.buildActivity(Activity.class);
        mActivity = mActivityController.get();
        mActivity.setTheme(R.style.App_Theme_Leanback_Browse);
        mActivityController.create().start().resume().visible();
        configureNetworkState(false, false);
    }

    @After
    public void tearDown() throws Exception {
        Utils.sHandler.removeCallbacksAndMessages(null);
        if (mActivityController != null) {
            mActivityController.pause().stop().destroy();
        }
        resetAllSingletons();
        resetAutoplayGuardCache();
    }

    @Test
    public void heroAutoplayIgnoresCardPreviewDisabledSetting() {
        MainUIData uiData = MainUIData.instance(mActivity);
        HeroPreviewController controller = createPreviewController();
        Video video = createSampleVideo("vid_1", "Sample Video", "Sample Channel");

        uiData.setCardPreviewType(MainUIData.CARD_PREVIEW_DISABLED);
        assertTrue(controller.canStartVideoPreview(video));

        uiData.setCardPreviewType(MainUIData.CARD_PREVIEW_MUTED);
        assertTrue(controller.canStartVideoPreview(video));

        uiData.setCardPreviewType(MainUIData.CARD_PREVIEW_FULL);
        assertTrue(controller.canStartVideoPreview(video));
    }

    @Test
    public void heroAutoplayRespectsItemNetworkPowerAndBackgroundGuards() throws Exception {
        HeroPreviewController controller = createPreviewController();
        Video validVideo = createSampleVideo("vid_1", "Sample Video", "Sample Channel");
        Video upcomingVideo = createSampleVideo("vid_2", "Upcoming", "Channel");
        upcomingVideo.isUpcoming = true;
        Video missingIdVideo = createSampleVideo(null, "No ID", "Channel");

        assertFalse(controller.canStartVideoPreview(null));
        assertFalse(controller.canStartVideoPreview(upcomingVideo));
        assertFalse(controller.canStartVideoPreview(missingIdVideo));
        assertTrue(controller.canStartVideoPreview(validVideo));

        // Power save mode blocks autoplay
        resetAutoplayGuardCache();
        configureNetworkState(false, true);
        assertFalse(controller.canStartVideoPreview(validVideo));

        // Metered network blocks autoplay
        resetAutoplayGuardCache();
        configureNetworkState(true, false);
        assertFalse(controller.canStartVideoPreview(validVideo));

        // Background playback blocks autoplay
        resetAutoplayGuardCache();
        configureNetworkState(false, false);
        ActivityController<FragmentActivity> hostController = Robolectric.buildActivity(FragmentActivity.class);
        FragmentActivity hostActivity = hostController.create().start().resume().visible().get();
        try {
            PlaybackFragment fakeBackgroundFragment = new PlaybackFragment() {
                @Override
                public boolean isEngineBlocked() {
                    return true;
                }

                @Override
                public boolean isEngineInitialized() {
                    return true;
                }

                @Override
                public Video getVideo() {
                    return null;
                }
            };
            Field hostField = Fragment.class.getDeclaredField("mHost");
            hostField.setAccessible(true);
            hostField.set(fakeBackgroundFragment, new FragmentHostCallback<FragmentActivity>(
                    hostActivity, new Handler(Looper.getMainLooper()), 0) {
                @Override
                public FragmentActivity onGetHost() {
                    return hostActivity;
                }
            });
            PlaybackPresenter playbackPresenter = PlaybackPresenter.instance(hostActivity);
            playbackPresenter.setContext(hostActivity);
            playbackPresenter.setView(fakeBackgroundFragment);
            assertTrue(playbackPresenter.isRunningInBackground());
            assertFalse(controller.canStartVideoPreview(validVideo));
        } finally {
            hostController.pause().stop().destroy();
        }
    }

    @Test
    public void setResumedTrueAfterReleaseRestartsPreviewLoading() throws Exception {
        HeroPreviewController controller = createPreviewController();
        Video video = createSampleVideo("vid_resume", "Resume Test", "Channel");

        // Seed a fresh unplayable cached format so resumeIfNeeded() deterministically runs
        // prepareFromFormatInfo() -> fallbackToThumbnail() without hitting the network.
        MediaItemFormatInfo unplayableInfo = (MediaItemFormatInfo) Proxy.newProxyInstance(
                MediaItemFormatInfo.class.getClassLoader(),
                new Class<?>[]{MediaItemFormatInfo.class},
                (proxy, method, args) -> {
                    if ("isUnplayable".equals(method.getName())) {
                        return true;
                    }
                    Class<?> ret = method.getReturnType();
                    if (ret == boolean.class) return false;
                    if (ret == int.class) return 0;
                    if (ret == long.class) return 0L;
                    if (ret == float.class) return 0f;
                    return null;
                });
        Field cacheField = HeroPreviewController.class.getDeclaredField("mFormatCache");
        cacheField.setAccessible(true);
        @SuppressWarnings("unchecked")
        LruCache<String, Object> formatCache = (LruCache<String, Object>) cacheField.get(controller);
        Class<?> cachedFormatClass = Class.forName(
                HeroPreviewController.class.getName() + "$CachedFormat");
        Constructor<?> ctor = cachedFormatClass.getDeclaredConstructor(MediaItemFormatInfo.class);
        ctor.setAccessible(true);
        formatCache.put(video.videoId, ctor.newInstance(unplayableInfo));

        Field abortedField = HeroPreviewController.class.getDeclaredField("mAbortedToThumbnail");
        abortedField.setAccessible(true);
        Field isResumedField = HeroPreviewController.class.getDeclaredField("mIsResumed");
        isResumedField.setAccessible(true);

        controller.setHeroVisible(true);
        controller.bindVideo(video, null);
        assertTrue("Initial bind should invoke prepareFromFormatInfo", abortedField.getBoolean(controller));

        // Simulate triggerWatch() / onHostStop() calling release() while mIsResumed remains true
        controller.release();
        assertTrue(isResumedField.getBoolean(controller));
        assertFalse(abortedField.getBoolean(controller));

        // Subsequent setResumed(true) must resume rather than early-returning
        controller.setResumed(true);
        assertTrue("setResumed(true) after release() must invoke resumeIfNeeded()",
                abortedField.getBoolean(controller));
    }

    @Test
    public void geometryCentersHeroWithShelfChipsInTvRedesign() {
        MainUIData.instance(mActivity).setTvRedesignEnabled(true);
        ViewUtil.applyTvRedesignThemeOverlay(mActivity, false);
        GeometryFixture f = buildFixture(true, true, View.VISIBLE);
        performLayoutPasses(f.browseFrame, 8);

        Metrics m = measureMetrics(f);
        assertCentered(m, true);
        assertEquals(expectedBaselineBottom(true), m.wrapperBottom);

        // Verify idempotence across repeated layout passes
        performLayoutPasses(f.browseFrame, 6);
        Metrics m2 = measureMetrics(f);
        assertEquals(m.cardTop, m2.cardTop);
        assertEquals(m.cardHeight, m2.cardHeight);
        assertEquals(m.wrapperPaddingBottom, m2.wrapperPaddingBottom);
        assertEquals(m.wrapperBottom, m2.wrapperBottom);
    }

    @Test
    public void geometryCentersHeroWithListRowInTvRedesign() {
        MainUIData.instance(mActivity).setTvRedesignEnabled(true);
        ViewUtil.applyTvRedesignThemeOverlay(mActivity, false);
        GeometryFixture f = buildFixture(false, true, View.VISIBLE);
        performLayoutPasses(f.browseFrame, 8);

        Metrics m = measureMetrics(f);
        assertCentered(m, true);
        assertEquals(expectedBaselineBottom(true), m.wrapperBottom);
    }

    @Test
    public void geometryCentersHeroWithShelfChipsInClassicTheme() {
        MainUIData.instance(mActivity).setTvRedesignEnabled(false);
        GeometryFixture f = buildFixture(true, false, View.VISIBLE);
        performLayoutPasses(f.browseFrame, 8);

        Metrics m = measureMetrics(f);
        assertCentered(m, false);
        assertEquals(expectedBaselineBottom(false), m.wrapperBottom);
    }

    @Test
    public void geometryRecentersWhenShelfChipsInsertedDynamically() {
        MainUIData.instance(mActivity).setTvRedesignEnabled(true);
        ViewUtil.applyTvRedesignThemeOverlay(mActivity, false);
        GeometryFixture f = buildFixture(false, true, View.VISIBLE);
        performLayoutPasses(f.browseFrame, 8);

        Metrics before = measureMetrics(f);
        assertCentered(before, true);

        // Dynamically insert ShelfChipRow at index 1 and trigger hook used by MultipleRowsFragment
        ShelfChipRow chipRow = new ShelfChipRow(pos -> {
        });
        chipRow.setChips(Arrays.asList(
                new ChipItem(2, "Recommended"),
                new ChipItem(3, "Latest")), 0);
        f.rowsAdapter.add(1, chipRow);
        f.heroPresenter.onAdjacentRowChanged();
        performLayoutPasses(f.browseFrame, 8);

        Metrics after = measureMetrics(f);
        assertCentered(after, true);
        assertEquals(before.wrapperBottom, after.wrapperBottom);
        assertTrue("Expected non-zero chip row top inset", after.nextInset > 0);
    }

    @Test
    public void geometryCentersHeroWhenTitleStartsInvisibleThenBecomesVisible() {
        MainUIData.instance(mActivity).setTvRedesignEnabled(true);
        ViewUtil.applyTvRedesignThemeOverlay(mActivity, false);
        GeometryFixture f = buildFixture(true, true, View.INVISIBLE);
        performLayoutPasses(f.browseFrame, 4);

        f.titleView.setVisibility(View.VISIBLE);
        performLayoutPasses(f.browseFrame, 8);

        Metrics m = measureMetrics(f);
        assertCentered(m, true);
        assertEquals(expectedBaselineBottom(true), m.wrapperBottom);
    }

    @Test
    public void geometryFallsBackToLaidOutTitleBoundsWhenTitleStaysInvisible() {
        MainUIData.instance(mActivity).setTvRedesignEnabled(true);
        ViewUtil.applyTvRedesignThemeOverlay(mActivity, false);
        GeometryFixture f = buildFixture(true, true, View.INVISIBLE);
        // Exceed MAX_GEOMETRY_RETRIES (45) so fallback triggers
        performLayoutPasses(f.browseFrame, 55);

        Metrics m = measureMetrics(f);
        assertCentered(m, true);
        assertEquals(expectedBaselineBottom(true), m.wrapperBottom);
    }

    private void assertCentered(Metrics m, boolean tvRedesign) {
        float density = mActivity.getResources().getDisplayMetrics().density;
        int minGapPx = Math.round(12f * density);
        assertTrue("gapAbove (" + m.gapAbove + "px) < 12dp (" + minGapPx + "px)", m.gapAbove >= minGapPx);
        assertTrue("Hero not vertically centered: gapAbove=" + m.gapAbove
                        + "px gapBelow=" + m.gapBelow + "px diff=" + (m.gapAbove - m.gapBelow) + "px",
                Math.abs(m.gapAbove - m.gapBelow) <= 2);
    }

    private int expectedBaselineBottom(boolean tvRedesign) {
        int marginTop = resolveThemeDimen(
                mActivity, androidx.leanback.R.attr.browseRowsMarginTop, R.dimen.lb_browse_rows_margin_top);
        int baseHeight = mActivity.getResources().getDimensionPixelSize(
                tvRedesign ? R.dimen.tv_hero_spotlight_baseline_height : R.dimen.hero_spotlight_baseline_height);
        int basePadBottom = Math.round(12f * mActivity.getResources().getDisplayMetrics().density);
        return marginTop + baseHeight + basePadBottom;
    }

    private HeroPreviewController createPreviewController() {
        PlayerView playerView = new PlayerView(mActivity);
        return new HeroPreviewController(
                mActivity,
                playerView,
                new HeroPreviewController.Listener() {
                    @Override
                    public void onAutoAdvance() {
                    }

                    @Override
                    public void onPlaybackProgress(float fraction) {
                    }
                });
    }

    private void configureNetworkState(boolean metered, boolean powerSave) {
        ConnectivityManager cm = (ConnectivityManager) mActivity.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm != null) {
            NetworkInfo info = ShadowNetworkInfo.newInstance(
                    NetworkInfo.DetailedState.CONNECTED,
                    metered ? ConnectivityManager.TYPE_MOBILE : ConnectivityManager.TYPE_WIFI,
                    0, true, NetworkInfo.State.CONNECTED);
            Shadows.shadowOf(cm).setActiveNetworkInfo(info);
            NetworkCapabilities caps = ShadowNetworkCapabilities.newInstance();
            if (!metered) {
                Shadows.shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
            }
            Shadows.shadowOf(cm).setNetworkCapabilities(cm.getActiveNetwork(), caps);
        }
        PowerManager pm = (PowerManager) mActivity.getSystemService(Context.POWER_SERVICE);
        if (pm != null) {
            Shadows.shadowOf(pm).setIsPowerSaveMode(powerSave);
        }
    }

    private static final class GeometryFixture {
        BrowseFrameLayout browseFrame;
        VerticalGridView gridView;
        NavigateTitleView titleView;
        HeroSpotlightPresenter heroPresenter;
        ArrayObjectAdapter rowsAdapter;
    }

    private static final class Metrics {
        int wrapperBottom;
        int wrapperPaddingBottom;
        int cardTop;
        int cardHeight;
        int nextInset;
        int gapAbove;
        int gapBelow;
    }

    private GeometryFixture buildFixture(
            boolean includeShelfChips,
            boolean tvRedesign,
            int initialTitleVisibility) {
        GeometryFixture f = new GeometryFixture();
        f.browseFrame = new BrowseFrameLayout(mActivity);
        f.browseFrame.setId(R.id.browse_frame);

        LayoutInflater inflater = LayoutInflater.from(mActivity);
        f.gridView = (VerticalGridView) inflater.inflate(
                androidx.leanback.R.layout.lb_rows_fragment, f.browseFrame, false);
        f.browseFrame.addView(f.gridView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        f.titleView = (NavigateTitleView) inflater.inflate(
                R.layout.lb_browse_title, f.browseFrame, false);
        f.browseFrame.addView(f.titleView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int browseRowsMarginTop = resolveThemeDimen(
                mActivity, androidx.leanback.R.attr.browseRowsMarginTop, R.dimen.lb_browse_rows_margin_top);

        f.gridView.setItemAlignmentViewId(R.id.row_content);
        f.gridView.setItemAlignmentOffset(0);
        f.gridView.setItemAlignmentOffsetPercent(VerticalGridView.ITEM_ALIGN_OFFSET_PERCENT_DISABLED);
        f.gridView.setItemAlignmentOffsetWithPadding(true);
        f.gridView.setWindowAlignmentOffset(browseRowsMarginTop);
        f.gridView.setWindowAlignmentOffsetPercent(VerticalGridView.WINDOW_ALIGN_OFFSET_PERCENT_DISABLED);
        f.gridView.setWindowAlignment(VerticalGridView.WINDOW_ALIGN_NO_EDGE);
        f.gridView.setClipChildren(false);
        if (tvRedesign) {
            int safeVerticalPx = mActivity.getResources().getDimensionPixelSize(R.dimen.tv_safe_margin_vertical);
            f.gridView.setPaddingRelative(
                    f.gridView.getPaddingStart(),
                    f.gridView.getPaddingTop(),
                    f.gridView.getPaddingEnd(),
                    Math.max(f.gridView.getPaddingBottom(), safeVerticalPx));
            f.gridView.setClipToPadding(false);
        }

        f.heroPresenter = new HeroSpotlightPresenter();
        // Keep preview playback paused during layout geometry tests so no network calls fire
        f.heroPresenter.onHostPause();
        ClassPresenterSelector selector = new ClassPresenterSelector();
        selector.addClassPresenter(HeroSpotlightRow.class, f.heroPresenter);
        selector.addClassPresenter(ShelfChipRow.class, new ShelfChipPresenter());
        selector.addClassPresenter(ListRow.class, new CustomListRowPresenter());

        f.rowsAdapter = new ArrayObjectAdapter(selector);
        Video v1 = createSampleVideo("v1", "Hero Video Title", "Channel A");
        Video v2 = createSampleVideo("v2", "Second Video", "Channel B");
        f.rowsAdapter.add(new HeroSpotlightRow("Home", Arrays.asList(v1, v2),
                new HeroSpotlightRow.OnHeroActionListener() {
                    @Override
                    public void onWatchClicked(Video video, long previewPositionMs) {
                    }

                    @Override
                    public void onVideoHighlighted(Video video) {
                    }
                }));

        if (includeShelfChips) {
            ShelfChipRow chipRow = new ShelfChipRow(pos -> {
            });
            chipRow.setChips(Arrays.asList(
                    new ChipItem(2, "Recommended"),
                    new ChipItem(3, "Latest")), 0);
            f.rowsAdapter.add(chipRow);
        }

        ArrayObjectAdapter cardAdapter = new ArrayObjectAdapter(new VideoCardPresenter());
        cardAdapter.add(v1);
        cardAdapter.add(v2);
        f.rowsAdapter.add(new ListRow(new HeaderItem("Recommended"), cardAdapter));

        f.gridView.setAdapter(new ItemBridgeAdapter(f.rowsAdapter));

        mActivity.setContentView(f.browseFrame, new ViewGroup.LayoutParams(SCREEN_WIDTH_PX, SCREEN_HEIGHT_PX));
        f.titleView.updateComponentsVisibility(TitleViewAdapter.FULL_VIEW_VISIBLE);
        f.titleView.setSettingsMode(false, false);
        f.titleView.setTitle("SmartTube");
        f.titleView.setVisibility(initialTitleVisibility);
        return f;
    }

    private void performLayoutPasses(View root, int passes) {
        for (int i = 0; i < passes; i++) {
            int wSpec = View.MeasureSpec.makeMeasureSpec(SCREEN_WIDTH_PX, View.MeasureSpec.EXACTLY);
            int hSpec = View.MeasureSpec.makeMeasureSpec(SCREEN_HEIGHT_PX, View.MeasureSpec.EXACTLY);
            root.measure(wSpec, hSpec);
            root.layout(0, 0, SCREEN_WIDTH_PX, SCREEN_HEIGHT_PX);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
        }
    }

    private Metrics measureMetrics(GeometryFixture f) {
        int[] loc = new int[2];
        f.titleView.getLocationInWindow(loc);
        int titleTop = loc[1];
        int titleContentBottom = titleTop + Math.max(
                f.titleView.getPaddingTop(),
                f.titleView.getHeight() - f.titleView.getPaddingBottom());
        int lowestVisible = f.titleView.getVisibility() == View.VISIBLE
                ? findLowestVisibleBottom(f.titleView, loc) : 0;
        int topBarRef = Math.max(lowestVisible, titleContentBottom);

        RecyclerView.ViewHolder vh0 = f.gridView.findViewHolderForAdapterPosition(0);
        RecyclerView.ViewHolder vh1 = f.gridView.findViewHolderForAdapterPosition(1);
        assertNotNull(vh0);
        assertNotNull(vh1);

        View wrapper = vh0.itemView;
        View card = wrapper.findViewById(R.id.hero_spotlight_card);
        View nextRow = vh1.itemView;

        Metrics m = new Metrics();
        m.wrapperBottom = wrapper.getBottom();
        m.wrapperPaddingBottom = wrapper.getPaddingBottom();
        // Use unscaled layout coordinates so radial focus zoom does not skew bounds
        m.cardTop = wrapper.getTop() + card.getTop();
        m.cardHeight = card.getHeight();
        int cardBottom = m.cardTop + m.cardHeight;

        int nextVisibleTop = nextRow.getTop() + findHighestVisibleTopOffset(nextRow, 0);
        m.nextInset = nextVisibleTop - nextRow.getTop();
        m.gapAbove = m.cardTop - topBarRef;
        m.gapBelow = nextVisibleTop - cardBottom;
        return m;
    }

    private static int findLowestVisibleBottom(View root, int[] loc) {
        if (root.getVisibility() != View.VISIBLE || root.getAlpha() <= 0.05f
                || root.getWidth() <= 0 || root.getHeight() <= 0) {
            return 0;
        }
        if (root instanceof ViewGroup && !(root instanceof M3ClockView)) {
            ViewGroup vg = (ViewGroup) root;
            int maxBottom = 0;
            for (int i = 0; i < vg.getChildCount(); i++) {
                maxBottom = Math.max(maxBottom, findLowestVisibleBottom(vg.getChildAt(i), loc));
            }
            return maxBottom;
        }
        if (root instanceof TextView && ((TextView) root).getText().length() == 0) {
            return 0;
        }
        root.getLocationInWindow(loc);
        return loc[1] + Math.round(root.getHeight() * root.getScaleY());
    }

    private static int findHighestVisibleTopOffset(View view, int topInRow) {
        if (view.getVisibility() != View.VISIBLE || view.getAlpha() <= 0.05f
                || view.getWidth() <= 0 || view.getHeight() <= 0) {
            return Integer.MAX_VALUE;
        }
        if (view instanceof TextView) {
            return ((TextView) view).getText().length() == 0 ? Integer.MAX_VALUE : topInRow;
        }
        if (view.getBackground() != null && !(view instanceof RecyclerView)) {
            return topInRow;
        }
        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            int minTop = Integer.MAX_VALUE;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View child = vg.getChildAt(i);
                int childTop = topInRow + child.getTop() - vg.getScrollY();
                minTop = Math.min(minTop, findHighestVisibleTopOffset(child, childTop));
            }
            return minTop;
        }
        return Integer.MAX_VALUE;
    }

    private static Video createSampleVideo(String id, String title, String author) {
        Video video = new Video();
        video.videoId = id;
        video.title = title;
        video.author = author;
        video.cardImageUrl = "https://example.com/" + id + ".jpg";
        video.bgImageUrl = "https://example.com/" + id + "_bg.jpg";
        return video;
    }

    private static int resolveThemeDimen(Context ctx, int attrRes, int fallbackRes) {
        TypedValue tv = new TypedValue();
        if (ctx.getTheme().resolveAttribute(attrRes, tv, true)) {
            if (tv.type == TypedValue.TYPE_DIMENSION) {
                return TypedValue.complexToDimensionPixelSize(tv.data, ctx.getResources().getDisplayMetrics());
            }
            if (tv.resourceId != 0) {
                return ctx.getResources().getDimensionPixelSize(tv.resourceId);
            }
        }
        return ctx.getResources().getDimensionPixelSize(fallbackRes);
    }

    private static void resetAllSingletons() throws Exception {
        resetSingleton(ViewManager.class, "sInstance");
        resetSingleton(PlaybackPresenter.class, "sInstance");
        resetSingleton(MainUIData.class, "sInstance");
        resetSingleton(GeneralData.class, "sInstance");
        resetSingleton(AppPrefs.class, "sInstance");
    }

    private static void resetAutoplayGuardCache() throws Exception {
        Field lastCheck = HeroPreviewController.class.getDeclaredField("sLastAutoplayGuardCheckMs");
        lastCheck.setAccessible(true);
        lastCheck.setLong(null, 0L);
        Field cached = HeroPreviewController.class.getDeclaredField("sCachedSkipAutoplay");
        cached.setAccessible(true);
        cached.setBoolean(null, false);
    }

    private static void resetSingleton(Class<?> clazz, String fieldName) throws Exception {
        Field field = clazz.getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(null, null);
    }
}
