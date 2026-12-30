package com.liskovsoft.smartyoutubetv2.tv.presenter;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.View.OnFocusChangeListener;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.RelativeLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.leanback.widget.Row;
import androidx.leanback.widget.RowPresenter;
import androidx.leanback.widget.SearchBar;
import androidx.leanback.widget.SearchEditText;
import androidx.leanback.widget.SearchOrbView;
import androidx.leanback.widget.SpeechOrbView;
import androidx.leanback.widget.SpeechRecognitionCallback;

import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.helpers.KeyHelpers;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.sharedutils.helpers.PermissionHelpers;
import com.liskovsoft.smartyoutubetv2.common.misc.MotherActivity;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.common.prefs.SearchData;
import com.liskovsoft.smartyoutubetv2.tv.BuildConfig;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.util.M3Motion;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

import net.gotev.speech.GoogleVoiceTypingDisabledException;
import net.gotev.speech.Speech;
import net.gotev.speech.SpeechDelegate;
import net.gotev.speech.SpeechRecognitionNotAvailable;
import net.gotev.speech.SpeechUtil;

import java.util.ArrayList;
import java.util.List;

public class ChannelHeaderPresenter extends RowPresenter {
    private static final String TAG = ChannelHeaderPresenter.class.getSimpleName();
    private static final String EXTRA_LEANBACK_BADGE_PRESENT = "LEANBACK_BADGE_PRESENT";
    private static final int REQUEST_SPEECH = 0x00000010;
    private static final int QUERY_COMPLETE = 0x2;
    private boolean mIsKeyboardAutoShowEnabled;
    private boolean mIsKeyboardFixEnabled;
    private Drawable mBadgeDrawable;
    private int mStatus;
    private String mTitle;

    public interface ChannelHeaderProvider {
        boolean onSearchChange(String newQuery);
        boolean onSearchSubmit(String query);
        void onSearchSettingsClicked();
        String getChannelTitle();
        default String getChannelName() {
            return getChannelTitle();
        }
        default String getChannelMetadata() {
            return null;
        }
    }

    public static class ChannelHeaderCallback extends Row implements ChannelHeaderProvider {
        @Override
        public boolean onSearchChange(String newQuery) {
            return false;
        }

        @Override
        public boolean onSearchSubmit(String query) {
            return false;
        }

        @Override
        public void onSearchSettingsClicked() {

        }

        @Override
        public String getChannelTitle() {
            return null;
        }
    }

    private static class ChannelHeaderViewHolder extends RowPresenter.ViewHolder {
        final SearchBar mSearchBar;
        final SearchOrbView mSearchOrb;
        final SpeechOrbView mSpeechOrb;
        final SearchEditText mSearchTextEditor;
        final SearchOrbView mSearchSettingsOrb;
        final View mSearchBarItems;
        final View mHeaderInfoContainer;
        final TextView mHeaderTitleView;
        final TextView mHeaderMetaView;
        SpeechRecognizer speechRecognizer;

        ChannelHeaderViewHolder(View view) {
            super(view);
            mSearchBar = view.findViewById(R.id.lb_search_bar);
            mSearchOrb = mSearchBar != null ? mSearchBar.findViewById(R.id.lb_search_bar_search_orb) : null;
            mSpeechOrb = mSearchBar != null ? mSearchBar.findViewById(R.id.lb_search_bar_speech_orb) : null;
            mSearchTextEditor = mSearchBar != null ? mSearchBar.findViewById(R.id.lb_search_text_editor) : null;
            mSearchSettingsOrb = mSearchBar != null ? mSearchBar.findViewById(R.id.search_settings_orb) : null;
            mSearchBarItems = mSearchBar != null ? mSearchBar.findViewById(R.id.lb_search_bar_items) : null;
            mHeaderInfoContainer = view.findViewById(R.id.channel_header_info);
            mHeaderTitleView = view.findViewById(R.id.channel_header_title);
            mHeaderMetaView = view.findViewById(R.id.channel_header_metadata);
        }
    }

    @Override
    protected ViewHolder createRowViewHolder(ViewGroup parent) {
        Context context = parent.getContext();
        LayoutInflater inflater = LayoutInflater.from(context);
        View channelHeader = inflater.inflate(
                ViewUtil.isTvRedesignEnabled(context) ? R.layout.tv_channel_header : R.layout.channel_header,
                parent,
                false);
        ChannelHeaderViewHolder holder = new ChannelHeaderViewHolder(channelHeader);
        init(holder);

        setSelectEffectEnabled(ViewUtil.ROW_SELECT_EFFECT_ENABLED);

        return holder;
    }

    private void init(ChannelHeaderViewHolder holder) {
        View header = holder.view;
        Context context = header.getContext();
        boolean tvRedesign = ViewUtil.isTvRedesignEnabled(context);
        if (tvRedesign && MainUIData.instance(context).isUserFriendlyUiEnabled()) {
            View searchFrame = header.findViewById(R.id.lb_search_frame);
            if (searchFrame != null) {
                searchFrame.setVisibility(View.GONE);
            }
            header.setFocusable(false);
            header.setFocusableInTouchMode(false);
            if (header instanceof ViewGroup) {
                ((ViewGroup) header).setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            }
            return;
        }
        SearchData searchData = SearchData.instance(context);
        mIsKeyboardAutoShowEnabled = searchData.isKeyboardAutoShowEnabled();
        mIsKeyboardFixEnabled = searchData.isKeyboardFixEnabled();
        SearchBar searchBar = holder.mSearchBar;
        SearchOrbView searchOrbView = holder.mSearchOrb;
        SpeechOrbView speechOrbView = holder.mSpeechOrb;
        SearchEditText searchTextEditor = holder.mSearchTextEditor;
        SearchOrbView searchSettingsOrbView = holder.mSearchSettingsOrb;
        View searchBarItems = holder.mSearchBarItems;

        int orbBg = ViewUtil.getThemeColor(context, R.attr.m3OrbBackground, R.color.m3_grey_surface_container_high);
        int orbFocusedBg = ViewUtil.getThemeColor(context, R.attr.m3OrbFocusedBackground, R.color.m3_grey_primary_container);
        int orbIconColor = ViewUtil.getThemeColor(context, R.attr.m3OrbIconColor, R.color.m3_on_surface);
        int orbStrokeColor = ViewUtil.getThemeColor(context, R.attr.m3Outline, R.color.m3_grey_outline);
        int surfaceHigh = ViewUtil.getThemeColor(context, R.attr.m3SurfaceContainerHigh, R.color.m3_grey_surface_container_high);
        int surfaceHighest = ViewUtil.getThemeColor(context, R.attr.m3SurfaceContainerHighest, R.color.m3_grey_surface_container_highest);
        int onSurface = ViewUtil.getThemeColor(context, R.attr.m3OnSurface, R.color.m3_on_surface);
        float pillRadius = context.getResources().getDimension(R.dimen.m3_pill_corner_radius);

        searchBar.setOnFocusChangeListener((v, focused) -> {
            Log.d(TAG, "search bar focused");
        });
        searchBar.setPermissionListener(() -> PermissionHelpers.verifyMicPermissions(context));
        searchTextEditor.setSelectAllOnFocus(true); // Select all on focus (easy clear previous search)

        if (tvRedesign) {
            int outlineVariant = ViewUtil.getThemeColor(context, R.attr.m3OutlineVariant, R.color.m3_grey_outline_variant);
            int focusStrokePx = ViewUtil.getTvFocusStrokePx(context);
            int hairlineStrokePx = context.getResources().getDimensionPixelSize(R.dimen.m3_hairline_stroke_width);
            int tvOnSurfaceVariant = ViewUtil.getTvOnSurfaceVariantColor(context);

            if (header instanceof ViewGroup) {
                ((ViewGroup) header).setClipChildren(false);
                ((ViewGroup) header).setClipToPadding(false);
            }
            applyRedesignedSearchBarLayout(searchBar, 52);

            styleSearchOrb(searchOrbView, orbBg, orbFocusedBg, orbIconColor, orbStrokeColor, focusStrokePx, false);
            styleSearchOrb(searchSettingsOrbView, orbBg, orbFocusedBg, orbIconColor, orbStrokeColor, focusStrokePx, false);
            styleSearchOrb(speechOrbView, orbBg, orbFocusedBg, orbIconColor, orbStrokeColor, focusStrokePx, true);

            if (searchBarItems != null) {
                boolean initiallyFocused = searchTextEditor.hasFocus();
                applySearchPillState(searchBarItems, initiallyFocused, surfaceHigh, surfaceHighest,
                        orbStrokeColor, outlineVariant, focusStrokePx, hairlineStrokePx, pillRadius, false);
            }

            searchTextEditor.setOnFocusChangeListener((v, focused) -> {
                Log.d(TAG, "on search field focused");

                searchTextEditor.setTextColor(onSurface);
                searchTextEditor.setHintTextColor(tvOnSurfaceVariant);
                if (searchBarItems != null) {
                    applySearchPillState(searchBarItems, focused, surfaceHigh, surfaceHighest,
                            orbStrokeColor, outlineVariant, focusStrokePx, hairlineStrokePx, pillRadius, true);
                }

                if (mIsKeyboardAutoShowEnabled && focused) {
                    Helpers.showKeyboardAlt(v.getContext(), v);
                }
            });

            if (mIsKeyboardFixEnabled) {
                KeyHelpers.fixEnterKey(searchTextEditor);
            }

            chainFocusListener(searchOrbView, (v, focused) -> {
                if (focused) {
                    Helpers.hideKeyboard(context, v);
                }
            });

            chainFocusListener(searchSettingsOrbView, (v, focused) -> {
                if (focused) {
                    Helpers.hideKeyboard(context, v);
                }
            });

            chainFocusListener(speechOrbView, (v, focused) -> {
                if (!focused) {
                    stopSpeechService(context);
                }
            });
            return;
        }

        SearchOrbView.Colors orbColors = new SearchOrbView.Colors(orbBg, orbFocusedBg, orbIconColor);
        searchOrbView.setOrbColors(orbColors);
        searchOrbView.setFocusedStrokeColor(orbStrokeColor);
        searchSettingsOrbView.setOrbColors(orbColors);
        searchSettingsOrbView.setFocusedStrokeColor(orbStrokeColor);
        speechOrbView.setNotListeningOrbColors(orbColors);
        speechOrbView.setFocusedStrokeColor(orbStrokeColor);
        speechOrbView.showNotListening();

        int onSurfaceVariant = ViewUtil.getThemeColor(context, R.attr.m3OnSurfaceVariant, R.color.m3_on_surface_variant);
        int focusStrokePx = context.getResources().getDimensionPixelSize(R.dimen.m3_focus_stroke_width);
        searchTextEditor.setTextColor(onSurface);
        searchTextEditor.setHintTextColor(onSurfaceVariant);
        if (searchBarItems != null) {
            boolean initiallyFocused = searchTextEditor.hasFocus();
            M3Motion.cancelFocusAnimations(searchBarItems);
            M3Motion.applyCardFocusTransition(
                    searchBarItems,
                    initiallyFocused,
                    initiallyFocused ? surfaceHigh : surfaceHighest,
                    initiallyFocused ? surfaceHighest : surfaceHigh,
                    0,
                    orbStrokeColor,
                    initiallyFocused ? 0 : focusStrokePx,
                    initiallyFocused ? focusStrokePx : 0,
                    pillRadius,
                    null);
        }

        searchTextEditor.setOnFocusChangeListener((v, focused) -> {
            Log.d(TAG, "on search field focused");

            if (searchBarItems != null) {
                M3Motion.applyCardFocusTransition(
                        searchBarItems,
                        focused,
                        focused ? surfaceHigh : surfaceHighest,
                        focused ? surfaceHighest : surfaceHigh,
                        focused ? 0 : orbStrokeColor,
                        focused ? orbStrokeColor : 0,
                        focused ? 0 : focusStrokePx,
                        focused ? focusStrokePx : 0,
                        pillRadius,
                        null);
                M3Motion.animateFocusScale(searchBarItems, focused, M3Motion.FOCUS_SCALE_SUBTLE);
            }

            if (mIsKeyboardAutoShowEnabled && focused) {
                Helpers.showKeyboardAlt(v.getContext(), v);
            }
        });

        if (mIsKeyboardFixEnabled) {
            KeyHelpers.fixEnterKey(searchTextEditor);
        }

        searchOrbView.setOnFocusChangeListener((v, focused) -> {
            if (focused) {
                Helpers.hideKeyboard(context, v);
            }
        });

        searchSettingsOrbView.setOnFocusChangeListener((v, focused) -> {
            if (focused) {
                Helpers.hideKeyboard(context, v);
            }
        });

        OnFocusChangeListener previousListener = speechOrbView.getOnFocusChangeListener();
        speechOrbView.setOnFocusChangeListener((v, focused) -> {
            if (!focused) {
                stopSpeechService(context);
            }

            // Fix: Enable edit field dynamic style: white/grey, listening/non listening
            if (previousListener != null) {
                previousListener.onFocusChange(v, focused);
            }
        });
    }

    /**
     * Applies redesigned full-width SearchBar layout rules, pill height, typography, and tune icon
     * dynamically on top of the classic {@code lb_search_bar.xml} inflation.
     */
    public static void applyRedesignedSearchBarLayout(SearchBar searchBar, int pillHeightDp) {
        if (searchBar == null) {
            return;
        }
        Context context = searchBar.getContext();
        float density = context.getResources().getDisplayMetrics().density;
        int onSurface = ViewUtil.getThemeColor(context, R.attr.m3OnSurface, R.color.m3_on_surface);
        int tvOnSurfaceVariant = ViewUtil.getTvOnSurfaceVariantColor(context);

        searchBar.setClipChildren(false);
        searchBar.setClipToPadding(false);

        SpeechOrbView speechOrbView = searchBar.findViewById(R.id.lb_search_bar_speech_orb);
        if (speechOrbView != null) {
            speechOrbView.setClipChildren(false);
            speechOrbView.setClipToPadding(false);
            if (speechOrbView.getLayoutParams() instanceof RelativeLayout.LayoutParams) {
                RelativeLayout.LayoutParams lp = (RelativeLayout.LayoutParams) speechOrbView.getLayoutParams();
                lp.addRule(RelativeLayout.ALIGN_PARENT_START, RelativeLayout.TRUE);
                lp.setMarginStart(0);
                speechOrbView.setLayoutParams(lp);
            }
            speechOrbView.setNextFocusLeftId(R.id.lb_search_bar_speech_orb);
            speechOrbView.setNextFocusRightId(R.id.lb_search_text_editor);
        }

        View searchBarItems = searchBar.findViewById(R.id.lb_search_bar_items);
        if (searchBarItems != null) {
            int pillHeight = Math.round(pillHeightDp * density);
            int marginH = Math.round(12 * density);
            int marginV = Math.round(4 * density);
            int padH = Math.round(18 * density);
            searchBarItems.setMinimumHeight(Math.round(52 * density));
            searchBarItems.setPaddingRelative(padH, 0, padH, 0);
            if (searchBarItems instanceof ViewGroup) {
                ((ViewGroup) searchBarItems).setClipChildren(false);
                ((ViewGroup) searchBarItems).setClipToPadding(false);
            }
            if (searchBarItems.getLayoutParams() instanceof RelativeLayout.LayoutParams) {
                RelativeLayout.LayoutParams lp = (RelativeLayout.LayoutParams) searchBarItems.getLayoutParams();
                lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                lp.height = pillHeight;
                lp.addRule(RelativeLayout.END_OF, R.id.lb_search_bar_speech_orb);
                lp.addRule(RelativeLayout.START_OF, R.id.search_settings_orb);
                lp.setMarginStart(marginH);
                lp.setMarginEnd(marginH);
                lp.topMargin = marginV;
                lp.bottomMargin = marginV;
                searchBarItems.setLayoutParams(lp);
            }
        }

        View badgeView = searchBar.findViewById(R.id.lb_search_bar_badge);
        if (badgeView != null && badgeView.getLayoutParams() instanceof RelativeLayout.LayoutParams) {
            RelativeLayout.LayoutParams lp = (RelativeLayout.LayoutParams) badgeView.getLayoutParams();
            lp.setMarginStart(0);
            lp.setMarginEnd(Math.round(8 * density));
            badgeView.setLayoutParams(lp);
        }

        SearchEditText searchTextEditor = searchBar.findViewById(R.id.lb_search_text_editor);
        if (searchTextEditor != null) {
            if (searchTextEditor.getLayoutParams() instanceof RelativeLayout.LayoutParams) {
                RelativeLayout.LayoutParams lp = (RelativeLayout.LayoutParams) searchTextEditor.getLayoutParams();
                lp.setMarginStart(Math.round(4 * density));
                searchTextEditor.setLayoutParams(lp);
            }
            searchTextEditor.setPaddingRelative(
                    Math.round(4 * density),
                    searchTextEditor.getPaddingTop(),
                    Math.round(8 * density),
                    searchTextEditor.getPaddingBottom());
            searchTextEditor.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            searchTextEditor.setTextColor(onSurface);
            searchTextEditor.setHintTextColor(tvOnSurfaceVariant);
            searchTextEditor.setNextFocusLeftId(R.id.lb_search_bar_speech_orb);
            searchTextEditor.setNextFocusRightId(R.id.search_settings_orb);
        }

        SearchOrbView searchSettingsOrbView = searchBar.findViewById(R.id.search_settings_orb);
        if (searchSettingsOrbView != null) {
            searchSettingsOrbView.setClipChildren(false);
            searchSettingsOrbView.setClipToPadding(false);
            if (searchSettingsOrbView.getLayoutParams() instanceof RelativeLayout.LayoutParams) {
                RelativeLayout.LayoutParams lp = (RelativeLayout.LayoutParams) searchSettingsOrbView.getLayoutParams();
                lp.setMarginEnd(Math.round(12 * density));
                searchSettingsOrbView.setLayoutParams(lp);
            }
            Drawable tuneIcon = ContextCompat.getDrawable(context, R.drawable.ic_m3_tune);
            if (tuneIcon != null) {
                searchSettingsOrbView.setOrbIcon(tuneIcon);
            }
            searchSettingsOrbView.setNextFocusLeftId(R.id.lb_search_text_editor);
            searchSettingsOrbView.setNextFocusRightId(R.id.lb_search_bar_search_orb);
        }

        SearchOrbView searchOrbView = searchBar.findViewById(R.id.lb_search_bar_search_orb);
        if (searchOrbView != null) {
            searchOrbView.setClipChildren(false);
            searchOrbView.setClipToPadding(false);
            if (searchOrbView.getLayoutParams() instanceof RelativeLayout.LayoutParams) {
                RelativeLayout.LayoutParams lp = (RelativeLayout.LayoutParams) searchOrbView.getLayoutParams();
                lp.setMarginEnd(0);
                searchOrbView.setLayoutParams(lp);
            }
            searchOrbView.setNextFocusLeftId(R.id.search_settings_orb);
            searchOrbView.setNextFocusRightId(R.id.lb_search_bar_search_orb);
        }
    }

    /**
     * Applies unified M3 pill surface, 3dp m3Outline focus border, and subtle scale to a SearchBar input container.
     */
    public static void applySearchPillState(
            View searchBarItems,
            boolean focused,
            int surfaceHigh,
            int surfaceHighest,
            int outlineColor,
            int outlineVariantColor,
            int focusStrokePx,
            int hairlineStrokePx,
            float pillRadius,
            boolean animate) {
        if (searchBarItems == null) {
            return;
        }
        if (!animate) {
            M3Motion.cancelFocusAnimations(searchBarItems);
        }
        M3Motion.applyCardFocusTransition(
                searchBarItems,
                focused,
                focused ? surfaceHigh : surfaceHighest,
                focused ? surfaceHighest : surfaceHigh,
                focused ? outlineVariantColor : outlineColor,
                focused ? outlineColor : outlineVariantColor,
                focused ? hairlineStrokePx : focusStrokePx,
                focused ? focusStrokePx : hairlineStrokePx,
                pillRadius,
                null);
        if (animate) {
            M3Motion.animateFocusScale(searchBarItems, focused, M3Motion.FOCUS_SCALE_SUBTLE);
        } else {
            float targetScale = focused ? M3Motion.FOCUS_SCALE_SUBTLE : 1.0f;
            searchBarItems.setScaleX(targetScale);
            searchBarItems.setScaleY(targetScale);
        }
    }

    /**
     * Configures a SearchOrbView / SpeechOrbView as a 48dp M3 tonal target with a 3dp m3Outline focus ring.
     */
    public static void styleSearchOrb(
            SearchOrbView orb,
            int orbBg,
            int orbFocusedBg,
            int orbIconColor,
            int outlineColor,
            int focusStrokePx,
            boolean isSpeechOrb) {
        if (orb == null) {
            return;
        }
        Context context = orb.getContext();
        float density = context.getResources().getDisplayMetrics().density;
        int targetSize = Math.round(48 * density);
        int iconSize = Math.round(22 * density);

        orb.setMinimumWidth(targetSize);
        orb.setMinimumHeight(targetSize);
        orb.setClipChildren(false);
        orb.setClipToPadding(false);

        View orbCircle = orb.findViewById(androidx.leanback.R.id.search_orb);
        if (orbCircle != null) {
            ViewUtil.setDimensions(orbCircle, targetSize, targetSize);
        }
        ImageView iconView = orb.findViewById(androidx.leanback.R.id.icon);
        if (iconView != null) {
            ViewUtil.setDimensions(iconView, iconSize, iconSize);
            iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        }

        SearchOrbView.Colors orbColors = new SearchOrbView.Colors(orbBg, orbFocusedBg, orbIconColor);
        if (isSpeechOrb && orb instanceof SpeechOrbView) {
            ((SpeechOrbView) orb).setNotListeningOrbColors(orbColors);
            ((SpeechOrbView) orb).showNotListening();
        } else {
            orb.setOrbColors(orbColors);
        }
        orb.setFocusedZoom(M3Motion.FOCUS_SCALE_ICON);
        orb.setFocusedStrokeWidthPx(focusStrokePx);
        orb.setFocusedStrokeColor(outlineColor);
        M3Motion.attachPressFeedback(orb, M3Motion.FOCUS_SCALE_ICON);
    }

    /**
     * Attaches an additional focus listener without clobbering any existing listener on the view.
     */
    public static void chainFocusListener(View view, OnFocusChangeListener extra) {
        if (view == null || extra == null) {
            return;
        }
        OnFocusChangeListener prev = view.getOnFocusChangeListener();
        view.setOnFocusChangeListener((v, hasFocus) -> {
            if (prev != null) {
                prev.onFocusChange(v, hasFocus);
            }
            extra.onFocusChange(v, hasFocus);
        });
    }

    @Override
    protected void onBindRowViewHolder(ViewHolder vh, Object item) {
        super.onBindRowViewHolder(vh, item);

        ChannelHeaderProvider provider = (ChannelHeaderProvider) item;
        ChannelHeaderViewHolder headerVh = vh instanceof ChannelHeaderViewHolder ? (ChannelHeaderViewHolder) vh : null;
        SearchBar searchBar = headerVh != null ? headerVh.mSearchBar : vh.view.findViewById(R.id.lb_search_bar);
        Context context = searchBar.getContext();
        if (ViewUtil.isTvRedesignEnabled(context) && MainUIData.instance(context).isUserFriendlyUiEnabled()) {
            if (headerVh != null) {
                bindHeaderText(
                        context,
                        headerVh.mHeaderInfoContainer,
                        headerVh.mHeaderTitleView,
                        headerVh.mHeaderMetaView,
                        provider.getChannelName(),
                        provider.getChannelMetadata());
            } else {
                bindHeaderText(vh.view, provider.getChannelName(), provider.getChannelMetadata());
            }
            releaseSpeechRecognizer(vh, searchBar);
            return;
        }
        SearchOrbView searchOrbView = headerVh != null ? headerVh.mSearchOrb : searchBar.findViewById(R.id.lb_search_bar_search_orb);
        SpeechOrbView speechOrbView = headerVh != null ? headerVh.mSpeechOrb : searchBar.findViewById(R.id.lb_search_bar_speech_orb);
        SearchEditText searchTextEditor = headerVh != null ? headerVh.mSearchTextEditor : searchBar.findViewById(R.id.lb_search_text_editor);
        SearchOrbView searchSettingsOrbView = headerVh != null ? headerVh.mSearchSettingsOrb : searchBar.findViewById(R.id.search_settings_orb);
        if (ViewUtil.isTvRedesignEnabled(context)) {
            if (headerVh != null) {
                bindHeaderText(
                        context,
                        headerVh.mHeaderInfoContainer,
                        headerVh.mHeaderTitleView,
                        headerVh.mHeaderMetaView,
                        provider.getChannelName(),
                        provider.getChannelMetadata());
            } else {
                bindHeaderText(vh.view, provider.getChannelName(), provider.getChannelMetadata());
            }
            searchBar.setTitle(context.getString(R.string.lb_search_bar_hint));
        } else {
            String channelName = provider.getChannelTitle();
            searchBar.setTitle(channelName != null ? channelName : context.getString(R.string.content_type_channel));
        }
        releaseSpeechRecognizer(vh, searchBar);
        switch (SearchData.instance(context).getSpeechRecognizerType()) {
            case SearchData.SPEECH_RECOGNIZER_SYSTEM:
                searchBar.setSpeechRecognitionCallback(null);
                SpeechRecognizer recognizer = SpeechRecognizer.createSpeechRecognizer(context);
                if (vh instanceof ChannelHeaderViewHolder) {
                    ((ChannelHeaderViewHolder) vh).speechRecognizer = recognizer;
                }
                searchBar.setSpeechRecognizer(recognizer);
                break;
            case SearchData.SPEECH_RECOGNIZER_INTENT:
                searchBar.setSpeechRecognizer(null);
                searchBar.setSpeechRecognitionCallback(new RecognizerIntentCallback(context, provider, searchBar));
                break;
            case SearchData.SPEECH_RECOGNIZER_GOTEV:
                searchBar.setSpeechRecognizer(null);
                Speech.init(context);
                searchBar.setSpeechRecognitionCallback(new GotevCallback(context, provider, searchBar, speechOrbView));
                break;
        }
        searchBar.setSearchBarListener(new SearchBar.SearchBarListener() {
            @Override
            public void onSearchQueryChange(String query) {
                if (BuildConfig.DEBUG) Log.v(TAG, String.format("onSearchQueryChange %s %s", query,
                        null == provider ? "(null)" : provider));
                if (null != provider) {
                    retrieveResults(provider, query);
                }
            }

            @Override
            public void onSearchQuerySubmit(String query) {
                if (BuildConfig.DEBUG) Log.v(TAG, String.format("onSearchQuerySubmit %s", query));
                submitQuery(provider, query);
            }

            @Override
            public void onKeyboardDismiss(String query) {
                if (BuildConfig.DEBUG) Log.v(TAG, String.format("onKeyboardDismiss %s", query));
                // MOD: don't focus on results row after hiding keyboard
                //queryComplete();
            }
        });
        searchOrbView.setOnOrbClickedListener(v -> submitQuery(provider, getSearchBarText(searchTextEditor)));
        searchSettingsOrbView.setOnOrbClickedListener(v -> provider.onSearchSettingsClicked());

        if (null != mBadgeDrawable) {
            setBadgeDrawable(searchBar, mBadgeDrawable);
        }

        if (null != mTitle) {
            setTitle(searchBar, mTitle);
        }
    }

    @Override
    protected void onUnbindRowViewHolder(ViewHolder vh) {
        SearchBar searchBar = vh instanceof ChannelHeaderViewHolder
                ? ((ChannelHeaderViewHolder) vh).mSearchBar
                : vh.view.findViewById(R.id.lb_search_bar);
        releaseSpeechRecognizer(vh, searchBar);
        if (searchBar != null) {
            searchBar.setSpeechRecognitionCallback(null);
            searchBar.setSearchBarListener(null);
        }
        super.onUnbindRowViewHolder(vh);
    }

    private void releaseSpeechRecognizer(ViewHolder vh, SearchBar searchBar) {
        if (searchBar != null) {
            searchBar.setSpeechRecognizer(null);
        }
        if (vh instanceof ChannelHeaderViewHolder) {
            ChannelHeaderViewHolder headerVh = (ChannelHeaderViewHolder) vh;
            if (headerVh.speechRecognizer != null) {
                try {
                    headerVh.speechRecognizer.destroy();
                } catch (Exception e) {
                    Log.w(TAG, "Error destroying SpeechRecognizer", e);
                }
                headerVh.speechRecognizer = null;
            }
        }
    }

    private final class RecognizerIntentCallback implements SpeechRecognitionCallback {
        private final Context mContext;
        private final ChannelHeaderProvider mProvider;
        private final SearchBar mSearchBar;

        public RecognizerIntentCallback(Context context, ChannelHeaderProvider provider, SearchBar searchBar) {
            mContext = context;
            mProvider = provider;
            mSearchBar = searchBar;
        }

        @Override
        public void recognizeSpeech() {
            if (PermissionHelpers.hasMicPermissions(mContext)) {
                MessageHelpers.showMessage(mContext, R.string.disable_mic_permission);
            }

            try {
                if (mContext instanceof MotherActivity) {
                    ((MotherActivity) mContext).addOnResult(this::onActivityResult);
                    ((MotherActivity) mContext).startActivityForResult(getRecognizerIntent(mSearchBar), REQUEST_SPEECH);
                }
            } catch (ActivityNotFoundException e) {
                Log.e(TAG, "Cannot find activity for speech recognizer", e);
            } catch (NullPointerException e) {
                Log.e(TAG, "Speech recognizer can't obtain applicationInfo", e);
            }
        }

        private void onActivityResult(int requestCode, int resultCode, Intent data) {
            if (requestCode == REQUEST_SPEECH) {
                switch (resultCode) {
                    case Activity.RESULT_OK:
                        String result = getRecognizerResult(data);
                        if (result != null) {
                            submitQuery(mProvider, result);
                        }
                        break;
                    case Activity.RESULT_CANCELED:
                        Log.i(TAG, "Recognizer canceled");
                        break;
                }
            }
        }
    }

    private final class GotevCallback implements SpeechRecognitionCallback {
        private final Context mContext;
        private final ChannelHeaderProvider mProvider;
        private final SearchBar mSearchBar;
        private final SpeechOrbView mSpeechOrbView;

        public GotevCallback(Context context, ChannelHeaderProvider provider, SearchBar searchBar, SpeechOrbView speechOrbView) {
            mContext = context;
            mProvider = provider;
            mSearchBar = searchBar;
            mSpeechOrbView = speechOrbView;
        }

        @Override
        public void recognizeSpeech() {
            try {
                // you must have android.permission.RECORD_AUDIO granted at this point
                PermissionHelpers.verifyMicPermissions(mContext);
                Speech.getInstance().startListening(new SpeechDelegate() {
                    @Override
                    public void onStartOfSpeech() {
                        com.liskovsoft.sharedutils.mylogger.Log.i(TAG, "speech recognition is now active");
                        showListening(mSpeechOrbView);
                    }

                    @Override
                    public void onSpeechRmsChanged(float value) {
                        com.liskovsoft.sharedutils.mylogger.Log.d(TAG, "rms is now: " + value);
                    }

                    @Override
                    public void onSpeechPartialResults(List<String> results) {
                        StringBuilder str = new StringBuilder();
                        for (String res : results) {
                            str.append(res).append(" ");
                        }

                        String result = str.toString().trim();
                        com.liskovsoft.sharedutils.mylogger.Log.i(TAG, "partial result: " + result);
                        applyExternalQuery(mProvider, mSearchBar, result, true);

                        showNotListening(mSpeechOrbView);
                    }

                    @Override
                    public void onSpeechResult(String result) {
                        com.liskovsoft.sharedutils.mylogger.Log.i(TAG, "result: " + result);
                        applyExternalQuery(mProvider, mSearchBar, result, true);

                        showNotListening(mSpeechOrbView);
                    }
                });
            } catch (SpeechRecognitionNotAvailable | GoogleVoiceTypingDisabledException exc) {
                com.liskovsoft.sharedutils.mylogger.Log.e(TAG, "Speech recognition is not available on this device!");
                // You can prompt the user if he wants to install Google App to have
                // speech recognition, and then you can simply call:
                try {
                    SpeechUtil.redirectUserToGoogleAppOnPlayStore(mContext);
                } catch (ActivityNotFoundException e) {
                    e.printStackTrace();
                }
            }
        }
    }

    /**
     * Returns an intent that can be used to request speech recognition.
     * Built from the base {@link RecognizerIntent#ACTION_RECOGNIZE_SPEECH} plus
     * extras:
     *
     * <ul>
     * <li>{@link RecognizerIntent#EXTRA_LANGUAGE_MODEL} set to
     * {@link RecognizerIntent#LANGUAGE_MODEL_FREE_FORM}</li>
     * <li>{@link RecognizerIntent#EXTRA_PARTIAL_RESULTS} set to true</li>
     * <li>{@link RecognizerIntent#EXTRA_PROMPT} set to the search bar hint text</li>
     * </ul>
     */
    private Intent getRecognizerIntent(SearchBar searchBar) {
        Intent recognizerIntent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        if (searchBar != null && searchBar.getHint() != null) {
            recognizerIntent.putExtra(RecognizerIntent.EXTRA_PROMPT, searchBar.getHint());
        }
        recognizerIntent.putExtra(EXTRA_LEANBACK_BADGE_PRESENT, mBadgeDrawable != null);
        return recognizerIntent;
    }

    private String getRecognizerResult(Intent intent) {
        ArrayList<String> matches = intent.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        return matches != null && matches.size() > 0 ? matches.get(0) : null;
    }

    private void submitQuery(ChannelHeaderProvider provider, String query) {
        if (query == null) {
            return;
        }
        
        if (null != provider) {
            provider.onSearchSubmit(query);
        }
    }

    private String getSearchBarText(SearchEditText searchTextEditor) {
        return searchTextEditor.getText().toString();
    }

    private void retrieveResults(ChannelHeaderProvider provider, String searchQuery) {
        if (BuildConfig.DEBUG) Log.v(TAG, "retrieveResults " + searchQuery);
        if (provider.onSearchChange(searchQuery)) {
            mStatus &= ~QUERY_COMPLETE;
        }
    }

    private void stopSpeechService(Context context) {
        // Note: Other services don't need to be stopped

        if (SearchData.instance(context).getSpeechRecognizerType() != SearchData.SPEECH_RECOGNIZER_GOTEV) {
            return;
        }

        try {
            Speech.getInstance().stopListening();
        } catch (IllegalArgumentException | NoSuchMethodError e) { // Speech service not registered/Android 4 (no such method)
            e.printStackTrace();
        }
    }

    private void setTitle(SearchBar searchBar, String title) {
        mTitle = title;
        if (null != searchBar) {
            searchBar.setTitle(title);
        }
    }

    private void setBadgeDrawable(SearchBar searchBar, Drawable drawable) {
        mBadgeDrawable = drawable;
        if (null != searchBar) {
            searchBar.setBadgeDrawable(drawable);
        }
    }

    private void applyExternalQuery(ChannelHeaderProvider provider, SearchBar mSearchBar, String query, boolean submit) {
        if (query == null || mSearchBar == null) {
            return;
        }
        mSearchBar.setSearchQuery(query);
        if (submit) {
            submitQuery(provider, query);
        }
    }

    /**
     * Populates the 24sp channel title and 14sp metadata strip inside the channel header.
     */
    public static void bindHeaderText(View headerView, String channelName, String channelMetadata) {
        if (headerView == null) {
            return;
        }
        bindHeaderText(
                headerView.getContext(),
                headerView.findViewById(R.id.channel_header_info),
                headerView.findViewById(R.id.channel_header_title),
                headerView.findViewById(R.id.channel_header_metadata),
                channelName,
                channelMetadata);
    }

    private static void bindHeaderText(
            Context context,
            View infoContainer,
            TextView titleView,
            TextView metaView,
            String channelName,
            String channelMetadata) {
        boolean hasName = !TextUtils.isEmpty(channelName);
        boolean hasMeta = !TextUtils.isEmpty(channelMetadata);

        if (titleView != null) {
            titleView.setTextColor(ViewUtil.getThemeColor(context, R.attr.m3OnSurface, R.color.m3_on_surface));
            if (hasName) {
                titleView.setText(channelName);
                titleView.setVisibility(View.VISIBLE);
            } else {
                titleView.setVisibility(View.GONE);
            }
        }
        if (metaView != null) {
            metaView.setTextColor(ViewUtil.getTvOnSurfaceVariantColor(context));
            if (hasMeta) {
                metaView.setText(channelMetadata);
                metaView.setVisibility(View.VISIBLE);
            } else {
                metaView.setVisibility(View.GONE);
            }
        }
        if (infoContainer != null) {
            infoContainer.setVisibility((hasName || hasMeta) ? View.VISIBLE : View.GONE);
        }
    }

    private void showListening(SpeechOrbView speechOrbView) {
        if (speechOrbView != null) {
            speechOrbView.showListening();
        }
    }

    private void showNotListening(SpeechOrbView speechOrbView) {
        if (speechOrbView != null) {
            speechOrbView.showNotListening();
        }

        //if (mSearchTextEditor != null) {
        //    // Hide "Speak to search" when not listening
        //    mSearchTextEditor.setHint("");
        //}
    }
}
