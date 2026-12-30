package com.liskovsoft.smartyoutubetv2.common.app.presenters.settings;

import android.content.Context;
import android.os.Build;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.base.BasePresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.DeArrowData;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData.ColorScheme;
import com.liskovsoft.smartyoutubetv2.common.utils.AccentColorPickerDialog;
import com.liskovsoft.smartyoutubetv2.common.utils.ClickbaitRemover;
import com.liskovsoft.smartyoutubetv2.common.utils.ThemePaletteHelper;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

import java.util.ArrayList;
import java.util.List;

public class MainUISettingsPresenter extends BasePresenter<Void> {
    public static final float[] QUICK_SCALE_STEPS = {0.8f, 0.9f, 1.0f, 1.1f, 1.2f, 1.3f};
    public static final int[][] ACCENT_PRESETS = {
            {R.string.accent_color_crimson, 0xFFFF4E45},
            {R.string.accent_color_coral, 0xFFFF897D},
            {R.string.accent_color_orange, 0xFFFFB74D},
            {R.string.accent_color_amber, 0xFFFFD54F},
            {R.string.accent_color_sage, 0xFFAED581},
            {R.string.accent_color_emerald, 0xFF66BB6A},
            {R.string.accent_color_teal, 0xFF56D6E8},
            {R.string.accent_color_sky, 0xFF64B5F6},
            {R.string.accent_color_cobalt, 0xFF9ECAFF},
            {R.string.accent_color_indigo, 0xFF9FA8DA},
            {R.string.accent_color_lavender, 0xFFD0BCFF},
            {R.string.accent_color_pink, 0xFFF48FB1},
            {R.string.accent_color_mono, 0xFFE2E2E8}
    };

    private final MainUIData mMainUIData;
    private final GeneralData mGeneralData;
    private final DeArrowData mDeArrowData;
    private boolean mRestartApp;
    private final Runnable mOnFinish = () -> {
        if (mRestartApp) {
            mRestartApp = false;
            MessageHelpers.showLongMessage(getContext(), R.string.msg_restart_app);
        }
    };

    private MainUISettingsPresenter(Context context) {
        super(context);
        mMainUIData = MainUIData.instance(context);
        mGeneralData = GeneralData.instance(context);
        mDeArrowData = DeArrowData.instance(context);
    }

    public static MainUISettingsPresenter instance(Context context) {
        return new MainUISettingsPresenter(context);
    }

    public void show() {
        AppDialogPresenter settingsPresenter = AppDialogPresenter.instance(getContext());
        boolean userFriendly = mMainUIData.isUserFriendlyUiEnabled();

        settingsPresenter.appendSectionHeader(getContext().getString(R.string.settings_sec_theme_colors));
        appendColorScheme(settingsPresenter);
        appendAccentColor(settingsPresenter);

        settingsPresenter.appendSectionHeader(getContext().getString(R.string.settings_sec_cards_thumbnails));
        appendCardPreviews(settingsPresenter);
        if (!userFriendly) {
            appendCardStyle(settingsPresenter);
            appendThumbSource(settingsPresenter);
            if (Build.VERSION.SDK_INT > 19) {
                appendCardTextScrollSpeed(settingsPresenter);
            }
        }

        settingsPresenter.appendSectionHeader(getContext().getString(R.string.settings_sec_layout_scale));
        appendScaleUI(settingsPresenter);
        if (!userFriendly) {
            if (Build.VERSION.SDK_INT > 19) {
                appendVideoGridScale(settingsPresenter);
            }
            appendTopButtonsCategory(settingsPresenter);
        }
        appendDisplayOptionsCategory(settingsPresenter);

        settingsPresenter.showDialog(getContext().getString(R.string.settings_appearance), mOnFinish);
    }

    private void appendTopButtonsCategory(AppDialogPresenter settingsPresenter) {
        List<OptionItem> options = new ArrayList<>();

        for (int[] pair : new int[][] {
                {R.string.settings_search, MainUIData.TOP_BUTTON_SEARCH},
                {R.string.settings_language_country, MainUIData.TOP_BUTTON_CHANGE_LANGUAGE},
                {R.string.settings_accounts, MainUIData.TOP_BUTTON_BROWSE_ACCOUNTS}}) {
            options.add(UiOptionItem.from(getContext().getString(pair[0]), optionItem -> {
                if (optionItem.isSelected()) {
                    mMainUIData.setTopButtonEnabled(pair[1]);
                } else {
                    mMainUIData.setTopButtonDisabled(pair[1]);
                }
            }, mMainUIData.isTopButtonEnabled(pair[1])));
        }

        settingsPresenter.appendCheckedCategory(getContext().getString(R.string.various_buttons), options);
    }

    private void appendColorScheme(AppDialogPresenter settingsPresenter) {
        List<ColorScheme> colorSchemes = mMainUIData.getColorSchemes();

        settingsPresenter.appendRadioCategory(getContext().getString(R.string.color_scheme), fromColorSchemes(colorSchemes));
    }

    private List<OptionItem> fromColorSchemes(List<ColorScheme> colorSchemes) {
        List<OptionItem> styleOptions = new ArrayList<>();

        for (ColorScheme colorScheme : colorSchemes) {
            styleOptions.add(UiOptionItem.from(
                    getContext().getString(colorScheme.nameResId),
                    option -> {
                        mMainUIData.setColorScheme(colorScheme);
                        mRestartApp = true;
                    },
                    colorScheme.equals(mMainUIData.getColorScheme())));
        }

        return styleOptions;
    }

    private void appendAccentColor(AppDialogPresenter settingsPresenter) {
        List<OptionItem> options = new ArrayList<>();
        int currentAccent = mMainUIData.getAccentColor();

        options.add(UiOptionItem.from(
                getContext().getString(R.string.accent_color_default),
                option -> {
                    mMainUIData.setAccentColor(0);
                    mRestartApp = true;
                },
                currentAccent == 0));

        boolean matchedPreset = false;
        for (int[] preset : ACCENT_PRESETS) {
            int color = preset[1];
            boolean selected = currentAccent != 0 && currentAccent == color;
            if (selected) {
                matchedPreset = true;
            }
            CharSequence label = android.text.TextUtils.concat(
                    Utils.color("●  ", color),
                    getContext().getString(preset[0]));
            options.add(UiOptionItem.from(
                    label,
                    option -> {
                        mMainUIData.setAccentColor(color);
                        mRestartApp = true;
                    },
                    selected));
        }

        boolean isCustomSelected = currentAccent != 0 && !matchedPreset;
        CharSequence customLabel = isCustomSelected
                ? android.text.TextUtils.concat(
                        Utils.color("●  ", currentAccent),
                        getContext().getString(R.string.accent_color_custom),
                        " (" + ThemePaletteHelper.formatHex(currentAccent) + ")")
                : getContext().getString(R.string.accent_color_custom);

        options.add(UiOptionItem.from(
                customLabel,
                option -> {
                    settingsPresenter.closeDialog();
                    Utils.postDelayed(() -> AccentColorPickerDialog.show(getContext(), currentAccent, newColor -> {
                        mMainUIData.setAccentColor(newColor);
                        MessageHelpers.showLongMessage(getContext(), R.string.msg_restart_app);
                    }), 150);
                },
                isCustomSelected));

        settingsPresenter.appendRadioCategory(getContext().getString(R.string.accent_color), options);
    }

    private void appendCardPreviews(AppDialogPresenter settingsPresenter) {
        List<OptionItem> options = new ArrayList<>();

        for (int[] pair : new int[][] {
                {R.string.option_disabled, MainUIData.CARD_PREVIEW_DISABLED},
                {R.string.card_preview_full, MainUIData.CARD_PREVIEW_FULL},
                {R.string.card_preview_muted, MainUIData.CARD_PREVIEW_MUTED}}) {
            options.add(UiOptionItem.from(getContext().getString(pair[0]), optionItem -> {
                mMainUIData.setCardPreviewType(pair[1]);
            }, mMainUIData.getCardPreviewType() == pair[1]));
        }

        settingsPresenter.appendRadioCategory(getContext().getString(R.string.card_preview), options);
    }

    private void appendCardStyle(AppDialogPresenter settingsPresenter) {
        List<OptionItem> options = new ArrayList<>();

        OptionItem multilineTitle = UiOptionItem.from(getContext().getString(R.string.card_multiline_title),
                option -> mMainUIData.setCardMultilineTitleEnabled(option.isSelected()), mMainUIData.isCardMultilineTitleEnabled());

        OptionItem multilineSubtitle = UiOptionItem.from(getContext().getString(R.string.card_multiline_subtitle),
                option -> mMainUIData.setCardMultilineSubtitleEnabled(option.isSelected()), mMainUIData.isCardMultilineSubtitleEnabled());

        OptionItem autoScrolledTitle = UiOptionItem.from(getContext().getString(R.string.card_auto_scrolled_title),
                option -> mMainUIData.setCardTextAutoScrollEnabled(option.isSelected()), mMainUIData.isCardTextAutoScrollEnabled());

        OptionItem unlocalizedTitle = UiOptionItem.from(getContext().getString(R.string.card_unlocalized_titles),
                option -> {
                    mMainUIData.setUnlocalizedTitlesEnabled(option.isSelected());
                    if (option.isSelected()) {
                        mDeArrowData.setReplaceTitlesEnabled(false);
                    }
                },
                mMainUIData.isUnlocalizedTitlesEnabled());

        OptionItem roundedCardCorners = UiOptionItem.from(getContext().getString(R.string.rounded_card_corners),
                option -> {
                    if (option.isSelected()) {
                        mMainUIData.setUiTweakEnabled(MainUIData.UI_TWEAK_ROUNDED_CORNERS);
                    } else {
                        mMainUIData.setUiTweakDisabled(MainUIData.UI_TWEAK_ROUNDED_CORNERS);
                    }
                    mRestartApp = true;
                },
                mMainUIData.isUiTweakEnabled(MainUIData.UI_TWEAK_ROUNDED_CORNERS));
        
        options.add(multilineTitle);
        options.add(multilineSubtitle);
        if (Build.VERSION.SDK_INT > 19) {
            options.add(autoScrolledTitle);
        }
        options.add(unlocalizedTitle);
        options.add(roundedCardCorners);

        settingsPresenter.appendCheckedCategory(getContext().getString(R.string.cards_style), options);
    }

    private void appendThumbSource(AppDialogPresenter settingsPresenter) {
        List<OptionItem> options = new ArrayList<>();

        for (int[] pair : new int[][] {
                {R.string.thumb_quality_default, ClickbaitRemover.THUMB_QUALITY_DEFAULT},
                {R.string.thumb_quality_start, ClickbaitRemover.THUMB_QUALITY_START},
                {R.string.thumb_quality_middle, ClickbaitRemover.THUMB_QUALITY_MIDDLE},
                {R.string.thumb_quality_end, ClickbaitRemover.THUMB_QUALITY_END}}) {
            options.add(UiOptionItem.from(getContext().getString(pair[0]),
                    optionItem -> mMainUIData.setThumbQuality(pair[1]),
                    mMainUIData.getThumbQuality() == pair[1]
                    ));
        }

        settingsPresenter.appendRadioCategory(getContext().getString(R.string.card_content), options);
    }

    private void appendScaleUI(AppDialogPresenter settingsPresenter) {
        List<OptionItem> options = new ArrayList<>();

        float[] scales = mMainUIData.isUserFriendlyUiEnabled()
                ? QUICK_SCALE_STEPS
                : new float[] {0.4f, 0.5f, 0.6f, 0.65f, 0.7f, 0.75f, 0.8f, 0.85f, 0.9f, 0.95f, 1.0f, 1.05f, 1.1f, 1.15f, 1.2f, 1.25f, 1.3f, 1.35f, 1.4f};
        for (float scale : scales) {
            options.add(UiOptionItem.from(String.format("%sx", scale),
                    optionItem -> {
                        mMainUIData.setUIScale(scale);
                        mRestartApp = true;
                    },
                    Helpers.floatEquals(scale, mMainUIData.getUIScale())));
        }

        settingsPresenter.appendRadioCategory(getContext().getString(R.string.scale_ui), options);
    }

    private void appendCardTextScrollSpeed(AppDialogPresenter settingsPresenter) {
        List<OptionItem> options = new ArrayList<>();

        for (float factor : new float[] {1, 1.5f, 2, 2.5f, 3, 3.5f, 4, 4.5f, 5, 5.5f, 6, 6.5f, 7, 7.5f, 8}) {
            options.add(UiOptionItem.from(String.format("%sx", Helpers.formatFloat(factor)),
                    optionItem -> mMainUIData.setCardTextScrollSpeed(factor),
                    Helpers.floatEquals(factor, mMainUIData.getCardTextScrollSpeed())));
        }

        settingsPresenter.appendRadioCategory(getContext().getString(R.string.card_text_scroll_factor), options);
    }

    private void appendVideoGridScale(AppDialogPresenter settingsPresenter) {
        List<OptionItem> options = new ArrayList<>();

        for (float scale : new float[] {0.5f, 0.6f, 0.7f, 0.8f, 0.9f, 1.0f, 1.1f, 1.2f, 1.25f, 1.3f, 1.35f, 1.4f, 1.5f}) {
            options.add(UiOptionItem.from(String.format("%sx", scale),
                    optionItem -> {
                        mMainUIData.setVideoGridScale(scale);
                        mRestartApp = true;
                    },
                    Helpers.floatEquals(scale, mMainUIData.getVideoGridScale())));
        }

        settingsPresenter.appendRadioCategory(getContext().getString(R.string.video_grid_scale), options);
    }

    private void appendDisplayOptionsCategory(AppDialogPresenter settingsPresenter) {
        List<OptionItem> options = new ArrayList<>();

        options.add(UiOptionItem.from(getContext().getString(R.string.user_friendly_ui),
                optionItem -> {
                    mMainUIData.setUserFriendlyUiEnabled(optionItem.isSelected());
                    BrowsePresenter.instance(getContext()).updateSections();
                    mRestartApp = true;
                },
                mMainUIData.isUserFriendlyUiEnabled()));

        options.add(UiOptionItem.from(getContext().getString(R.string.app_corner_clock),
                option -> {
                    mGeneralData.setGlobalClockEnabled(option.isSelected());
                    mRestartApp = true;
                },
                mGeneralData.isGlobalClockEnabled()));

        options.add(UiOptionItem.from(getContext().getString(R.string.fullscreen_mode),
                option -> {
                    mGeneralData.setFullscreenModeEnabled(option.isSelected());
                    mRestartApp = true;
                },
                mGeneralData.isFullscreenModeEnabled()));

        options.add(UiOptionItem.from(getContext().getString(R.string.tv_redesign_ui),
                optionItem -> {
                    mMainUIData.setTvRedesignEnabled(optionItem.isSelected());
                    mRestartApp = true;
                },
                mMainUIData.isTvRedesignEnabled()));

        settingsPresenter.appendCheckedCategory(getContext().getString(R.string.display_options), options);
    }
}
