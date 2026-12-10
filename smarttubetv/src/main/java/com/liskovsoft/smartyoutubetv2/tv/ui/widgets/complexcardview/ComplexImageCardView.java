package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.complexcardview;

import android.content.Context;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ImageView.ScaleType;
import android.widget.TextView;
import androidx.leanback.widget.ImageCardView;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

public class ComplexImageCardView extends ImageCardView {
    private ComplexImageView mComplexImageView;
    private TextView mTitleView;
    private TextView mContentView;
    private Runnable mTitleMarqueeRunnable;
    private Runnable mContentMarqueeRunnable;
    private boolean mIsCardTextAutoScrollEnabled;
    private boolean mIsBadgeEnabled;

    public ComplexImageCardView(Context context) {
        super(context);

        init();
    }

    public ComplexImageCardView(Context context, AttributeSet attrs) {
        super(context, attrs);

        init();
    }

    public ComplexImageCardView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);

        init();
    }

    private void init() {
        mComplexImageView = findViewById(R.id.main_image_wrapper);
        mTitleView = findViewById(R.id.title_text);
        mContentView = findViewById(R.id.content_text);
        if (ViewUtil.isTvRedesignEnabled(getContext())) {
            if (mTitleView != null) {
                mTitleView.setEllipsize(TextUtils.TruncateAt.END);
                mTitleView.setIncludeFontPadding(false);
            }
            if (mContentView != null) {
                mContentView.setEllipsize(TextUtils.TruncateAt.END);
                mContentView.setIncludeFontPadding(false);
            }
        }
    }

    public TextView getTitleView() {
        return mTitleView;
    }

    public TextView getContentView() {
        return mContentView;
    }

    private void enableTitleAnimation(boolean enable) {
        if (mTitleView == null) {
            return;
        }
        if (enable && mTitleMarqueeRunnable == null) {
            mTitleMarqueeRunnable = () -> ViewUtil.enableMarquee(mTitleView);
        }
        enableTextAnimation(mTitleView, mTitleMarqueeRunnable, enable);
    }

    private void enableContentAnimation(boolean enable) {
        if (mContentView == null) {
            return;
        }
        if (enable && mContentMarqueeRunnable == null) {
            mContentMarqueeRunnable = () -> ViewUtil.enableMarquee(mContentView);
        }
        enableTextAnimation(mContentView, mContentMarqueeRunnable, enable);
    }

    private static void enableTextAnimation(TextView view, Runnable marqueeRunnable, boolean enable) {
        if (marqueeRunnable != null) {
            view.removeCallbacks(marqueeRunnable);
        }
        if (enable) {
            view.postDelayed(marqueeRunnable, 1_000);
        } else {
            ViewUtil.disableMarquee(view);
        }
    }

    /**
     * Sets the badge text.
     */
    public void setBadgeText(String text) {
        if (mIsBadgeEnabled) {
            mComplexImageView.setBadgeText(text);
        }
    }

    public void setBadgeColor(int color) {
        mComplexImageView.setBadgeColor(color);
    }

    /**
     * Sets the progress.
     */
    public void setProgress(int percent) {
        mComplexImageView.setProgress(percent);
    }

    @Override
    public void setSelected(boolean selected) {
        super.setSelected(selected);

        if (mIsCardTextAutoScrollEnabled) {
            enableTitleAnimation(selected);
            enableContentAnimation(selected);
        }

        enableVideoPreview(selected);
    }

    @Override
    protected void onDetachedFromWindow() {
        enableTitleAnimation(false);
        enableContentAnimation(false);
        super.onDetachedFromWindow();
    }

    @Override
    public boolean performClick() {
        mComplexImageView.stopPlayback(true);

        return super.performClick();
    }

    @Override
    public boolean performLongClick() {
        mComplexImageView.stopPlayback(true);

        return super.performLongClick();
    }

    private void enableVideoPreview(boolean selected) {
        if (selected) {
            mComplexImageView.startPlayback();
        } else {
            mComplexImageView.stopPlayback();
        }
    }

    public void setPreview(Video video) {
        mComplexImageView.setPreview(video);
    }

    public void stopPlayback() {
        if (mComplexImageView != null) {
            mComplexImageView.stopPlayback(true);
        }
    }

    public void setMute(boolean muted) {
        mComplexImageView.setMute(muted);
    }

    public void setTitleLinesNum(int lines) {
        if (mTitleView == null || lines <= 0) {
            return;
        }

        mTitleView.setMaxLines(lines);
        mTitleView.setLines(lines);
    }

    public void setContentLinesNum(int lines) {
        if (mContentView == null || lines <= 0) {
            return;
        }

        mContentView.setMaxLines(lines);
        mContentView.setLines(lines);
    }

    public void enableBadge(boolean enabled) {
        mIsBadgeEnabled = enabled;
    }

    public void enableTextAutoScroll(boolean enabled) {
        mIsCardTextAutoScrollEnabled = enabled;
    }

    public void setTextScrollSpeed(float speed) {
        ViewUtil.setTextScrollSpeed(mTitleView, speed);
        ViewUtil.setTextScrollSpeed(mContentView, speed);
    }

    public void enableTitle(boolean enabled) {
        ViewUtil.enableView(mTitleView, enabled);
    }

    public void enableContent(boolean enabled) {
        ViewUtil.enableView(mContentView, enabled);
    }

    /**
     * Enables or disables adjustment of view bounds on the main image.
     */
    @Override
    public void setMainImageAdjustViewBounds(boolean adjustViewBounds) {
        super.setMainImageAdjustViewBounds(adjustViewBounds);
        mComplexImageView.setMainImageAdjustViewBounds(adjustViewBounds);
    }

    /**
     * Sets the ScaleType of the main image.
     */
    @Override
    public void setMainImageScaleType(ScaleType scaleType) {
        super.setMainImageScaleType(scaleType);
        mComplexImageView.setMainImageScaleType(scaleType);
    }

    /**
     * Sets the layout dimensions of the ImageView.
     */
    @Override
    public void setMainImageDimensions(int width, int height) {
        ImageView mainImage = getMainImageView();
        if (mainImage != null) {
            ViewGroup.LayoutParams lp = mainImage.getLayoutParams();
            if (lp == null || lp.width != width || lp.height != height) {
                super.setMainImageDimensions(width, height);
            }
        }
        if (mComplexImageView != null) {
            mComplexImageView.setMainImageDimensions(width, height);
        }
    }
}
