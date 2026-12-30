/*
 * Copyright (C) 2017 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.liskovsoft.smartyoutubetv2.tv.ui.mod.leanback.misc;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.Build.VERSION;
import android.os.Bundle;
import android.util.AttributeSet;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import androidx.annotation.RestrictTo;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.leanback.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.SeekBarSegment;
import com.liskovsoft.smartyoutubetv2.tv.util.M3Motion;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

import java.util.ArrayList;
import java.util.List;

import static androidx.annotation.RestrictTo.Scope.LIBRARY_GROUP;

/**
 * Replacement of SeekBar, has two bar heights and two thumb size when focused/not_focused.
 * The widget does not deal with KeyEvent, it's client's responsibility to set a key listener.
 * @hide
 */
@RestrictTo(LIBRARY_GROUP)
public final class SeekBar extends View {
    /**
     * @hide
     */
    @RestrictTo(LIBRARY_GROUP)
    public abstract static class AccessibilitySeekListener {
        /**
         * Called to perform AccessibilityNodeInfoCompat.ACTION_SCROLL_FORWARD
         */
        public abstract boolean onAccessibilitySeekForward();
        /**
         * Called to perform AccessibilityNodeInfoCompat.ACTION_SCROLL_BACKWARD
         */
        public abstract boolean onAccessibilitySeekBackward();
        /**
         * Touch event handling
         */
        public abstract boolean onAccessibilitySeekProgress(int progress);
    }

    private static class SeekBarRectangle {
        public final RectF rect = new RectF();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    }

    private final RectF mProgressRect = new RectF();
    private final RectF mSecondProgressRect = new RectF();
    private final RectF mBackgroundRect = new RectF();
    private final RectF mSegmentRect = new RectF();
    private final RectF mKnobRect = new RectF();
    private final RectF mHaloRect = new RectF();
    private final RectF mShadowRect = new RectF();
    private final Path mTrackClipPath = new Path();
    private final Path mSegmentPath = new Path();
    private final float[] mSegmentRadii = new float[8];
    private final Paint mSecondProgressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mProgressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mBackgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mKnobPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mKnobHaloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mKnobShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mStopIndicatorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private int mProgress;
    private int mSecondProgress;
    private int mMax;
    private int mKnobx;
    private int mLastWidth = -1;
    private int mLastHeight = -1;
    private int mLastKnobx = Integer.MIN_VALUE;
    private float mLastVerticalPadding = Float.NaN;
    private float mLastTrackLeft = Float.NaN;
    private float mLastTrackRight = Float.NaN;
    private float mLastSpatialFocusFraction = Float.NaN;
    private float mLastEffectsFocusFraction = Float.NaN;
    private float mLastPressFraction = Float.NaN;
    private float mLastProgressRight = Float.NaN;
    private float mLastSecondRight = Float.NaN;
    private float mClipPathLeft = Float.NaN;
    private float mClipPathTop = Float.NaN;
    private float mClipPathRight = Float.NaN;
    private float mClipPathBottom = Float.NaN;
    private float mClipPathRadius = Float.NaN;

    private int mActiveRadius;
    private int mBarHeight;
    private int mActiveBarHeight;
    private final float mDensity;
    private final float mHaloExpandMaxPx;
    private final float mShadowOffsetPx;
    private final float mShadowRadiusExtraPx;
    private final float mStopIndicatorRadiusPx;
    private final float mStopIndicatorHideDistPx;
    private final float mInnerCornerRadiusPx;
    private final float mHandleWidthPx;
    private final float mHandlePressedWidthPx;
    private final float mHandleHeightPx;
    private final float mHandleGapPx;
    private float mRestingDotRadiusPx;
    private float mTrackHorizontalInsetPx;
    private final boolean mTvRedesignEnabled;
    private final int mUnfocusedKnobColor;
    private int mFocusedKnobColor;
    private int mHaloBaseColor;
    private float mSpatialFocusFraction;
    private float mEffectsFocusFraction;
    private float mPressFraction;
    private boolean mHandlePressedState;
    private boolean mIsKeySeeking;
    private ValueAnimator mSpatialFocusAnimator;
    private ValueAnimator mEffectsFocusAnimator;
    private ValueAnimator mPressAnimator;
    private final List<SeekBarRectangle> mSeekBarRectangles = new ArrayList<>();
    private List<SeekBarSegment> mSegments;

    private AccessibilitySeekListener mAccessibilitySeekListener;

    public SeekBar(Context context, AttributeSet attrs) {
        super(context, attrs);
        setWillNotDraw(false);
        int trackBase = ViewUtil.getThemeColor(
                context, com.liskovsoft.smartyoutubetv2.tv.R.attr.m3OnSurfaceVariant,
                com.liskovsoft.smartyoutubetv2.tv.R.color.m3_seekbar_track);
        mBackgroundPaint.setColor(Color.argb(
                102, Color.red(trackBase), Color.green(trackBase), Color.blue(trackBase)));
        mSecondProgressPaint.setColor(ViewUtil.getThemeColor(
                context, R.attr.playbackProgressSecondaryColor,
                com.liskovsoft.smartyoutubetv2.tv.R.color.m3_seekbar_buffer));
        mProgressPaint.setColor(ViewUtil.getThemeColor(
                context, R.attr.playbackProgressPrimaryColor,
                com.liskovsoft.smartyoutubetv2.tv.R.color.m3_grey_accent_red));
        mTvRedesignEnabled = ViewUtil.isTvRedesignEnabled(context);
        mUnfocusedKnobColor = ViewUtil.getThemeColor(
                context, com.liskovsoft.smartyoutubetv2.tv.R.attr.m3OnSurface,
                com.liskovsoft.smartyoutubetv2.tv.R.color.m3_seekbar_knob);
        mHaloBaseColor = ViewUtil.getThemeColor(
                context, com.liskovsoft.smartyoutubetv2.tv.R.attr.m3Primary,
                mTvRedesignEnabled
                        ? com.liskovsoft.smartyoutubetv2.tv.R.color.m3_grey_primary
                        : com.liskovsoft.smartyoutubetv2.tv.R.color.m3_seekbar_knob);
        mFocusedKnobColor = mTvRedesignEnabled ? mHaloBaseColor : Color.WHITE;
        mKnobPaint.setColor(mUnfocusedKnobColor);
        mKnobHaloPaint.setColor(Color.argb(
                0, Color.red(mHaloBaseColor), Color.green(mHaloBaseColor), Color.blue(mHaloBaseColor)));
        mStopIndicatorPaint.setColor(mProgressPaint.getColor());
        mKnobShadowPaint.setColor(0x4D000000);
        mDensity = context.getResources().getDisplayMetrics().density;
        mHaloExpandMaxPx = (mTvRedesignEnabled ? 3.5f : 3f) * mDensity;
        mScaledTouchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        mShadowOffsetPx = 0.75f * mDensity;
        mShadowRadiusExtraPx = 1.25f * mDensity;
        mStopIndicatorRadiusPx = 2f * mDensity; // 4dp M3 Expressive end stop indicator
        mStopIndicatorHideDistPx = 12f * mDensity;
        mInnerCornerRadiusPx = 2f * mDensity;
        mHandleWidthPx = 4.5f * mDensity;
        mHandlePressedWidthPx = 2.5f * mDensity;
        mHandleHeightPx = 22f * mDensity;
        mHandleGapPx = 3.5f * mDensity;
        int dimenBarHeight = context.getResources().getDimensionPixelSize(
                R.dimen.lb_playback_transport_progressbar_bar_height);
        int dimenActiveBarHeight = context.getResources().getDimensionPixelSize(
                R.dimen.lb_playback_transport_progressbar_active_bar_height);
        mBarHeight = mTvRedesignEnabled
                ? Math.max(dimenBarHeight, Math.round(6f * mDensity))
                : dimenBarHeight;
        mActiveBarHeight = mTvRedesignEnabled
                ? Math.max(dimenActiveBarHeight, Math.round(10f * mDensity))
                : dimenActiveBarHeight;
        mActiveRadius = context.getResources().getDimensionPixelSize(
                R.dimen.lb_playback_transport_progressbar_active_radius);
        mRestingDotRadiusPx = mBarHeight / 2f + 1.5f * mDensity;
        mTrackHorizontalInsetPx = computeTrackHorizontalInsetPx();
    }

    private float computeTrackHorizontalInsetPx() {
        float haloPadMax = (mHandleWidthPx / 2f + mHaloExpandMaxPx) + mShadowRadiusExtraPx;
        float baseInset = Math.max(Math.max(mBarHeight / 2f, mRestingDotRadiusPx), haloPadMax);
        if (mTvRedesignEnabled) {
            float tvMinInset = Math.max(12f * mDensity, haloPadMax + 2f * mDensity);
            return Math.max(Math.max(baseInset, mActiveRadius + mHaloExpandMaxPx), tvMinInset);
        }
        return Math.max(baseInset, mActiveRadius);
    }

    private float getTrackLeft() {
        return getPaddingLeft() + mTrackHorizontalInsetPx;
    }

    private float getTrackRight(int width) {
        return Math.max(getTrackLeft(), width - getPaddingRight() - mTrackHorizontalInsetPx);
    }

    /**
     * Set radius in pixels for thumb when SeekBar is focused.
     */
    public void setActiveRadius(int radius) {
        mActiveRadius = radius;
        mTrackHorizontalInsetPx = computeTrackHorizontalInsetPx();
        calculate();
        if (mSegments != null) {
            calculateSegments(mSegments);
        }
    }

    /**
     * Set horizontal bar height in pixels when SeekBar is not focused.
     */
    public void setBarHeight(int barHeight) {
        mBarHeight = barHeight;
        mRestingDotRadiusPx = mBarHeight / 2f + 1.5f * mDensity;
        mTrackHorizontalInsetPx = computeTrackHorizontalInsetPx();
        calculate();
        if (mSegments != null) {
            calculateSegments(mSegments);
        }
    }

    /**
     * Set horizontal bar height in pixels when SeekBar is focused.
     */
    public void setActiveBarHeight(int activeBarHeight) {
        mActiveBarHeight = activeBarHeight;
        calculate();
    }

    @Override
    protected void onFocusChanged(boolean gainFocus,
            int direction, Rect previouslyFocusedRect) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect);
        if (!gainFocus) {
            mIsKeySeeking = false;
            updateHandlePressState();
        }
        animateFocus(gainFocus);
    }

    @Override
    public void setPressed(boolean pressed) {
        super.setPressed(pressed);
        updateHandlePressState();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event != null) {
            int keyCode = event.getKeyCode();
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                    || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                    || keyCode == KeyEvent.KEYCODE_MEDIA_REWIND
                    || keyCode == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD
                    || keyCode == KeyEvent.KEYCODE_MINUS
                    || keyCode == KeyEvent.KEYCODE_PLUS) {
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    if (!mIsKeySeeking) {
                        mIsKeySeeking = true;
                        updateHandlePressState();
                    }
                } else if (event.getAction() == KeyEvent.ACTION_UP) {
                    if (mIsKeySeeking) {
                        mIsKeySeeking = false;
                        updateHandlePressState();
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelFocusAnimators();
        if (mPressAnimator != null) {
            mPressAnimator.cancel();
            mPressAnimator = null;
        }
        mIsKeySeeking = false;
        super.onDetachedFromWindow();
    }

    private void cancelFocusAnimators() {
        if (mSpatialFocusAnimator != null) {
            mSpatialFocusAnimator.cancel();
            mSpatialFocusAnimator = null;
        }
        if (mEffectsFocusAnimator != null) {
            mEffectsFocusAnimator.cancel();
            mEffectsFocusAnimator = null;
        }
    }

    private void animateFocus(boolean gainFocus) {
        cancelFocusAnimators();
        float target = gainFocus ? 1f : 0f;
        if (!M3Motion.areAnimationsEnabled(getContext()) || !ViewCompat.isAttachedToWindow(this)) {
            mSpatialFocusFraction = target;
            mEffectsFocusFraction = target;
            calculate();
            return;
        }
        mSpatialFocusAnimator = ValueAnimator.ofFloat(mSpatialFocusFraction, target);
        mSpatialFocusAnimator.setDuration(M3Motion.SPRING_FAST_SPATIAL_MS);
        mSpatialFocusAnimator.setInterpolator(M3Motion.fastSpatial());
        mSpatialFocusAnimator.addUpdateListener(animation -> {
            mSpatialFocusFraction = (float) animation.getAnimatedValue();
            calculate();
        });
        mSpatialFocusAnimator.start();

        mEffectsFocusAnimator = ValueAnimator.ofFloat(mEffectsFocusFraction, target);
        mEffectsFocusAnimator.setDuration(M3Motion.SPRING_FAST_EFFECTS_MS);
        mEffectsFocusAnimator.setInterpolator(M3Motion.fastEffects());
        mEffectsFocusAnimator.addUpdateListener(animation -> {
            mEffectsFocusFraction = (float) animation.getAnimatedValue();
            calculate();
        });
        mEffectsFocusAnimator.start();
    }

    private void updateHandlePressState() {
        boolean pressed = isPressed() || mIsDragging || mIsKeySeeking;
        if (pressed == mHandlePressedState) {
            return;
        }
        mHandlePressedState = pressed;
        if (mPressAnimator != null) {
            mPressAnimator.cancel();
            mPressAnimator = null;
        }
        float target = pressed ? 1f : 0f;
        if (!M3Motion.areAnimationsEnabled(getContext()) || !ViewCompat.isAttachedToWindow(this)) {
            mPressFraction = target;
            calculate();
            return;
        }
        mPressAnimator = ValueAnimator.ofFloat(mPressFraction, target);
        mPressAnimator.setDuration(M3Motion.SPRING_FAST_SPATIAL_MS);
        mPressAnimator.setInterpolator(M3Motion.fastSpatial());
        mPressAnimator.addUpdateListener(animation -> {
            mPressFraction = (float) animation.getAnimatedValue();
            calculate();
        });
        mPressAnimator.start();
    }

    @Override
    protected void onSizeChanged(final int w, final int h, final int oldw, final int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        calculate();
        if (mSegments != null) {
            calculateSegments(mSegments);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (getWidth() <= 0 || getHeight() <= 0) {
            return;
        }
        final float spatialFraction = mSpatialFocusFraction;
        final float clampedEffects = Math.max(0f, Math.min(1f, mEffectsFocusFraction));
        final float barHeight = Math.max(2f * mDensity,
                mBarHeight + (mActiveBarHeight - mBarHeight) * spatialFraction);
        final float barRadius = barHeight / 2f;
        final float centerY = getHeight() / 2f;

        // Morph resting dot -> tall M3 Expressive vertical pill handle with track-handle gap
        // and narrow handle width slightly while pressed/scrubbing (4.5dp -> 2.5dp)
        final float restingDiameter = mRestingDotRadiusPx * 2f;
        final float focusedHandleW = Math.max(1.5f * mDensity,
                mHandleWidthPx + (mHandlePressedWidthPx - mHandleWidthPx) * mPressFraction);
        final float halfW = Math.max(1f * mDensity,
                (restingDiameter + (focusedHandleW - restingDiameter) * spatialFraction) / 2f);
        final float halfH = Math.max(1f * mDensity, Math.min(
                centerY - mShadowRadiusExtraPx,
                (restingDiameter + (mHandleHeightPx - restingDiameter) * spatialFraction) / 2f));
        final float handleCornerR = Math.min(halfW, halfH);
        final float gapSize = Math.max(0f, mHandleGapPx * spatialFraction);
        final float gapLeft = mKnobx - halfW - gapSize;
        final float gapRight = mKnobx + halfW + gapSize;

        if (mSeekBarRectangles.isEmpty()) {
            // Fast path without canvas.clipPath: draw independent rounded segments with 2dp inner gap corners
            drawTrackNoSegments(canvas, barRadius, gapSize, gapLeft, gapRight);
        } else if (VERSION.SDK_INT >= 18) {
            final int trackSave = canvas.save();
            if (mClipPathLeft != mBackgroundRect.left
                    || mClipPathTop != mBackgroundRect.top
                    || mClipPathRight != mBackgroundRect.right
                    || mClipPathBottom != mBackgroundRect.bottom
                    || mClipPathRadius != barRadius) {
                mTrackClipPath.rewind();
                mTrackClipPath.addRoundRect(mBackgroundRect, barRadius, barRadius, Path.Direction.CW);
                mClipPathLeft = mBackgroundRect.left;
                mClipPathTop = mBackgroundRect.top;
                mClipPathRight = mBackgroundRect.right;
                mClipPathBottom = mBackgroundRect.bottom;
                mClipPathRadius = barRadius;
            }
            canvas.clipPath(mTrackClipPath);
            if (gapSize > 0.5f) {
                drawTrackSlice(canvas, mBackgroundRect.left, Math.min(mBackgroundRect.right, gapLeft), barRadius);
                if (gapRight < mBackgroundRect.right) {
                    drawTrackSlice(canvas, Math.max(mBackgroundRect.left, gapRight), mBackgroundRect.right, barRadius);
                }
            } else {
                drawTrackSlice(canvas, mBackgroundRect.left, mBackgroundRect.right, barRadius);
            }
            canvas.restoreToCount(trackSave);
        } else {
            // API 17 hardware-accelerated Canvas throws UnsupportedOperationException on clipPath().
            if (gapSize > 0.5f) {
                drawTrackSlice(canvas, mBackgroundRect.left, Math.min(mBackgroundRect.right, gapLeft), barRadius);
                if (gapRight < mBackgroundRect.right) {
                    drawTrackSlice(canvas, Math.max(mBackgroundRect.left, gapRight), mBackgroundRect.right, barRadius);
                }
            } else {
                drawTrackSlice(canvas, mBackgroundRect.left, mBackgroundRect.right, barRadius);
            }
        }

        // M3 Expressive 4dp end stop indicator at trailing edge of inactive track (hidden within ~12dp of end)
        if (mMax > 0 && (mBackgroundRect.right - mKnobx) > mStopIndicatorHideDistPx) {
            float stopX = mBackgroundRect.right - barRadius;
            if (stopX > gapRight + mStopIndicatorRadiusPx && stopX >= mBackgroundRect.left + mStopIndicatorRadiusPx) {
                int progressColor = mProgressPaint.getColor();
                int stopAlpha = Math.round(150f + 80f * clampedEffects);
                mStopIndicatorPaint.setColor(Color.argb(
                        stopAlpha,
                        Color.red(progressColor), Color.green(progressColor), Color.blue(progressColor)));
                canvas.drawCircle(stopX, centerY, mStopIndicatorRadiusPx, mStopIndicatorPaint);
            }
        }

        mKnobPaint.setColor(ColorUtils.blendARGB(
                mUnfocusedKnobColor, mFocusedKnobColor, clampedEffects));

        if (clampedEffects > 0.01f) {
            float haloExpand = mHaloExpandMaxPx * Math.max(0f, spatialFraction);
            float haloPad = (halfW + haloExpand) + mShadowRadiusExtraPx;
            float haloHalfH = Math.min(centerY, halfH + haloExpand);
            mHaloRect.set(mKnobx - haloPad, centerY - haloHalfH, mKnobx + haloPad, centerY + haloHalfH);
            int haloAlpha = Math.round((mTvRedesignEnabled ? 92 : 72) * clampedEffects);
            mKnobHaloPaint.setColor(Color.argb(
                    haloAlpha, Color.red(mHaloBaseColor), Color.green(mHaloBaseColor), Color.blue(mHaloBaseColor)));
            canvas.drawRoundRect(mHaloRect, haloPad, haloPad, mKnobHaloPaint);

            mShadowRect.set(
                    mKnobx - halfW - mShadowRadiusExtraPx,
                    centerY - halfH + mShadowOffsetPx - mShadowRadiusExtraPx * 0.4f,
                    mKnobx + halfW + mShadowRadiusExtraPx,
                    centerY + halfH + mShadowOffsetPx + mShadowRadiusExtraPx * 0.6f);
            int shadowAlpha = Math.round(77 * clampedEffects);
            mKnobShadowPaint.setColor(Color.argb(shadowAlpha, 0, 0, 0));
            canvas.drawRoundRect(mShadowRect, handleCornerR + mShadowRadiusExtraPx, handleCornerR + mShadowRadiusExtraPx, mKnobShadowPaint);
        }

        mKnobRect.set(mKnobx - halfW, centerY - halfH, mKnobx + halfW, centerY + halfH);
        canvas.drawRoundRect(mKnobRect, handleCornerR, handleCornerR, mKnobPaint);
    }

    private void drawTrackNoSegments(
            Canvas canvas, float barRadius, float gapSize, float gapLeft, float gapRight) {
        final float top = mBackgroundRect.top;
        final float bottom = mBackgroundRect.bottom;
        final float trackLeft = mBackgroundRect.left;
        final float trackRight = mBackgroundRect.right;
        if (trackRight <= trackLeft) {
            return;
        }
        if (gapSize <= 0.5f) {
            // Resting continuous pill track: pure drawRoundRect without clipPath
            canvas.drawRoundRect(mBackgroundRect, barRadius, barRadius, mBackgroundPaint);
            if (mSecondProgressRect.right > trackLeft) {
                float bufLeft = mProgressPaint.getAlpha() == 255
                        ? trackLeft
                        : Math.max(trackLeft, mProgressRect.right);
                if (mSecondProgressRect.right > bufLeft) {
                    mSegmentRect.set(bufLeft, top, mSecondProgressRect.right, bottom);
                    canvas.drawRoundRect(mSegmentRect, barRadius, barRadius, mSecondProgressPaint);
                }
            }
            if (mProgressRect.right > mProgressRect.left) {
                canvas.drawRoundRect(mProgressRect, barRadius, barRadius, mProgressPaint);
            }
            return;
        }

        final float innerRadius = Math.min(mInnerCornerRadiusPx, barRadius);

        // Left (active) segment: outer pill radius on left, subtle 2dp inner radius flanking handle gap
        final float leftEnd = Math.min(trackRight, gapLeft);
        if (leftEnd > trackLeft) {
            float rightCorner = leftEnd >= trackRight - 0.5f ? barRadius : innerRadius;
            drawAsymmetricRoundRect(canvas, trackLeft, top, leftEnd, bottom, barRadius, rightCorner, mProgressPaint);
        }

        // Right (inactive + buffer) segment: subtle 2dp inner radius flanking handle gap, outer pill radius on right
        final float rightStart = Math.max(trackLeft, gapRight);
        if (rightStart < trackRight) {
            float leftCorner = rightStart <= trackLeft + 0.5f ? barRadius : innerRadius;
            drawAsymmetricRoundRect(canvas, rightStart, top, trackRight, bottom, leftCorner, barRadius, mBackgroundPaint);
            float bufferEnd = Math.min(trackRight, mSecondProgressRect.right);
            if (bufferEnd > rightStart) {
                float bufferRightCorner = bufferEnd >= trackRight - barRadius ? barRadius : innerRadius;
                drawAsymmetricRoundRect(canvas, rightStart, top, bufferEnd, bottom, leftCorner, bufferRightCorner, mSecondProgressPaint);
            }
        }
    }

    private void drawAsymmetricRoundRect(
            Canvas canvas,
            float left,
            float top,
            float right,
            float bottom,
            float leftRadius,
            float rightRadius,
            Paint paint) {
        if (right <= left || bottom <= top) {
            return;
        }
        mSegmentRect.set(left, top, right, bottom);
        if (Math.abs(leftRadius - rightRadius) < 0.25f) {
            canvas.drawRoundRect(mSegmentRect, leftRadius, leftRadius, paint);
            return;
        }
        mSegmentRadii[0] = leftRadius;
        mSegmentRadii[1] = leftRadius;
        mSegmentRadii[2] = rightRadius;
        mSegmentRadii[3] = rightRadius;
        mSegmentRadii[4] = rightRadius;
        mSegmentRadii[5] = rightRadius;
        mSegmentRadii[6] = leftRadius;
        mSegmentRadii[7] = leftRadius;
        mSegmentPath.rewind();
        mSegmentPath.addRoundRect(mSegmentRect, mSegmentRadii, Path.Direction.CW);
        canvas.drawPath(mSegmentPath, paint);
    }

    private void drawTrackSlice(Canvas canvas, float sliceLeft, float sliceRight, float barRadius) {
        if (sliceRight <= sliceLeft) {
            return;
        }
        final int sliceSave = canvas.save();
        canvas.clipRect(sliceLeft, 0, sliceRight, getHeight());

        canvas.drawRoundRect(mBackgroundRect, barRadius, barRadius, mBackgroundPaint);
        if (mSecondProgressRect.right > mSecondProgressRect.left) {
            canvas.drawRoundRect(mSecondProgressRect, barRadius, barRadius, mSecondProgressPaint);
        }
        if (mProgressRect.right > mProgressRect.left) {
            canvas.drawRoundRect(mProgressRect, barRadius, barRadius, mProgressPaint);
        }
        for (int i = 0, size = mSeekBarRectangles.size(); i < size; i++) {
            SeekBarRectangle rectangle = mSeekBarRectangles.get(i);
            if (rectangle.rect.right <= sliceLeft || rectangle.rect.left >= sliceRight) {
                continue;
            }
            // Keep SponsorBlock/chapter segment heights in lockstep with the 6dp -> 10dp focus animation.
            rectangle.rect.top = mBackgroundRect.top;
            rectangle.rect.bottom = mBackgroundRect.bottom;
            canvas.drawRect(rectangle.rect, rectangle.paint);
        }
        canvas.restoreToCount(sliceSave);
    }

    /**
     * Set progress within 0 and {@link #getMax()}
     */
    public void setProgress(int progress) {
        if (progress > mMax) {
            progress = mMax;
        } else if (progress < 0) {
            progress = 0;
        }
        mProgress = progress;
        calculate();
    }

    /**
     * Set secondary progress within 0 and {@link #getMax()}
     */
    public void setSecondaryProgress(int progress) {
        if (progress > mMax) {
            progress = mMax;
        } else if (progress < 0) {
            progress = 0;
        }
        mSecondProgress = progress;
        calculate();
    }

    /**
     * Get progress within 0 and {@link #getMax()}
     */
    public int getProgress() {
        return mProgress;
    }

    /**
     * Get secondary progress within 0 and {@link #getMax()}
     */
    public int getSecondProgress() {
        return mSecondProgress;
    }

    /**
     * Get max value.
     */
    public int getMax() {
        return mMax;
    }

    /**
     * Set max value.
     */
    public void setMax(int max) {
        this.mMax = max;
        calculate();
    }

    /**
     * Set color for progress.
     */
    public void setProgressColor(int color) {
        mProgressPaint.setColor(color);
        mStopIndicatorPaint.setColor(color);
        mHaloBaseColor = color;
        if (mTvRedesignEnabled) {
            mFocusedKnobColor = color;
        }
        invalidate();
    }

    /**
     * Set color for second progress which is usually for buffering indication.
     */
    public void setSecondaryProgressColor(int color) {
        mSecondProgressPaint.setColor(color);
    }

    /**
     * Set color for second progress which is usually for buffering indication.
     */
    public int getSecondaryProgressColor() {
        return mSecondProgressPaint.getColor();
    }

    private void calculate() {
        final float spatialFraction = mSpatialFocusFraction;
        final float clampedEffects = Math.max(0f, Math.min(1f, mEffectsFocusFraction));
        final float barHeight = Math.max(2f * mDensity,
                mBarHeight + (mActiveBarHeight - mBarHeight) * spatialFraction);

        final int width = getWidth();
        final int height = getHeight();
        final float verticalPadding = (height - barHeight) / 2f;

        final float trackLeft = getTrackLeft();
        final float trackRight = getTrackRight(width);
        final float trackWidth = Math.max(0f, trackRight - trackLeft);
        final float progressPixels = mMax > 0 ? mProgress / (float) mMax * trackWidth : 0f;
        final int newKnobx = Math.round(trackLeft + progressPixels);
        final float progressRight = mProgress > 0
                ? (mProgress >= mMax && mMax > 0 ? trackRight : Math.max(trackLeft, newKnobx))
                : trackLeft;
        final float secondProgressPixels = mMax > 0 ? mSecondProgress / (float) mMax * trackWidth : 0f;
        final float secondRight = mSecondProgress > 0
                ? Math.min(trackRight, trackLeft + secondProgressPixels)
                : progressRight;
        final float resolvedSecondRight = Math.max(progressRight, secondRight);

        final boolean boundsChanged = width != mLastWidth
                || height != mLastHeight
                || verticalPadding != mLastVerticalPadding
                || trackLeft != mLastTrackLeft
                || trackRight != mLastTrackRight;
        final boolean progressChanged = newKnobx != mLastKnobx
                || progressRight != mLastProgressRight
                || resolvedSecondRight != mLastSecondRight
                || spatialFraction != mLastSpatialFocusFraction
                || clampedEffects != mLastEffectsFocusFraction
                || mPressFraction != mLastPressFraction;

        if (!boundsChanged && !progressChanged) {
            return;
        }

        mKnobx = newKnobx;
        if (boundsChanged) {
            mBackgroundRect.set(trackLeft, verticalPadding, trackRight, height - verticalPadding);
            for (SeekBarRectangle seekBarRectangle : mSeekBarRectangles) {
                seekBarRectangle.rect.set(seekBarRectangle.rect.left, verticalPadding, seekBarRectangle.rect.right, height - verticalPadding);
            }
            mLastWidth = width;
            mLastHeight = height;
            mLastVerticalPadding = verticalPadding;
            mLastTrackLeft = trackLeft;
            mLastTrackRight = trackRight;
        }
        mProgressRect.set(trackLeft, verticalPadding, progressRight, height - verticalPadding);
        mSecondProgressRect.set(progressRight, verticalPadding, resolvedSecondRight, height - verticalPadding);

        mLastKnobx = newKnobx;
        mLastProgressRight = progressRight;
        mLastSecondRight = resolvedSecondRight;
        mLastSpatialFocusFraction = spatialFraction;
        mLastEffectsFocusFraction = clampedEffects;
        mLastPressFraction = mPressFraction;

        invalidate();
    }

    @Override
    public CharSequence getAccessibilityClassName() {
        return SeekBar.class.getName();
    }

    public void setAccessibilitySeekListener(AccessibilitySeekListener listener) {
        mAccessibilitySeekListener = listener;
    }

    @Override
    public boolean performAccessibilityAction(int action, Bundle arguments) {
        if (mAccessibilitySeekListener != null) {
            switch (action) {
                case AccessibilityNodeInfoCompat.ACTION_SCROLL_FORWARD:
                    return mAccessibilitySeekListener.onAccessibilitySeekForward();
                case AccessibilityNodeInfoCompat.ACTION_SCROLL_BACKWARD:
                    return mAccessibilitySeekListener.onAccessibilitySeekBackward();
            }
        }
        return super.performAccessibilityAction(action, arguments);
    }

    public void setSegments(List<SeekBarSegment> segments) {
        mSegments = segments;
        calculateSegments(segments);
    }

    private void calculateSegments(List<SeekBarSegment> segments) {
        mSeekBarRectangles.clear();
        if (segments == null || getWidth() <= 0) {
            invalidate();
            return;
        }

        final float barHeight = Math.max(2f * mDensity,
                mBarHeight + (mActiveBarHeight - mBarHeight) * mSpatialFocusFraction);

        final int width = getWidth();
        final int height = getHeight();
        final float verticalPadding = (height - barHeight) / 2f;

        final float trackLeft = getTrackLeft();
        final float trackRight = getTrackRight(width);
        final float trackWidth = Math.max(0f, trackRight - trackLeft);

        for (SeekBarSegment segment : segments) {
            if (segment.endProgress < 0 || segment.startProgress < 0 || segment.startProgress >= 1) {
                continue;
            }

            if (segment.endProgress > 1) {
                segment.endProgress = 1;
            }

            float rightPixels = trackLeft + segment.endProgress * trackWidth;
            float leftPixels = trackLeft + segment.startProgress * trackWidth;

            // Bookmark segment (1px width) fix
            float bookmarkWidth = mBarHeight / 2f;
            if (rightPixels - leftPixels < bookmarkWidth) {
                rightPixels = Math.min(trackRight, leftPixels + bookmarkWidth);
            }

            SeekBarRectangle rect = new SeekBarRectangle();
            rect.rect.set(leftPixels, verticalPadding, rightPixels, height - verticalPadding);
            rect.paint.setColor(segment.color);
            mSeekBarRectangles.add(rect);
        }

        invalidate();
    }

    // Touch interceptor

    private int mScaledTouchSlop;
    private int mTouchProgressOffset;
    private float mTouchDownX;
    private boolean mIsDragging;

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                mTouchDownX = event.getX();
                startDrag(event);
                break;

            case MotionEvent.ACTION_MOVE:
                if (mIsDragging) {
                    trackTouchEvent(event);
                } else {
                    final float x = event.getX();
                    if (Math.abs(x - mTouchDownX) > mScaledTouchSlop) {
                        startDrag(event);
                    }
                }
                break;

            case MotionEvent.ACTION_UP:
                if (mIsDragging) {
                    trackTouchEvent(event);
                    onStopTrackingTouch();
                    setPressed(false);
                } else {
                    // Touch up when we never crossed the touch slop threshold should
                    // be interpreted as a tap-seek to that location.
                    onStartTrackingTouch();
                    trackTouchEvent(event);
                    onStopTrackingTouch();
                }
                // ProgressBar doesn't know to repaint the thumb drawable
                // in its inactive state when the touch stops (because the
                // value has not apparently changed)
                invalidate();
                break;

            case MotionEvent.ACTION_CANCEL:
                if (mIsDragging) {
                    onStopTrackingTouch();
                    setPressed(false);
                }
                invalidate(); // see above explanation
                break;
        }
        return true;
    }

    private void startDrag(MotionEvent event) {
        setPressed(true);

        onStartTrackingTouch();
        trackTouchEvent(event);
        attemptClaimDrag();
    }

    private void setHotspot(float x, float y) {
        if (VERSION.SDK_INT < 21) {
            return;
        }

        final Drawable bg = getBackground();
        if (bg != null) {
            bg.setHotspot(x, y);
        }
    }
    
    private void trackTouchEvent(MotionEvent event) {
        final int x = Math.round(event.getX());
        final int y = Math.round(event.getY());
        final int width = getWidth();
        final float trackLeft = getTrackLeft();
        final float trackRight = getTrackRight(width);
        final float availableWidth = Math.max(1f, trackRight - trackLeft);

        final float scale;
        float progress = 0.0f;
        if (x < trackLeft) {
            scale = 0.0f;
        } else if (x > trackRight) {
            scale = 1.0f;
        } else {
            scale = (x - trackLeft) / availableWidth;
            progress = mTouchProgressOffset;
        }

        final int range = getMax() - getMin();
        progress += scale * range + getMin();

        setHotspot(x, y);
        setProgress(Math.round(progress));
        if (mAccessibilitySeekListener != null) {
            mAccessibilitySeekListener.onAccessibilitySeekProgress(mProgress);
        }
    }

    /**
     * Tries to claim the user's drag motion, and requests disallowing any
     * ancestors from stealing events in the drag.
     */
    private void attemptClaimDrag() {
        //if (mParent != null) {
        //    mParent.requestDisallowInterceptTouchEvent(true);
        //}
    }

    /**
     * This is called when the user has started touching this widget.
     */
    void onStartTrackingTouch() {
        mIsDragging = true;
        updateHandlePressState();
    }

    /**
     * This is called when the user either releases his touch or the touch is
     * canceled.
     */
    void onStopTrackingTouch() {
        mIsDragging = false;
        updateHandlePressState();
    }

    public synchronized int getMin() {
        return 0;
    }
}
