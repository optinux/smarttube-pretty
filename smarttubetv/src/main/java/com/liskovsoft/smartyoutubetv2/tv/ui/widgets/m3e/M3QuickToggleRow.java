package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.m3e;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.ViewCompat;

import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.util.M3Motion;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

/**
 * Interactive Material 3 Expressive segmented setting row supporting instant inline toggles (M3Switch),
 * value cycling / segmented pills, and stepper adjustments via D-pad or click.
 */
public class M3QuickToggleRow extends LinearLayout {
    private static final Typeface TYPEFACE_MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private static final Typeface TYPEFACE_BOLD = Typeface.create("sans-serif-medium", Typeface.BOLD);
    private static final Typeface TYPEFACE_REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);

    public interface OnStepListener {
        void onStep(int delta);
    }

    /**
     * Pre-resolved theme tokens shared across rows rendered in the same batch to avoid
     * repeating theme attribute lookups per row.
     */
    public static final class ThemeTokens {
        final int restingFill;
        final int focusedFill;
        final int primary;
        final int onSurface;
        final int onSurfaceVariant;
        final int onSecondaryContainer;
        final int primaryContainer;
        final int onPrimaryContainer;
        final int outline;
        final float outerRadiusPx;
        final float innerRadiusPx;
        final float pillRadiusPx;
        final int focusStrokePx;
        final float[] radiiSingle;
        final float[] radiiTop;
        final float[] radiiMiddle;
        final float[] radiiBottom;

        private ThemeTokens(@NonNull Context ctx) {
            restingFill = ViewUtil.getThemeColor(ctx, R.attr.m3SurfaceContainerHigh, R.color.m3_grey_surface_container_high);
            focusedFill = ViewUtil.getThemeColor(ctx, R.attr.m3SecondaryContainer, R.color.m3_grey_secondary_container);
            primary = ViewUtil.getThemeColor(ctx, R.attr.m3Primary, R.color.m3_grey_primary);
            onSurface = ViewUtil.getThemeColor(ctx, R.attr.m3OnSurface, R.color.m3_on_surface);
            onSurfaceVariant = ViewUtil.getThemeColor(ctx, R.attr.m3OnSurfaceVariant, R.color.m3_on_surface_variant);
            onSecondaryContainer = ViewUtil.getThemeColor(ctx, R.attr.m3OnSecondaryContainer, R.color.m3_grey_on_secondary_container);
            primaryContainer = ViewUtil.getThemeColor(ctx, R.attr.m3PrimaryContainer, R.color.m3_grey_primary_container);
            onPrimaryContainer = ViewUtil.getThemeColor(ctx, R.attr.m3OnPrimaryContainer, R.color.m3_grey_on_primary_container);
            outline = ViewUtil.getThemeColor(ctx, R.attr.m3Outline, R.color.m3_grey_outline);
            outerRadiusPx = ctx.getResources().getDimension(R.dimen.m3_card_corner_radius);
            innerRadiusPx = ctx.getResources().getDimension(R.dimen.m3_segment_inner_corner_radius);
            pillRadiusPx = ctx.getResources().getDimension(R.dimen.m3_pill_corner_radius);
            focusStrokePx = ViewUtil.getTvFocusStrokePx(ctx);
            radiiSingle = M3Motion.buildSegmentedRadii(outerRadiusPx, innerRadiusPx, true, true);
            radiiTop = M3Motion.buildSegmentedRadii(outerRadiusPx, innerRadiusPx, true, false);
            radiiMiddle = M3Motion.buildSegmentedRadii(outerRadiusPx, innerRadiusPx, false, false);
            radiiBottom = M3Motion.buildSegmentedRadii(outerRadiusPx, innerRadiusPx, false, true);
        }

        public static ThemeTokens resolve(@NonNull Context ctx) {
            return new ThemeTokens(ctx);
        }

        float[] segmentedRadii(boolean isFirst, boolean isLast) {
            if (isFirst && isLast) return radiiSingle;
            if (isFirst) return radiiTop;
            if (isLast) return radiiBottom;
            return radiiMiddle;
        }
    }

    private ImageView mIconView;
    private TextView mTitleView;
    private TextView mSubtitleView;
    private TextView mValuePill;
    private M3Switch mSwitch;
    private ImageView mTrailingIcon;
    private boolean mTrailingAccentTint;
    private OnStepListener mStepListener;
    private float[] mSegmentedRadii;
    private float mOuterRadiusPx;
    private float mInnerRadiusPx;
    private float mPillRadiusPx;
    private int mFocusStrokePx;
    private ThemeTokens mTokens;
    private boolean mVisualInitialized;
    private boolean mLastVisualFocused;
    private float[] mLastVisualRadii;

    private int mRestingFill;
    private int mFocusedFill;
    private int mPrimary;
    private int mOnSurface;
    private int mOnSurfaceVariant;
    private int mOnSecondaryContainer;
    private int mPrimaryContainer;
    private int mOnPrimaryContainer;
    private int mOutline;

    public M3QuickToggleRow(Context context) {
        this(context, (ThemeTokens) null);
    }

    public M3QuickToggleRow(Context context, @Nullable ThemeTokens tokens) {
        super(context);
        init(context, tokens);
    }

    public M3QuickToggleRow(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public M3QuickToggleRow(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context, null);
    }

    private void init(Context context, @Nullable ThemeTokens tokens) {
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setFocusable(true);
        setFocusableInTouchMode(true);
        setClickable(true);

        float density = context.getResources().getDisplayMetrics().density;
        setMinimumHeight(Math.round(58 * density));
        int padH = Math.round(16 * density);
        int padV = Math.round(10 * density);
        setPaddingRelative(padH, padV, padH, padV);

        mTokens = tokens != null ? tokens : ThemeTokens.resolve(context);
        applyTokens(mTokens);

        mIconView = new ImageView(context);
        int iconSize = Math.round(22 * density);
        LayoutParams iconLp = new LayoutParams(iconSize, iconSize);
        iconLp.setMarginEnd(Math.round(14 * density));
        mIconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        mIconView.setVisibility(GONE);
        addView(mIconView, iconLp);

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(VERTICAL);
        LayoutParams textColLp = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        textColLp.setMarginEnd(Math.round(12 * density));

        mTitleView = new TextView(context);
        mTitleView.setTypeface(TYPEFACE_MEDIUM);
        mTitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        mTitleView.setSingleLine(true);
        mTitleView.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(mTitleView);

        mSubtitleView = new TextView(context);
        mSubtitleView.setTypeface(TYPEFACE_REGULAR);
        mSubtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        mSubtitleView.setSingleLine(true);
        mSubtitleView.setEllipsize(TextUtils.TruncateAt.END);
        mSubtitleView.setVisibility(GONE);
        textCol.addView(mSubtitleView);

        addView(textCol, textColLp);

        mValuePill = new TextView(context);
        mValuePill.setTypeface(TYPEFACE_BOLD);
        mValuePill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        if (Build.VERSION.SDK_INT >= 21) {
            mValuePill.setLetterSpacing(0.04f);
        }
        mValuePill.setSingleLine(true);
        mValuePill.setEllipsize(TextUtils.TruncateAt.END);
        mValuePill.setMaxWidth(Math.round(180 * density));
        mValuePill.setPaddingRelative(Math.round(12 * density), Math.round(6 * density), Math.round(12 * density), Math.round(6 * density));
        mValuePill.setVisibility(GONE);
        addView(mValuePill);

        mTrailingIcon = new ImageView(context);
        int trailingSize = Math.round(20 * density);
        LayoutParams trailingLp = new LayoutParams(trailingSize, trailingSize);
        trailingLp.setMarginStart(Math.round(8 * density));
        mTrailingIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        mTrailingIcon.setVisibility(GONE);
        addView(mTrailingIcon, trailingLp);

        applyVisualState(false, false);

        setOnFocusChangeListener((v, hasFocus) -> {
            applyVisualState(hasFocus, true);
            M3Motion.animateFocusScale(this, hasFocus, M3Motion.FOCUS_SCALE_SUBTLE);
        });
        M3Motion.attachPressFeedback(this, M3Motion.FOCUS_SCALE_SUBTLE);
    }

    private void applyTokens(@NonNull ThemeTokens tokens) {
        mRestingFill = tokens.restingFill;
        mFocusedFill = tokens.focusedFill;
        mPrimary = tokens.primary;
        mOnSurface = tokens.onSurface;
        mOnSurfaceVariant = tokens.onSurfaceVariant;
        mOnSecondaryContainer = tokens.onSecondaryContainer;
        mPrimaryContainer = tokens.primaryContainer;
        mOnPrimaryContainer = tokens.onPrimaryContainer;
        mOutline = tokens.outline;
        mOuterRadiusPx = tokens.outerRadiusPx;
        mInnerRadiusPx = tokens.innerRadiusPx;
        mPillRadiusPx = tokens.pillRadiusPx;
        mFocusStrokePx = tokens.focusStrokePx;
    }

    public void setSegmentedPosition(boolean isFirst, boolean isLast) {
        mSegmentedRadii = mTokens != null
                ? mTokens.segmentedRadii(isFirst, isLast)
                : M3Motion.buildSegmentedRadii(mOuterRadiusPx, mInnerRadiusPx, isFirst, isLast);
        applyVisualState(hasFocus(), false);
    }

    public void setTitle(CharSequence title) {
        mTitleView.setText(title);
    }

    public void setSubtitle(@Nullable CharSequence subtitle) {
        if (TextUtils.isEmpty(subtitle)) {
            mSubtitleView.setVisibility(GONE);
        } else {
            mSubtitleView.setText(subtitle);
            mSubtitleView.setVisibility(VISIBLE);
        }
    }

    public void setIcon(@DrawableRes int resId) {
        if (resId != 0) {
            mIconView.setImageDrawable(ContextCompat.getDrawable(getContext(), resId));
            mIconView.setVisibility(VISIBLE);
            M3Motion.setImageTint(mIconView, hasFocus() ? mOnSecondaryContainer : mOnSurfaceVariant);
        } else {
            mIconView.setVisibility(GONE);
        }
    }

    private M3Switch ensureSwitch() {
        if (mSwitch == null) {
            mSwitch = new M3Switch(getContext());
            mSwitch.setDuplicateParentStateEnabled(true);
            int trailingIdx = indexOfChild(mTrailingIcon);
            addView(mSwitch, trailingIdx >= 0 ? trailingIdx : getChildCount());
        }
        return mSwitch;
    }

    public void bindSwitch(boolean checked, boolean animate) {
        mValuePill.setVisibility(GONE);
        mTrailingIcon.setVisibility(GONE);
        mTrailingIcon.setRotation(0f);
        M3Switch sw = ensureSwitch();
        sw.setVisibility(VISIBLE);
        sw.setChecked(checked, animate);
    }

    public void bindValuePill(CharSequence text) {
        if (mSwitch != null) {
            mSwitch.setVisibility(GONE);
        }
        mTrailingIcon.setVisibility(GONE);
        mTrailingIcon.setRotation(0f);
        boolean wasVisible = mValuePill.getVisibility() == VISIBLE;
        mValuePill.setVisibility(VISIBLE);
        if (wasVisible) {
            M3Motion.animateTextSwap(mValuePill, text);
        } else {
            mValuePill.setText(text);
        }
        updateValuePillStyle();
    }

    public void bindExpandableValuePill(CharSequence text, boolean expanded) {
        if (mSwitch != null) {
            mSwitch.setVisibility(GONE);
        }
        boolean wasVisible = mValuePill.getVisibility() == VISIBLE;
        mValuePill.setVisibility(VISIBLE);
        if (wasVisible) {
            M3Motion.animateTextSwap(mValuePill, text);
        } else {
            mValuePill.setText(text);
        }
        updateValuePillStyle();

        mTrailingAccentTint = false;
        mTrailingIcon.setImageDrawable(ContextCompat.getDrawable(getContext(), R.drawable.ic_m3_chevron_right));
        mTrailingIcon.setVisibility(VISIBLE);
        boolean isRtl = ViewCompat.getLayoutDirection(this) == ViewCompat.LAYOUT_DIRECTION_RTL;
        mTrailingIcon.setScaleX(isRtl ? -1f : 1f);
        M3Motion.setImageTint(mTrailingIcon, hasFocus() ? mOnSecondaryContainer : mOnSurfaceVariant);
        setExpandedIndicator(expanded, false);
    }

    public void setExpandedIndicator(boolean expanded, boolean animate) {
        boolean isRtl = ViewCompat.getLayoutDirection(this) == ViewCompat.LAYOUT_DIRECTION_RTL;
        float targetRotation = expanded ? (isRtl ? -90f : 90f) : 0f;
        mTrailingIcon.animate().cancel();
        if (animate && M3Motion.areAnimationsEnabled(getContext())) {
            mTrailingIcon.animate()
                    .rotation(targetRotation)
                    .setDuration(M3Motion.DURATION_FAST_MS)
                    .setInterpolator(M3Motion.fastEffects())
                    .start();
        } else {
            mTrailingIcon.setRotation(targetRotation);
        }
    }

    private void updateValuePillStyle() {
        Drawable bg = mValuePill.getBackground();
        if (bg instanceof GradientDrawable) {
            ((GradientDrawable) bg).setColor(mPrimaryContainer);
        } else {
            mValuePill.setBackground(ViewUtil.createRoundedDrawable(mPrimaryContainer, 0, 0, mPillRadiusPx));
        }
        mValuePill.setTextColor(mOnPrimaryContainer);
    }

    public void bindTrailingIcon(@DrawableRes int resId, boolean accentTint) {
        if (mSwitch != null) {
            mSwitch.setVisibility(GONE);
        }
        mValuePill.setVisibility(GONE);
        mTrailingIcon.setRotation(0f);
        mTrailingIcon.setScaleX(1f);
        mTrailingAccentTint = accentTint;
        if (resId != 0) {
            boolean wasHidden = mTrailingIcon.getVisibility() != VISIBLE;
            mTrailingIcon.setImageDrawable(ContextCompat.getDrawable(getContext(), resId));
            mTrailingIcon.setVisibility(VISIBLE);
            int restingColor = mTrailingAccentTint ? mPrimary : mOnSurfaceVariant;
            M3Motion.setImageTint(mTrailingIcon, hasFocus() ? mOnSecondaryContainer : restingColor);
            if (wasHidden) {
                M3Motion.animateIconReveal(mTrailingIcon);
            }
        } else {
            mTrailingIcon.setVisibility(GONE);
        }
    }

    public void setOnStepListener(@Nullable OnStepListener listener) {
        mStepListener = listener;
    }

    public void refreshThemeColors() {
        mTokens = ThemeTokens.resolve(getContext());
        applyTokens(mTokens);
        mVisualInitialized = false;
        if (mSwitch != null) {
            mSwitch.refreshThemeColors();
        }
        applyVisualState(hasFocus(), false);
        if (mValuePill.getVisibility() == VISIBLE) {
            updateValuePillStyle();
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (mStepListener != null) {
            boolean isRtl = ViewCompat.getLayoutDirection(this) == ViewCompat.LAYOUT_DIRECTION_RTL;
            int forwardKey = isRtl ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT;
            if (keyCode == forwardKey) {
                mStepListener.onStep(1);
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    private void applyVisualState(boolean focused, boolean animate) {
        if (!animate && mVisualInitialized && mLastVisualFocused == focused && mLastVisualRadii == mSegmentedRadii) {
            return;
        }
        mVisualInitialized = true;
        mLastVisualFocused = focused;
        mLastVisualRadii = mSegmentedRadii;

        if (!animate) {
            M3Motion.cancelFocusAnimations(this);
        }

        int fromBg = focused ? mRestingFill : mFocusedFill;
        int toBg = focused ? mFocusedFill : mRestingFill;
        int fromStroke = focused ? Color.TRANSPARENT : mOutline;
        int toStroke = focused ? mOutline : Color.TRANSPARENT;
        int fromStrokePx = focused ? 0 : mFocusStrokePx;
        int toStrokePx = focused ? mFocusStrokePx : 0;
        int fromTitle = focused ? mOnSurface : mOnSecondaryContainer;
        int toTitle = focused ? mOnSecondaryContainer : mOnSurface;
        int fromSub = focused ? mOnSurfaceVariant : ColorUtils.setAlphaComponent(mOnSecondaryContainer, 200);
        int toSub = focused ? ColorUtils.setAlphaComponent(mOnSecondaryContainer, 200) : mOnSurfaceVariant;

        M3Motion.applyCardFocusTransition(
                this,
                focused,
                fromBg,
                toBg,
                fromStroke,
                toStroke,
                fromStrokePx,
                toStrokePx,
                mOuterRadiusPx,
                mSegmentedRadii,
                (fraction, currentFill) -> {
                    mTitleView.setTextColor(fromTitle == toTitle ? toTitle : ColorUtils.blendARGB(fromTitle, toTitle, fraction));
                    mSubtitleView.setTextColor(fromSub == toSub ? toSub : ColorUtils.blendARGB(fromSub, toSub, fraction));
                    if (mIconView.getVisibility() == VISIBLE) {
                        int iconColor = mOnSurfaceVariant == mOnSecondaryContainer
                                ? mOnSecondaryContainer
                                : ColorUtils.blendARGB(mOnSurfaceVariant, mOnSecondaryContainer, focused ? fraction : 1f - fraction);
                        M3Motion.setImageTint(mIconView, iconColor);
                    }
                    if (mTrailingIcon.getVisibility() == VISIBLE) {
                        int restingColor = mTrailingAccentTint ? mPrimary : mOnSurfaceVariant;
                        int trailingColor = restingColor == mOnSecondaryContainer
                                ? mOnSecondaryContainer
                                : ColorUtils.blendARGB(restingColor, mOnSecondaryContainer, focused ? fraction : 1f - fraction);
                        M3Motion.setImageTint(mTrailingIcon, trailingColor);
                    }
                });
    }

    @Override
    protected void onDetachedFromWindow() {
        M3Motion.cancelFocusAnimations(this);
        super.onDetachedFromWindow();
    }
}
