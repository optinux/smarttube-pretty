package com.liskovsoft.smartyoutubetv2.tv.presenter;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.util.Pair;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.leanback.widget.Presenter;
import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestBuilder;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.common.utils.ClickbaitRemover;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.presenter.base.LongClickPresenter;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.video.GridFragmentHelper;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.complexcardview.ComplexImageCardView;
import com.liskovsoft.smartyoutubetv2.tv.util.M3Motion;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

/*
 * A CardPresenter is used to generate Views and bind Objects to them on demand.
 * It contains an Image CardView
 */
public class VideoCardPresenter extends LongClickPresenter {
    private static final String TAG = VideoCardPresenter.class.getSimpleName();
    private int mDefaultBackgroundColor = -1;
    private int mDefaultTextColor = -1;
    private int mDefaultSubtitleColor = -1;
    private int mSelectedBackgroundColor = -1;
    private int mSelectedTextColor = -1;
    private int mSelectedSubtitleColor = -1;
    private int mOutlineColor = -1;
    private int mBadgeNewColor;
    private int mBadgeLiveColor;
    private int mBadgeShortsColor;
    private int mBadgeDefaultColor;
    private String mBadgeNewText;
    private String mBadgeLiveText;
    private String mBadgeShortsText;
    private float mCornerRadius;
    private int mFocusStrokePx;
    private int mCardPreviewType;
    private int mThumbQuality;
    private int mWidth;
    private int mHeight;
    private boolean mTvRedesign;
    private boolean mThemeResolved;
    private boolean mIsCardMultilineTitleEnabled;
    private boolean mIsCardMultilineSubtitleEnabled;
    private boolean mIsCardTextAutoScrollEnabled;
    private float mCardTextScrollSpeed;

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
            mDefaultTextColor =
                    ViewUtil.getThemeColor(context, R.attr.m3OnSurface, R.color.card_default_text);
            mDefaultSubtitleColor =
                    ViewUtil.getTvOnSurfaceVariantColor(context);
            mSelectedTextColor =
                    ViewUtil.getThemeColor(context, R.attr.m3OnSecondaryContainer, R.color.card_selected_text_grey);
            mSelectedSubtitleColor =
                    ColorUtils.setAlphaComponent(mSelectedTextColor, mTvRedesign ? 220 : 205);
            mOutlineColor =
                    ViewUtil.getThemeColor(context, R.attr.m3Outline, R.color.m3_grey_outline);

            mBadgeNewColor = ContextCompat.getColor(context, R.color.m3_badge_new_bg);
            mBadgeLiveColor = ContextCompat.getColor(context, R.color.m3_badge_live_bg);
            mBadgeShortsColor = ContextCompat.getColor(context, R.color.m3_badge_shorts_bg);
            mBadgeDefaultColor = ContextCompat.getColor(context, R.color.m3_badge_default_bg);
            mBadgeNewText = context.getString(R.string.badge_new_content);
            mBadgeLiveText = context.getString(R.string.badge_live);
            mBadgeShortsText = context.getString(R.string.header_shorts).toUpperCase();

            MainUIData uiData = MainUIData.instance(context);
            boolean roundedCorners = uiData.isUiTweakEnabled(MainUIData.UI_TWEAK_ROUNDED_CORNERS);
            mCornerRadius = roundedCorners ? context.getResources().getDimension(R.dimen.lb_rounded_rect_corner_radius) : 0f;
            mFocusStrokePx = ViewUtil.getTvFocusStrokePx(context);

            mCardPreviewType = getCardPreviewType(context);
            mThumbQuality = getThumbQuality(context);

            boolean userFriendly = uiData.isUserFriendlyUiEnabled();
            mIsCardMultilineTitleEnabled = userFriendly || isCardMultilineTitleEnabled(context);
            mIsCardMultilineSubtitleEnabled = !userFriendly && isCardMultilineSubtitleEnabled(context);
            mIsCardTextAutoScrollEnabled = !userFriendly && isCardTextAutoScrollEnabled(context);
            mCardTextScrollSpeed = getCardTextScrollSpeed(context);

            updateDimensions(context);
        }

        ComplexImageCardView cardView = new ComplexImageCardView(context) {
            @Override
            public void setSelected(boolean selected) {
                if (selected != isSelected()) {
                    updateCardBackgroundColor(this, selected);
                }
                super.setSelected(selected);
            }
        };

        cardView.setTitleLinesNum(mIsCardMultilineTitleEnabled ? 2 : 1);
        cardView.setContentLinesNum(mIsCardMultilineSubtitleEnabled ? 2 : 1);
        cardView.enableTextAutoScroll(mIsCardTextAutoScrollEnabled);
        cardView.setTextScrollSpeed(mCardTextScrollSpeed);
        cardView.setFocusable(true);
        cardView.setFocusableInTouchMode(true);
        cardView.enableBadge(isBadgeEnabled());
        cardView.enableTitle(isTitleEnabled());
        cardView.enableContent(isContentEnabled());
        cardView.setInfoAreaBackground(null);
        cardView.setMainImageDimensions(mWidth, mHeight);
        ViewUtil.applyRoundedOutline(cardView, mCornerRadius);
        updateCardBackgroundColor(cardView, false);
        return new ViewHolder(cardView);
    }

    private void updateCardBackgroundColor(ComplexImageCardView view, boolean selected) {
        int fromBg = selected ? mDefaultBackgroundColor : mSelectedBackgroundColor;
        int toBg = selected ? mSelectedBackgroundColor : mDefaultBackgroundColor;
        int fromStroke = selected ? 0 : mOutlineColor;
        int toStroke = selected ? mOutlineColor : 0;
        int fromStrokePx = selected ? 0 : mFocusStrokePx;
        int toStrokePx = selected ? mFocusStrokePx : 0;

        int fromTitle = selected ? mDefaultTextColor : mSelectedTextColor;
        int toTitle = selected ? mSelectedTextColor : mDefaultTextColor;
        int fromSubtitle = selected ? mDefaultSubtitleColor : mSelectedSubtitleColor;
        int toSubtitle = selected ? mSelectedSubtitleColor : mDefaultSubtitleColor;

        TextView titleText = view.getTitleView();
        TextView contentText = view.getContentView();

        M3Motion.applyCardFocusTransition(
                view,
                selected,
                fromBg,
                toBg,
                fromStroke,
                toStroke,
                fromStrokePx,
                toStrokePx,
                mCornerRadius,
                (fraction, currentFill) -> {
                    if (titleText != null) {
                        titleText.setTextColor(ColorUtils.blendARGB(fromTitle, toTitle, fraction));
                    }
                    if (contentText != null) {
                        contentText.setTextColor(ColorUtils.blendARGB(fromSubtitle, toSubtitle, fraction));
                    }
                });
    }

    @Override
    public void onBindViewHolder(Presenter.ViewHolder viewHolder, Object item) {
        super.onBindViewHolder(viewHolder, item);

        Video video = (Video) item;

        ComplexImageCardView cardView = (ComplexImageCardView) viewHolder.view;
        Context context = cardView.getContext();

        cardView.setTitleText(video.getTitle());
        cardView.setContentText(video.getSecondTitle());
        // Count progress that very close to zero. E.g. when user closed video immediately.
        cardView.setProgress(video.percentWatched > 0 && video.percentWatched < 1 ? 1 : Math.round(video.percentWatched));
        cardView.setBadgeText(
                video.hasNewContent ? mBadgeNewText :
                video.isLive ? mBadgeLiveText :
                video.isShorts ? mBadgeShortsText :
                video.badge
        );
        int badgeColor =
                video.hasNewContent ? mBadgeNewColor :
                video.isLive || video.isUpcoming ? mBadgeLiveColor :
                video.isShorts ? mBadgeShortsColor :
                mBadgeDefaultColor;
        cardView.setBadgeColor(badgeColor);

        if (mCardPreviewType != MainUIData.CARD_PREVIEW_DISABLED) {
            cardView.setPreview(video);
            cardView.setMute(mCardPreviewType == MainUIData.CARD_PREVIEW_MUTED);
        }

        cardView.setMainImageDimensions(mWidth, mHeight);

        if (context instanceof Activity && ((Activity) context).isDestroyed()) {
            // Glide.with(context): IllegalArgumentException: You cannot start a load for a destroyed activity
            return;
        }

        String thumbnailUrl = ClickbaitRemover.updateThumbnail(video, mThumbQuality);
        RequestBuilder<Drawable> request = Glide.with(cardView)
                //.asBitmap() // disable animation (webp, gif)
                .load(thumbnailUrl)
                //.placeholder(mDefaultCardImage)
                .apply(ViewUtil.glideOpaqueThumbnailOptions())
                // improve image compression on low end devices
                .override(mWidth, mHeight)
                .listener(mErrorListener)
                .transition(ViewUtil.glideCrossFade(context));

        if (TextUtils.equals(thumbnailUrl, video.cardImageUrl) || TextUtils.isEmpty(video.cardImageUrl)) {
            request.error(R.drawable.card_placeholder); // R.color.lb_grey
        } else {
            request.error(
                // Updated thumbnail url not found
                Glide.with(cardView)
                    .load(video.cardImageUrl) // always working
                    //.placeholder(mDefaultCardImage)
                    .apply(ViewUtil.glideOpaqueThumbnailOptions())
                    .override(mWidth, mHeight)
                    .listener(mErrorListener)
                    .transition(ViewUtil.glideCrossFade(context))
                    .error(R.drawable.card_placeholder) // R.color.lb_grey
            );
        }

        request.into(cardView.getMainImageView());
    }

    @Override
    public void onUnbindViewHolder(Presenter.ViewHolder viewHolder) {
        super.onUnbindViewHolder(viewHolder);

        ComplexImageCardView cardView = (ComplexImageCardView) viewHolder.view;
        cardView.stopPlayback();
        if (mTvRedesign) {
            M3Motion.resetOnUnbind(cardView);
        } else {
            M3Motion.cancelFocusAnimations(cardView);
        }

        // Cleanup Glide resources using matching RequestManager.
        Glide.with(cardView).clear(cardView.getMainImageView());
    }

    private void updateDimensions(Context context) {
        Pair<Integer, Integer> dimens = getCardDimensPx(context);

        mWidth = dimens.first;
        mHeight = dimens.second;
    }
    
    protected Pair<Integer, Integer> getCardDimensPx(Context context) {
        return GridFragmentHelper.getCardDimensPx(context, R.dimen.card_width, R.dimen.card_height, MainUIData.instance(context).getVideoGridScale());
    }

    protected boolean isCardTextAutoScrollEnabled(Context context) {
        return MainUIData.instance(context).isCardTextAutoScrollEnabled();
    }

    protected int getCardPreviewType(Context context) {
        return MainUIData.instance(context).getCardPreviewType();
    }

    protected boolean isCardMultilineTitleEnabled(Context context) {
        return MainUIData.instance(context).isCardMultilineTitleEnabled();
    }

    protected boolean isCardMultilineSubtitleEnabled(Context context) {
        return MainUIData.instance(context).isCardMultilineSubtitleEnabled();
    }

    protected float getCardTextScrollSpeed(Context context) {
        return MainUIData.instance(context).getCardTextScrollSpeed();
    }

    protected int getThumbQuality(Context context) {
        return MainUIData.instance(context).getThumbQuality();
    }

    protected boolean isContentEnabled() {
        return true;
    }

    protected boolean isTitleEnabled() {
        return true;
    }

    protected boolean isBadgeEnabled() {
        return true;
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
