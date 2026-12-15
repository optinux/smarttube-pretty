package com.liskovsoft.smartyoutubetv2.tv.ui.common;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.util.DisplayMetrics;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.leanback.app.BackgroundManager;
import com.bumptech.glide.Glide;
import com.bumptech.glide.request.target.SimpleTarget;
import com.bumptech.glide.request.transition.Transition;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackActivity;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

public class UriBackgroundManager {
    private static final String TAG = UriBackgroundManager.class.getSimpleName();
    private static final int BACKGROUND_UPDATE_DELAY_MS = 300;
    private Uri mBackgroundURI;
    private Drawable mDefaultBackground;
    private DisplayMetrics mMetrics;
    private Runnable mBackgroundTask;
    private BackgroundManager mBackgroundManager;
    private final Activity mActivity;
    private final Context mAppContext;
    private final boolean mIsPlayerActivity;
    private final Handler mHandler;
    private SimpleTarget<Bitmap> mBackgroundTarget;
    private int mBackgroundColor = -1;

    public UriBackgroundManager(Activity activity) {
        mActivity = activity;
        mAppContext = activity.getApplicationContext();
        mIsPlayerActivity = activity instanceof PlaybackActivity;
        mHandler = new Handler();
        prepareBackgroundManager();
        setDefaultBackground();
    }

    private void prepareBackgroundManager() {
        mBackgroundManager = BackgroundManager.getInstance(mActivity);
        mBackgroundManager.attach(mActivity.getWindow());
        int surfaceColor = ViewUtil.getThemeColor(mActivity, R.attr.m3Surface, R.color.m3_grey_surface);
        mDefaultBackground = new ColorDrawable(surfaceColor);
        mBackgroundTask = new UpdateBackgroundTask();
        mMetrics = new DisplayMetrics();
        mActivity.getWindowManager().getDefaultDisplay().getMetrics(mMetrics);
    }

    private void startBackgroundTimer(Uri backgroundURI) {
        mBackgroundURI = backgroundURI;
        mHandler.removeCallbacks(mBackgroundTask);
        mHandler.postDelayed(mBackgroundTask, BACKGROUND_UPDATE_DELAY_MS);
    }

    public void startBackgroundTimer(String bgImageUrl) {
        if (bgImageUrl != null) {
            startBackgroundTimer(Uri.parse(bgImageUrl));
        }
    }

    private boolean isActivityInvalid() {
        if (mActivity == null || mActivity.isFinishing()) {
            return true;
        }
        return Build.VERSION.SDK_INT >= 17 && mActivity.isDestroyed();
    }

    private void clearBackgroundTarget() {
        if (mBackgroundTarget != null) {
            Glide.with(mAppContext).clear(mBackgroundTarget);
            mBackgroundTarget = null;
        }
    }

    /**
     * Keeps the full-screen solid Material You / M3 surface color background instead of
     * applying a blurred ambient gradient glow per focused video.
     */
    public void setBackgroundFrom(@Nullable Video item) {
        if (mBackgroundManager == null || isActivityInvalid() || mIsPlayerActivity) {
            return;
        }
        setDefaultBackground();
    }

    public void onStart() {
        if (mBackgroundURI != null) {
            showBackground(mBackgroundURI.toString());
        } else if (mBackgroundColor != -1) {
            setBackgroundColor(mBackgroundColor);
        } else {
            setDefaultBackground();
        }
    }

    public void onStop() {
        if (mBackgroundManager != null) {
            mBackgroundManager.release();
        }
    }

    public void onDestroy() {
        mHandler.removeCallbacks(mBackgroundTask);
        clearBackgroundTarget();
        mBackgroundManager = null;
    }

    public void removeBackground() {
        if (mBackgroundManager != null) {
            mBackgroundManager.setDrawable(null);
        }
    }

    public void setDefaultBackground() {
        if (mBackgroundManager != null) {
            mBackgroundManager.setDrawable(mDefaultBackground);
        }
    }

    public void setBackgroundColor(int color) {
        mBackgroundColor = color;
        if (mBackgroundManager != null) {
            mBackgroundManager.setColor(color);
        }
    }

    private class UpdateBackgroundTask implements Runnable {
        @Override
        public void run() {
            if (mBackgroundURI != null) {
                showBackground(mBackgroundURI.toString());
            }
        }
    }

    public BackgroundManager getBackgroundManager() {
        return mBackgroundManager;
    }

    public void showBackground(String uri) {
        if (isActivityInvalid() || mBackgroundManager == null) {
            return;
        }

        View videoView = mIsPlayerActivity ? mActivity.findViewById(R.id.video_surface) : null;

        if (videoView != null) {
            videoView.setVisibility(uri == null ? View.VISIBLE : View.INVISIBLE);
        }

        clearBackgroundTarget();

        if (uri == null) {
            removeBackground();
            return;
        }

        int width = Math.min(Math.max(1, mMetrics.widthPixels), 1280);
        int height = Math.min(Math.max(1, mMetrics.heightPixels), 720);

        SimpleTarget<Bitmap> target = new SimpleTarget<Bitmap>(width, height) {
            @Override
            public void onResourceReady(
                    @NonNull Bitmap resource,
                    Transition<? super Bitmap> transition) {
                if (mBackgroundManager == null || isActivityInvalid() || mBackgroundTarget != this) {
                    return;
                }
                mBackgroundManager.setBitmap(resource);
            }
        };
        mBackgroundTarget = target;
        Glide.with(mAppContext)
                .asBitmap()
                .load(uri)
                .apply(ViewUtil.glideStaticOptions())
                .override(width, height)
                .centerCrop()
                .error(mDefaultBackground)
                .into(target);
    }

    public void showBackgroundColor(int colorResId) {
        try {
            showBackgroundColorInternal(colorResId);
        } catch (NullPointerException e) {
            // Likely caused by OOM in View.setVisibility
            Log.w(TAG, "showBackgroundColor: NPE swallowed", e);
        }
    }

    private void showBackgroundColorInternal(int colorResId) {
        if (isActivityInvalid()) {
            return;
        }
        View videoView = mIsPlayerActivity ? mActivity.findViewById(R.id.video_surface) : null;

        if (videoView != null) {
            videoView.setVisibility(colorResId == -1 ? View.VISIBLE : View.INVISIBLE);
        }

        if (colorResId == -1) {
            removeBackground();
            return;
        }

        if (mBackgroundManager != null) {
            mBackgroundManager.setColor(ContextCompat.getColor(mActivity, colorResId));
        }
    }
}
