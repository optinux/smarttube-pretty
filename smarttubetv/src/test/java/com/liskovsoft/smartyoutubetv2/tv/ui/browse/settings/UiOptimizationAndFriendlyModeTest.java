package com.liskovsoft.smartyoutubetv2.tv.ui.browse.settings;

import android.app.Activity;
import android.app.Application;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionCategory;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerTweaksData;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.settings.SettingsHubHelper.RailEntry;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.marqueetextviewcompat.MarqueeTextViewCompat;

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

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class UiOptimizationAndFriendlyModeTest {
    private ActivityController<Activity> mActivityController;
    private Activity mActivity;

    @Before
    public void setUp() throws Exception {
        resetAllSingletons();

        mActivityController = Robolectric.buildActivity(Activity.class);
        mActivity = mActivityController.get();
        mActivity.setTheme(R.style.App_Theme_Leanback_Browse);
        mActivityController.create().start().resume().visible();
    }

    @After
    public void tearDown() throws Exception {
        Utils.sHandler.removeCallbacksAndMessages(null);
        if (mActivityController != null) {
            mActivityController.pause().stop().destroy();
        }
        resetAllSingletons();
    }

    @Test
    public void userFriendlyUiDefaultsOnPersistsAndIsNonDestructive() throws Exception {
        MainUIData mainUIData = MainUIData.instance(mActivity);
        assertTrue(mainUIData.isUserFriendlyUiEnabled());

        mainUIData.setMenuItemDisabled(MainUIData.MENU_ITEM_SHARE_LINK);
        mainUIData.setTopButtonDisabled(MainUIData.TOP_BUTTON_CHANGE_LANGUAGE);
        assertFalse(mainUIData.isMenuItemEnabled(MainUIData.MENU_ITEM_SHARE_LINK));
        assertFalse(mainUIData.isTopButtonEnabled(MainUIData.TOP_BUTTON_CHANGE_LANGUAGE));

        mainUIData.setUserFriendlyUiEnabled(false);
        assertFalse(mainUIData.isUserFriendlyUiEnabled());
        assertFalse(mainUIData.isMenuItemEnabled(MainUIData.MENU_ITEM_SHARE_LINK));
        assertFalse(mainUIData.isTopButtonEnabled(MainUIData.TOP_BUTTON_CHANGE_LANGUAGE));

        // Flush deferred preference persistence and verify reloaded state without clobbering prefs.
        mainUIData.persistNow();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        AppPrefs.instance(mActivity).flush();
        resetAllSingletons();
        MainUIData reloaded = MainUIData.instance(mActivity);
        assertFalse(reloaded.isUserFriendlyUiEnabled());
        assertFalse(reloaded.isMenuItemEnabled(MainUIData.MENU_ITEM_SHARE_LINK));
        assertFalse(reloaded.isTopButtonEnabled(MainUIData.TOP_BUTTON_CHANGE_LANGUAGE));
    }

    @Test
    public void settingsHubFiltersAdvancedCategoriesInUserFriendlyMode() {
        List<SettingsItem> allItems = Arrays.asList(
                new SettingsItem(SettingsItem.ID_ACCOUNTS, "Accounts", () -> {}, -1),
                new SettingsItem(SettingsItem.ID_LANGUAGE, "Language", () -> {}, -1),
                new SettingsItem(SettingsItem.ID_APPEARANCE, "Appearance", () -> {}, -1),
                new SettingsItem(SettingsItem.ID_BROWSE, "Browse", () -> {}, -1),
                new SettingsItem(SettingsItem.ID_SEARCH, "Search", () -> {}, -1),
                new SettingsItem(SettingsItem.ID_VIDEO_AUDIO, "Video & Audio", () -> {}, -1),
                new SettingsItem(SettingsItem.ID_PLAYER_CONTROLS, "Player Controls", () -> {}, -1),
                new SettingsItem(SettingsItem.ID_SUBTITLES, "Subtitles", () -> {}, -1),
                new SettingsItem(SettingsItem.ID_AFR, "AFR", () -> {}, -1),
                new SettingsItem(SettingsItem.ID_SPONSORBLOCK, "SponsorBlock", () -> {}, -1),
                new SettingsItem(SettingsItem.ID_DEARROW, "DeArrow", () -> {}, -1),
                new SettingsItem(SettingsItem.ID_CAST, "Cast", () -> {}, -1),
                new SettingsItem(SettingsItem.ID_REMOTE_KEYS, "Remote Keys", () -> {}, -1),
                new SettingsItem(SettingsItem.ID_SYSTEM_PRIVACY, "System & Privacy", () -> {}, -1),
                new SettingsItem(SettingsItem.ID_BACKUP, "Backup", () -> {}, -1),
                new SettingsItem(SettingsItem.ID_ABOUT, "About", () -> {}, -1)
        );

        MainUIData mainUIData = MainUIData.instance(mActivity);
        mainUIData.setUserFriendlyUiEnabled(true);
        Set<Integer> friendlyIds = extractCategoryIds(SettingsHubHelper.buildRailEntries(mActivity, allItems));

        assertEquals(10, friendlyIds.size());
        assertFalse(friendlyIds.contains(SettingsItem.ID_SEARCH));
        assertFalse(friendlyIds.contains(SettingsItem.ID_PLAYER_CONTROLS));
        assertFalse(friendlyIds.contains(SettingsItem.ID_AFR));
        assertFalse(friendlyIds.contains(SettingsItem.ID_DEARROW));
        assertFalse(friendlyIds.contains(SettingsItem.ID_REMOTE_KEYS));
        assertFalse(friendlyIds.contains(SettingsItem.ID_BACKUP));

        mainUIData.setUserFriendlyUiEnabled(false);
        Set<Integer> fullIds = extractCategoryIds(SettingsHubHelper.buildRailEntries(mActivity, allItems));
        assertEquals(16, fullIds.size());
        assertTrue(fullIds.contains(SettingsItem.ID_SEARCH));
        assertTrue(fullIds.contains(SettingsItem.ID_PLAYER_CONTROLS));
        assertTrue(fullIds.contains(SettingsItem.ID_AFR));
        assertTrue(fullIds.contains(SettingsItem.ID_DEARROW));
        assertTrue(fullIds.contains(SettingsItem.ID_REMOTE_KEYS));
        assertTrue(fullIds.contains(SettingsItem.ID_BACKUP));
    }

    @Test
    public void inlineOptionsRendererLazilyPopulatesCollapsedAccordions() {
        LinearLayout container = new LinearLayout(mActivity);
        container.setOrientation(LinearLayout.VERTICAL);

        List<OptionCategory> categories = new ArrayList<>();
        for (int c = 0; c < 4; c++) {
            List<OptionItem> options = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                options.add(UiOptionItem.from("Option " + i, item -> {}, i == 0));
            }
            categories.add(OptionCategory.radioList("Category " + c, options));
        }

        InlineOptionsRenderer.renderCategories(mActivity, container, categories, new InlineOptionsRenderer.Host() {
            @Override
            public void attachReturnToRailOnLeft(@NonNull View view) {
            }

            @Override
            public void onOptionsMutated() {
            }
        });

        // Each collapsed accordion adds a header row followed by an initially empty LinearLayout.
        assertEquals(8, container.getChildCount());
        View header = container.getChildAt(0);
        LinearLayout listContainer = (LinearLayout) container.getChildAt(1);
        assertEquals(View.GONE, listContainer.getVisibility());
        assertEquals(0, listContainer.getChildCount());

        // First click populates lazily and expands.
        header.performClick();
        assertEquals(View.VISIBLE, listContainer.getVisibility());
        assertEquals(5, listContainer.getChildCount());

        // Second click collapses back to GONE without losing populated rows.
        header.performClick();
        assertEquals(View.GONE, listContainer.getVisibility());
        assertEquals(5, listContainer.getChildCount());
    }

    @Test
    public void marqueeTextViewCompatStopsScrollingWhenHidden() throws Exception {
        MarqueeTextViewCompat marquee = new MarqueeTextViewCompat(mActivity);
        mActivity.setContentView(marquee);
        marquee.setText("A very long title that would overflow and scroll horizontally on TV cards");
        marquee.setEllipsize(TextUtils.TruncateAt.MARQUEE);
        marquee.setSelected(true);

        setField(marquee, "mAttached", true);
        setField(marquee, "mLaidOut", true);
        setField(marquee, "mIsTextFullyVisible", false);

        Field isScrollingField = MarqueeTextViewCompat.class.getDeclaredField("mIsScrolling");
        isScrollingField.setAccessible(true);

        // Simulate visibility change to GONE while marked scrolling.
        isScrollingField.setBoolean(marquee, true);
        marquee.setVisibility(View.GONE);
        assertFalse(isScrollingField.getBoolean(marquee));

        // Restore VISIBLE and verify window visibility GONE also halts scrolling.
        marquee.setVisibility(View.VISIBLE);
        isScrollingField.setBoolean(marquee, true);
        marquee.dispatchWindowVisibilityChanged(View.GONE);
        assertFalse(isScrollingField.getBoolean(marquee));
    }

    @Test
    public void defaultFlagsExcludeVideoStatsAndAddWatchLater() {
        assertEquals(0, PlayerTweaksData.PLAYER_BUTTON_DEFAULT & PlayerTweaksData.PLAYER_BUTTON_VIDEO_STATS);
        assertTrue((MainUIData.MENU_ITEM_DEFAULT & MainUIData.MENU_ITEM_ADD_TO_WATCH_LATER) != 0);
        assertEquals(0, MainUIData.MENU_ITEM_DEFAULT & MainUIData.MENU_ITEM_ADD_TO_NEW_PLAYLIST);
    }

    private static Set<Integer> extractCategoryIds(List<RailEntry> entries) {
        Set<Integer> ids = new HashSet<>();
        for (RailEntry entry : entries) {
            if (entry.type == RailEntry.TYPE_CATEGORY && entry.settingsItem != null) {
                ids.add(entry.settingsItem.id);
            }
        }
        return ids;
    }

    private static void resetAllSingletons() throws Exception {
        resetSingleton(MainUIData.class, "sInstance");
        resetSingleton(PlayerTweaksData.class, "sInstance");
        resetSingleton(GeneralData.class, "sInstance");
        resetSingleton(AppPrefs.class, "sInstance");
    }

    private static void resetSingleton(Class<?> clazz, String fieldName) throws Exception {
        Field field = clazz.getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(null, null);
    }

    private static void setField(Object target, String fieldName, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);
    }
}
