package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.content.Context;
import android.content.pm.PackageManager;

import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerEngine;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.service.SidebarService;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class DefaultSettingsTest {
    private Context mContext;

    @Before
    public void setUp() throws Exception {
        mContext = RuntimeEnvironment.getApplication();
        Utils.sHandler.removeCallbacksAndMessages(null);
        GlobalPreferences.instance(mContext);
        clearAppPrefs();
        resetAllSingletons();
    }

    @After
    public void tearDown() throws Exception {
        Utils.sHandler.removeCallbacksAndMessages(null);
        clearAppPrefs();
        resetAllSingletons();
    }

    @Test
    public void mainUiDefaultsMatchBackup() {
        MainUIData ui = MainUIData.instance(mContext);

        assertEquals(8, MainUIData.COLOR_SCHEME_DEFAULT);
        assertEquals(0xFFF48FB1, MainUIData.ACCENT_COLOR_DEFAULT);
        assertEquals(-749647, MainUIData.ACCENT_COLOR_DEFAULT);
        assertEquals(199715714542L, MainUIData.MENU_ITEM_DEFAULT);

        assertEquals(ui.getColorSchemes().get(8), ui.getColorScheme());
        assertTrue(ui.getColorScheme().isMaterialYou);
        assertFalse(ui.getColorScheme().isOled);
        assertEquals(0xFFF48FB1, ui.getAccentColor());
        assertEquals(MainUIData.CARD_PREVIEW_MUTED, ui.getCardPreviewType());

        assertTrue(ui.isMenuItemEnabled(MainUIData.MENU_ITEM_ADD_TO_QUEUE));
        assertTrue(ui.isMenuItemEnabled(MainUIData.MENU_ITEM_SHARE_LINK));
        assertTrue(ui.isMenuItemEnabled(MainUIData.MENU_ITEM_ADD_TO_NEW_PLAYLIST));
        assertTrue(ui.isMenuItemEnabled(MainUIData.MENU_ITEM_SHOW_QUEUE));
        assertTrue(ui.isMenuItemEnabled(MainUIData.MENU_ITEM_TOGGLE_HISTORY));
        assertTrue(ui.isMenuItemEnabled(MainUIData.MENU_ITEM_UPDATE_CHECK));
        assertTrue(ui.isMenuItemEnabled(MainUIData.MENU_ITEM_PLAY_VIDEO_INCOGNITO));
        assertTrue(ui.isMenuItemEnabled(MainUIData.MENU_ITEM_MARK_AS_WATCHED));
        assertTrue(ui.isMenuItemEnabled(MainUIData.MENU_ITEM_EXCLUDE_FROM_CONTENT_BLOCK));
        assertTrue(ui.isMenuItemEnabled(MainUIData.MENU_ITEM_EXIT_FROM_PIP));
        assertFalse(ui.isMenuItemEnabled(MainUIData.MENU_ITEM_ADD_TO_WATCH_LATER));
    }

    @Test
    public void generalDefaultsMatchBackupAndExcludePersonalData() {
        GeneralData general = GeneralData.instance(mContext);

        assertTrue(general.isReturnToLauncherEnabled());
        assertFalse(general.isBridgeCheckEnabled());
        assertFalse(general.isScreensaverDisabled());
        assertEquals(GeneralData.HISTORY_ENABLED, general.getHistoryState());

        assertNull(general.getLastPlaylistId());
        assertNull(general.getLastPlaylistTitle());
    }

    @Test
    public void playerDefaultsMatchBackupWithAndWithoutPip() throws Exception {
        Shadows.shadowOf(mContext.getPackageManager())
                .setSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE, true);
        PlayerData pipPlayer = PlayerData.instance(mContext);

        assertEquals(PlayerData.OK_ONLY_PAUSE, pipPlayer.getOKButtonBehavior());
        assertEquals(PlayerEngine.BACKGROUND_MODE_PIP, pipPlayer.getBackgroundMode());
        assertEquals(PlayerEngine.BUFFER_HIGHEST, pipPlayer.getVideoBufferType());
        assertEquals(R.string.subtitle_yellow_transparent, pipPlayer.getSubtitleStyle().nameResId);
        assertTrue(pipPlayer.isAfrEnabled());
        assertFalse(pipPlayer.isDoubleRefreshRateEnabled());
        assertEquals("", pipPlayer.getAudioLanguage());

        resetSingleton(PlayerData.class, "sInstance");
        Shadows.shadowOf(mContext.getPackageManager())
                .setSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE, false);
        PlayerData noPipPlayer = PlayerData.instance(mContext);

        assertEquals(PlayerEngine.BACKGROUND_MODE_DEFAULT, noPipPlayer.getBackgroundMode());
    }

    @Test
    public void playerTweaksDefaultsMatchBackup() {
        PlayerTweaksData tweaks = PlayerTweaksData.instance(mContext);

        assertEquals(29785587, PlayerTweaksData.PLAYER_BUTTON_DEFAULT);
        assertTrue(tweaks.isChatPlacedLeft());
        assertTrue(tweaks.isQualityInfoBitrateEnabled());
        assertFalse(tweaks.isUIAnimationsEnabled());
        assertFalse(tweaks.isUnsafeAudioFormatsEnabled());
        assertFalse(tweaks.isRememberPositionOfLiveVideosEnabled());

        assertTrue(tweaks.isPlayerButtonEnabled(PlayerTweaksData.PLAYER_BUTTON_VIDEO_ZOOM));
        assertTrue(tweaks.isPlayerButtonEnabled(PlayerTweaksData.PLAYER_BUTTON_PLAYBACK_QUEUE));
        assertTrue(tweaks.isPlayerButtonEnabled(PlayerTweaksData.PLAYER_BUTTON_VIDEO_STATS));
        assertTrue(tweaks.isPlayerButtonEnabled(PlayerTweaksData.PLAYER_BUTTON_VIDEO_ROTATE));
        assertFalse(tweaks.isPlayerButtonEnabled(PlayerTweaksData.PLAYER_BUTTON_PIP));
        assertFalse(tweaks.isPlayerButtonEnabled(PlayerTweaksData.PLAYER_BUTTON_SUBSCRIBE));
        assertFalse(tweaks.isPlayerButtonEnabled(PlayerTweaksData.PLAYER_BUTTON_NEXT));
        assertFalse(tweaks.isPlayerButtonEnabled(PlayerTweaksData.PLAYER_BUTTON_PREVIOUS));
    }

    @Test
    @SuppressWarnings("unchecked")
    public void sponsorBlockDefaultsMatchBackup() throws Exception {
        SponsorBlockData sb = SponsorBlockData.instance(mContext);

        assertTrue(sb.isSponsorBlockEnabled());
        assertEquals(SponsorBlockData.ACTION_SKIP_WITH_TOAST, sb.getAction(SponsorSegment.CATEGORY_SPONSOR));
        assertEquals(SponsorBlockData.ACTION_SKIP_WITH_TOAST, sb.getAction(SponsorSegment.CATEGORY_INTRO));
        assertEquals(SponsorBlockData.ACTION_SHOW_DIALOG, sb.getAction(SponsorSegment.CATEGORY_OUTRO));
        assertEquals(SponsorBlockData.ACTION_SKIP_WITH_TOAST, sb.getAction(SponsorSegment.CATEGORY_INTERACTION));
        assertEquals(SponsorBlockData.ACTION_SKIP_WITH_TOAST, sb.getAction(SponsorSegment.CATEGORY_SELF_PROMO));
        assertEquals(SponsorBlockData.ACTION_SHOW_DIALOG, sb.getAction(SponsorSegment.CATEGORY_MUSIC_OFF_TOPIC));
        assertEquals(SponsorBlockData.ACTION_SHOW_DIALOG, sb.getAction(SponsorSegment.CATEGORY_PREVIEW_RECAP));
        assertEquals(SponsorBlockData.ACTION_DO_NOTHING, sb.getAction(SponsorSegment.CATEGORY_POI_HIGHLIGHT));
        assertEquals(SponsorBlockData.ACTION_DO_NOTHING, sb.getAction(SponsorSegment.CATEGORY_FILLER));

        Set<String> allCategories = sb.getAllCategories();
        assertEquals(9, allCategories.size());
        for (String category : allCategories) {
            assertTrue("Expected color marker enabled for " + category, sb.isColorMarkerEnabled(category));
        }

        Field excludedField = SponsorBlockData.class.getDeclaredField("mExcludedChannels");
        excludedField.setAccessible(true);
        Set<String> excludedChannels = (Set<String>) excludedField.get(sb);
        assertTrue(excludedChannels.isEmpty());
    }

    @Test
    public void deArrowDefaultsAndNullTokenRoundTrip() throws Exception {
        DeArrowData da = DeArrowData.instance(mContext);

        assertTrue(da.isReplaceTitlesEnabled());
        assertTrue(da.isReplaceThumbnailsEnabled());

        da.setReplaceThumbnailsEnabled(false);
        da.persistNow();
        ShadowLooper.shadowMainLooper().idle();
        AppPrefs.instance(mContext).flush();

        resetSingleton(DeArrowData.class, "sInstance");
        resetSingleton(AppPrefs.class, "sInstance");

        DeArrowData reloaded = DeArrowData.instance(mContext);
        assertTrue(reloaded.isReplaceTitlesEnabled());
        assertFalse(reloaded.isReplaceThumbnailsEnabled());
    }

    @Test
    public void remoteControlDefaultsMatchBackup() {
        RemoteControlData remote = RemoteControlData.instance(mContext);

        assertTrue(remote.isDeviceLinkEnabled());
        assertFalse(remote.isDialEnabled());
    }

    @Test
    public void sidebarDefaultsMatchBackup() {
        SidebarService sidebar = SidebarService.instance(mContext);

        List<Integer> actualSectionIds = new ArrayList<>();
        for (Video item : sidebar.getPinnedItems()) {
            actualSectionIds.add(item.sectionId);
        }

        assertEquals(
                Arrays.asList(
                        MediaGroup.TYPE_HOME,
                        MediaGroup.TYPE_MUSIC,
                        MediaGroup.TYPE_HISTORY,
                        MediaGroup.TYPE_USER_PLAYLISTS,
                        MediaGroup.TYPE_SETTINGS
                ),
                actualSectionIds
        );
        assertEquals(MediaGroup.TYPE_HOME, sidebar.getBootSectionId());
        assertTrue(sidebar.isSettingsSectionEnabled());
    }

    private void clearAppPrefs() {
        AppPrefs prefs = AppPrefs.instance(mContext);
        prefs.clear();
        prefs.flush();
    }

    private static void resetAllSingletons() throws Exception {
        resetSingleton(MainUIData.class, "sInstance");
        resetSingleton(GeneralData.class, "sInstance");
        resetSingleton(PlayerData.class, "sInstance");
        resetSingleton(PlayerTweaksData.class, "sInstance");
        resetSingleton(SponsorBlockData.class, "sInstance");
        resetSingleton(DeArrowData.class, "sInstance");
        resetSingleton(RemoteControlData.class, "sInstance");
        resetSingleton(SidebarService.class, "sInstance");
        resetSingleton(AppPrefs.class, "sInstance");
    }

    private static void resetSingleton(Class<?> clazz, String fieldName) throws Exception {
        Field field = clazz.getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(null, null);
    }
}
