package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.complexcardview;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ImageView.ScaleType;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestBuilder;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.embedplayer.EmbedPlayerView;
import com.liskovsoft.smartyoutubetv2.tv.util.M3Motion;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

import java.lang.ref.WeakReference;

public class ComplexImageView extends FrameLayout {
    private static final long PLAYER_START_DELAY_MS = 2_000;
    private static final Typeface BADGE_TYPEFACE = Typeface.create("sans-serif-medium", Typeface.BOLD);
    private ImageView mMainImage;
    private ImageView mPreviewImage;
    private EmbedPlayerView mPreviewPlayer;
    private FrameLayout mPreviewContainer;
    private ProgressBar mProgressBar;
    private TextView mBadgeText;
    private ViewGroup mProgressContainer;
    private int mPreviewWidth;
    private int mPreviewHeight;
    private int mLastBadgeColor = Color.TRANSPARENT;
    private Runnable mCreateAndStartPlayer;
    private Runnable mDelayedStopPlayer;
    private EmbedPlayerView mStoppingPlayer;
    private WeakReference<Video> mVideo;
    private boolean mIsPreviewUrlEnabled;
    private boolean mMute;

    public ComplexImageView(Context context) {
        super(context);
        init();
    }

    public ComplexImageView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public ComplexImageView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        inflate(getContext(), R.layout.text_badge_image_view, this);
        mMainImage = findViewById(R.id.main_image);
        mBadgeText = findViewById(R.id.extra_text_badge);
        mProgressBar = findViewById(R.id.clip_progress);
        mProgressContainer = findViewById(R.id.clip_info);
        mPreviewContainer = findViewById(R.id.preview_container);
        if (ViewUtil.isTvRedesignEnabled(getContext())) {
            if (mProgressContainer != null) {
                int padTopPx = Math.round(18 * getResources().getDisplayMetrics().density);
                mProgressContainer.setPadding(
                        mProgressContainer.getPaddingLeft(),
                        padTopPx,
                        mProgressContainer.getPaddingRight(),
                        mProgressContainer.getPaddingBottom());
                mProgressContainer.setBackgroundResource(R.drawable.tv_card_thumb_scrim);
            }
            if (mBadgeText != null) {
                float pillRadius = getResources().getDimension(R.dimen.m3_badge_corner_radius);
                int defaultBadgeColor = androidx.core.content.ContextCompat.getColor(getContext(), R.color.m3_badge_default_bg);
                mBadgeText.setBackground(ViewUtil.createRoundedDrawable(
                        defaultBadgeColor,
                        0, 0, pillRadius));
                mLastBadgeColor = defaultBadgeColor;
                mBadgeText.setTypeface(BADGE_TYPEFACE);
                if (Build.VERSION.SDK_INT >= 21) {
                    mBadgeText.setLetterSpacing(0.04f);
                }
                mBadgeText.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                        getResources().getDimension(R.dimen.tv_card_badge_text_size));
            }
        }
        updateProgressContainerVisibility();
    }

    /**
     * Main trick is to apply visibility to child image views<br/>
     * See: androidx.leanback.widget.BaseCardView#findChildrenViews()
     */
    @Override
    public void setVisibility(int visibility) {
        super.setVisibility(visibility);
        if (mMainImage != null) {
            mMainImage.setVisibility(visibility);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);

        if (!hasWindowFocus) {
            stopPlayback();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();

        stopPlayback(true);
    }

    /**
     * Sets the badge text.
     */
    public void setBadgeText(String text) {
        if (mBadgeText == null) {
            return;
        }
        if (!TextUtils.isEmpty(text)) {
            mBadgeText.setText(text);
            if (mBadgeText.getVisibility() != View.VISIBLE) {
                mBadgeText.setVisibility(View.VISIBLE);
            }
        } else if (mBadgeText.getVisibility() != View.GONE) {
            mBadgeText.setVisibility(View.GONE);
        }
        updateProgressContainerVisibility();
    }

    public void setBadgeColor(int color) {
        if (mBadgeText == null || mLastBadgeColor == color) {
            return;
        }

        mLastBadgeColor = color;
        Drawable bg = mBadgeText.getBackground();
        if (bg instanceof GradientDrawable) {
            ((GradientDrawable) bg).setColor(color);
        } else {
            float pillRadius = getResources().getDimension(R.dimen.m3_badge_corner_radius);
            mBadgeText.setBackground(ViewUtil.createRoundedDrawable(color, 0, 0, pillRadius));
        }
    }

    /**
     * Sets the progress.
     */
    public void setProgress(int percent) {
        if (mProgressBar == null) {
            return;
        }
        if (percent > 0) {
            mProgressBar.setProgress(percent);
            if (mProgressBar.getVisibility() != View.VISIBLE) {
                mProgressBar.setVisibility(View.VISIBLE);
            }
        } else if (mProgressBar.getVisibility() != View.GONE) {
            mProgressBar.setVisibility(View.GONE);
        }
        updateProgressContainerVisibility();
    }

    private void updateProgressContainerVisibility() {
        if (mProgressContainer == null) {
            return;
        }
        boolean showBadge = mBadgeText != null && mBadgeText.getVisibility() == View.VISIBLE;
        boolean showProgress = mProgressBar != null && mProgressBar.getVisibility() == View.VISIBLE;
        int targetVisibility = (showBadge || showProgress) ? View.VISIBLE : View.GONE;
        if (mProgressContainer.getVisibility() != targetVisibility) {
            mProgressContainer.setVisibility(targetVisibility);
        }
    }

    public void setPreviewUrlEnabled(boolean enabled) {
        mIsPreviewUrlEnabled = enabled;
    }

    public void setPreview(Video video) {
        if (video != null) {
            mVideo = new WeakReference<>(video);
        }
    }

    public void setMute(boolean mute) {
        mMute = mute;
    }

    public void startPlayback() {
        Video video = getVideo();
        if (video == null) {
            return;
        }

        finishStoppingPlayerImmediately();

        if (mIsPreviewUrlEnabled) {
            if (video.previewUrl == null)
                return;

            if (mPreviewImage == null) {
                mPreviewImage = new ImageView(getContext());
                mPreviewImage.setScaleType(ScaleType.CENTER_CROP);
                mPreviewImage.setAdjustViewBounds(true);
                mPreviewContainer.addView(mPreviewImage, new FrameLayout.LayoutParams(mPreviewWidth, mPreviewHeight));
                revealPreviewContainer();
            }

            RequestBuilder<Drawable> request = Glide.with(getContext().getApplicationContext()) // FIX: "You cannot start a load for a destroyed activity"
                    .load(video.previewUrl)
                    .apply(ViewUtil.glideAnimatedOptions());
            if (mPreviewWidth > 0 && mPreviewHeight > 0) {
                request = request.override(mPreviewWidth, mPreviewHeight);
            }
            request.into(mPreviewImage);
        } else if (video.videoId != null) {
            if (mCreateAndStartPlayer == null) {
                mCreateAndStartPlayer = this::createAndStartPlayer;
            }

            Utils.postDelayed(mCreateAndStartPlayer, PLAYER_START_DELAY_MS);
        }
    }

    private void createAndStartPlayer() {
        Video video = getVideo();
        if (video == null) {
            return;
        }

        finishStoppingPlayerImmediately();

        if (mPreviewPlayer == null) {
            mPreviewPlayer = new EmbedPlayerView(getContext());
            mPreviewPlayer.setQuality(Math.min(mPreviewWidth, mPreviewHeight) < 300 ? EmbedPlayerView.QUALITY_LOW : EmbedPlayerView.QUALITY_NORMAL);
            mPreviewPlayer.setUseController(false);
            mPreviewPlayer.setMute(mMute);
            mPreviewPlayer.setBackgroundColor(Color.BLACK);
            mPreviewContainer.addView(mPreviewPlayer, new FrameLayout.LayoutParams(mPreviewWidth, mPreviewHeight));
            revealPreviewContainer();
        }

        mPreviewPlayer.openVideo(video);
    }

    private void finishStoppingPlayerImmediately() {
        if (mDelayedStopPlayer != null) {
            Utils.removeCallbacks(mDelayedStopPlayer);
            mDelayedStopPlayer = null;
        }
        if (mStoppingPlayer != null) {
            mStoppingPlayer.finish();
            if (mPreviewContainer != null) {
                mPreviewContainer.removeView(mStoppingPlayer);
            }
            mStoppingPlayer = null;
        }
    }

    private void revealPreviewContainer() {
        mPreviewContainer.animate().cancel();
        mPreviewContainer.setVisibility(View.VISIBLE);
        if (M3Motion.areAnimationsEnabled(getContext())) {
            mPreviewContainer.setAlpha(0f);
            mPreviewContainer.animate()
                    .alpha(1f)
                    .setDuration(M3Motion.DURATION_FAST_MS)
                    .setInterpolator(M3Motion.emphasizedDecelerate())
                    .start();
        } else {
            mPreviewContainer.setAlpha(1f);
        }
    }

    public void stopPlayback() {
        stopPlayback(false);
    }

    public void stopPlayback(boolean stopImmediately) {
        if (mCreateAndStartPlayer != null) {
            Utils.removeCallbacks(mCreateAndStartPlayer);
        }

        if (mPreviewImage != null) {
            if (mPreviewContainer != null) {
                mPreviewContainer.animate().cancel();
                mPreviewContainer.removeView(mPreviewImage);
                mPreviewContainer.setVisibility(View.GONE);
            }
            mPreviewImage.setImageDrawable(null);
            Glide.with(getContext().getApplicationContext()).clear(mPreviewImage);
            mPreviewImage = null;
        }

        if (stopImmediately) {
            finishStoppingPlayerImmediately();
        }

        if (mPreviewPlayer != null) {
            if (mPreviewContainer != null) {
                mPreviewContainer.animate().cancel();
                mPreviewContainer.setVisibility(View.GONE);
            }
            if (stopImmediately) {
                mPreviewPlayer.finish();
                if (mPreviewContainer != null) {
                    mPreviewContainer.removeView(mPreviewPlayer);
                }
            } else {
                finishStoppingPlayerImmediately();
                final EmbedPlayerView epv = mPreviewPlayer;
                epv.setMute(true);
                mStoppingPlayer = epv;
                mDelayedStopPlayer = () -> {
                    mDelayedStopPlayer = null;
                    if (mStoppingPlayer == epv) {
                        mStoppingPlayer = null;
                    }
                    epv.finish();
                    if (mPreviewContainer != null) {
                        mPreviewContainer.removeView(epv);
                    }
                };
                Utils.postDelayed(mDelayedStopPlayer, 500);
            }
            mPreviewPlayer = null;
        }
    }

    public void setMainImageAdjustViewBounds(boolean adjustViewBounds) {
        if (mPreviewImage != null) {
            mPreviewImage.setAdjustViewBounds(adjustViewBounds);
        }
    }

    public void setMainImageScaleType(ScaleType scaleType) {
        if (mPreviewImage != null) {
            mPreviewImage.setScaleType(scaleType);
        }
    }

    public void setMainImageDimensions(int width, int height) {
        setPreviewDimensions(width, height);
        setProgressDimensions(width, height);
    }

    private void setProgressDimensions(int width, int height) {
        ViewGroup.LayoutParams lp = mProgressContainer.getLayoutParams();
        if (lp.width != width) {
            lp.width = width;
            mProgressContainer.setLayoutParams(lp);
        }
    }

    private void setPreviewDimensions(int width, int height) {
        mPreviewWidth = width;
        mPreviewHeight = height;
        //ViewGroup.LayoutParams lp = mPreviewImage.getLayoutParams();
        //lp.width = width;
        //lp.height = height;
        //mPreviewImage.setLayoutParams(lp);
    }

    private Video getVideo() {
        return mVideo != null ? mVideo.get() : null;
    }
}
