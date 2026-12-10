package com.liskovsoft.smartyoutubetv2.tv.ui.common;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.leanback.app.BackgroundManager;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.request.RequestOptions;
import com.bumptech.glide.request.target.SimpleTarget;
import com.bumptech.glide.request.transition.Transition;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.common.utils.ThemePaletteHelper;
import com.liskovsoft.smartyoutubetv2.common.utils.ThemePaletteHelper.M3Palette;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackActivity;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

public class UriBackgroundManager {
    private static final String TAG = UriBackgroundManager.class.getSimpleName();
    private static final int BACKGROUND_UPDATE_DELAY_MS = 300;
    private static final int AMBIENT_UPDATE_DELAY_MS = 260;
    private static final RequestOptions AMBIENT_GLIDE_OPTIONS = new RequestOptions()
            .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
            .skipMemoryCache(false)
            .override(160, 90)
            .centerCrop()
            .autoClone();
    private Uri mBackgroundURI;
    private Drawable mDefaultBackground;
    private DisplayMetrics mMetrics;
    private Runnable mBackgroundTask;
    private Runnable mAmbientTask;
    private String mPendingAmbientUrl;
    private String mCurrentAmbientUrl;
    private BackgroundManager mBackgroundManager;
    private final Activity mActivity;
    private final Context mAppContext;
    private final boolean mIsPlayerActivity;
    private final Handler mHandler;
    private SimpleTarget<Bitmap> mAmbientTarget;
    private SimpleTarget<Bitmap> mBackgroundTarget;
    private int[] mAmbientPixelBuffer;
    private final float[] mHslBuffer = new float[3];
    private int mBackgroundColor = -1;
    private boolean mAmbientTokensResolved;
    private int mBaseSurfaceColor;
    private int mThemePrimaryColor;
    private boolean mIsOledScheme;
    private final AmbientSlot[] mAmbientSlots = new AmbientSlot[2];
    private int mAmbientSlotIndex;

    private static final class AmbientSlot {
        final ColorDrawable baseLayer;
        final GradientDrawable leftUndertone;
        final GradientDrawable rightGlow;
        final int[] rightGlowColors;
        final LayerDrawable layerDrawable;

        AmbientSlot(int baseSurface, int themePrimary, boolean isOled, float glowRadius) {
            baseLayer = new ColorDrawable(baseSurface);
            int subtleThemeAlpha = isOled ? 0x10 : 0x1A;
            leftUndertone = new GradientDrawable(
                    GradientDrawable.Orientation.BL_TR,
                    new int[]{
                            ColorUtils.setAlphaComponent(themePrimary, subtleThemeAlpha),
                            Color.TRANSPARENT
                    });
            rightGlowColors = new int[]{Color.TRANSPARENT, Color.TRANSPARENT, Color.TRANSPARENT};
            rightGlow = new GradientDrawable(GradientDrawable.Orientation.TR_BL, rightGlowColors);
            rightGlow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
            rightGlow.setGradientCenter(0.82f, 0.14f);
            rightGlow.setGradientRadius(glowRadius);
            layerDrawable = new LayerDrawable(new Drawable[]{baseLayer, leftUndertone, rightGlow});
        }
    }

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
        M3Palette palette = ThemePaletteHelper.getActivePalette(mActivity);
        if (palette != null && palette.overrideSurfaces) {
            mDefaultBackground = new ColorDrawable(palette.surface);
        } else {
            mDefaultBackground = ContextCompat.getDrawable(mActivity, Helpers.getThemeAttr(mActivity, R.attr.shelfBackground));
        }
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

    private void clearAmbientTarget() {
        if (mAmbientTarget != null) {
            Glide.with(mAppContext).clear(mAmbientTarget);
            mAmbientTarget = null;
        }
    }

    private void clearBackgroundTarget() {
        if (mBackgroundTarget != null) {
            Glide.with(mAppContext).clear(mBackgroundTarget);
            mBackgroundTarget = null;
        }
    }

    public void setBackgroundFrom(@Nullable Video item) {
        if (mBackgroundManager == null || isActivityInvalid() || mIsPlayerActivity) {
            return;
        }
        String imageUrl = item != null
                ? (!TextUtils.isEmpty(item.bgImageUrl) ? item.bgImageUrl : item.getCardImageUrl())
                : null;
        if (TextUtils.isEmpty(imageUrl)) {
            mPendingAmbientUrl = null;
            if (mAmbientTask != null) {
                mHandler.removeCallbacks(mAmbientTask);
            }
            clearAmbientTarget();
            if (mCurrentAmbientUrl != null) {
                mCurrentAmbientUrl = null;
                setDefaultBackground();
            }
            return;
        }
        if (TextUtils.equals(imageUrl, mCurrentAmbientUrl) || TextUtils.equals(imageUrl, mPendingAmbientUrl)) {
            return;
        }
        mPendingAmbientUrl = imageUrl;
        if (mAmbientTask != null) {
            mHandler.removeCallbacks(mAmbientTask);
        }
        mAmbientTask = () -> applyAmbientBackdrop(imageUrl);
        mHandler.postDelayed(mAmbientTask, AMBIENT_UPDATE_DELAY_MS);
    }

    private void applyAmbientBackdrop(String imageUrl) {
        if (isActivityInvalid() || mBackgroundManager == null || mIsPlayerActivity) {
            return;
        }

        clearAmbientTarget();
        SimpleTarget<Bitmap> target = new SimpleTarget<Bitmap>(160, 90) {
            @Override
            public void onResourceReady(@NonNull Bitmap resource, @Nullable Transition<? super Bitmap> transition) {
                if (mBackgroundManager == null || isActivityInvalid() || mAmbientTarget != this) {
                    return;
                }
                if (!TextUtils.equals(imageUrl, mPendingAmbientUrl)) {
                    return;
                }
                mCurrentAmbientUrl = imageUrl;
                int accentColor = extractAmbientColor(resource);
                mBackgroundManager.setDrawable(buildAmbientDrawable(accentColor));
            }
        };
        mAmbientTarget = target;
        Glide.with(mAppContext)
                .asBitmap()
                .load(imageUrl)
                .apply(AMBIENT_GLIDE_OPTIONS)
                .into(target);
    }

    private void ensureAmbientThemeTokens() {
        if (mAmbientTokensResolved || mActivity == null) {
            return;
        }
        mBaseSurfaceColor = ViewUtil.getThemeColor(mActivity, R.attr.m3Surface, R.color.m3_grey_surface);
        mThemePrimaryColor = ViewUtil.getThemeColor(mActivity, R.attr.m3Primary, R.color.m3_grey_primary);
        mIsOledScheme = MainUIData.instance(mActivity).isOledScheme();
        mAmbientTokensResolved = true;
    }

    private int extractAmbientColor(Bitmap bitmap) {
        ensureAmbientThemeTokens();
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        if (width <= 0 || height <= 0) {
            return mThemePrimaryColor;
        }
        if (Build.VERSION.SDK_INT >= 26 && bitmap.getConfig() == Bitmap.Config.HARDWARE) {
            return mThemePrimaryColor;
        }

        int totalPixels = width * height;
        if (mAmbientPixelBuffer == null || mAmbientPixelBuffer.length < totalPixels) {
            mAmbientPixelBuffer = new int[totalPixels];
        }
        bitmap.getPixels(mAmbientPixelBuffer, 0, width, 0, 0, width, height);

        long sumR = 0;
        long sumG = 0;
        long sumB = 0;
        long weightSum = 0;
        float[] hsl = mHslBuffer;

        int stepX = Math.max(1, width / 16);
        int stepY = Math.max(1, height / 9);
        for (int y = 0; y < height; y += stepY) {
            int rowOffset = y * width;
            for (int x = 0; x < width; x += stepX) {
                int px = mAmbientPixelBuffer[rowOffset + x];
                ColorUtils.colorToHSL(px, hsl);
                // Prefer colorful mid-tone pixels over pure shadows or blown highlights
                if (hsl[2] < 0.08f || hsl[2] > 0.92f) {
                    continue;
                }
                int weight = Math.max(1, Math.round(hsl[1] * 10f));
                sumR += (long) Color.red(px) * weight;
                sumG += (long) Color.green(px) * weight;
                sumB += (long) Color.blue(px) * weight;
                weightSum += weight;
            }
        }

        if (weightSum == 0) {
            return mThemePrimaryColor;
        }
        int avg = Color.rgb(
                (int) (sumR / weightSum),
                (int) (sumG / weightSum),
                (int) (sumB / weightSum));
        ColorUtils.colorToHSL(avg, hsl);
        hsl[1] = Math.min(0.85f, Math.max(0.32f, hsl[1]));
        hsl[2] = Math.min(0.62f, Math.max(0.28f, hsl[2]));
        return ColorUtils.HSLToColor(hsl);
    }

    private Drawable buildAmbientDrawable(int accentColor) {
        ensureAmbientThemeTokens();
        int glowAlpha = mIsOledScheme ? 0x26 : 0x4C;
        int midGlowAlpha = mIsOledScheme ? 0x10 : 0x22;
        float glowRadius = Math.max(mMetrics.widthPixels, mMetrics.heightPixels) * 0.78f;

        AmbientSlot slot = mAmbientSlots[mAmbientSlotIndex];
        if (slot == null) {
            slot = new AmbientSlot(mBaseSurfaceColor, mThemePrimaryColor, mIsOledScheme, glowRadius);
            mAmbientSlots[mAmbientSlotIndex] = slot;
        }
        mAmbientSlotIndex = 1 - mAmbientSlotIndex;

        slot.rightGlowColors[0] = ColorUtils.setAlphaComponent(accentColor, glowAlpha);
        slot.rightGlowColors[1] = ColorUtils.setAlphaComponent(accentColor, midGlowAlpha);
        slot.rightGlowColors[2] = Color.TRANSPARENT;
        slot.rightGlow.setColors(slot.rightGlowColors);
        return slot.layerDrawable;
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
        if (mAmbientTask != null) {
            mHandler.removeCallbacks(mAmbientTask);
            mAmbientTask = null;
        }
        clearAmbientTarget();
        clearBackgroundTarget();
        mAmbientPixelBuffer = null;
        mAmbientSlots[0] = null;
        mAmbientSlots[1] = null;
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
