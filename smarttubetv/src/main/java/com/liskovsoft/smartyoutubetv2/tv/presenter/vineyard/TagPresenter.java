package com.liskovsoft.smartyoutubetv2.tv.presenter.vineyard;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.ViewGroup;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.ViewCompat;

import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.search.vineyard.Tag;
import com.liskovsoft.smartyoutubetv2.common.app.models.search.vineyard.User;
import com.liskovsoft.smartyoutubetv2.tv.presenter.base.LongClickPresenter;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.vineyard.TagCardView;
import com.liskovsoft.smartyoutubetv2.tv.util.M3Motion;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

public class TagPresenter extends LongClickPresenter {
    private boolean mThemeResolved;
    private boolean mTvRedesign;
    private int mDefaultBackgroundColor;
    private int mDefaultTextColor;
    private int mSelectedBackgroundColor;
    private int mSelectedTextColor;
    private int mOutlineColor;
    private int mHairlineColor;
    private float mPillRadius;
    private float mFocusedRadius;
    private int mFocusStrokePx;
    private int mHairlineStrokePx;

    @Override
    public ViewHolder onCreateViewHolder(ViewGroup parent) {
        Context context = parent.getContext();
        if (!mThemeResolved) {
            mThemeResolved = true;
            mTvRedesign = ViewUtil.isTvRedesignEnabled(context);

            mDefaultBackgroundColor =
                    ViewUtil.getThemeColor(context, R.attr.m3SurfaceContainerHigh, R.color.m3_grey_surface_container_high);
            mDefaultTextColor =
                    ViewUtil.getThemeColor(context, R.attr.m3OnSurface, R.color.m3_on_surface);
            mOutlineColor =
                    ViewUtil.getThemeColor(context, R.attr.m3Outline, R.color.m3_grey_outline);
            mHairlineColor =
                    ViewUtil.getThemeColor(context, R.attr.m3OutlineVariant, R.color.m3_grey_outline_variant);

            if (mTvRedesign) {
                float density = context.getResources().getDisplayMetrics().density;
                mSelectedBackgroundColor =
                        ViewUtil.getThemeColor(context, R.attr.m3SecondaryContainer, R.color.m3_grey_secondary_container);
                mSelectedTextColor =
                        ViewUtil.getThemeColor(context, R.attr.m3OnSecondaryContainer, R.color.m3_grey_on_secondary_container);
                mPillRadius = 22f * density;
                mFocusedRadius = context.getResources().getDimension(R.dimen.m3_card_small_corner_radius);
                mFocusStrokePx = ViewUtil.getTvFocusStrokePx(context);
                mHairlineStrokePx = context.getResources().getDimensionPixelSize(R.dimen.m3_hairline_stroke_width);
            } else {
                mSelectedBackgroundColor =
                        ViewUtil.getThemeColor(context, R.attr.m3PrimaryContainer, R.color.m3_grey_primary_container);
                mSelectedTextColor =
                        ViewUtil.getThemeColor(context, R.attr.m3OnPrimaryContainer, R.color.m3_on_surface);
                mPillRadius = context.getResources().getDimension(R.dimen.m3_pill_corner_radius);
                mFocusedRadius = mPillRadius;
                mFocusStrokePx = context.getResources().getDimensionPixelSize(R.dimen.m3_focus_stroke_width);
                mHairlineStrokePx = 0;
            }
        }

        TagCardView cardView = new TagCardView(context) {
            @Override
            public void setSelected(boolean selected) {
                if (selected != isSelected()) {
                    updateCardAppearance(this, selected, mTvRedesign);
                }
                super.setSelected(selected);
            }
        };

        cardView.setFocusable(true);
        cardView.setFocusableInTouchMode(true);
        if (!mTvRedesign) {
            ViewUtil.applyRoundedOutline(cardView, mPillRadius);
        }
        updateCardAppearance(cardView, false, false);
        M3Motion.attachPressFeedback(cardView, M3Motion.FOCUS_SCALE_SUBTLE);
        return new ViewHolder(cardView);
    }

    private void updateCardAppearance(TagCardView view, boolean selected, boolean animate) {
        if (mTvRedesign && !animate) {
            M3Motion.cancelFocusAnimations(view);
        }

        view.setTextEmphasized(selected);

        int fromBg = selected ? mDefaultBackgroundColor : mSelectedBackgroundColor;
        int toBg = selected ? mSelectedBackgroundColor : mDefaultBackgroundColor;
        int fromStroke = selected ? (mTvRedesign ? mHairlineColor : 0) : mOutlineColor;
        int toStroke = selected ? mOutlineColor : (mTvRedesign ? mHairlineColor : 0);
        int fromStrokePx = selected ? mHairlineStrokePx : mFocusStrokePx;
        int toStrokePx = selected ? mFocusStrokePx : mHairlineStrokePx;
        int fromText = selected ? mDefaultTextColor : mSelectedTextColor;
        int toText = selected ? mSelectedTextColor : mDefaultTextColor;

        float targetRadius = selected ? mFocusedRadius : mPillRadius;
        boolean canMorph = mTvRedesign && animate && view.getBackground() instanceof GradientDrawable
                && ViewCompat.isAttachedToWindow(view);
        if (canMorph) {
            float fromRadius = selected ? mPillRadius : mFocusedRadius;
            M3Motion.animateCornerMorph(view, (GradientDrawable) view.getBackground(), fromRadius, targetRadius);
        }

        M3Motion.applyCardFocusTransition(
                view,
                selected,
                fromBg,
                toBg,
                fromStroke,
                toStroke,
                fromStrokePx,
                toStrokePx,
                canMorph ? -1f : (mTvRedesign ? targetRadius : mPillRadius),
                (fraction, currentFill) -> view.setTextColor(ColorUtils.blendARGB(fromText, toText, fraction)));
    }

    @Override
    public void onBindViewHolder(ViewHolder viewHolder, Object item) {
        super.onBindViewHolder(viewHolder, item);

        if (item instanceof Tag) {
            Tag post = (Tag) item;
            TagCardView cardView = (TagCardView) viewHolder.view;

            if (post.tag != null) {
                cardView.setCardText(post.tag);
                cardView.clearCardIcon();
            }
        } else if (item instanceof User) {
            User post = (User) item;
            TagCardView cardView = (TagCardView) viewHolder.view;

            if (post.username != null) {
                cardView.setCardText(post.username);
                cardView.setCardIcon(R.drawable.ic_user);
            }
        }
    }

    @Override
    public void onUnbindViewHolder(ViewHolder viewHolder) {
        super.onUnbindViewHolder(viewHolder);
        if (viewHolder.view instanceof TagCardView) {
            ((TagCardView) viewHolder.view).clearCardIcon();
        }
        M3Motion.resetOnUnbind(viewHolder.view);
    }

}