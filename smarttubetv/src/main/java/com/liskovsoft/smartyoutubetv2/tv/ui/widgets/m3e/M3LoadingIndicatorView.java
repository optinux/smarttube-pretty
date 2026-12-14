package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.m3e;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Build;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.LinearInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.util.M3Motion;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

/**
 * Material 3 Expressive Contained Loading Indicator.
 * Renders a circular {@code primaryContainer} badge housing a 60fps morphing and rotating
 * geometric shape in {@code onPrimaryContainer} with zero per-frame allocations.
 */
public class M3LoadingIndicatorView extends View {
    private static final float DEFAULT_SIZE_DP = 56f;
    private static final float TV_REDESIGN_SIZE_DP = 64f;
    private static final float SHAPE_RADIUS_RATIO = 0.62f;
    private static final long CYCLE_DURATION_MS = 4200L;

    private static final int VERTEX_COUNT = 48;
    private static final int PROFILE_COUNT = 6;

    // Precomputed polar trig & normalized radius profiles for 6 expressive shapes:
    // 0: SoftBurst (8-lobe), 1: Clover (4-lobe), 2: Cookie (6-lobe),
    // 3: Rounded Diamond (4-lobe), 4: Pill/Oval (2-lobe), 5: Flower (5-lobe).
    private static final float[] COS_THETA = new float[VERTEX_COUNT];
    private static final float[] SIN_THETA = new float[VERTEX_COUNT];
    private static final float[][] PROFILE_RADII = new float[PROFILE_COUNT][VERTEX_COUNT];

    static {
        final int[] lobes = {8, 4, 6, 4, 2, 5};
        final float[] amps = {0.14f, 0.24f, 0.16f, 0.20f, 0.28f, 0.20f};
        final double[] phases = {0.0, Math.PI * 0.25, 0.0, 0.0, 0.0, 0.0};

        for (int i = 0; i < VERTEX_COUNT; i++) {
            double theta = (2.0 * Math.PI * i) / VERTEX_COUNT;
            COS_THETA[i] = (float) Math.cos(theta);
            SIN_THETA[i] = (float) Math.sin(theta);

            for (int p = 0; p < PROFILE_COUNT; p++) {
                float amp = amps[p];
                float raw = 1f + amp * (float) Math.cos(lobes[p] * (theta + phases[p]));
                PROFILE_RADII[p][i] = raw / (1f + amp);
            }
        }
    }

    private final Paint mContainerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mShapePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mShapePath = new Path();
    private final float[] mX = new float[VERTEX_COUNT];
    private final float[] mY = new float[VERTEX_COUNT];

    private int mDefaultSizePx;
    private float mPhase;
    private boolean mAttached;
    private ValueAnimator mAnimator;

    private final ValueAnimator.AnimatorUpdateListener mUpdateListener = animation -> {
        mPhase = (Float) animation.getAnimatedValue();
        invalidate();
    };

    public M3LoadingIndicatorView(Context context) {
        this(context, null);
    }

    public M3LoadingIndicatorView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public M3LoadingIndicatorView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        float density = context.getResources().getDisplayMetrics().density;
        float sizeDp = ViewUtil.isTvRedesignEnabled(context) ? TV_REDESIGN_SIZE_DP : DEFAULT_SIZE_DP;
        mDefaultSizePx = Math.round(sizeDp * density);

        mContainerPaint.setStyle(Paint.Style.FILL);
        mShapePaint.setStyle(Paint.Style.FILL);

        if (Build.VERSION.SDK_INT >= 21) {
            setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    int w = view.getWidth();
                    int h = view.getHeight();
                    if (w > 0 && h > 0) {
                        int d = Math.min(w, h);
                        int left = (w - d) / 2;
                        int top = (h - d) / 2;
                        outline.setOval(left, top, left + d, top + d);
                    }
                }
            });
        }

        refreshThemeColors();
    }

    public void setIndicatorSizeDp(float sizeDp) {
        float density = getResources().getDisplayMetrics().density;
        int newSizePx = Math.round(sizeDp * density);
        if (mDefaultSizePx != newSizePx) {
            mDefaultSizePx = newSizePx;
            requestLayout();
        }
    }

    public void refreshThemeColors() {
        Context ctx = getContext();
        int containerColor = ViewUtil.getThemeColor(
                ctx, R.attr.m3PrimaryContainer, R.color.m3_grey_primary_container);
        int shapeColor = ViewUtil.getThemeColor(
                ctx, R.attr.m3OnPrimaryContainer, R.color.m3_grey_on_primary_container);
        mContainerPaint.setColor(containerColor);
        mShapePaint.setColor(shapeColor);
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(
                resolveSize(mDefaultSizePx, widthMeasureSpec),
                resolveSize(mDefaultSizePx, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float containerRadius = Math.min(w, h) * 0.5f;
        canvas.drawCircle(cx, cy, containerRadius, mContainerPaint);

        float shapeBaseR = containerRadius * SHAPE_RADIUS_RATIO;
        float scaled = mPhase * PROFILE_COUNT;
        int idxA = ((int) scaled) % PROFILE_COUNT;
        if (idxA < 0) {
            idxA += PROFILE_COUNT;
        }
        int idxB = (idxA + 1) % PROFILE_COUNT;
        float localT = scaled - (float) Math.floor(scaled);
        float easedT = localT * localT * (3f - 2f * localT);
        float invT = 1f - easedT;

        float[] radiiA = PROFILE_RADII[idxA];
        float[] radiiB = PROFILE_RADII[idxB];
        for (int i = 0; i < VERTEX_COUNT; i++) {
            float r = shapeBaseR * (radiiA[i] * invT + radiiB[i] * easedT);
            mX[i] = cx + r * COS_THETA[i];
            mY[i] = cy + r * SIN_THETA[i];
        }

        mShapePath.rewind();
        float startX = (mX[VERTEX_COUNT - 1] + mX[0]) * 0.5f;
        float startY = (mY[VERTEX_COUNT - 1] + mY[0]) * 0.5f;
        mShapePath.moveTo(startX, startY);
        for (int i = 0; i < VERTEX_COUNT; i++) {
            int next = (i + 1) % VERTEX_COUNT;
            float midX = (mX[i] + mX[next]) * 0.5f;
            float midY = (mY[i] + mY[next]) * 0.5f;
            mShapePath.quadTo(mX[i], mY[i], midX, midY);
        }
        mShapePath.close();

        canvas.save();
        canvas.rotate(mPhase * 360f, cx, cy);
        canvas.drawPath(mShapePath, mShapePaint);
        canvas.restore();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        mAttached = true;
        updateAnimationState();
    }

    @Override
    protected void onDetachedFromWindow() {
        mAttached = false;
        stopAnimation();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        updateAnimationState();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        updateAnimationState();
    }

    private void updateAnimationState() {
        boolean shouldRun = mAttached
                && getWindowVisibility() == VISIBLE
                && isShown()
                && M3Motion.areAnimationsEnabled(getContext());
        if (shouldRun) {
            startAnimation();
        } else {
            stopAnimation();
            if (!M3Motion.areAnimationsEnabled(getContext()) && mPhase != 0f) {
                mPhase = 0f;
                invalidate();
            }
        }
    }

    private void startAnimation() {
        if (mAnimator != null && mAnimator.isRunning()) {
            return;
        }
        if (mAnimator == null) {
            mAnimator = ValueAnimator.ofFloat(0f, 1f);
            mAnimator.setDuration(CYCLE_DURATION_MS);
            mAnimator.setRepeatCount(ValueAnimator.INFINITE);
            mAnimator.setRepeatMode(ValueAnimator.RESTART);
            mAnimator.setInterpolator(new LinearInterpolator());
            mAnimator.addUpdateListener(mUpdateListener);
        }
        mAnimator.start();
    }

    private void stopAnimation() {
        if (mAnimator != null) {
            mAnimator.cancel();
            mAnimator = null;
        }
    }
}
