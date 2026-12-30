package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.marqueetextviewcompat;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.Build;
import android.text.Layout;
import android.text.TextUtils;
import android.text.TextUtils.TruncateAt;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Choreographer;
import android.view.Choreographer.FrameCallback;
import android.view.Display;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

@SuppressLint("AppCompatCustomView")
public class MarqueeTextViewCompat extends TextView {
    /**
     * Unit: PX
     */
    private static final int DEFAULT_SPACE = 100;

    /**
     * Unit: DP
     */
    private static final float ORIGINAL_SPEED = 0.5f; // Don't change. The original marquee speed.
    private static final float DEFAULT_SPEED = ORIGINAL_SPEED * 2;
    private static final float BASE_FPS = 60f;
    private static final int MAX_HARDWARE_LAYER_WIDTH_PX = 4096;
    private static volatile int sCachedFps;

    private int mFps = 60;

    private boolean mIsTextFullyVisible = true;

    /*
     * Lazily instantiated internal TextView used only while marquee scrolling is active
     * so static cards do not pay extra View, measurement, layout, or hardware layer costs.
     */
    private TextView mTextView;
    private boolean mTextViewDirty = true;
    private boolean mHasBackgroundColor;
    private int mBackgroundColor;

    private final FrameCallback mFrameCallback = new FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            if (!mIsScrolling || !mAttached || getWindowVisibility() != VISIBLE || !isShown()) {
                stopScroll();
                return;
            }
            if (getLayoutDirection() == LAYOUT_DIRECTION_RTL) {
                mLeftX += BASE_FPS / mFps * mSpeed;
            } else {
                mLeftX -= BASE_FPS / mFps * mSpeed;
            }

            //invalidate();
            postInvalidateOnAnimation();
            Choreographer.getInstance().postFrameCallback(this);
        }
    };

    private float mLeftX = 0f;

    /**
     * Minimum spacing distance between head and tail when scrolling text
     */
    private int mSpace = DEFAULT_SPACE;

    /**
     * Text scrolling speed
     */
    private float mSpeed = ORIGINAL_SPEED * 2;

    // Focus handling vars
    private boolean mAttached;
    private boolean mLaidOut;
    private boolean mIsMarqueeEnabled;
    private boolean mIsScrolling;

    public MarqueeTextViewCompat(Context context) {
        super(context);
        init(null);
    }

    public MarqueeTextViewCompat(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(attrs);
    }

    public MarqueeTextViewCompat(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(attrs);
    }

    private void init(@Nullable AttributeSet attrs) {
        if (Build.VERSION.SDK_INT <= 19) {
            //super.setHorizontallyScrolling(true); // Android 4: Broken grid layout fix
            super.setEllipsize(TruncateAt.END);
            return;
        }

        if (attrs != null) {
            TypedArray typedArray = getContext().obtainStyledAttributes(attrs, R.styleable.MarqueeTextViewCompat);
            mSpace = typedArray.getDimensionPixelSize(
                    R.styleable.MarqueeTextViewCompat_space,
                    DEFAULT_SPACE
            );
            float speedDp = typedArray.getFloat(
                    R.styleable.MarqueeTextViewCompat_speed, DEFAULT_SPEED
            );
            mSpeed = dpToPx(speedDp, getContext());
            typedArray.recycle();
        } else {
            mSpeed = dpToPx(DEFAULT_SPEED, getContext());
        }

        super.setEllipsize(TruncateAt.END); // Important: disable marquee on the container view

        ViewUtil.fixApi28BrokenGridNavigation(this);
    }

    private void ensureMarqueeTextView() {
        if (mTextView != null) {
            return;
        }
        mTextView = new TextView(getContext());
        mTextView.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        mTextView.setMaxLines(1);
        mTextView.setMaxWidth(Integer.MAX_VALUE);
        mTextView.setEllipsize(TruncateAt.END);
        mTextViewDirty = true;
    }

    private void syncMarqueeTextView() {
        if (mTextView == null) {
            return;
        }
        mTextView.setText(getText());
        mTextView.setTextSize(TypedValue.COMPLEX_UNIT_PX, getTextSize());
        mTextView.setTypeface(getTypeface());
        ColorStateList colors = getTextColors();
        if (colors != null) {
            mTextView.setTextColor(colors);
        } else {
            mTextView.setTextColor(getCurrentTextColor());
        }
        mTextView.setPaintFlags(getPaintFlags());
        if (Build.VERSION.SDK_INT >= 21) {
            mTextView.setLetterSpacing(getLetterSpacing());
            mTextView.setFontFeatureSettings(getFontFeatureSettings());
        }
        if (Build.VERSION.SDK_INT >= 28) {
            mTextView.setFallbackLineSpacing(isFallbackLineSpacing());
        }
        mTextView.setIncludeFontPadding(getIncludeFontPadding());
        mTextView.setGravity(getGravity());
        mTextView.setLayoutDirection(getLayoutDirection());
        mTextView.setTextDirection(getTextDirection());
        mTextView.setTextAlignment(getTextAlignment());
        // Horizontal padding is applied via clip bounds in onDraw so scrolling text stays inside the pill.
        mTextView.setPadding(0, getPaddingTop(), 0, getPaddingBottom());
        if (getShadowRadius() > 0f) {
            mTextView.setShadowLayer(getShadowRadius(), getShadowDx(), getShadowDy(), getShadowColor());
        }
        if (mHasBackgroundColor) {
            mTextView.setBackgroundColor(mBackgroundColor);
        }
    }

    private void layoutMarqueeTextView() {
        if (mTextView == null) {
            return;
        }
        int height = getHeight();
        if (height <= 0) {
            height = getMeasuredHeight();
        }
        int heightSpec = MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY);
        mTextView.measure(MeasureSpec.UNSPECIFIED, heightSpec);
        mTextView.layout(0, 0, mTextView.getMeasuredWidth(), height);
    }

    @Override
    public void setText(CharSequence text, BufferType type) {
        CharSequence previous = getText();
        super.setText(text, type);
        if (!TextUtils.equals(previous, text)) {
            mLeftX = 0f;
            mTextViewDirty = true;
            stopScroll();
            if (mTextView != null && !isStaticMode()) {
                mTextView.setText(text);
            }
            if (mLaidOut && !isLayoutRequested()) {
                requestLayout();
            }
        }
    }

    @Override
    public void setTextSize(int unit, float size) {
        super.setTextSize(unit, size);
        mTextViewDirty = true;
        if (mTextView != null && !isStaticMode()) {
            mTextView.setTextSize(unit, size);
            if (!isLayoutRequested()) {
                requestLayout();
            }
        }
    }

    @Override
    public void setTypeface(@Nullable Typeface tf) {
        super.setTypeface(tf);
        mTextViewDirty = true;
        if (mTextView != null && !isStaticMode()) {
            mTextView.setTypeface(tf);
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        if (mTextView != null && !isStaticMode()) {
            mTextView.measure(MeasureSpec.UNSPECIFIED, heightMeasureSpec);
        }
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (Build.VERSION.SDK_INT <= 19) {
            return;
        }
        mLaidOut = true;
        updateTextFullyVisible();
        if (changed) {
            mTextViewDirty = true;
        }
        if (!isStaticMode()) {
            ensureMarqueeTextView();
            if (mTextViewDirty) {
                syncMarqueeTextView();
                mTextViewDirty = false;
            }
            layoutMarqueeTextView();
        }
        updateMarquee();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (isStaticMode() || !mIsScrolling || mTextView == null) {
            // When static or waiting for the initial marquee delay, draw cleanly ellipsized text.
            super.onDraw(canvas);
            return;
        }

        int clipLeft = getPaddingLeft();
        int clipRight = getWidth() - getPaddingRight();
        if (clipRight <= clipLeft) {
            return;
        }

        int save = canvas.save();
        canvas.clipRect(clipLeft, 0, clipRight, getHeight());
        if (getLayoutDirection() == LAYOUT_DIRECTION_RTL) {
            onDrawRTL(canvas, clipLeft, clipRight);
        } else {
            onDrawLTR(canvas, clipLeft, clipRight);
        }
        canvas.restoreToCount(save);
    }

    private void onDrawLTR(Canvas canvas, int clipLeft, int clipRight) {
        int textWidth = mTextView.getMeasuredWidth();
        if (textWidth <= 0) {
            return;
        }
        int visibleWidth = clipRight - clipLeft;
        float cycle = textWidth + mSpace;

        // When left shift exceeds actual text length + space, reset mLeftX to create loop scrolling
        if (mLeftX <= -cycle) {
            mLeftX += cycle;
        }

        int save = canvas.save();
        canvas.translate(clipLeft + mLeftX, 0f);
        mTextView.draw(canvas);
        canvas.restoreToCount(save);

        // When the first copy leaves room on the right, draw a second copy for seamless looping
        if (mLeftX + cycle < visibleWidth) {
            int save2 = canvas.save();
            canvas.translate(clipLeft + mLeftX + cycle, 0f);
            mTextView.draw(canvas);
            canvas.restoreToCount(save2);
        }
    }

    private void onDrawRTL(Canvas canvas, int clipLeft, int clipRight) {
        int textWidth = mTextView.getMeasuredWidth();
        if (textWidth <= 0) {
            return;
        }
        float cycle = textWidth + mSpace;

        // When right shift exceeds actual text length + space, reset mLeftX to create loop scrolling
        if (mLeftX >= cycle) {
            mLeftX -= cycle;
        }

        float firstLeft = clipRight - textWidth + mLeftX;
        int save = canvas.save();
        canvas.translate(firstLeft, 0f);
        mTextView.draw(canvas);
        canvas.restoreToCount(save);

        // When the first copy leaves room on the left, draw a second copy for seamless looping
        if (firstLeft - mSpace > clipLeft) {
            int save2 = canvas.save();
            canvas.translate(firstLeft - cycle, 0f);
            mTextView.draw(canvas);
            canvas.restoreToCount(save2);
        }
    }

    private void updateFps() {
        updateFps(false);
    }

    private void updateFps(boolean force) {
        int cached = sCachedFps;
        if (!force && cached > 0) {
            mFps = cached;
            return;
        }
        int fps = 60;
        try {
            float refreshRate = 0f;
            if (Build.VERSION.SDK_INT >= 30) {
                Display display = getDisplay();
                if (display == null) {
                    display = getContext().getDisplay();
                }
                if (display != null) {
                    refreshRate = display.getRefreshRate();
                }
            } else {
                WindowManager windowManager =
                        (WindowManager) getContext().getSystemService(Context.WINDOW_SERVICE);
                if (windowManager != null && windowManager.getDefaultDisplay() != null) {
                    refreshRate = windowManager.getDefaultDisplay().getRefreshRate();
                }
            }
            if (refreshRate >= 15f) {
                fps = Math.round(refreshRate);
            }
        } catch (Exception ignored) {
            // Fallback to 60fps
        }
        sCachedFps = fps;
        mFps = fps;
    }

    private void updateTextFullyVisible() {
        mIsTextFullyVisible = true;

        // Android 4: Broken grid layout fix
        if (Build.VERSION.SDK_INT <= 19) return;

        Layout layout = getLayout();
        if (layout == null) return;

        int lines = layout.getLineCount();
        for (int i = 0; i < lines; i++) {
            if (layout.getEllipsisCount(i) > 0) {
                mIsTextFullyVisible = false;
                break;
            }
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();

        mAttached = false;
        stopScroll();
        if (mTextView != null && mTextView.getLayerType() != View.LAYER_TYPE_NONE) {
            mTextView.setLayerType(View.LAYER_TYPE_NONE, null);
        }
    }
    
    @Override
    public void setBackgroundColor(int color) {
        super.setBackgroundColor(color);
        mHasBackgroundColor = true;
        mBackgroundColor = color;
        if (mTextView != null) {
            mTextView.setBackgroundColor(color);
        }
    }

    @Override
    public void setTextColor(int color) {
        super.setTextColor(color);
        if (mTextView != null) {
            mTextView.setTextColor(color);
        }
    }

    @Override
    public void setTextColor(ColorStateList colors) {
        super.setTextColor(colors);
        if (mTextView != null && colors != null) {
            mTextView.setTextColor(colors);
        }
    }

    @Override
    public void setLayoutDirection(int layoutDirection) {
        if (getLayoutDirection() == layoutDirection) {
            return;
        }
        super.setLayoutDirection(layoutDirection);
        mTextViewDirty = true;
        if (mTextView != null) {
            mTextView.setLayoutDirection(layoutDirection);
        }
    }

    @Override
    public void setTextDirection(int textDirection) {
        if (getTextDirection() == textDirection) {
            return;
        }
        super.setTextDirection(textDirection);
        mTextViewDirty = true;
        if (mTextView != null) {
            mTextView.setTextDirection(textDirection);
        }
    }

    @Override
    public void setTextAlignment(int textAlignment) {
        if (getTextAlignment() == textAlignment) {
            return;
        }
        super.setTextAlignment(textAlignment);
        mTextViewDirty = true;
        if (mTextView != null) {
            mTextView.setTextAlignment(textAlignment);
        }
    }

    @Override
    public void setGravity(int gravity) {
        if (getGravity() == gravity) {
            return;
        }
        super.setGravity(gravity);
        mTextViewDirty = true;
        if (mTextView != null) {
            mTextView.setGravity(gravity);
        }
    }

    @RequiresApi(28)
    @Override
    public void setFallbackLineSpacing(boolean enabled) {
        if (isFallbackLineSpacing() == enabled) {
            return;
        }
        super.setFallbackLineSpacing(enabled);
        mTextViewDirty = true;
        if (mTextView != null) {
            mTextView.setFallbackLineSpacing(enabled);
        }
    }

    @Override
    public void setIncludeFontPadding(boolean includepad) {
        if (getIncludeFontPadding() == includepad) {
            return;
        }
        super.setIncludeFontPadding(includepad);
        mTextViewDirty = true;
        if (mTextView != null) {
            mTextView.setIncludeFontPadding(includepad);
        }
    }

    @Override
    public void setPadding(int left, int top, int right, int bottom) {
        super.setPadding(left, top, right, bottom);
        mTextViewDirty = true;
        if (mTextView != null) {
            mTextView.setPadding(0, top, 0, bottom);
        }
    }

    @Override
    public void setEllipsize(TruncateAt where) {
        if (Build.VERSION.SDK_INT <= 19)
            return;

        mIsMarqueeEnabled = where == TruncateAt.MARQUEE;

        updateMarquee();
    }

    @Override
    public void setMarqueeRepeatLimit(int marqueeLimit) {
        // NOP
    }
    
    @Override
    public void setHorizontallyScrolling(boolean whether) {
        // Android 4: Broken grid layout fix
        if (Build.VERSION.SDK_INT <= 19)
            super.setHorizontallyScrolling(whether);
        // NOP
    }

    public void setMarqueeSpeedFactor(float factor) {
        mSpeed = dpToPx(ORIGINAL_SPEED * factor, getContext());
    }

    private void stopScroll() {
        if (mIsScrolling) {
            mIsScrolling = false;
            Choreographer.getInstance().removeFrameCallback(mFrameCallback);
        }
    }

    private void startScroll() {
        mIsScrolling = true;
        Choreographer.getInstance().postFrameCallback(mFrameCallback);
    }

    private void restartScroll() {
        stopScroll();
        startScroll();
    }

    // Convert px value to sp value
    private float dpToPx(float dp, Context context) {
        float density = context.getResources().getDisplayMetrics().density;
        return dp * density;
    }

    private boolean isStaticMode() {
        return !mIsMarqueeEnabled
                || isTextFullyVisible()
                || !(isFocused() || isSelected())
                || (!mAttached || !mLaidOut || getWindowVisibility() != VISIBLE || !isShown());
    }

    private boolean isTextFullyVisible() {
        return mIsTextFullyVisible;
    }

    protected void updateMarquee() {
        if (Build.VERSION.SDK_INT <= 19) {
            return;
        }
        if (isStaticMode()) {
            boolean wasScrolling = mIsScrolling || mLeftX != 0f;
            mLeftX = 0f;
            stopScroll();
            if (mTextView != null && mTextView.getLayerType() != View.LAYER_TYPE_NONE) {
                mTextView.setLayerType(View.LAYER_TYPE_NONE, null);
            }
            if (wasScrolling) {
                invalidate();
            }
        } else {
            ensureMarqueeTextView();
            if (mTextViewDirty || mTextView.getMeasuredWidth() == 0) {
                syncMarqueeTextView();
                layoutMarqueeTextView();
                mTextViewDirty = false;
            }
            int desiredLayer = mTextView.getMeasuredWidth() <= MAX_HARDWARE_LAYER_WIDTH_PX
                    ? View.LAYER_TYPE_HARDWARE
                    : View.LAYER_TYPE_NONE;
            if (mTextView.getLayerType() != desiredLayer) {
                mTextView.setLayerType(desiredLayer, null);
            }
            updateFps();
            restartScroll();
            invalidate();
        }
    }
    
    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        mAttached = true;
        if (Build.VERSION.SDK_INT > 19) {
            updateFps(true);
        }
        if (mLaidOut) {
            updateMarquee();
        }
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        updateMarquee();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        updateMarquee();
    }

    @Override
    protected void onFocusChanged(boolean focused, int direction, Rect previouslyFocusedRect) {
        super.onFocusChanged(focused, direction, previouslyFocusedRect);
        updateMarquee();
    }

    @Override
    public void setSelected(boolean selected) {
        boolean old = isSelected();
        super.setSelected(selected);
        if (old != selected) {
            updateMarquee();
        }
    }
}