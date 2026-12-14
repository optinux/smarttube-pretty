package com.liskovsoft.smartyoutubetv2.tv.presenter;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.util.Pair;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;
import androidx.leanback.widget.Presenter;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.presenter.base.LongClickPresenter;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.video.GridFragmentHelper;
import com.liskovsoft.smartyoutubetv2.tv.util.M3Motion;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

public class ChannelCardPresenter extends LongClickPresenter {
    private static final String TAG = ChannelCardPresenter.class.getSimpleName();
    private static final Typeface TYPEFACE_MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private static final Typeface TYPEFACE_BOLD = Typeface.create("sans-serif-medium", Typeface.BOLD);
    private int mDefaultBackgroundColor;
    private int mDefaultTextColor;
    private int mSelectedBackgroundColor;
    private int mSelectedTextColor;
    private int mNewContentBackgroundColor;
    private int mNewContentTextColor;
    private int mPrimaryColor;
    private int mOutlineColor;
    private int mHairlineColor;
    private float mCornerRadius;
    private int mFocusStrokePx;
    private int mAvatarSizePx;
    private int mWidth;
    private int mHeight;
    private boolean mTvRedesign;
    private boolean mThemeResolved;
    private float mDensity;
    private int mCardHeight;
    private boolean mAutoScrollEnabled;
    private float mTextScrollSpeed;

    private static class ChannelViewHolder extends Presenter.ViewHolder {
        final View wrapper;
        final ImageView imageView;
        final View newDot;
        final TextView textView;
        int boundWidth = -1;

        ChannelViewHolder(View view) {
            super(view);
            wrapper = view.findViewById(R.id.channel_card_wrapper);
            imageView = view.findViewById(R.id.channel_image);
            newDot = view.findViewById(R.id.channel_new_indicator);
            textView = view.findViewById(R.id.channel_title);
        }
    }

    @Override
    public ViewHolder onCreateViewHolder(ViewGroup parent) {
        Context context = parent.getContext();
        if (!mThemeResolved) {
            mThemeResolved = true;
            mTvRedesign = ViewUtil.isTvRedesignEnabled(context);

            mDefaultBackgroundColor =
                    ViewUtil.getThemeColor(context, R.attr.m3SurfaceContainer, R.color.m3_grey_surface_container);
            mSelectedBackgroundColor =
                    ViewUtil.getThemeColor(context, R.attr.m3SecondaryContainer, R.color.m3_grey_secondary_container);
            mNewContentBackgroundColor =
                    ViewUtil.getThemeColor(context, R.attr.m3PrimaryContainer, R.color.m3_grey_primary_container);
            mDefaultTextColor =
                    ViewUtil.getThemeColor(context, R.attr.m3OnSurface, R.color.m3_on_surface);
            mSelectedTextColor =
                    ViewUtil.getThemeColor(context, R.attr.m3OnSecondaryContainer, R.color.m3_on_surface);
            mNewContentTextColor =
                    ViewUtil.getThemeColor(context, R.attr.m3OnPrimaryContainer, R.color.m3_on_surface);
            mPrimaryColor =
                    ViewUtil.getThemeColor(context, R.attr.m3Primary, R.color.m3_grey_primary);
            mOutlineColor =
                    ViewUtil.getThemeColor(context, R.attr.m3Outline, R.color.m3_grey_outline);
            mHairlineColor =
                    ViewUtil.getThemeColor(context, R.attr.m3OutlineVariant, R.color.m3_grey_outline_variant);

            mCornerRadius = context.getResources().getDimension(R.dimen.m3_pill_corner_radius);
            mFocusStrokePx = ViewUtil.getTvFocusStrokePx(context);
            mDensity = context.getResources().getDisplayMetrics().density;
            mAvatarSizePx = Math.round((mTvRedesign ? 32 : 28) * mDensity);
            if (mTvRedesign) {
                mCardHeight = context.getResources().getDimensionPixelSize(R.dimen.tv_channel_card_height);
            }
            mAutoScrollEnabled = isCardTextAutoScrollEnabled(context);
            if (mAutoScrollEnabled) {
                mTextScrollSpeed = getCardTextScrollSpeed(context);
            }

            updateDimensions(context);
        }

        @SuppressLint("InflateParams")
        FrameLayout container = (FrameLayout) LayoutInflater.from(context).inflate(R.layout.channel_card, null);
        ViewUtil.applyRoundedOutline(container, mCornerRadius);

        ChannelViewHolder holder = new ChannelViewHolder(container);
        float density = mDensity;

        if (mTvRedesign) {
            if (holder.wrapper != null) {
                int padStart = Math.round(8 * density);
                int padEnd = Math.round(14 * density);
                int padV = Math.round(6 * density);
                holder.wrapper.setPaddingRelative(padStart, padV, padEnd, padV);
                holder.wrapper.setMinimumHeight(mCardHeight);
                ViewGroup.LayoutParams wrapperLp = holder.wrapper.getLayoutParams();
                if (wrapperLp != null) {
                    wrapperLp.height = mCardHeight;
                    holder.wrapper.setLayoutParams(wrapperLp);
                }
            }
        }

        if (mTvRedesign && holder.imageView != null) {
            ViewGroup.LayoutParams imgLp = holder.imageView.getLayoutParams();
            if (imgLp != null) {
                imgLp.width = mAvatarSizePx;
                imgLp.height = mAvatarSizePx;
                holder.imageView.setLayoutParams(imgLp);
            }
        }
        ViewUtil.applyRoundedOutline(holder.imageView, mCornerRadius);

        if (holder.newDot != null) {
            holder.newDot.setBackground(ViewUtil.createRoundedDrawable(mPrimaryColor, 0, 0, mCornerRadius));
        }

        if (mTvRedesign && holder.textView != null) {
            holder.textView.setIncludeFontPadding(false);
        }
        M3Motion.attachPressFeedback(container, M3Motion.FOCUS_SCALE_SUBTLE);

        boolean autoScrollEnabled = mAutoScrollEnabled;
        if (autoScrollEnabled) {
            ViewUtil.setTextScrollSpeed(holder.textView, mTextScrollSpeed);
        }

        container.setOnFocusChangeListener((v, hasFocus) -> {
            boolean hasNew = holder.textView.getTag(R.id.channel_new_content) != null;
            updateCardStyle(container, holder.textView, hasFocus, hasNew, true);

            if (!autoScrollEnabled) {
                return;
            }

            if (hasFocus) {
                ViewUtil.enableMarquee(holder.textView);
            } else {
                ViewUtil.disableMarquee(holder.textView);
            }
        });

        return holder;
    }

    private void updateCardStyle(FrameLayout container, TextView textView, boolean hasFocus, boolean hasNew, boolean allowAnimation) {
        if (!allowAnimation) {
            M3Motion.cancelFocusAnimations(container);
        }
        int unfocusedBg = hasNew ? mNewContentBackgroundColor : mDefaultBackgroundColor;
        int unfocusedText = hasNew ? mNewContentTextColor : mDefaultTextColor;
        int unfocusedStrokeColor = hasNew ? mPrimaryColor : mHairlineColor;

        Typeface targetTypeface = (hasFocus || hasNew) ? TYPEFACE_BOLD : TYPEFACE_MEDIUM;
        if (textView.getTypeface() != targetTypeface) {
            textView.setTypeface(targetTypeface);
        }

        int fromBg = hasFocus ? unfocusedBg : mSelectedBackgroundColor;
        int toBg = hasFocus ? mSelectedBackgroundColor : unfocusedBg;
        int fromStroke = hasFocus ? unfocusedStrokeColor : mOutlineColor;
        int toStroke = hasFocus ? mOutlineColor : unfocusedStrokeColor;
        int fromStrokePx = hasFocus ? 0 : mFocusStrokePx;
        int toStrokePx = hasFocus ? mFocusStrokePx : 0;
        int fromText = hasFocus ? unfocusedText : mSelectedTextColor;
        int toText = hasFocus ? mSelectedTextColor : unfocusedText;

        M3Motion.applyCardFocusTransition(
                container,
                hasFocus,
                fromBg,
                toBg,
                fromStroke,
                toStroke,
                fromStrokePx,
                toStrokePx,
                mCornerRadius,
                (fraction, currentFill) -> textView.setTextColor(ColorUtils.blendARGB(fromText, toText, fraction)));
    }

    @Override
    public void onBindViewHolder(ViewHolder viewHolder, Object item) {
        super.onBindViewHolder(viewHolder, item);

        Context context = viewHolder.view.getContext();
        Video video = (Video) item;
        ChannelViewHolder vh = (ChannelViewHolder) viewHolder;

        if (vh.boundWidth != mWidth) {
            ViewUtil.setDimensions(vh.wrapper, mWidth, -1); // don't do auto height
            vh.boundWidth = mWidth;
        }

        vh.textView.setText(video.getTitle());

        // We should setup props each time because object may be reused by the underlying RecyclerView
        vh.textView.setTag(R.id.channel_new_content, video.hasNewContent ? true : null);
        updateCardStyle((FrameLayout) viewHolder.view, vh.textView, viewHolder.view.hasFocus(), video.hasNewContent, false);

        if (vh.newDot != null) {
            vh.newDot.setVisibility(video.hasNewContent ? View.VISIBLE : View.GONE);
        }

        vh.imageView.setVisibility(View.VISIBLE);

        if (context instanceof Activity && ((Activity) context).isDestroyed()) {
            // Glide.with(context): IllegalArgumentException: You cannot start a load for a destroyed activity
            return;
        }

        Glide.with(context)
                .load(video.cardImageUrl)
                .apply(ViewUtil.glideStaticOptions())
                .override(mAvatarSizePx, mAvatarSizePx)
                .listener(mErrorListener)
                .transition(ViewUtil.glideCrossFade(context))
                //.error(R.drawable.card_placeholder) // R.color.lb_grey
                .into(vh.imageView);
    }

    @Override
    public void onUnbindViewHolder(ViewHolder viewHolder) {
        super.onUnbindViewHolder(viewHolder);
        M3Motion.resetOnUnbind(viewHolder.view);
        // Remove references to images so that the garbage collector can free up memory.
        ChannelViewHolder vh = (ChannelViewHolder) viewHolder;
        vh.imageView.setImageDrawable(null);
        Glide.with(viewHolder.view.getContext().getApplicationContext()).clear(vh.imageView);
    }

    private void updateDimensions(Context context) {
        Pair<Integer, Integer> dimens = getCardDimensPx(context);

        mWidth = dimens.first;
        mHeight = dimens.second;
    }

    protected Pair<Integer, Integer> getCardDimensPx(Context context) {
        return GridFragmentHelper.getCardDimensPx(
                context, R.dimen.channel_card_width,
                mTvRedesign ? R.dimen.tv_channel_card_height : R.dimen.channel_card_height,
                MainUIData.instance(context).getVideoGridScale(),
                true);
    }

    protected boolean isCardTextAutoScrollEnabled(Context context) {
        return MainUIData.instance(context).isCardTextAutoScrollEnabled();
    }

    protected float getCardTextScrollSpeed(Context context) {
        return MainUIData.instance(context).getCardTextScrollSpeed();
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
