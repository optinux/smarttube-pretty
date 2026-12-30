package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.m3e;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.util.M3Motion;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * Material 3 Expressive horizontal filter / quick-jump chip strip optimized for TV D-pad navigation.
 * Supports optional color-dot indicators and shape-morphing active chips.
 */
public class M3ChipBarView extends HorizontalScrollView {
    public static final class ChipItem {
        public final int id;
        public final CharSequence label;
        public final int dotColor;
        public final boolean hasDot;

        public ChipItem(int id, CharSequence label) {
            this(id, label, 0, false);
        }

        public ChipItem(int id, CharSequence label, int dotColor) {
            this(id, label, dotColor, true);
        }

        private ChipItem(int id, CharSequence label, int dotColor, boolean hasDot) {
            this.id = id;
            this.label = label;
            this.dotColor = dotColor;
            this.hasDot = hasDot;
        }
    }

    public interface OnChipSelectedListener {
        void onChipSelected(int index, ChipItem item);
    }

    private static final Typeface TYPEFACE_MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private static final Typeface TYPEFACE_BOLD = Typeface.create("sans-serif-medium", Typeface.BOLD);

    private LinearLayout mContainer;
    private final List<ChipItem> mItems = new ArrayList<>();
    private final List<LinearLayout> mChipViews = new ArrayList<>();
    private final List<TextView> mChipLabels = new ArrayList<>();
    private final List<Boolean> mChipSelectedStates = new ArrayList<>();
    private int mSelectedIndex = 0;
    private OnChipSelectedListener mListener;

    private boolean mTvRedesign;
    private float mDensity;

    private int mSurfaceHigh;
    private int mPrimaryContainer;
    private int mSecondaryContainer;
    private int mOnPrimaryContainer;
    private int mOnSecondaryContainer;
    private int mOnSurfaceVariant;
    private int mOutline;
    private int mOutlineVariant;
    private float mPillRadiusPx;
    private float mSelectedRadiusPx;
    private int mChipMinHeightPx;
    private int mFocusStrokePx;
    private int mHairlineStrokePx;

    public M3ChipBarView(Context context) {
        this(context, null);
    }

    public M3ChipBarView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public M3ChipBarView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        setHorizontalScrollBarEnabled(false);
        setClipToPadding(false);
        setClipChildren(false);
        setFocusable(false);

        mContainer = new LinearLayout(context);
        mContainer.setOrientation(LinearLayout.HORIZONTAL);
        mContainer.setGravity(Gravity.CENTER_VERTICAL);
        mContainer.setClipToPadding(false);
        mContainer.setClipChildren(false);
        addView(mContainer, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));

        mTvRedesign = ViewUtil.isTvRedesignEnabled(context);
        mDensity = context.getResources().getDisplayMetrics().density;

        resolveThemeColors();
    }

    public void setOnChipSelectedListener(@Nullable OnChipSelectedListener listener) {
        mListener = listener;
    }

    public void setChips(List<ChipItem> items, int selectedIndex) {
        int newCount = items != null ? items.size() : 0;
        int clampedSelected = Math.max(0, Math.min(selectedIndex, Math.max(0, newCount - 1)));
        if (mChipViews.size() == mItems.size() && areChipItemsEqual(mItems, items)) {
            if (clampedSelected != mSelectedIndex) {
                setSelectedIndex(clampedSelected);
            }
            return;
        }
        mItems.clear();
        if (items != null) {
            mItems.addAll(items);
        }
        mSelectedIndex = clampedSelected;
        rebuildChips();
    }

    private static boolean areChipItemsEqual(List<ChipItem> existing, @Nullable List<ChipItem> incoming) {
        int incomingSize = incoming != null ? incoming.size() : 0;
        if (existing.size() != incomingSize) {
            return false;
        }
        for (int i = 0; i < incomingSize; i++) {
            ChipItem a = existing.get(i);
            ChipItem b = incoming.get(i);
            if (a.id != b.id
                    || a.hasDot != b.hasDot
                    || a.dotColor != b.dotColor
                    || !TextUtils.equals(a.label, b.label)) {
                return false;
            }
        }
        return true;
    }

    public void setSelectedIndex(int selectedIndex) {
        if (selectedIndex < 0 || selectedIndex >= mChipViews.size() || selectedIndex == mSelectedIndex) {
            return;
        }
        int prev = mSelectedIndex;
        mSelectedIndex = selectedIndex;
        updateChipVisual(prev, mChipViews.get(prev).hasFocus(), true);
        updateChipVisual(mSelectedIndex, mChipViews.get(mSelectedIndex).hasFocus(), true);
    }

    public int getSelectedIndex() {
        return mSelectedIndex;
    }

    public void refreshThemeColors() {
        if (!resolveThemeColors()) {
            return;
        }
        for (int i = 0; i < mChipViews.size(); i++) {
            updateChipVisual(i, mChipViews.get(i).hasFocus(), false);
        }
    }

    private boolean resolveThemeColors() {
        Context ctx = getContext();
        boolean tvRedesign = ViewUtil.isTvRedesignEnabled(ctx);
        float density = ctx.getResources().getDisplayMetrics().density;
        int surfaceHigh = ViewUtil.getThemeColor(ctx, R.attr.m3SurfaceContainerHigh, R.color.m3_grey_surface_container_high);
        int primaryContainer = ViewUtil.getThemeColor(ctx, R.attr.m3PrimaryContainer, R.color.m3_grey_primary_container);
        int secondaryContainer = ViewUtil.getThemeColor(ctx, R.attr.m3SecondaryContainer, R.color.m3_grey_secondary_container);
        int onPrimaryContainer = ViewUtil.getThemeColor(ctx, R.attr.m3OnPrimaryContainer, R.color.m3_grey_on_primary_container);
        int onSecondaryContainer = ViewUtil.getThemeColor(ctx, R.attr.m3OnSecondaryContainer, R.color.m3_grey_on_secondary_container);
        int onSurfaceVariant = ViewUtil.getTvOnSurfaceVariantColor(ctx);
        int outline = ViewUtil.getThemeColor(ctx, R.attr.m3Outline, R.color.m3_grey_outline);
        int outlineVariant = ViewUtil.getThemeColor(ctx, R.attr.m3OutlineVariant, R.color.m3_grey_outline_variant);
        float pillRadiusPx = ctx.getResources().getDimension(R.dimen.m3_pill_corner_radius);
        float selectedRadiusPx = 12f * density;
        int focusStrokePx = ViewUtil.getTvFocusStrokePx(ctx);
        int hairlineStrokePx = ctx.getResources().getDimensionPixelSize(R.dimen.m3_hairline_stroke_width);

        boolean changed = mTvRedesign != tvRedesign
                || mSurfaceHigh != surfaceHigh
                || mPrimaryContainer != primaryContainer
                || mSecondaryContainer != secondaryContainer
                || mOnPrimaryContainer != onPrimaryContainer
                || mOnSecondaryContainer != onSecondaryContainer
                || mOnSurfaceVariant != onSurfaceVariant
                || mOutline != outline
                || mOutlineVariant != outlineVariant
                || mPillRadiusPx != pillRadiusPx
                || mSelectedRadiusPx != selectedRadiusPx
                || mFocusStrokePx != focusStrokePx
                || mHairlineStrokePx != hairlineStrokePx;

        mTvRedesign = tvRedesign;
        mSurfaceHigh = surfaceHigh;
        mPrimaryContainer = primaryContainer;
        mSecondaryContainer = secondaryContainer;
        mOnPrimaryContainer = onPrimaryContainer;
        mOnSecondaryContainer = onSecondaryContainer;
        mOnSurfaceVariant = onSurfaceVariant;
        mOutline = outline;
        mOutlineVariant = outlineVariant;
        mPillRadiusPx = pillRadiusPx;
        mSelectedRadiusPx = selectedRadiusPx;
        mFocusStrokePx = focusStrokePx;
        mHairlineStrokePx = hairlineStrokePx;
        return changed;
    }

    private void rebuildChips() {
        cancelAllChipAnimations();
        mContainer.removeAllViews();
        mChipViews.clear();
        mChipLabels.clear();
        mChipSelectedStates.clear();
        Context ctx = getContext();
        float density = mDensity;
        int gap = Math.round(10 * density);
        int padH = Math.round(14 * density);
        int padV = Math.round(8 * density);
        int dotSize = Math.round(12 * density);
        mChipMinHeightPx = Math.round((mTvRedesign ? 44 : 36) * density);

        for (int i = 0; i < mItems.size(); i++) {
            final int index = i;
            final ChipItem item = mItems.get(i);

            LinearLayout chip = new LinearLayout(ctx);
            chip.setOrientation(LinearLayout.HORIZONTAL);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setFocusable(true);
            chip.setFocusableInTouchMode(true);
            chip.setClickable(true);
            chip.setMinimumHeight(mChipMinHeightPx);
            chip.setPaddingRelative(padH, padV, padH, padV);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            if (i < mItems.size() - 1) {
                lp.setMarginEnd(gap);
            }

            if (item.hasDot) {
                View dot = new View(ctx);
                GradientDrawable dotDrawable = new GradientDrawable();
                dotDrawable.setShape(GradientDrawable.OVAL);
                dotDrawable.setColor(item.dotColor);
                dotDrawable.setStroke(Math.max(1, Math.round(1 * density)), ColorUtils.setAlphaComponent(Color.WHITE, 120));
                dot.setBackground(dotDrawable);
                LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dotSize, dotSize);
                dotLp.setMarginEnd(Math.round(8 * density));
                chip.addView(dot, dotLp);
            }

            TextView label = new TextView(ctx);
            label.setText(item.label);
            label.setTypeface(TYPEFACE_MEDIUM);
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, mTvRedesign ? 14 : 13);
            if (Build.VERSION.SDK_INT >= 21) {
                label.setLetterSpacing(0.007f);
            }
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setIncludeFontPadding(false);
            chip.addView(label, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));

            chip.setOnFocusChangeListener((v, hasFocus) -> {
                updateChipVisual(index, hasFocus, true);
                M3Motion.animateFocusScale(chip, hasFocus, M3Motion.FOCUS_SCALE_DEFAULT);
                if (hasFocus) {
                    smoothEnsureVisible(chip);
                }
            });
            M3Motion.attachPressFeedback(chip, M3Motion.FOCUS_SCALE_DEFAULT);

            chip.setOnClickListener(v -> {
                setSelectedIndex(index);
                if (mListener != null) {
                    mListener.onChipSelected(index, item);
                }
            });

            mChipViews.add(chip);
            mChipLabels.add(label);
            mChipSelectedStates.add(null);
            mContainer.addView(chip, lp);
            updateChipVisual(index, false, false);
        }
    }

    private void cancelAllChipAnimations() {
        for (int i = 0; i < mChipViews.size(); i++) {
            M3Motion.cancelFocusAnimations(mChipViews.get(i));
        }
    }

    private void smoothEnsureVisible(View child) {
        int left = child.getLeft() - getPaddingLeft();
        int right = child.getRight() + getPaddingRight();
        int scrollX = getScrollX();
        int width = getWidth();
        if (width <= 0) {
            return;
        }
        int scrollMargin = Math.round(24f * mDensity);
        if (left < scrollX) {
            int targetX = Math.max(0, left - scrollMargin);
            if (M3Motion.areAnimationsEnabled(getContext())) {
                smoothScrollTo(targetX, 0);
            } else {
                scrollTo(targetX, 0);
            }
        } else if (right > scrollX + width) {
            int targetX = right - width + scrollMargin;
            if (M3Motion.areAnimationsEnabled(getContext())) {
                smoothScrollTo(targetX, 0);
            } else {
                scrollTo(targetX, 0);
            }
        }
    }

    private void updateChipVisual(int index, boolean focused, boolean animate) {
        if (index < 0 || index >= mChipViews.size()) {
            return;
        }
        LinearLayout chip = mChipViews.get(index);
        boolean selected = index == mSelectedIndex;
        Boolean prevFocused = (Boolean) chip.getTag(R.id.m3_focus_state_tag);
        Boolean prevSelected = index < mChipSelectedStates.size() ? mChipSelectedStates.get(index) : null;
        boolean focusChanged = prevFocused != null && prevFocused != focused;
        boolean selectionChanged = prevSelected != null && prevSelected != selected;

        if (animate && !focusChanged && !selectionChanged && chip.getBackground() != null) {
            return;
        }

        if (index < mChipSelectedStates.size()) {
            mChipSelectedStates.set(index, selected);
        }
        if (!animate) {
            M3Motion.cancelFocusAnimations(chip);
        }

        int restingFill = selected ? mPrimaryContainer : ColorUtils.setAlphaComponent(mSurfaceHigh, 200);
        int focusedFill = selected ? mPrimaryContainer : mSecondaryContainer;
        int restingText = selected ? mOnPrimaryContainer : mOnSurfaceVariant;
        int focusedText = selected ? mOnPrimaryContainer : mOnSecondaryContainer;
        int restingStroke = selected ? Color.TRANSPARENT : mOutlineVariant;
        int focusedStroke = mOutline;

        int fromFill;
        int fromStroke;
        int fromStrokePx;
        int fromText;
        if (animate && selectionChanged && !focusChanged) {
            boolean wasSelected = prevSelected;
            fromFill = focused
                    ? (wasSelected ? mPrimaryContainer : mSecondaryContainer)
                    : (wasSelected ? mPrimaryContainer : ColorUtils.setAlphaComponent(mSurfaceHigh, 200));
            fromStroke = focused ? mOutline : (wasSelected ? Color.TRANSPARENT : mOutlineVariant);
            fromStrokePx = focused ? mFocusStrokePx : (wasSelected ? 0 : mHairlineStrokePx);
            fromText = focused
                    ? (wasSelected ? mOnPrimaryContainer : mOnSecondaryContainer)
                    : (wasSelected ? mOnPrimaryContainer : mOnSurfaceVariant);
            // Selection changed while focus state stayed the same; nudge tag so color transition animates
            chip.setTag(R.id.m3_focus_state_tag, !focused);
        } else {
            fromFill = focused ? restingFill : focusedFill;
            fromStroke = focused ? restingStroke : focusedStroke;
            fromStrokePx = focused ? (selected ? 0 : mHairlineStrokePx) : mFocusStrokePx;
            fromText = focused ? restingText : focusedText;
        }

        int toFill = focused ? focusedFill : restingFill;
        int toStroke = focused ? focusedStroke : restingStroke;
        int toStrokePx = focused ? mFocusStrokePx : (selected ? 0 : mHairlineStrokePx);
        int toText = focused ? focusedText : restingText;
        float effectivePillRadius = Math.min(
                mPillRadiusPx,
                (chip.getHeight() > 0 ? chip.getHeight() : mChipMinHeightPx) / 2f);
        float restingRadius = chip.getHeight() > 0 ? effectivePillRadius : mPillRadiusPx;
        boolean isMorphed = selected || focused;
        boolean wasMorphed = Boolean.TRUE.equals(prevSelected) || Boolean.TRUE.equals(prevFocused);
        boolean morphChanged = (prevSelected != null || prevFocused != null) && (isMorphed != wasMorphed);
        boolean canMorph = animate && morphChanged && chip.getBackground() instanceof GradientDrawable;
        float radius = isMorphed ? mSelectedRadiusPx : (canMorph ? effectivePillRadius : restingRadius);

        TextView label = index < mChipLabels.size() ? mChipLabels.get(index) : null;
        if (label != null) {
            Typeface targetTypeface = isMorphed ? TYPEFACE_BOLD : TYPEFACE_MEDIUM;
            if (label.getTypeface() != targetTypeface) {
                label.setTypeface(targetTypeface);
            }
        }

        if (canMorph) {
            float prevRadius = wasMorphed ? mSelectedRadiusPx : effectivePillRadius;
            M3Motion.animateCornerMorph(chip, (GradientDrawable) chip.getBackground(), prevRadius, radius);
        }

        boolean preserveAnimatedRadius = canMorph || (animate && chip.getTag(R.id.m3_corner_morph_animator) != null);
        M3Motion.applyCardFocusTransition(
                chip,
                focused,
                fromFill,
                toFill,
                fromStroke,
                toStroke,
                fromStrokePx,
                toStrokePx,
                preserveAnimatedRadius ? -1f : radius,
                (fraction, currentFill) -> {
                    if (label != null) {
                        label.setTextColor(ColorUtils.blendARGB(fromText, toText, fraction));
                    }
                });
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelAllChipAnimations();
        super.onDetachedFromWindow();
    }

    @Nullable
    public View getFirstChipView() {
        return mChipViews.isEmpty() ? null : mChipViews.get(0);
    }

    @Nullable
    public View getSelectedChipView() {
        if (mSelectedIndex >= 0 && mSelectedIndex < mChipViews.size()) {
            return mChipViews.get(mSelectedIndex);
        }
        return getFirstChipView();
    }
}
