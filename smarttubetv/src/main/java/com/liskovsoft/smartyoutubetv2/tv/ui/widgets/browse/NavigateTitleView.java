package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.browse;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.leanback.widget.SearchOrbView;
import androidx.leanback.widget.SearchOrbView.Colors;
import androidx.leanback.widget.TitleView;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.transition.Transition;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.sharedutils.locale.LocaleUtility;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.AccountSelectionPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.AccountSettingsPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.LanguageSettingsPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.app.views.ViewManager;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.AccountChangeListener;
import com.liskovsoft.smartyoutubetv2.common.prefs.common.DataChangeBase.OnDataChange;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.mod.leanback.playerglue.tooltips.TooltipCompatHandler;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.m3e.M3ClockView;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.search.LongClickSearchOrbView;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.time.DateTimeView;
import com.liskovsoft.smartyoutubetv2.tv.util.M3Motion;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import static androidx.leanback.widget.TitleViewAdapter.BRANDING_VIEW_VISIBLE;
import static androidx.leanback.widget.TitleViewAdapter.FULL_VIEW_VISIBLE;
import static androidx.leanback.widget.TitleViewAdapter.SEARCH_VIEW_VISIBLE;

/**
 * View that supports dpad navigation between children<br/>
 * NOTE: You should set android:nextFocusLeft and android:nextFocusRight<br/>
 * https://stackoverflow.com/questions/38169378/use-multiple-orb-buttons-or-other-buttons-in-the-leanbacks-title-view<br/>
 * https://stackoverflow.com/questions/40802470/add-button-to-browsefragment
 */
public class NavigateTitleView extends TitleView implements OnDataChange, AccountChangeListener {
    private LongClickSearchOrbView mAccountView;
    private SearchOrbView mLanguageView;
    private SearchOrbView mExitPip;
    private TextView mPipTitle;
    private ViewGroup mStartGroup;
    private View mEndGroup;
    private int mDefaultPipMaxWidthPx;
    private int mPipBubbleHeightPx;
    private int mSearchVisibility = View.INVISIBLE;
    private int mBrandingVisibility = View.INVISIBLE;
    private M3ClockView mGlobalClockContainer;
    private DateTimeView mGlobalClock;
    private DateTimeView mGlobalDate;
    private View mTitleBadgeView;
    private View mTitleTextView;
    private SearchOrbView mSearchOrbView;
    private boolean mInitDone;
    private int mFlags = FULL_VIEW_VISIBLE;
    private int mIconWidth;
    private int mIconHeight;
    private boolean mIsSearchOrbEnabled;
    private boolean mIsAccountViewEnabled;
    private boolean mIsLanguageViewEnabled;
    private boolean mIsGlobalClockEnabled;
    private boolean mInSettingsMode;
    private float mSettingsProgress;
    private ValueAnimator mSettingsAnimator;
    private Drawable mMutatedBackground;
    private final Map<SearchOrbView, OnLayoutChangeListener> mPendingIconLayoutListeners = new HashMap<>();
    private final Map<SearchOrbView, CustomTarget<Drawable>> mActiveIconTargets = new HashMap<>();
    private final Runnable mUpdateAccountIconTask = this::updateAccountIcon;
    private final Runnable mUpdateLanguageIconTask = this::loadLanguageIconNow;

    public NavigateTitleView(Context context) {
        super(context);
    }

    public NavigateTitleView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public NavigateTitleView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);

        // findViewById is null in constructor. Init mAccountView later.
    }

    @Override
    public View focusSearch(View focused, int direction) {
        // Only concerned about focusing left and right within the title bar
        if (focused != null && (direction == View.FOCUS_LEFT || direction == View.FOCUS_RIGHT)) {
            View current = focused;
            for (int step = 0; step < 8; step++) {
                int nextId = direction == View.FOCUS_LEFT
                        ? current.getNextFocusLeftId()
                        : current.getNextFocusRightId();
                if (nextId == View.NO_ID) {
                    break;
                }
                View next = findViewById(nextId);
                if (next == null || next == focused || next == current) {
                    break;
                }
                if (next.getVisibility() == View.VISIBLE && next.isFocusable() && next.isEnabled()) {
                    return next;
                }
                current = next;
            }
        }

        // No focusable view found in layout...propagate to super (should invoke the BrowseFrameLayout.OnFocusSearchListener)
        return super.focusSearch(focused, direction);
    }

    @Override
    protected boolean onRequestFocusInDescendants(int direction, Rect previouslyFocusedRect) {
        if (mInSettingsMode) {
            return false;
        }
        // Gives focus to the SearchOrb first....if not...default to normal descendant focus search
        View searchView = getSearchAffordanceView();
        if (searchView != null && searchView.getVisibility() == View.VISIBLE && searchView.isFocusable() && searchView.isEnabled() && searchView.requestFocus()) {
            return true;
        }
        return super.onRequestFocusInDescendants(direction, previouslyFocusedRect);
    }

    @Override
    public void updateComponentsVisibility(int flags) {
        // Fix for: Fatal Exception: java.lang.IllegalStateException
        // Fragment has not been attached yet.
        // Inside: super.updateComponentsVisibility(flags);
        if (getWindowToken() == null) {
            return;
        }

        super.updateComponentsVisibility(flags);

        init();

        mFlags = flags;

        mSearchVisibility = (flags & SEARCH_VIEW_VISIBLE) == SEARCH_VIEW_VISIBLE
                ? View.VISIBLE : View.INVISIBLE;

        mBrandingVisibility = (flags & BRANDING_VIEW_VISIBLE) == BRANDING_VIEW_VISIBLE
                ? View.VISIBLE : View.INVISIBLE;

        if (!mIsSearchOrbEnabled) {
            mSearchOrbView.setVisibility(View.GONE);
        }

        if (mIsAccountViewEnabled) {
            mAccountView.setVisibility(mSearchVisibility);
        }

        if (mIsLanguageViewEnabled) {
            mLanguageView.setVisibility(mSearchVisibility);
        }

        syncPipViews();

        if (mIsGlobalClockEnabled) {
            if (mGlobalClockContainer != null) {
                mGlobalClockContainer.setVisibility(mBrandingVisibility);
            } else {
                mGlobalClock.setVisibility(mBrandingVisibility);
                mGlobalDate.setVisibility(mBrandingVisibility);
            }
        }

        applySettingsProgress(mSettingsProgress);
        updateSettingsInteractiveState(mInSettingsMode);
    }

    @Override
    public void setBackground(Drawable background) {
        super.setBackground(background);
        mMutatedBackground = null;
    }

    private void ensureMutatedBackground() {
        Drawable bg = getBackground();
        if (bg != null && bg != mMutatedBackground) {
            mMutatedBackground = bg.mutate();
        }
    }

    private void init() {
        if (mInitDone) {
            return;
        }

        ensureMutatedBackground();
        MediaServiceManager.instance().addAccountListener(this);

        setupButtons();

        MainUIData mainUIData = MainUIData.instance(getContext());
        mainUIData.setOnChange(this);

        mInitDone = true;
    }

    private void setupButtons() {
        MainUIData mainUIData = MainUIData.instance(getContext());

        mSearchOrbView = findViewById(R.id.title_orb);

        mAccountView = findViewById(R.id.account_orb);
        mAccountView.setOnOrbClickedListener(v -> AccountSelectionPresenter.instance(getContext()).nextAccountOrDialog());
        mAccountView.setOnOrbLongClickedListener(v -> {
            AccountSettingsPresenter.instance(getContext()).show();
            return true;
        });
        TooltipCompatHandler.setTooltipText(mAccountView, getContext().getString(R.string.settings_accounts));

        mLanguageView = findViewById(R.id.language_orb);
        mLanguageView.setOnOrbClickedListener(v -> LanguageSettingsPresenter.instance(getContext()).show());
        TooltipCompatHandler.setTooltipText(mLanguageView, getContext().getString(R.string.settings_language_country));

        mExitPip = findViewById(R.id.exit_pip);
        mPipTitle = findViewById(R.id.pip_title);
        mExitPip.setOnOrbClickedListener(v -> ViewManager.instance(getContext()).startView(PlaybackView.class));
        mPipTitle.setEllipsize(TextUtils.TruncateAt.MARQUEE);
        mPipTitle.setMarqueeRepeatLimit(-1);
        mPipTitle.setHorizontallyScrolling(true);
        ViewUtil.setTextScrollSpeed(mPipTitle, mainUIData.getCardTextScrollSpeed());
        TooltipCompatHandler.setTooltipText(mExitPip, getContext().getString(R.string.return_to_background_video));

        mGlobalClockContainer = findViewById(R.id.global_clock_container);
        if (mGlobalClockContainer != null) {
            mGlobalClock = mGlobalClockContainer.getTimeView();
            mGlobalDate = mGlobalClockContainer.getDateView();
        } else {
            mGlobalClock = findViewById(R.id.global_time);
            mGlobalClock.showDate(false);

            mGlobalDate = findViewById(R.id.global_date);
            mGlobalDate.showTime(false);
            mGlobalDate.showDate(true);
        }

        mTitleBadgeView = findViewById(R.id.title_badge);
        mTitleTextView = findViewById(R.id.title_text);

        boolean tvRedesign = ViewUtil.isTvRedesignEnabled(getContext());
        setClipChildren(false);
        setClipToPadding(false);
        if (mAccountView != null && mAccountView.getParent() instanceof ViewGroup) {
            mStartGroup = (ViewGroup) mAccountView.getParent();
            mStartGroup.setClipChildren(false);
            mStartGroup.setClipToPadding(false);
        }
        if (mGlobalClockContainer != null && mGlobalClockContainer.getParent() instanceof ViewGroup) {
            mEndGroup = (View) mGlobalClockContainer.getParent();
            ((ViewGroup) mEndGroup).setClipChildren(false);
            ((ViewGroup) mEndGroup).setClipToPadding(false);
        } else if (mTitleBadgeView != null && mTitleBadgeView.getParent() instanceof View
                && ((View) mTitleBadgeView.getParent()).getParent() instanceof View) {
            mEndGroup = (View) ((View) mTitleBadgeView.getParent()).getParent();
        }

        int orbBg = ViewUtil.getThemeColor(getContext(), R.attr.m3OrbBackground, R.color.m3_grey_surface_container_high);
        int orbFocusedBg = ViewUtil.getThemeColor(getContext(), R.attr.m3OrbFocusedBackground, R.color.m3_grey_primary_container);
        int orbIconColor = ViewUtil.getThemeColor(getContext(), R.attr.m3OrbIconColor, R.color.m3_on_surface);
        int orbStrokeColor = ViewUtil.getThemeColor(getContext(), R.attr.m3Outline, R.color.m3_grey_outline);
        Colors orbColors = new Colors(orbBg, orbFocusedBg, orbIconColor);
        float density = getResources().getDisplayMetrics().density;
        if (tvRedesign) {
            int orbSizePx = Math.round(48f * density);
            int tvStrokePx = ViewUtil.getTvFocusStrokePx(getContext());

            configureTopBarOrb(mSearchOrbView, orbColors, orbStrokeColor, orbSizePx, tvStrokePx);
            configureTopBarOrb(mAccountView, orbColors, orbStrokeColor, orbSizePx, tvStrokePx);
            configureTopBarOrb(mLanguageView, orbColors, orbStrokeColor, orbSizePx, tvStrokePx);
            configureTopBarOrb(mExitPip, orbColors, orbStrokeColor, orbSizePx, tvStrokePx);
        } else {
            if (mSearchOrbView != null) {
                mSearchOrbView.setOrbColors(orbColors);
                mSearchOrbView.setFocusedStrokeColor(orbStrokeColor);
            }
            mAccountView.setOrbColors(orbColors);
            mAccountView.setFocusedStrokeColor(orbStrokeColor);
            mLanguageView.setOrbColors(orbColors);
            mLanguageView.setFocusedStrokeColor(orbStrokeColor);
            mExitPip.setOrbColors(orbColors);
            mExitPip.setFocusedStrokeColor(orbStrokeColor);
        }

        int onSurface = ViewUtil.getThemeColor(getContext(), R.attr.m3OnSurface, R.color.m3_on_surface);
        int onSurfaceVariant = ViewUtil.getTvOnSurfaceVariantColor(getContext());
        int surfaceContainerHigh = ViewUtil.getThemeColor(getContext(), R.attr.m3SurfaceContainerHigh, R.color.m3_grey_surface_container_high);
        int outlineVariant = ViewUtil.getThemeColor(getContext(), R.attr.m3OutlineVariant, R.color.m3_grey_outline_variant);
        float pillRadius = getResources().getDimension(R.dimen.m3_pill_corner_radius);
        int hairlinePx = getResources().getDimensionPixelSize(R.dimen.m3_hairline_stroke_width);
        int pipBubbleHeightPx = tvRedesign
                ? Math.round(48f * density)
                : getResources().getDimensionPixelSize(R.dimen.lb_search_orb_size);
        mPipBubbleHeightPx = pipBubbleHeightPx;
        int padH = Math.round(18 * density);
        int padV = Math.round(8 * density);

        mPipTitle.setFocusable(false);
        mPipTitle.setFocusableInTouchMode(false);
        mPipTitle.setClickable(false);
        mPipTitle.setTextColor(onSurface);
        mPipTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        mPipTitle.setIncludeFontPadding(false);
        mPipTitle.setSingleLine(true);
        mPipTitle.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        ViewGroup.LayoutParams pipTitleLp = mPipTitle.getLayoutParams();
        if (pipTitleLp != null && pipTitleLp.height != pipBubbleHeightPx) {
            pipTitleLp.height = pipBubbleHeightPx;
            mPipTitle.setLayoutParams(pipTitleLp);
        }
        mPipTitle.setMinHeight(pipBubbleHeightPx);
        mPipTitle.setMinimumHeight(pipBubbleHeightPx);
        mPipTitle.setMinWidth(pipBubbleHeightPx);
        if (tvRedesign) {
            mDefaultPipMaxWidthPx = Math.round(320f * density);
            mPipTitle.setMaxWidth(mDefaultPipMaxWidthPx);
        } else {
            int currentMax = mPipTitle.getMaxWidth();
            mDefaultPipMaxWidthPx = currentMax > 0
                    ? currentMax
                    : getResources().getDimensionPixelSize(R.dimen.pip_title_max_width);
        }
        mPipTitle.setBackground(ViewUtil.createRoundedDrawable(surfaceContainerHigh, outlineVariant, hairlinePx, pillRadius));
        mPipTitle.setPaddingRelative(padH, padV, padH, padV);
        if (mGlobalClockContainer != null) {
            mGlobalClockContainer.refreshThemeColors();
        } else {
            mGlobalClock.setTextColor(onSurface);
            mGlobalDate.setTextColor(onSurfaceVariant);
        }

        updateButtonsVisibility();
    }

    private static void configureTopBarOrb(
            @Nullable SearchOrbView orb,
            @NonNull Colors orbColors,
            int strokeColor,
            int orbSizePx,
            int strokeWidthPx) {
        if (orb == null) {
            return;
        }
        orb.setClipChildren(false);
        orb.setClipToPadding(false);
        ViewGroup.LayoutParams rootLp = orb.getLayoutParams();
        if (rootLp != null && (rootLp.width != orbSizePx || rootLp.height != orbSizePx)) {
            rootLp.width = orbSizePx;
            rootLp.height = orbSizePx;
            orb.setLayoutParams(rootLp);
        }
        View innerOrb = orb.findViewById(androidx.leanback.R.id.search_orb);
        if (innerOrb != null) {
            if (innerOrb.getBackground() != null) {
                innerOrb.setBackground(innerOrb.getBackground().mutate());
            }
            ViewGroup.LayoutParams innerLp = innerOrb.getLayoutParams();
            if (innerLp != null && (innerLp.width != orbSizePx || innerLp.height != orbSizePx)) {
                innerLp.width = orbSizePx;
                innerLp.height = orbSizePx;
                if (innerLp instanceof FrameLayout.LayoutParams) {
                    ((FrameLayout.LayoutParams) innerLp).gravity = Gravity.CENTER;
                }
                innerOrb.setLayoutParams(innerLp);
            }
        }
        orb.setFocusedStrokeWidthPx(strokeWidthPx);
        orb.setFocusedZoom(M3Motion.FOCUS_SCALE_ICON);
        orb.setOrbColors(orbColors);
        orb.setFocusedStrokeColor(strokeColor);
        M3Motion.attachPressFeedback(orb, M3Motion.FOCUS_SCALE_ICON);
    }

    private void updateButtonsVisibility() {
        MainUIData mainUIData = MainUIData.instance(getContext());

        mIsSearchOrbEnabled = mainUIData.isTopButtonEnabled(MainUIData.TOP_BUTTON_SEARCH);
        mIsAccountViewEnabled = mainUIData.isTopButtonEnabled(MainUIData.TOP_BUTTON_BROWSE_ACCOUNTS);
        mIsLanguageViewEnabled = mainUIData.isTopButtonEnabled(MainUIData.TOP_BUTTON_CHANGE_LANGUAGE);
        mIsGlobalClockEnabled = GeneralData.instance(getContext()).isGlobalClockEnabled();

        mSearchOrbView.setVisibility(mIsSearchOrbEnabled ? View.VISIBLE : View.GONE);
        mAccountView.setVisibility(mIsAccountViewEnabled ? View.VISIBLE : View.GONE);
        mLanguageView.setVisibility(mIsLanguageViewEnabled ? View.VISIBLE : View.GONE);
        int clockVisibility = mIsGlobalClockEnabled ? View.VISIBLE : View.GONE;
        if (mGlobalClockContainer != null) {
            mGlobalClockContainer.refreshThemeColors();
            mGlobalClockContainer.setVisibility(clockVisibility);
        } else {
            mGlobalClock.setVisibility(clockVisibility);
            mGlobalDate.setVisibility(clockVisibility);
        }

        applySettingsProgress(mSettingsProgress);
        updateSettingsInteractiveState(mInSettingsMode);

        removeCallbacks(mUpdateAccountIconTask);
        postDelayed(mUpdateAccountIconTask, 1_000); // give a time to engine to fetch an updated icon url
        //updateAccountIcon();
        updateLanguageIcon();
    }

    /**
     * Smoothly fades out top bar elements (profile icon, clock, logo, extra orbs) when entering
     * full-height Settings, and fades them back in when leaving. Cancel-safe if toggled mid-animation.
     */
    public void setSettingsMode(boolean inSettings, boolean animate) {
        init();
        float targetProgress = inSettings ? 1f : 0f;
        if (mInSettingsMode == inSettings) {
            if (mSettingsAnimator != null && mSettingsAnimator.isRunning()) {
                return;
            }
            if (Math.abs(mSettingsProgress - targetProgress) < 0.001f) {
                updateSettingsInteractiveState(inSettings);
                return;
            }
        }
        mInSettingsMode = inSettings;
        updateSettingsInteractiveState(inSettings);

        if (mSettingsAnimator != null) {
            mSettingsAnimator.cancel();
            mSettingsAnimator = null;
        }

        if (!animate || !M3Motion.areAnimationsEnabled(getContext()) || !ViewCompat.isAttachedToWindow(this)) {
            mSettingsProgress = targetProgress;
            applySettingsProgress(targetProgress);
            return;
        }

        float startProgress = mSettingsProgress;
        final float density = getResources().getDisplayMetrics().density;
        final boolean isRtl = ViewCompat.getLayoutDirection(this) == ViewCompat.LAYOUT_DIRECTION_RTL;
        final boolean pipActive = PlaybackPresenter.instance(getContext()).isRunningInBackground();
        long baseDuration = inSettings ? M3Motion.SPRING_FAST_EFFECTS_MS : M3Motion.SPRING_DEFAULT_EFFECTS_MS;
        long duration = M3Motion.scaledDuration(baseDuration, targetProgress - startProgress);
        ValueAnimator animator = ValueAnimator.ofFloat(startProgress, targetProgress);
        animator.setDuration(duration);
        animator.setInterpolator(inSettings ? M3Motion.fastEffects() : M3Motion.defaultEffects());
        animator.addUpdateListener(anim -> {
            mSettingsProgress = (float) anim.getAnimatedValue();
            applySettingsProgress(mSettingsProgress, density, isRtl, pipActive);
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (mSettingsAnimator == animation) {
                    mSettingsAnimator = null;
                    mSettingsProgress = targetProgress;
                    applySettingsProgress(targetProgress, density, isRtl, pipActive);
                    updateSettingsInteractiveState(mInSettingsMode);
                }
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                if (mSettingsAnimator == animation) {
                    mSettingsAnimator = null;
                }
            }
        });
        mSettingsAnimator = animator;
        animator.start();
    }

    private void updateSettingsInteractiveState(boolean inSettings) {
        setOrbInteractive(mAccountView, !inSettings && mIsAccountViewEnabled);
        setOrbInteractive(mLanguageView, !inSettings && mIsLanguageViewEnabled);
        setOrbInteractive(mSearchOrbView, !inSettings && mIsSearchOrbEnabled);
        boolean pipRunning = PlaybackPresenter.instance(getContext()).isRunningInBackground();
        setOrbInteractive(mExitPip, !inSettings && pipRunning);
        if (mGlobalClockContainer != null) {
            mGlobalClockContainer.setFocusable(false);
            mGlobalClockContainer.setClickable(false);
        }
        if (mGlobalClock != null) {
            mGlobalClock.setFocusable(false);
            mGlobalClock.setClickable(false);
        }
        if (mGlobalDate != null) {
            mGlobalDate.setFocusable(false);
            mGlobalDate.setClickable(false);
        }
    }

    private static void setOrbInteractive(@Nullable View view, boolean interactive) {
        if (view == null) {
            return;
        }
        view.setFocusable(interactive);
        view.setFocusableInTouchMode(interactive);
        view.setClickable(interactive);
        view.setEnabled(interactive);
    }

    private void applySettingsProgress(float p) {
        if (!mInitDone) {
            return;
        }
        applySettingsProgress(
                p,
                getResources().getDisplayMetrics().density,
                ViewCompat.getLayoutDirection(this) == ViewCompat.LAYOUT_DIRECTION_RTL,
                PlaybackPresenter.instance(getContext()).isRunningInBackground());
    }

    private void applySettingsProgress(float p, float density, boolean isRtl, boolean pipActive) {
        if (!mInitDone) {
            return;
        }
        float clamped = Math.max(0f, Math.min(1f, p));
        float fadeAlpha = 1f - clamped;
        float rtlSign = isRtl ? -1f : 1f;

        boolean showBrowseItems = clamped < 0.999f;

        // Profile icon fade-out (no morph/crossfade into back arrow)
        if (mAccountView != null) {
            if (mIsAccountViewEnabled && mSearchVisibility == View.VISIBLE) {
                mAccountView.setVisibility(showBrowseItems ? View.VISIBLE : View.INVISIBLE);
                mAccountView.setAlpha(fadeAlpha);
            } else {
                mAccountView.setVisibility(View.GONE);
            }
        }

        // Clock fade out with alpha + slight translate
        if (mGlobalClockContainer != null) {
            if (mIsGlobalClockEnabled && mBrandingVisibility == View.VISIBLE) {
                mGlobalClockContainer.setVisibility(showBrowseItems ? View.VISIBLE : View.INVISIBLE);
                mGlobalClockContainer.setAlpha(fadeAlpha);
                mGlobalClockContainer.setTranslationY(-6f * density * clamped);
                mGlobalClockContainer.setTranslationX(8f * density * rtlSign * clamped);
            } else {
                mGlobalClockContainer.setVisibility(View.GONE);
            }
        }

        // Fade branding logo/title and top scrim so full-height Settings is unobstructed
        boolean showBranding = (mFlags & BRANDING_VIEW_VISIBLE) == BRANDING_VIEW_VISIBLE;
        boolean hasBadge = getBadgeDrawable() != null;
        if (mTitleBadgeView != null) {
            if (showBranding && hasBadge) {
                mTitleBadgeView.setVisibility(showBrowseItems ? View.VISIBLE : View.INVISIBLE);
                mTitleBadgeView.setAlpha(fadeAlpha);
            } else {
                mTitleBadgeView.setVisibility(View.GONE);
            }
        }
        if (mTitleTextView != null) {
            if (showBranding && !hasBadge) {
                mTitleTextView.setVisibility(showBrowseItems ? View.VISIBLE : View.INVISIBLE);
                mTitleTextView.setAlpha(fadeAlpha);
            } else {
                mTitleTextView.setVisibility(View.GONE);
            }
        }

        if (mLanguageView != null && mIsLanguageViewEnabled && mSearchVisibility == View.VISIBLE) {
            mLanguageView.setVisibility(showBrowseItems ? View.VISIBLE : View.GONE);
            mLanguageView.setAlpha(fadeAlpha);
            mLanguageView.setTranslationY(-4f * density * clamped);
        }
        if (mSearchOrbView != null) {
            if (mIsSearchOrbEnabled && mSearchVisibility == View.VISIBLE) {
                mSearchOrbView.setVisibility(showBrowseItems ? View.VISIBLE : View.INVISIBLE);
                mSearchOrbView.setAlpha(fadeAlpha);
            } else if (!mIsSearchOrbEnabled) {
                mSearchOrbView.setVisibility(View.GONE);
            }
        }
        if (mExitPip != null && mPipTitle != null) {
            if (pipActive && mSearchVisibility == View.VISIBLE) {
                int vis = showBrowseItems ? View.VISIBLE : View.INVISIBLE;
                mExitPip.setVisibility(vis);
                mExitPip.setAlpha(fadeAlpha);
                if (!TextUtils.isEmpty(mPipTitle.getText())) {
                    mPipTitle.setVisibility(vis);
                    mPipTitle.setAlpha(fadeAlpha);
                } else {
                    mPipTitle.setVisibility(View.GONE);
                }
            } else {
                mExitPip.setVisibility(View.GONE);
                mPipTitle.setVisibility(View.GONE);
            }
        }

        if (mMutatedBackground == null) {
            ensureMutatedBackground();
        }
        if (mMutatedBackground != null) {
            mMutatedBackground.setAlpha(Math.round(255 * fadeAlpha));
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        ensureMutatedBackground();
        if (mInitDone) {
            MediaServiceManager.instance().addAccountListener(this);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        if (mSettingsAnimator != null) {
            mSettingsAnimator.cancel();
            mSettingsAnimator = null;
        }
        MediaServiceManager.instance().removeAccountListener(this);
        cancelPendingIconLoads();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);

        if (visibility == View.VISIBLE) { // scroll grid up, scroll grid down
            applyPipParameters();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);

        if (hasWindowFocus) { // pip window closed, dialog closed
            applyPipParameters();
        }
    }

    @Override
    public void onAccountChanged(Account account) {
        updateAccountIcon();
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        updatePipTitleMaxWidth();
    }

    private void updatePipTitleMaxWidth() {
        if (mPipTitle == null || mPipTitle.getVisibility() != View.VISIBLE
                || mStartGroup == null || getWidth() <= 0 || mDefaultPipMaxWidthPx <= 0) {
            return;
        }

        int innerWidth = getWidth() - getPaddingLeft() - getPaddingRight();
        int endWidth = (mEndGroup != null && mEndGroup.getVisibility() == View.VISIBLE)
                ? mEndGroup.getWidth() : 0;
        int gapPx = getResources().getDimensionPixelSize(R.dimen.search_bar_right_items_margin);

        int prefixWidth = 0;
        int count = mStartGroup.getChildCount();
        for (int i = 0; i < count; i++) {
            View child = mStartGroup.getChildAt(i);
            if (child == null || child.getVisibility() == View.GONE) {
                continue;
            }
            if (child == mPipTitle) {
                prefixWidth += getHorizontalMargins(child);
                break;
            }
            prefixWidth += child.getWidth() + getHorizontalMargins(child);
        }

        int available = innerWidth - prefixWidth - (endWidth > 0 ? endWidth + gapPx : 0);
        if (available <= 0) {
            return;
        }

        int minWidthPx = mPipBubbleHeightPx > 0
                ? mPipBubbleHeightPx
                : Math.round(48f * getResources().getDisplayMetrics().density);
        int targetMax = Math.max(minWidthPx, Math.min(mDefaultPipMaxWidthPx, available));
        if (targetMax != mPipTitle.getMaxWidth()) {
            mPipTitle.setMaxWidth(targetMax);
            post(this::requestLayout);
        }
    }

    private static int getHorizontalMargins(@NonNull View view) {
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
            return mlp.getMarginStart() + mlp.getMarginEnd();
        }
        return 0;
    }

    private static String formatPipTitle(@Nullable Video video) {
        if (video == null) {
            return "";
        }
        String title = video.getTitle() != null ? video.getTitle().trim() : "";
        String author = video.getAuthor() != null ? video.getAuthor().trim() : "";
        if (!title.isEmpty() && !author.isEmpty()) {
            return title + " - " + author;
        }
        return !title.isEmpty() ? title : author;
    }

    private void syncPipViews() {
        if (mExitPip == null || mPipTitle == null) {
            return;
        }
        boolean pipActive = PlaybackPresenter.instance(getContext()).isRunningInBackground();
        int pipVisibility = pipActive ? mSearchVisibility : View.GONE;
        mExitPip.setVisibility(pipVisibility);

        if (pipVisibility == View.VISIBLE) {
            Video video = PlaybackPresenter.instance(getContext()).getVideo();
            String pipText = formatPipTitle(video);
            mPipTitle.setText(pipText);
            if (!TextUtils.isEmpty(pipText)) {
                mPipTitle.setVisibility(View.VISIBLE);
                updatePipTitleMaxWidth();
            } else {
                mPipTitle.setVisibility(View.GONE);
            }
        } else {
            mPipTitle.setVisibility(pipVisibility);
        }
    }

    private void applyPipParameters() {
        if (mExitPip != null && mPipTitle != null) {
            syncPipViews();
            applySettingsProgress(mSettingsProgress);
            updateSettingsInteractiveState(mInSettingsMode);
        }
    }

    private void updateAccountIcon() {
        if (!mIsAccountViewEnabled) {
            clearPendingIconLayoutListener(mAccountView);
            return;
        }
        if (!ViewCompat.isAttachedToWindow(this)) {
            return;
        }

        Account current = MediaServiceManager.instance().getSelectedAccount();

        if (current != null && current.getAvatarImageUrl() != null) {
            loadIcon(mAccountView, current.getAvatarImageUrl(), false);
            String accountName = current.getName() != null ? current.getName() : current.getEmail();
            //TooltipCompatHandler.setTooltipText(mAccountView, Utils.updateTooltip(getContext(), accountName));
            TooltipCompatHandler.setTooltipText(mAccountView, accountName);
        } else {
            clearPendingIconLayoutListener(mAccountView);
            Colors orbColors = mAccountView.getOrbColors();
            int iconColor = ViewUtil.getThemeColor(getContext(), R.attr.m3OrbIconColor, R.color.m3_on_surface);
            mAccountView.setOrbColors(new Colors(orbColors.color, orbColors.brightColor, iconColor));
            mAccountView.setOrbIcon(ContextCompat.getDrawable(getContext(), R.drawable.browse_title_account));
            TooltipCompatHandler.setTooltipText(mAccountView, getContext().getString(R.string.dialog_account_none));
        }
    }

    private void updateLanguageIcon() {
        removeCallbacks(mUpdateLanguageIconTask);
        if (!mIsLanguageViewEnabled) {
            clearPendingIconLayoutListener(mLanguageView);
            return;
        }

        // Use delay to fix icon initialization on app boot
        postDelayed(mUpdateLanguageIconTask, 100);
    }

    private void loadLanguageIconNow() {
        if (!mIsLanguageViewEnabled || !ViewCompat.isAttachedToWindow(this)) {
            return;
        }
        Locale locale = LocaleUtility.getCurrentLocale(getContext());
        loadIcon(mLanguageView, Utils.getCountryFlagUrl(locale.getCountry()), true); // flag server could be down
        TooltipCompatHandler.setTooltipText(mLanguageView, String.format("%s (%s)", locale.getDisplayCountry(), locale.getDisplayLanguage()));
    }

    private void loadIcon(SearchOrbView view, String url, boolean useCache) {
        if (view == null) {
            return;
        }

        clearPendingIconLayoutListener(view);

        if (!ViewCompat.isAttachedToWindow(view) || view.getVisibility() != View.VISIBLE) {
            return;
        }

        // Defer icon loading until the orb has been laid out with non-zero dimensions
        if (view.getWidth() <= 0 || view.getHeight() <= 0) {
            OnLayoutChangeListener listener = new OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                           int oldLeft, int oldTop, int oldRight, int oldBottom) {
                    if (right - left > 0 && bottom - top > 0) {
                        v.removeOnLayoutChangeListener(this);
                        mPendingIconLayoutListeners.remove(view);
                        loadIcon(view, url, useCache);
                    }
                }
            };
            mPendingIconLayoutListeners.put(view, listener);
            view.addOnLayoutChangeListener(listener);
            return;
        }

        Context context = view.getContext();

        if (context instanceof Activity && !Utils.checkActivity((Activity) context)) {
            return;
        }

        // Size of the view might increase after icon change (bug on some firmwares). So, it's better to cache initial values.
        if (mIconWidth == 0 || mIconHeight == 0) {
            if (ViewUtil.isTvRedesignEnabled(context)) {
                int strokeInset = ViewUtil.getTvFocusStrokePx(context) * 2;
                mIconWidth = Math.max(1, view.getWidth() - strokeInset);
                mIconHeight = Math.max(1, view.getHeight() - strokeInset);
            } else {
                mIconWidth = view.getWidth();
                mIconHeight = view.getHeight();
            }
        }

        try {
            loadIcon(context, view, url, mIconWidth, mIconHeight, useCache);
        } catch (ExceptionInInitializerError e) {
            // Glide Kivi error
            e.printStackTrace();
        }
    }

    private void clearPendingIconLayoutListener(@Nullable SearchOrbView view) {
        if (view == null) {
            return;
        }
        OnLayoutChangeListener listener = mPendingIconLayoutListeners.remove(view);
        if (listener != null) {
            view.removeOnLayoutChangeListener(listener);
        }
    }

    private void cancelPendingIconLoads() {
        removeCallbacks(mUpdateAccountIconTask);
        removeCallbacks(mUpdateLanguageIconTask);
        for (Map.Entry<SearchOrbView, OnLayoutChangeListener> entry : mPendingIconLayoutListeners.entrySet()) {
            entry.getKey().removeOnLayoutChangeListener(entry.getValue());
        }
        mPendingIconLayoutListeners.clear();
        Context appContext = getContext() != null ? getContext().getApplicationContext() : null;
        for (CustomTarget<Drawable> target : mActiveIconTargets.values()) {
            if (appContext != null) {
                Glide.with(appContext).clear(target);
            }
        }
        mActiveIconTargets.clear();
    }

    private void loadIcon(Context context, SearchOrbView view, String url, int iconWidth, int iconHeight, boolean useCache) {
        CustomTarget<Drawable> prev = mActiveIconTargets.remove(view);
        if (prev != null) {
            Glide.with(context.getApplicationContext()).clear(prev);
        }
        CustomTarget<Drawable> target = new CustomTarget<Drawable>(iconWidth, iconHeight) {
            @Override
            public void onResourceReady(@NonNull Drawable resource, @Nullable Transition<? super Drawable> transition) {
                if (mActiveIconTargets.get(view) == this) {
                    mActiveIconTargets.remove(view);
                }
                Colors orbColors = view.getOrbColors();
                view.setOrbColors(new Colors(orbColors.color, orbColors.brightColor, Color.TRANSPARENT));
                view.setOrbIcon(resource);
            }

            @Override
            public void onLoadCleared(@Nullable Drawable placeholder) {
                if (mActiveIconTargets.get(view) == this) {
                    mActiveIconTargets.remove(view);
                }
            }
        };
        mActiveIconTargets.put(view, target);
        Glide.with(context.getApplicationContext())
                .load(url)
                .apply(ViewUtil.glideStaticOptions())
                .diskCacheStrategy(useCache ? DiskCacheStrategy.ALL : DiskCacheStrategy.NONE)
                .circleCrop() // resize image
                .into(target);
    }

    @Override
    public void onDataChange() {
        try {
            updateButtonsVisibility();
            updateComponentsVisibility(mFlags);
        } catch (IllegalStateException e) {
            // Fragment BrowseFragment has not been attached yet.
            e.printStackTrace();
        }
    }
}
