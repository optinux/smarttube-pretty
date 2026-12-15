package com.liskovsoft.smartyoutubetv2.common.app.presenters.settings;

import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.base.BasePresenter;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.SearchData;

import java.util.ArrayList;
import java.util.List;

public class SearchSettingsPresenter extends BasePresenter<Void> {
    private final SearchData mSearchData;
    private final GeneralData mGeneralData;

    public SearchSettingsPresenter(Context context) {
        super(context);
        mSearchData = SearchData.instance(context);
        mGeneralData = GeneralData.instance(context);
    }

    public static SearchSettingsPresenter instance(Context context) {
        return new SearchSettingsPresenter(context);
    }

    public void show() {
        AppDialogPresenter settingsPresenter = AppDialogPresenter.instance(getContext());

        settingsPresenter.appendSectionHeader(getContext().getString(R.string.settings_sec_voice_search));
        appendSpeechRecognizerCategory(settingsPresenter);
        settingsPresenter.appendSingleSwitch(UiOptionItem.from(getContext().getString(R.string.instant_voice_search),
                option -> mSearchData.setInstantVoiceSearchEnabled(option.isSelected()),
                mSearchData.isInstantVoiceSearchEnabled()));

        settingsPresenter.appendSectionHeader(getContext().getString(R.string.settings_sec_keyboard_behavior));
        appendKeyboardAndBehaviorSwitches(settingsPresenter);

        settingsPresenter.appendSectionHeader(getContext().getString(R.string.settings_sec_history));
        settingsPresenter.appendSingleSwitch(UiOptionItem.from(getContext().getString(R.string.disable_search_history),
                option -> mSearchData.setSearchHistoryDisabled(option.isSelected()),
                mSearchData.isSearchHistoryDisabled()));

        settingsPresenter.showDialog(getContext().getString(R.string.dialog_search), () -> {
            if (mSearchData.isSearchHistoryDisabled()) {
                MediaServiceManager.instance().clearSearchHistory();
            }
        });
    }

    private void appendSpeechRecognizerCategory(AppDialogPresenter settingsPresenter) {
        List<OptionItem> options = new ArrayList<>();

        for (int[] pair : new int[][] {
                {R.string.speech_recognizer_system, SearchData.SPEECH_RECOGNIZER_SYSTEM},
                {R.string.speech_recognizer_external_1, SearchData.SPEECH_RECOGNIZER_INTENT},
                {R.string.speech_recognizer_external_2, SearchData.SPEECH_RECOGNIZER_GOTEV}}) {
            options.add(UiOptionItem.from(getContext().getString(pair[0]),
                    optionItem -> mSearchData.setSpeechRecognizerType(pair[1]),
                    mSearchData.getSpeechRecognizerType() == pair[1]));
        }

        settingsPresenter.appendRadioCategory(getContext().getString(R.string.speech_engine), options);
    }

    private void appendKeyboardAndBehaviorSwitches(AppDialogPresenter settingsPresenter) {
        settingsPresenter.appendSingleSwitch(UiOptionItem.from(getContext().getString(R.string.focus_on_search_results),
                option -> mSearchData.setFocusOnResultsEnabled(option.isSelected()),
                mSearchData.isFocusOnResultsEnabled()));

        settingsPresenter.appendSingleSwitch(UiOptionItem.from(getContext().getString(R.string.keyboard_auto_show),
                option -> mSearchData.setKeyboardAutoShowEnabled(option.isSelected()),
                mSearchData.isKeyboardAutoShowEnabled()));

        settingsPresenter.appendSingleSwitch(UiOptionItem.from(getContext().getString(R.string.typing_corrections),
                option -> mSearchData.setTypingCorrectionDisabled(option.isSelected()),
                mSearchData.isTypingCorrectionDisabled()));

        settingsPresenter.appendSingleSwitch(UiOptionItem.from(getContext().getString(R.string.keyboard_fix),
                option -> mSearchData.setKeyboardFixEnabled(option.isSelected()),
                mSearchData.isKeyboardFixEnabled()));

        settingsPresenter.appendSingleSwitch(UiOptionItem.from(getContext().getString(R.string.search_background_playback),
                option -> mSearchData.setTempBackgroundModeEnabled(option.isSelected()),
                mSearchData.isTempBackgroundModeEnabled()));

        settingsPresenter.appendSingleSwitch(UiOptionItem.from(
                getContext().getString(R.string.search_exit_shortcut) + ": " + getContext().getString(R.string.app_double_back_exit),
                option -> mGeneralData.setSearchExitShortcut(option.isSelected() ? GeneralData.EXIT_DOUBLE_BACK : GeneralData.EXIT_SINGLE_BACK),
                mGeneralData.getSearchExitShortcut() == GeneralData.EXIT_DOUBLE_BACK));
    }
}
