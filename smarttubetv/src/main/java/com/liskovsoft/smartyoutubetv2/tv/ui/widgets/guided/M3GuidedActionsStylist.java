package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.guided;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build.VERSION;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.leanback.widget.GuidedAction;
import androidx.leanback.widget.GuidedActionAdapter;
import androidx.leanback.widget.GuidedActionsStylist;
import androidx.leanback.widget.VerticalGridView;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.util.M3Motion;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

/**
 * Material 3 Expressive GuidedActionsStylist for TV onboarding/sign-in action lists.
 * Uses segmented grouped corners, smooth M3 focus transitions, press feedback, and
 * emphasized focused typography while preserving Leanback click/focus/key listeners.
 */
public class M3GuidedActionsStylist extends GuidedActionsStylist {
    private static final Typeface TYPEFACE_BOLD = Typeface.create("sans-serif-medium", Typeface.BOLD);
    private static final Typeface TYPEFACE_MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private static final Typeface TYPEFACE_REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);

    private boolean mThemeResolved;
    private boolean mTvRedesign;
    private float mCornerRadius;
    private float mInnerCornerRadius;
    private float[] mRadiiSingle;
    private float[] mRadiiFirst;
    private float[] mRadiiMiddle;
    private float[] mRadiiLast;
    private int mFocusStrokePx;
    private int mDefaultBg;
    private int mFocusedBg;
    private int mOutline;
    private int mDefaultTitleColor;
    private int mFocusedTitleColor;
    private int mDefaultDescColor;
    private int mFocusedDescColor;
    private int mPadH;
    private int mPadV;

    private void ensureThemeTokens(Context context) {
        if (mThemeResolved || context == null) {
            return;
        }
        mTvRedesign = ViewUtil.isTvRedesignEnabled(context);
        float density = context.getResources().getDisplayMetrics().density;
        mCornerRadius = context.getResources().getDimension(R.dimen.m3_card_corner_radius);
        mInnerCornerRadius = context.getResources().getDimension(R.dimen.m3_segment_inner_corner_radius);
        mRadiiSingle = M3Motion.buildSegmentedRadii(mCornerRadius, mInnerCornerRadius, true, true);
        mRadiiFirst = M3Motion.buildSegmentedRadii(mCornerRadius, mInnerCornerRadius, true, false);
        mRadiiMiddle = M3Motion.buildSegmentedRadii(mCornerRadius, mInnerCornerRadius, false, false);
        mRadiiLast = M3Motion.buildSegmentedRadii(mCornerRadius, mInnerCornerRadius, false, true);
        mFocusStrokePx = ViewUtil.getTvFocusStrokePx(context);
        mDefaultBg = ViewUtil.getThemeColor(
                context, R.attr.m3SurfaceContainerHigh, R.color.m3_grey_surface_container_high);
        mFocusedBg = ViewUtil.getThemeColor(
                context, R.attr.m3PrimaryContainer, R.color.m3_grey_primary_container);
        mOutline = ViewUtil.getThemeColor(
                context, R.attr.m3Outline, R.color.m3_grey_outline);
        mDefaultTitleColor = ViewUtil.getThemeColor(
                context, R.attr.m3OnSurface, R.color.m3_on_surface);
        mFocusedTitleColor = ViewUtil.getThemeColor(
                context, R.attr.m3OnPrimaryContainer, R.color.m3_grey_on_primary_container);
        mDefaultDescColor = ViewUtil.getTvOnSurfaceVariantColor(context);
        mFocusedDescColor = ColorUtils.setAlphaComponent(mFocusedTitleColor, mTvRedesign ? 220 : 210);
        mPadH = Math.round((mTvRedesign ? 20 : 18) * density);
        mPadV = Math.round((mTvRedesign ? 16 : 14) * density);
        mThemeResolved = true;
    }

    private void initViewHolder(ViewHolder vh) {
        final View itemView = vh != null ? vh.itemView : null;
        if (itemView == null) {
            return;
        }
        Context context = itemView.getContext();
        ensureThemeTokens(context);
        if (VERSION.SDK_INT >= 23) {
            itemView.setForeground(null);
        }
        itemView.setPaddingRelative(mPadH, mPadV, mPadH, mPadV);
        M3Motion.attachPressFeedback(itemView, M3Motion.FOCUS_SCALE_SUBTLE);
        itemView.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                M3Motion.resetOnUnbind(v);
            }
        });
    }

    @Override
    public ViewHolder onCreateViewHolder(ViewGroup parent) {
        ViewHolder vh = super.onCreateViewHolder(parent);
        initViewHolder(vh);
        return vh;
    }

    @Override
    public ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        if (viewType == VIEW_TYPE_DEFAULT) {
            return onCreateViewHolder(parent);
        }
        ViewHolder vh = super.onCreateViewHolder(parent, viewType);
        initViewHolder(vh);
        return vh;
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container) {
        View mainView = super.onCreateView(inflater, container);
        VerticalGridView grid = getActionsGridView();
        if (grid != null) {
            Context context = grid.getContext();
            ensureThemeTokens(context);
            float density = context.getResources().getDisplayMetrics().density;
            int padH = Math.round((mTvRedesign ? 20 : 16) * density);
            int padV = Math.round((mTvRedesign ? 16 : 12) * density);
            grid.setPaddingRelative(padH, padV, padH, padV);
            grid.setClipToPadding(false);
            grid.setClipChildren(false);
            grid.setVerticalSpacing(Math.round((mTvRedesign ? 4 : 6) * density));
        }
        return mainView;
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder vh, GuidedAction action) {
        super.onBindViewHolder(vh, action);

        final View itemView = vh.itemView;
        if (itemView == null) {
            return;
        }
        ensureThemeTokens(itemView.getContext());

        boolean initiallyFocused = itemView.hasFocus();
        final TextView titleView = vh.getTitleView();
        final TextView descView = vh.getDescriptionView();
        if (titleView != null) {
            titleView.setAlpha(action.isEnabled() ? 1.0f : 0.45f);
            titleView.setTypeface(initiallyFocused ? TYPEFACE_BOLD : TYPEFACE_MEDIUM);
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        }
        if (descView != null) {
            descView.setAlpha(action.isEnabled() ? 1.0f : 0.45f);
            descView.setTypeface(TYPEFACE_REGULAR);
            descView.setTextSize(TypedValue.COMPLEX_UNIT_SP, mTvRedesign ? 14 : 13);
        }

        float[] radii = resolveSegmentedRadii(action);
        M3Motion.resetOnUnbind(itemView);
        applyActionColors(
                itemView,
                initiallyFocused,
                mDefaultBg,
                mFocusedBg,
                mOutline,
                mFocusStrokePx,
                mCornerRadius,
                radii,
                titleView,
                descView,
                mDefaultTitleColor,
                mFocusedTitleColor,
                mDefaultDescColor,
                mFocusedDescColor);
        float restScale = initiallyFocused ? M3Motion.FOCUS_SCALE_SUBTLE : 1.0f;
        itemView.setScaleX(restScale);
        itemView.setScaleY(restScale);
    }

    @Override
    public void onAnimateItemFocused(ViewHolder vh, boolean focused) {
        if (vh == null || vh.itemView == null) {
            return;
        }
        View itemView = vh.itemView;
        ensureThemeTokens(itemView.getContext());
        TextView titleView = vh.getTitleView();
        TextView descView = vh.getDescriptionView();
        if (titleView != null) {
            titleView.setTypeface(focused ? TYPEFACE_BOLD : TYPEFACE_MEDIUM);
        }
        applyActionColors(
                itemView,
                focused,
                mDefaultBg,
                mFocusedBg,
                mOutline,
                mFocusStrokePx,
                mCornerRadius,
                null,
                titleView,
                descView,
                mDefaultTitleColor,
                mFocusedTitleColor,
                mDefaultDescColor,
                mFocusedDescColor);
        M3Motion.animateFocusScale(itemView, focused, M3Motion.FOCUS_SCALE_SUBTLE);
    }

    @Override
    public void onAnimateItemPressed(ViewHolder vh, boolean pressed) {
        if (vh == null || vh.itemView == null) {
            return;
        }
        float restingScale = vh.itemView.hasFocus() ? M3Motion.FOCUS_SCALE_SUBTLE : 1.0f;
        M3Motion.animatePressScale(vh.itemView, pressed, restingScale);
    }

    @Override
    public void onAnimateItemPressedCancelled(ViewHolder vh) {
        if (vh == null || vh.itemView == null) {
            return;
        }
        float restingScale = vh.itemView.hasFocus() ? M3Motion.FOCUS_SCALE_SUBTLE : 1.0f;
        M3Motion.animatePressScale(vh.itemView, false, restingScale);
    }

    @Override
    public void onDestroyView() {
        VerticalGridView grid = getActionsGridView();
        if (grid != null) {
            for (int i = 0; i < grid.getChildCount(); i++) {
                M3Motion.resetOnUnbind(grid.getChildAt(i));
            }
        }
        super.onDestroyView();
    }

    private float[] resolveSegmentedRadii(GuidedAction action) {
        VerticalGridView grid = getActionsGridView();
        if (grid != null && grid.getAdapter() instanceof GuidedActionAdapter && action != null) {
            GuidedActionAdapter adapter = (GuidedActionAdapter) grid.getAdapter();
            int count = adapter.getCount();
            int pos = adapter.indexOf(action);
            if (pos >= 0 && count > 0) {
                boolean isFirst = pos == 0;
                boolean isLast = pos == count - 1;
                if (isFirst && isLast) {
                    return mRadiiSingle;
                }
                if (isFirst) {
                    return mRadiiFirst;
                }
                if (isLast) {
                    return mRadiiLast;
                }
                return mRadiiMiddle;
            }
        }
        return mRadiiSingle;
    }

    private static void applyActionColors(
            View itemView,
            boolean focused,
            int defaultBg,
            int focusedBg,
            int outline,
            int focusStrokePx,
            float cornerRadius,
            float[] radii,
            TextView titleView,
            TextView descView,
            int defaultTitleColor,
            int focusedTitleColor,
            int defaultDescColor,
            int focusedDescColor) {
        int fromBg = focused ? defaultBg : focusedBg;
        int toBg = focused ? focusedBg : defaultBg;
        int fromStroke = focused ? Color.TRANSPARENT : outline;
        int toStroke = focused ? outline : Color.TRANSPARENT;
        int fromStrokePx = focused ? 0 : focusStrokePx;
        int toStrokePx = focused ? focusStrokePx : 0;
        int fromTitle = focused ? defaultTitleColor : focusedTitleColor;
        int toTitle = focused ? focusedTitleColor : defaultTitleColor;
        int fromDesc = focused ? defaultDescColor : focusedDescColor;
        int toDesc = focused ? focusedDescColor : defaultDescColor;

        M3Motion.applyCardFocusTransition(
                itemView,
                focused,
                fromBg,
                toBg,
                fromStroke,
                toStroke,
                fromStrokePx,
                toStrokePx,
                cornerRadius,
                radii,
                (fraction, currentFill) -> {
                    if (titleView != null) {
                        titleView.setTextColor(ColorUtils.blendARGB(fromTitle, toTitle, fraction));
                    }
                    if (descView != null) {
                        descView.setTextColor(ColorUtils.blendARGB(fromDesc, toDesc, fraction));
                    }
                });
    }
}
