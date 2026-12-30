package com.liskovsoft.smartyoutubetv2.tv.ui.browse.settings;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.text.TextUtils;

import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.sharedutils.locale.LocaleUtility;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.service.SidebarService;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.other.SubtitleManager.SubtitleStyle;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.FormatItem;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.DeArrowData;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData.ColorScheme;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerTweaksData;
import com.liskovsoft.smartyoutubetv2.common.prefs.RemoteControlData;
import com.liskovsoft.smartyoutubetv2.common.prefs.SearchData;
import com.liskovsoft.smartyoutubetv2.common.prefs.SponsorBlockData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.youtubeapi.service.internal.MediaServiceData;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Categorizes SmartTube's settings items into logical M3 Expressive groups and computes live
 * status summaries and helpful descriptions from active preferences.
 */
final class SettingsHubHelper {
    static final class RailEntry {
        static final int TYPE_HEADER = 0;
        static final int TYPE_QUICK_CONTROLS = 1;
        static final int TYPE_CATEGORY = 2;

        final int type;
        final String headerTitle;
        final SettingsItem settingsItem;
        boolean isFirstInGroup;
        boolean isLastInGroup;

        private RailEntry(int type, String headerTitle, SettingsItem settingsItem) {
            this.type = type;
            this.headerTitle = headerTitle;
            this.settingsItem = settingsItem;
        }

        static RailEntry header(String title) {
            return new RailEntry(TYPE_HEADER, title, null);
        }

        static RailEntry quickControls() {
            return new RailEntry(TYPE_QUICK_CONTROLS, null, null);
        }

        static RailEntry category(SettingsItem item) {
            return new RailEntry(TYPE_CATEGORY, null, item);
        }
    }

    private static String sCachedAppVersion;

    private SettingsHubHelper() {
    }

    static List<RailEntry> buildRailEntries(Context ctx, List<SettingsItem> rawItems) {
        List<RailEntry> entries = new ArrayList<>();
        RailEntry quick = RailEntry.quickControls();
        quick.isFirstInGroup = true;
        quick.isLastInGroup = true;
        entries.add(quick);

        if (rawItems == null || rawItems.isEmpty()) {
            return entries;
        }

        boolean userFriendly = MainUIData.instance(ctx).isUserFriendlyUiEnabled();

        List<SettingsItem> accountGroup = new ArrayList<>();
        List<SettingsItem> appearanceGroup = new ArrayList<>();
        List<SettingsItem> playbackGroup = new ArrayList<>();
        List<SettingsItem> extensionsGroup = new ArrayList<>();
        List<SettingsItem> systemGroup = new ArrayList<>();

        for (SettingsItem item : rawItems) {
            if (item == null) {
                continue;
            }
            int id = resolveItemId(item);
            if (userFriendly && (id == SettingsItem.ID_SEARCH
                    || id == SettingsItem.ID_PLAYER_CONTROLS
                    || id == SettingsItem.ID_AFR
                    || id == SettingsItem.ID_DEARROW
                    || id == SettingsItem.ID_REMOTE_KEYS
                    || id == SettingsItem.ID_BACKUP)) {
                continue;
            }
            if (id == SettingsItem.ID_ACCOUNTS || id == SettingsItem.ID_LANGUAGE) {
                accountGroup.add(item);
            } else if (id == SettingsItem.ID_APPEARANCE || id == SettingsItem.ID_BROWSE || id == SettingsItem.ID_SEARCH) {
                appearanceGroup.add(item);
            } else if (id == SettingsItem.ID_VIDEO_AUDIO || id == SettingsItem.ID_PLAYER_CONTROLS
                    || id == SettingsItem.ID_SUBTITLES || id == SettingsItem.ID_AFR) {
                playbackGroup.add(item);
            } else if (id == SettingsItem.ID_SPONSORBLOCK || id == SettingsItem.ID_DEARROW || id == SettingsItem.ID_CAST) {
                extensionsGroup.add(item);
            } else {
                systemGroup.add(item);
            }
        }

        appendGroup(entries, ctx.getString(R.string.settings_group_account), accountGroup);
        appendGroup(entries, ctx.getString(R.string.settings_group_appearance), appearanceGroup);
        appendGroup(entries, ctx.getString(R.string.settings_group_playback), playbackGroup);
        appendGroup(entries, ctx.getString(R.string.settings_group_extensions), extensionsGroup);
        appendGroup(entries, ctx.getString(R.string.settings_group_system), systemGroup);
        return entries;
    }

    private static void appendGroup(List<RailEntry> entries, String title, List<SettingsItem> items) {
        if (items.isEmpty()) {
            return;
        }
        entries.add(RailEntry.header(title));
        for (int i = 0; i < items.size(); i++) {
            RailEntry entry = RailEntry.category(items.get(i));
            entry.isFirstInGroup = i == 0;
            entry.isLastInGroup = i == items.size() - 1;
            entries.add(entry);
        }
    }

    static int resolveItemId(SettingsItem item) {
        if (item == null) {
            return SettingsItem.ID_NONE;
        }
        if (item.id != SettingsItem.ID_NONE) {
            return item.id;
        }
        int res = item.imageResId;
        if (res == R.drawable.settings_account) return SettingsItem.ID_ACCOUNTS;
        if (res == R.drawable.settings_language) return SettingsItem.ID_LANGUAGE;
        if (res == R.drawable.settings_main_ui) return SettingsItem.ID_APPEARANCE;
        if (res == R.drawable.settings_browse) return SettingsItem.ID_BROWSE;
        if (res == R.drawable.settings_search) return SettingsItem.ID_SEARCH;
        if (res == R.drawable.settings_video) return SettingsItem.ID_VIDEO_AUDIO;
        if (res == R.drawable.settings_player) return SettingsItem.ID_PLAYER_CONTROLS;
        if (res == R.drawable.settings_subtitles) return SettingsItem.ID_SUBTITLES;
        if (res == R.drawable.settings_afr) return SettingsItem.ID_AFR;
        if (res == R.drawable.settings_block) return SettingsItem.ID_SPONSORBLOCK;
        if (res == R.drawable.settings_dearrow) return SettingsItem.ID_DEARROW;
        if (res == R.drawable.settings_cast) return SettingsItem.ID_CAST;
        if (res == R.drawable.settings_remote_keys) return SettingsItem.ID_REMOTE_KEYS;
        if (res == R.drawable.settings_app) return SettingsItem.ID_SYSTEM_PRIVACY;
        if (res == R.drawable.settings_backup) return SettingsItem.ID_BACKUP;
        if (res == R.drawable.settings_about) return SettingsItem.ID_ABOUT;
        return SettingsItem.ID_NONE;
    }

    static String getCategoryDescription(Context ctx, SettingsItem item) {
        if (ctx == null || item == null) {
            return "";
        }
        switch (resolveItemId(item)) {
            case SettingsItem.ID_ACCOUNTS:
                return ctx.getString(R.string.settings_desc_account);
            case SettingsItem.ID_LANGUAGE:
                return ctx.getString(R.string.settings_desc_language);
            case SettingsItem.ID_APPEARANCE:
                return ctx.getString(R.string.settings_desc_main_ui);
            case SettingsItem.ID_BROWSE:
                return ctx.getString(R.string.settings_desc_browse);
            case SettingsItem.ID_SEARCH:
                return ctx.getString(R.string.settings_desc_search);
            case SettingsItem.ID_VIDEO_AUDIO:
                return ctx.getString(R.string.settings_desc_video_audio);
            case SettingsItem.ID_PLAYER_CONTROLS:
                return ctx.getString(R.string.settings_desc_player);
            case SettingsItem.ID_SUBTITLES:
                return ctx.getString(R.string.settings_desc_subtitles);
            case SettingsItem.ID_AFR:
                return ctx.getString(R.string.settings_desc_afr);
            case SettingsItem.ID_SPONSORBLOCK:
                return ctx.getString(R.string.settings_desc_block);
            case SettingsItem.ID_DEARROW:
                return ctx.getString(R.string.settings_desc_dearrow);
            case SettingsItem.ID_CAST:
                return ctx.getString(R.string.settings_desc_cast);
            case SettingsItem.ID_REMOTE_KEYS:
                return ctx.getString(R.string.settings_desc_remote_keys);
            case SettingsItem.ID_SYSTEM_PRIVACY:
                return ctx.getString(R.string.settings_desc_app);
            case SettingsItem.ID_BACKUP:
                return ctx.getString(R.string.settings_desc_backup);
            case SettingsItem.ID_ABOUT:
                return ctx.getString(R.string.settings_desc_about);
            default:
                return "";
        }
    }

    static String getSubtitleSummary(Context ctx, SettingsItem item) {
        if (ctx == null || item == null) {
            return "";
        }
        switch (resolveItemId(item)) {
            case SettingsItem.ID_ACCOUNTS: {
                Account account = MediaServiceManager.instance().getSelectedAccount();
                if (account != null && !TextUtils.isEmpty(account.getName())) {
                    return account.getName();
                }
                return ctx.getString(R.string.settings_not_signed_in);
            }
            case SettingsItem.ID_LANGUAGE: {
                Locale locale = LocaleUtility.getCurrentLocale(ctx);
                return locale.getDisplayLanguage() + " (" + locale.getCountry() + ")";
            }
            case SettingsItem.ID_APPEARANCE: {
                ColorScheme scheme = MainUIData.instance(ctx).getColorScheme();
                return scheme != null ? ctx.getString(scheme.nameResId) : "";
            }
            case SettingsItem.ID_BROWSE: {
                String boot = getBootSectionName(ctx);
                int filters = countActiveContentFilters(ctx);
                if (!TextUtils.isEmpty(boot) && filters > 0) {
                    return boot + " · " + ctx.getString(R.string.settings_summary_filters_count, filters);
                }
                if (filters > 0) {
                    return ctx.getString(R.string.settings_summary_filters_count, filters);
                }
                return boot;
            }
            case SettingsItem.ID_SEARCH: {
                int speechType = SearchData.instance(ctx).getSpeechRecognizerType();
                if (speechType == SearchData.SPEECH_RECOGNIZER_INTENT) {
                    return ctx.getString(R.string.speech_recognizer_external_1);
                }
                if (speechType == SearchData.SPEECH_RECOGNIZER_GOTEV) {
                    return ctx.getString(R.string.speech_recognizer_external_2);
                }
                return ctx.getString(R.string.speech_recognizer_system);
            }
            case SettingsItem.ID_VIDEO_AUDIO: {
                PlayerData playerData = PlayerData.instance(ctx);
                FormatItem format = playerData.getFormat(FormatItem.TYPE_VIDEO);
                String quality = (format != null && format.isPreset() && format.getHeight() > 0)
                        ? format.getHeight() + "p"
                        : ctx.getString(R.string.settings_summary_auto);
                float speed = playerData.getSpeed();
                return String.format(Locale.US, "%s · %.2gx", quality, speed);
            }
            case SettingsItem.ID_PLAYER_CONTROLS: {
                int timeout = PlayerData.instance(ctx).getUiHideTimeoutSec();
                if (timeout == PlayerData.AUTO_HIDE_NEVER) {
                    return ctx.getString(R.string.settings_summary_auto_hide_never);
                }
                return ctx.getString(R.string.settings_summary_auto_hide_sec, timeout);
            }
            case SettingsItem.ID_SUBTITLES: {
                SubtitleStyle style = PlayerData.instance(ctx).getSubtitleStyle();
                return style != null && style.nameResId > 0 ? ctx.getString(style.nameResId) : "";
            }
            case SettingsItem.ID_AFR: {
                return PlayerData.instance(ctx).isAfrEnabled()
                        ? ctx.getString(R.string.settings_active)
                        : ctx.getString(R.string.settings_off);
            }
            case SettingsItem.ID_SPONSORBLOCK: {
                return SponsorBlockData.instance(ctx).isSponsorBlockEnabled()
                        ? ctx.getString(R.string.settings_enabled)
                        : ctx.getString(R.string.settings_disabled);
            }
            case SettingsItem.ID_DEARROW: {
                DeArrowData da = DeArrowData.instance(ctx);
                boolean active = da.isReplaceTitlesEnabled()
                        || da.isReplaceThumbnailsEnabled()
                        || MainUIData.instance(ctx).isUnlocalizedTitlesEnabled();
                return active
                        ? ctx.getString(R.string.settings_enabled)
                        : ctx.getString(R.string.settings_disabled);
            }
            case SettingsItem.ID_CAST: {
                RemoteControlData rc = RemoteControlData.instance(ctx);
                if (rc.isDeviceLinkEnabled()) {
                    return ctx.getString(R.string.settings_enabled);
                }
                if (rc.isDialEnabled()) {
                    return ctx.getString(R.string.settings_summary_dial);
                }
                return ctx.getString(R.string.settings_off);
            }
            case SettingsItem.ID_REMOTE_KEYS: {
                int remaps = countActiveKeyRemaps(ctx);
                return remaps > 0
                        ? ctx.getString(R.string.settings_summary_remaps_count, remaps)
                        : ctx.getString(R.string.settings_summary_default);
            }
            case SettingsItem.ID_SYSTEM_PRIVACY: {
                GeneralData gd = GeneralData.instance(ctx);
                if (gd.getSettingsPassword() != null || gd.isChildModeEnabled()) {
                    return ctx.getString(R.string.settings_summary_protected);
                }
                int history = gd.getHistoryState();
                if (history == GeneralData.HISTORY_DISABLED) {
                    return ctx.getString(R.string.disable_history);
                }
                if (history == GeneralData.HISTORY_ENABLED) {
                    return ctx.getString(R.string.enable_history);
                }
                return ctx.getString(R.string.auto_history);
            }
            case SettingsItem.ID_BACKUP: {
                GeneralData gd = GeneralData.instance(ctx);
                int freq = gd.getGDriveBackupFreqDays() > 0
                        ? gd.getGDriveBackupFreqDays()
                        : gd.getLocalDriveBackupFreqDays();
                if (freq == 1) return ctx.getString(R.string.once_a_day);
                if (freq == 7) return ctx.getString(R.string.once_a_week);
                if (freq == 30) return ctx.getString(R.string.once_a_month);
                return ctx.getString(R.string.settings_summary_manual);
            }
            case SettingsItem.ID_ABOUT: {
                return getAppVersion(ctx);
            }
            default:
                return "";
        }
    }

    private static String getBootSectionName(Context ctx) {
        SidebarService sidebar = SidebarService.instance(ctx);
        int bootId = sidebar.getBootSectionId();
        for (Map.Entry<Integer, Integer> entry : sidebar.getDefaultSections().entrySet()) {
            if (entry.getValue() == bootId) {
                return ctx.getString(entry.getKey());
            }
        }
        return "";
    }

    static int countActiveContentFilters(Context ctx) {
        MediaServiceData msd = MediaServiceData.instance();
        int count = 0;
        int[] flags = {
                MediaServiceData.CONTENT_SHORTS_ALL,
                MediaServiceData.CONTENT_SHORTS_HOME,
                MediaServiceData.CONTENT_SHORTS_SUBSCRIPTIONS,
                MediaServiceData.CONTENT_SHORTS_SEARCH,
                MediaServiceData.CONTENT_SHORTS_CHANNEL,
                MediaServiceData.CONTENT_SHORTS_HISTORY,
                MediaServiceData.CONTENT_SHORTS_TRENDING,
                MediaServiceData.CONTENT_MIXES,
                MediaServiceData.CONTENT_WATCHED_HOME,
                MediaServiceData.CONTENT_WATCHED_SUBSCRIPTIONS,
                MediaServiceData.CONTENT_WATCHED_WATCH_LATER,
                MediaServiceData.CONTENT_STREAMS_SUBSCRIPTIONS,
                MediaServiceData.CONTENT_UPCOMING_HOME,
                MediaServiceData.CONTENT_UPCOMING_SUBSCRIPTIONS,
                MediaServiceData.CONTENT_UPCOMING_CHANNEL
        };
        for (int flag : flags) {
            if (msd.isContentHidden(flag)) {
                count++;
            }
        }
        if (GeneralData.instance(ctx).isHideWatchedFromNotificationsEnabled()) {
            count++;
        }
        return count;
    }

    static int countActiveKeyRemaps(Context ctx) {
        GeneralData gd = GeneralData.instance(ctx);
        PlayerTweaksData ptd = PlayerTweaksData.instance(ctx);
        int count = 0;
        if (ptd.isQuickSkipChaptersEnabled()) count++;
        if (ptd.isQuickSkipShortsAltEnabled()) count++;
        if (ptd.isQuickSkipShortsEnabled()) count++;
        if (ptd.isQuickSkipVideosAltEnabled()) count++;
        if (ptd.isQuickSkipVideosEnabled()) count++;
        if (gd.isRemapPlayToOKEnabled()) count++;
        if (gd.isRemapDpadLeftToVolumeEnabled()) count++;
        if (gd.getDpadUpDownAction() != GeneralData.ACTION_UNDEFINED) count++;
        if (gd.isRemapNumbersToSpeedEnabled()) count++;
        if (gd.getNextPreviousAction() != GeneralData.ACTION_UNDEFINED) count++;
        if (gd.getFastForwardRewindAction() != GeneralData.ACTION_UNDEFINED) count++;
        if (gd.isRemapSToSpeedToggleEnabled()) count++;
        if (gd.getPageUpDownAction() != GeneralData.ACTION_UNDEFINED) count++;
        if (gd.getChannelUpDownAction() != GeneralData.ACTION_UNDEFINED) count++;
        return count;
    }

    private static String getAppVersion(Context ctx) {
        if (sCachedAppVersion != null) {
            return sCachedAppVersion;
        }
        try {
            PackageInfo info = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            sCachedAppVersion = info.versionName != null ? "v" + info.versionName : "";
            return sCachedAppVersion;
        } catch (Exception e) {
            return "";
        }
    }
}
