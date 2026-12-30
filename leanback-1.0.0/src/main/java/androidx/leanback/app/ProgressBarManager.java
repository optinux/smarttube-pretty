package androidx.leanback.app;

import android.animation.ObjectAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.PorterDuff;
import android.os.Build;
import android.os.Handler;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ProgressBar;

import androidx.core.view.ViewCompat;

import com.liskovsoft.sharedutils.motion.MotionSpec;

/**
 * Manager for showing/hiding progress bar widget. This class lets user specify an initial
 * delay after which the progress bar will be shown. This is currently being used in
 * {@link BrowseFragment} & {@link VerticalGridFragment} to show {@link ProgressBar}
 * while the data is being loaded.
 */
public final class ProgressBarManager {
    // Default delay for progress bar widget.
    private static final long DEFAULT_PROGRESS_BAR_DELAY = MotionSpec.LOADING_SHOW_DELAY_MS;
    private static int sM3PrimaryAttrId = -1;
    private static int sColorAccentAttrId = -1;

    private long mInitialDelay = DEFAULT_PROGRESS_BAR_DELAY;
    ViewGroup rootView;
    View mProgressBarView;
    private ObjectAnimator mAlphaAnimator;
    private Handler mHandler = new Handler();
    boolean mEnableProgressBar = true;
    boolean mUserProvidedProgressBar;
    boolean mIsShowing;
    private int mPrimaryColorOverride;

    private Runnable runnable = new Runnable() {
        @Override
        public void run() {
            if (!mEnableProgressBar || (!mUserProvidedProgressBar && rootView == null)) {
                return;
            }

            if (mIsShowing) {
                if (mProgressBarView == null) {
                    ProgressBar progressBar = new ProgressBar(
                            rootView.getContext(), null, android.R.attr.progressBarStyleLarge);
                    applyPrimaryTint(progressBar);
                    mProgressBarView = progressBar;
                    FrameLayout.LayoutParams progressBarParams = new FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.WRAP_CONTENT,
                            FrameLayout.LayoutParams.WRAP_CONTENT);
                    progressBarParams.gravity = Gravity.CENTER;
                    rootView.addView(mProgressBarView, progressBarParams);
                    animateShow(mProgressBarView);
                } else {
                    mProgressBarView.setVisibility(View.VISIBLE);
                    animateShow(mProgressBarView);
                }
            }
        }
    };

    public void setPrimaryColorOverride(int color) {
        mPrimaryColorOverride = color;
        if (mProgressBarView instanceof ProgressBar) {
            applyPrimaryTint((ProgressBar) mProgressBarView);
        }
    }

    private void applyPrimaryTint(ProgressBar progressBar) {
        Context context = progressBar.getContext();
        int tintColor = mPrimaryColorOverride != 0 ? mPrimaryColorOverride : resolvePrimaryColor(context);
        if (tintColor == 0) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 21) {
            progressBar.setIndeterminateTintList(ColorStateList.valueOf(tintColor));
        } else if (progressBar.getIndeterminateDrawable() != null) {
            progressBar.getIndeterminateDrawable().mutate().setColorFilter(tintColor, PorterDuff.Mode.SRC_IN);
        }
    }

    private static int resolvePrimaryColor(Context context) {
        if (sM3PrimaryAttrId == -1) {
            sM3PrimaryAttrId = context.getResources().getIdentifier(
                    "m3Primary", "attr", context.getPackageName());
        }
        int color = resolveThemeColorAttr(context, sM3PrimaryAttrId);
        if (color != 0) {
            return color;
        }
        if (Build.VERSION.SDK_INT >= 21) {
            color = resolveThemeColorAttr(context, android.R.attr.colorAccent);
            if (color != 0) {
                return color;
            }
        }
        if (sColorAccentAttrId == -1) {
            sColorAccentAttrId = context.getResources().getIdentifier(
                    "colorAccent", "attr", context.getPackageName());
        }
        return resolveThemeColorAttr(context, sColorAccentAttrId);
    }

    private static int resolveThemeColorAttr(Context context, int attrId) {
        if (attrId == 0) {
            return 0;
        }
        TypedValue out = new TypedValue();
        if (context.getTheme().resolveAttribute(attrId, out, true)) {
            if (out.resourceId != 0) {
                return context.getResources().getColor(out.resourceId);
            }
            return out.data;
        }
        return 0;
    }

    private void cancelAlphaAnimator() {
        if (mAlphaAnimator != null) {
            mAlphaAnimator.cancel();
            mAlphaAnimator = null;
        }
    }

    private void animateShow(View view) {
        if (view == null) {
            return;
        }
        cancelAlphaAnimator();
        view.animate().cancel();
        if (!MotionSpec.areAnimationsEnabled(view.getContext()) || !ViewCompat.isAttachedToWindow(view)) {
            view.setAlpha(1f);
            view.setScaleX(1f);
            view.setScaleY(1f);
            return;
        }
        view.setAlpha(0f);
        view.setScaleX(0.84f);
        view.setScaleY(0.84f);
        view.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(MotionSpec.SPRING_FAST_SPATIAL_MS)
                .setInterpolator(MotionSpec.fastSpatial())
                .start();
        mAlphaAnimator = ObjectAnimator.ofFloat(view, View.ALPHA, 0f, 1f);
        mAlphaAnimator.setDuration(MotionSpec.SPRING_FAST_EFFECTS_MS);
        mAlphaAnimator.setInterpolator(MotionSpec.fastEffects());
        mAlphaAnimator.start();
    }

    /**
     * Sets the root view on which the progress bar will be attached. This class assumes the
     * root view to be {@link FrameLayout} in order to position the progress bar widget
     * in the center of the screen.
     *
     * @param rootView view that will contain the progress bar.
     */
    public void setRootView(ViewGroup rootView) {
        this.rootView = rootView;
    }

    /**
     * Displays the progress bar.
     */
    public void show() {
        if (mEnableProgressBar) {
            mIsShowing = true;
            mHandler.removeCallbacks(runnable);
            if (mProgressBarView != null) {
                cancelAlphaAnimator();
                mProgressBarView.animate().cancel();
            }
            mHandler.postDelayed(runnable, mInitialDelay);
        }
    }

    /**
     * Hides the progress bar.
     */
    public void hide() {
        mIsShowing = false;
        mHandler.removeCallbacks(runnable);
        if (mProgressBarView == null) {
            return;
        }
        cancelAlphaAnimator();
        mProgressBarView.animate().cancel();
        if (!MotionSpec.areAnimationsEnabled(mProgressBarView.getContext())
                || !ViewCompat.isAttachedToWindow(mProgressBarView)) {
            finishHide();
            return;
        }
        mProgressBarView.animate()
                .alpha(0f)
                .scaleX(0.92f)
                .scaleY(0.92f)
                .setDuration(MotionSpec.DURATION_FAST_MS)
                .setInterpolator(MotionSpec.accelerate())
                .withEndAction(this::finishHide)
                .start();
    }

    private void finishHide() {
        if (mIsShowing || mProgressBarView == null) {
            return;
        }
        if (mUserProvidedProgressBar) {
            mProgressBarView.setVisibility(View.INVISIBLE);
            mProgressBarView.setAlpha(1f);
            mProgressBarView.setScaleX(1f);
            mProgressBarView.setScaleY(1f);
        } else if (rootView != null) {
            rootView.removeView(mProgressBarView);
            mProgressBarView = null;
        }
    }

    /**
     * Sets a custom view to be shown in place of the default {@link ProgressBar}. This
     * view must have a parent. Once set, we maintain the visibility property of this view.
     *
     * @param progressBarView custom view that will be shown to indicate progress.
     */
    public void setProgressBarView(View progressBarView) {
        if (progressBarView.getParent() == null) {
            throw new IllegalArgumentException("Must have a parent");
        }

        this.mProgressBarView = progressBarView;
        this.mProgressBarView.setVisibility(View.INVISIBLE);
        mUserProvidedProgressBar = true;
    }

    /**
     * Returns the initial delay.
     */
    public long getInitialDelay() {
        return mInitialDelay;
    }

    /**
     * Sets the initial delay. Progress bar will be shown after this delay has elapsed.
     *
     * @param initialDelay millisecond representing the initial delay.
     */
    public void setInitialDelay(long initialDelay) {
        this.mInitialDelay = initialDelay;
    }

    /**
     * Disables progress bar.
     */
    public void disableProgressBar() {
        mEnableProgressBar = false;
    }

    /**
     * Enables progress bar.
     */
    public void enableProgressBar() {
        mEnableProgressBar = true;
    }
}
