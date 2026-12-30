package com.liskovsoft.smartyoutubetv2.tv.presenter;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.widget.ImageViewCompat;
import androidx.leanback.widget.HeaderItem;
import androidx.leanback.widget.ListRow;
import androidx.leanback.widget.PageRow;
import androidx.leanback.widget.Presenter;
import androidx.leanback.widget.RowHeaderPresenter;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.SectionHeaderItem;
import com.liskovsoft.smartyoutubetv2.tv.util.M3Motion;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

public class IconHeaderItemPresenter extends RowHeaderPresenter {
    private static final String TAG = IconHeaderItemPresenter.class.getSimpleName();
    private static final Typeface TYPEFACE_NORMAL = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private static final Typeface TYPEFACE_BOLD = Typeface.create("sans-serif-medium", Typeface.BOLD);
    private final int mResId;
    private final String mIconUrl;
    private Drawable mDefaultIcon;
    private int mSecondaryContainerColor;
    private int mOnSecondaryContainerColor;
    private int mOnSurfaceVariantColor;
    private int mOutlineColor;
    private ColorStateList mInactiveIconTintList;
    private ColorStateList mActiveIconTintList;
    private float mPillCornerRadius;
    private int mFocusStrokeWidthPx;
    private boolean mTvRedesign;
    private boolean mThemeResolved;

    private static class IconHeaderViewHolder extends RowHeaderPresenter.ViewHolder {
        final ImageView iconView;
        final TextView label;
        int resId = -1;
        String iconUrl;
        boolean boldInitialized;
        boolean lastBold;
        boolean hasIconTint;
        int lastIconTint;

        IconHeaderViewHolder(View view) {
            super(view);
            iconView = view.findViewById(R.id.header_icon);
            label = view.findViewById(R.id.header_label);
        }
    }

    public IconHeaderItemPresenter() {
        this(-1, null);
    }

    public IconHeaderItemPresenter(int resId, String iconUrl) {
        mResId = resId;
        mIconUrl = iconUrl;
    }

    private void ensureThemeTokens(Context context) {
        if (mThemeResolved || context == null) {
            return;
        }
        mTvRedesign = ViewUtil.isTvRedesignEnabled(context);
        mSecondaryContainerColor = ViewUtil.getThemeColor(context, R.attr.m3SecondaryContainer, R.color.m3_grey_secondary_container);
        mOnSecondaryContainerColor = ViewUtil.getThemeColor(context, R.attr.m3OnSecondaryContainer, R.color.m3_grey_on_secondary_container);
        mOnSurfaceVariantColor = ViewUtil.getTvOnSurfaceVariantColor(context);
        mOutlineColor = ViewUtil.getThemeColor(context, R.attr.m3Outline, R.color.m3_grey_outline);
        mInactiveIconTintList = ColorStateList.valueOf(mOnSurfaceVariantColor);
        mActiveIconTintList = ColorStateList.valueOf(mOnSecondaryContainerColor);
        mPillCornerRadius = context.getResources().getDimension(R.dimen.m3_pill_corner_radius);
        mFocusStrokeWidthPx = mTvRedesign
                ? ViewUtil.getTvFocusStrokePx(context)
                : Math.max(1, Math.round(1.5f * context.getResources().getDisplayMetrics().density));
        mThemeResolved = true;
    }

    @Override
    public ViewHolder onCreateViewHolder(ViewGroup viewGroup) {
        Context context = viewGroup.getContext();
        ensureThemeTokens(context);
        LayoutInflater inflater = (LayoutInflater) context
                .getSystemService(Context.LAYOUT_INFLATER_SERVICE);
        if (mDefaultIcon == null) {
            mDefaultIcon = new ColorDrawable(Color.TRANSPARENT);
        }

        View view = inflater.inflate(R.layout.icon_header_item, viewGroup, false);
        view.setBackground(ViewUtil.createRoundedDrawable(Color.TRANSPARENT, Color.TRANSPARENT, 0, mPillCornerRadius));
        IconHeaderViewHolder holder = new IconHeaderViewHolder(view);
        if (mTvRedesign) {
            float density = context.getResources().getDisplayMetrics().density;
            view.setMinimumHeight(Math.round(48 * density));
            if (holder.iconView != null && holder.iconView.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                ((LinearLayout.LayoutParams) holder.iconView.getLayoutParams()).gravity = Gravity.CENTER_VERTICAL;
            }
            if (holder.label != null) {
                holder.label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
                holder.label.setIncludeFontPadding(false);
                if (holder.label.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                    ((LinearLayout.LayoutParams) holder.label.getLayoutParams()).gravity = Gravity.CENTER_VERTICAL;
                }
            }
        }

        applySelectLevel(holder);
        return holder;
    }

    @Override
    public void onBindViewHolder(Presenter.ViewHolder viewHolder, Object item) {
        HeaderItem headerItem;

        if (item instanceof PageRow) {
            headerItem = ((PageRow) item).getHeaderItem();
        } else if (item instanceof ListRow) {
            headerItem = ((ListRow) item).getHeaderItem();
        } else {
            headerItem = null;
        }

        int resId = mResId;
        String iconUrl = mIconUrl;
        if (headerItem instanceof SectionHeaderItem) {
            SectionHeaderItem sectionHeader = (SectionHeaderItem) headerItem;
            resId = sectionHeader.getResId();
            iconUrl = sectionHeader.getIconUrl();
        }

        View rootView = viewHolder.view;
        rootView.setFocusable(true);

        IconHeaderViewHolder vh = viewHolder instanceof IconHeaderViewHolder ? (IconHeaderViewHolder) viewHolder : null;
        if (vh != null) {
            vh.resId = resId;
            vh.iconUrl = iconUrl;
        }

        ImageView iconView = vh != null ? vh.iconView : rootView.findViewById(R.id.header_icon);
        if (iconView != null) {
            if (iconUrl != null) {
                ImageViewCompat.setImageTintList(iconView, null);
                iconView.clearColorFilter();
                if (vh != null) {
                    vh.hasIconTint = false;
                }
                if (!ViewUtil.isActivityDestroyed(rootView.getContext())) {
                    Glide.with(rootView.getContext())
                            .load(iconUrl)
                            .apply(ViewUtil.glideStaticOptions())
                            .circleCrop()
                            .error(mDefaultIcon)
                            .listener(mErrorListener)
                            .transition(ViewUtil.glideCrossFade(rootView.getContext()))
                            .into(iconView);
                }

                //ViewUtil.makeMonochrome(iconView);
            } else {
                Glide.with(rootView.getContext().getApplicationContext()).clear(iconView);
                Drawable icon = resId > 0 ? ContextCompat.getDrawable(rootView.getContext(), resId) : mDefaultIcon;
                iconView.setImageDrawable(icon);
            }
        }

        TextView label = vh != null ? vh.label : rootView.findViewById(R.id.header_label);
        if (label != null) {
            label.setText(headerItem != null ? headerItem.getName() : null);
        }

        if (viewHolder instanceof RowHeaderPresenter.ViewHolder) {
            applySelectLevel((RowHeaderPresenter.ViewHolder) viewHolder);
        }
    }

    @Override
    public void onUnbindViewHolder(Presenter.ViewHolder viewHolder) {
        if (viewHolder != null && viewHolder.view != null) {
            M3Motion.resetOnUnbind(viewHolder.view);
            IconHeaderViewHolder vh = viewHolder instanceof IconHeaderViewHolder ? (IconHeaderViewHolder) viewHolder : null;
            ImageView iconView = vh != null ? vh.iconView : viewHolder.view.findViewById(R.id.header_icon);
            if (vh != null) {
                vh.resId = -1;
                vh.iconUrl = null;
                vh.hasIconTint = false;
            }
            if (iconView != null) {
                Glide.with(viewHolder.view.getContext().getApplicationContext()).clear(iconView);
                iconView.setImageDrawable(null);
                ImageViewCompat.setImageTintList(iconView, null);
                iconView.clearColorFilter();
            }
        }
    }

    // TODO: This is a temporary fix. Remove me when leanback onCreateViewHolder no longer sets the
    // mUnselectAlpha, and also assumes the xml inflation will return a RowHeaderView.
    @Override
    protected void onSelectLevelChanged(RowHeaderPresenter.ViewHolder holder) {
        applySelectLevel(holder);
    }

    private void applySelectLevel(RowHeaderPresenter.ViewHolder holder) {
        if (holder == null || holder.view == null) {
            return;
        }
        ensureThemeTokens(holder.view.getContext());

        float level = Math.max(0f, Math.min(1f, holder.getSelectLevel()));
        holder.view.setAlpha(1.0f);

        Drawable bg = holder.view.getBackground();
        if (bg instanceof GradientDrawable) {
            GradientDrawable pill = (GradientDrawable) bg;
            int fillAlpha = Math.round(Color.alpha(mSecondaryContainerColor) * level);
            pill.setColor(ColorUtils.setAlphaComponent(mSecondaryContainerColor, fillAlpha));
            int strokeAlpha = Math.round(255 * level);
            pill.setStroke(strokeAlpha > 0 ? mFocusStrokeWidthPx : 0,
                    ColorUtils.setAlphaComponent(mOutlineColor, strokeAlpha));
        }

        IconHeaderViewHolder vh = holder instanceof IconHeaderViewHolder ? (IconHeaderViewHolder) holder : null;
        TextView label = vh != null ? vh.label : holder.view.findViewById(R.id.header_label);
        if (label != null) {
            label.setTextColor(ColorUtils.blendARGB(mOnSurfaceVariantColor, mOnSecondaryContainerColor, level));
            label.setAlpha(1.0f);
            boolean bold = level > 0.5f;
            if (vh == null || !vh.boldInitialized || vh.lastBold != bold) {
                label.setTypeface(bold ? TYPEFACE_BOLD : TYPEFACE_NORMAL);
                if (vh != null) {
                    vh.lastBold = bold;
                    vh.boldInitialized = true;
                }
            }
        }

        ImageView iconView = vh != null ? vh.iconView : holder.view.findViewById(R.id.header_icon);
        if (iconView != null) {
            iconView.setAlpha(1.0f);
            String boundIconUrl = vh != null ? vh.iconUrl : mIconUrl;
            int boundResId = vh != null ? vh.resId : mResId;
            if (boundIconUrl == null && boundResId > 0) {
                int iconTint = ColorUtils.blendARGB(mOnSurfaceVariantColor, mOnSecondaryContainerColor, level);
                if (vh == null || !vh.hasIconTint || vh.lastIconTint != iconTint) {
                    ColorStateList tintList = iconTint == mOnSecondaryContainerColor
                            ? mActiveIconTintList
                            : (iconTint == mOnSurfaceVariantColor ? mInactiveIconTintList : ColorStateList.valueOf(iconTint));
                    ImageViewCompat.setImageTintList(iconView, tintList);
                    if (vh != null) {
                        vh.lastIconTint = iconTint;
                        vh.hasIconTint = true;
                    }
                }
            } else if (vh == null || vh.hasIconTint) {
                ImageViewCompat.setImageTintList(iconView, null);
                if (vh != null) {
                    vh.hasIconTint = false;
                }
            }
        }
    }

    private final RequestListener<Drawable> mErrorListener = new RequestListener<Drawable>() {
        @Override
        public boolean onLoadFailed(@Nullable GlideException e, Object model, Target<Drawable> target, boolean isFirstResource) {
            Log.e(TAG, "Glide load failed: " + e);
            return false;
        }

        @Override
        public boolean onResourceReady(Drawable resource, Object model, Target<Drawable> target, DataSource dataSource, boolean isFirstResource) {
            return false;
        }
    };
}
