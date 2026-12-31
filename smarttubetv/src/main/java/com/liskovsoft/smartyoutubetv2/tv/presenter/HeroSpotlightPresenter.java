package com.liskovsoft.smartyoutubetv2.tv.presenter;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.AttrRes;
import androidx.annotation.DimenRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.Insets;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.leanback.widget.RowPresenter;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.google.android.exoplayer2.ui.PlayerView;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.common.utils.ClickbaitRemover;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.m3e.M3ClockView;
import com.liskovsoft.smartyoutubetv2.tv.util.M3Motion;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Renders the immersive Netflix-style autoplaying M3 Expressive Hero Spotlight Stage
 * at the top of the Home feed with muted TextureView preview, thumbnail-derived banner tone,
 * eased horizontal dissolve, card-consistent focus highlight, and click-to-resume handoff.
 */
public class HeroSpotlightPresenter extends RowPresenter {
    // Centralized tone extraction, surface blend & scrim curve tuning parameters
    private static final float TONE_EDGE_STRIP_FRACTION = 0.22f;
    private static final float TONE_MIN_SATURATION = 0.06f;
    private static final float TONE_MAX_SATURATION = 0.34f;
    private static final float TONE_MIN_LIGHTNESS = 0.08f;
    private static final float TONE_MAX_LIGHTNESS = 0.18f;
    private static final float TONE_SATURATION_SCALE = 0.48f;
    private static final float TONE_LIGHTNESS_SCALE = 0.34f;
    private static final float TONE_SURFACE_BLEND_RATIO = 0.65f; // 65% blend toward theme surface (mScreenBg)

    private static final float[] SCRIM_STOP_OFFSETS = {0f, 0.20f, 0.46f, 0.74f, 1.0f};
    private static final int[] SCRIM_STOP_ALPHAS = {255, 224, 148, 52, 0};
    private static final int TOP_SCRIM_MAX_ALPHA = 112;
    private static final int BOTTOM_SCRIM_END_ALPHA = 216;
    private static final int BOTTOM_SCRIM_MID_ALPHA = 104;

    private static final float MIN_CARD_HEIGHT_DP = 160f;
    private static final float HERO_VERTICAL_GAP_DP = 16f;
    private static final int MAX_GEOMETRY_RETRIES = 45;
    private static final com.bumptech.glide.request.RequestOptions GLIDE_HERO_OPTIONS =
            ViewUtil.glideOpaqueThumbnailOptions().centerCrop();
    private static final ExecutorService sToneExecutor = Executors.newSingleThreadExecutor();

    private WeakReference<HeroViewHolder> mActiveHolder = new WeakReference<>(null);
    private boolean mIsHostResumed = true;
    private boolean mIsRecyclerDragging = false;
    private boolean mShouldRestoreFocus = false;

    public HeroSpotlightPresenter() {
        setHeaderPresenter(null);
        setSelectEffectEnabled(false);
    }

    @Override
    protected ViewHolder createRowViewHolder(ViewGroup parent) {
        Context ctx = parent.getContext();
        int layoutRes = ViewUtil.isTvRedesignEnabled(ctx)
                ? R.layout.tv_hero_spotlight
                : R.layout.hero_spotlight;
        View view = LayoutInflater.from(ctx).inflate(layoutRes, parent, false);
        HeroViewHolder vh = new HeroViewHolder(view);
        mActiveHolder = new WeakReference<>(vh);
        return vh;
    }

    @Override
    protected void onBindRowViewHolder(ViewHolder vh, Object item) {
        super.onBindRowViewHolder(vh, item);
        if (vh instanceof HeroViewHolder && item instanceof HeroSpotlightRow) {
            HeroViewHolder heroVh = (HeroViewHolder) vh;
            mActiveHolder = new WeakReference<>(heroVh);
            heroVh.setHostResumed(mIsHostResumed);
            heroVh.setRecyclerDragging(mIsRecyclerDragging);
            heroVh.bind((HeroSpotlightRow) item);
        }
    }

    @Override
    protected void onUnbindRowViewHolder(ViewHolder vh) {
        if (vh instanceof HeroViewHolder) {
            ((HeroViewHolder) vh).unbind();
            if (mActiveHolder.get() == vh) {
                mActiveHolder.clear();
            }
        }
        super.onUnbindRowViewHolder(vh);
    }

    public void onHostResume() {
        mIsHostResumed = true;
        HeroViewHolder vh = mActiveHolder.get();
        if (vh != null) {
            vh.setHostResumed(true);
            vh.updateViewportVisibility();
            if (mShouldRestoreFocus) {
                mShouldRestoreFocus = false;
                vh.restoreFocusIfNeeded();
            }
        }
    }

    public void onHostPause() {
        mIsHostResumed = false;
        HeroViewHolder vh = mActiveHolder.get();
        if (vh != null) {
            mShouldRestoreFocus = vh.hasHeroFocus();
            vh.setHostResumed(false);
        }
    }

    public void onHostStop() {
        mIsHostResumed = false;
        HeroViewHolder vh = mActiveHolder.get();
        if (vh != null) {
            vh.onHostStop();
        }
    }

    public void onHostDestroy() {
        mIsHostResumed = false;
        HeroViewHolder vh = mActiveHolder.get();
        if (vh != null) {
            vh.onHostDestroy();
        }
        mActiveHolder.clear();
    }

    public void onScrollChanged() {
        HeroViewHolder vh = mActiveHolder.get();
        if (vh != null) {
            vh.onHostScrollChanged();
        }
    }

    public void onScrollDragging(boolean dragging) {
        mIsRecyclerDragging = dragging;
        HeroViewHolder vh = mActiveHolder.get();
        if (vh != null) {
            vh.setRecyclerDragging(dragging);
        }
    }

    public void onScrollStateChanged(int newState) {
        onScrollDragging(newState == RecyclerView.SCROLL_STATE_DRAGGING);
        if (newState == RecyclerView.SCROLL_STATE_IDLE) {
            HeroViewHolder vh = mActiveHolder.get();
            if (vh != null) {
                vh.onHostScrollIdle();
            }
        }
    }

    public void onVideosUpdated() {
        HeroViewHolder vh = mActiveHolder.get();
        if (vh != null) {
            vh.refreshPlaylist();
        }
    }

    public void onAdjacentRowChanged() {
        HeroViewHolder vh = mActiveHolder.get();
        if (vh != null) {
            vh.scheduleGeometryUpdate();
        }
    }

    /**
     * Multi-stop cubic-eased horizontal scrim dissolving the media stage's start edge
     * into the derived banner tone without a linear 2-stop band or hard vertical edge.
     * Builds the white+alpha LinearGradient only when bounds/fraction/RTL change and
     * tints via SRC_IN ColorFilter so tone crossfades allocate zero shaders per frame.
     */
    private static final class EasedHorizontalScrimDrawable extends Drawable {
        private static final int[] WHITE_STOP_COLORS = buildWhiteAlphaStops(SCRIM_STOP_ALPHAS);

        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float[] mPositions = new float[SCRIM_STOP_OFFSETS.length];
        private int mTone = Color.TRANSPARENT;
        private float mMediaStartFraction = 0.35f;
        private boolean mIsRtl = false;
        private int mLastWidth = -1;
        private float mLastStartFraction = -1f;
        private boolean mLastRtl = false;

        private static int[] buildWhiteAlphaStops(int[] alphas) {
            int[] stops = new int[alphas.length];
            for (int i = 0; i < alphas.length; i++) {
                stops[i] = Color.argb(alphas[i], 255, 255, 255);
            }
            return stops;
        }

        void setScrimParams(int color, @Nullable ColorFilter toneFilter, float mediaStartFraction, boolean isRtl) {
            float clamped = Math.max(0f, Math.min(0.75f, mediaStartFraction));
            if (mTone == color && Math.abs(mMediaStartFraction - clamped) < 0.005f && mIsRtl == isRtl) {
                return;
            }
            if (mTone != color) {
                mTone = color;
                if (Color.alpha(color) == 0) {
                    mPaint.setColorFilter(null);
                } else {
                    mPaint.setColorFilter(toneFilter != null
                            ? toneFilter
                            : new PorterDuffColorFilter(color | 0xFF000000, PorterDuff.Mode.SRC_IN));
                }
            }
            mMediaStartFraction = clamped;
            mIsRtl = isRtl;
            invalidateSelf();
        }

        @Override
        protected void onBoundsChange(Rect bounds) {
            super.onBoundsChange(bounds);
            mLastWidth = -1;
        }

        private void ensureShader(int width) {
            if (width <= 0) {
                return;
            }
            if (width == mLastWidth
                    && Math.abs(mMediaStartFraction - mLastStartFraction) < 0.005f
                    && mIsRtl == mLastRtl) {
                return;
            }
            mLastWidth = width;
            mLastStartFraction = mMediaStartFraction;
            mLastRtl = mIsRtl;

            float fadeStart = mMediaStartFraction;
            float fadeSpan = mMediaStartFraction > 0.05f
                    ? Math.min(0.46f, Math.max(0.28f, 1f - fadeStart - 0.06f))
                    : 0.65f;

            for (int i = 0; i < SCRIM_STOP_OFFSETS.length; i++) {
                mPositions[i] = Math.min(1f, fadeStart + fadeSpan * SCRIM_STOP_OFFSETS[i]);
            }

            float x0 = mIsRtl ? width : 0f;
            float x1 = mIsRtl ? 0f : width;
            mPaint.setShader(new LinearGradient(x0, 0f, x1, 0f, WHITE_STOP_COLORS, mPositions, Shader.TileMode.CLAMP));
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            Rect bounds = getBounds();
            if (bounds.isEmpty() || Color.alpha(mTone) == 0) {
                return;
            }
            ensureShader(bounds.width());
            canvas.drawRect(bounds, mPaint);
        }

        @Override
        public void setAlpha(int alpha) {
            mPaint.setAlpha(alpha);
            invalidateSelf();
        }

        @Override
        public void setColorFilter(@Nullable ColorFilter colorFilter) {
            mPaint.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /**
     * Vertical alpha-mask gradient scrim tinted via SRC_IN ColorFilter so tone crossfades
     * never rebuild native LinearGradient shaders.
     */
    private static final class TintedVerticalScrimDrawable extends Drawable {
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int[] mWhiteStopColors;
        private final float[] mPositions;
        private final boolean mBottomToTop;
        private int mTone = Color.TRANSPARENT;
        private int mLastTop = Integer.MIN_VALUE;
        private int mLastBottom = Integer.MIN_VALUE;

        TintedVerticalScrimDrawable(int[] whiteStopColors, float[] positions, boolean bottomToTop) {
            mWhiteStopColors = whiteStopColors;
            mPositions = positions;
            mBottomToTop = bottomToTop;
        }

        void setTone(int tone, @Nullable ColorFilter toneFilter) {
            if (mTone == tone) {
                return;
            }
            mTone = tone;
            if (Color.alpha(tone) == 0) {
                mPaint.setColorFilter(null);
            } else {
                mPaint.setColorFilter(toneFilter != null
                        ? toneFilter
                        : new PorterDuffColorFilter(tone | 0xFF000000, PorterDuff.Mode.SRC_IN));
            }
            invalidateSelf();
        }

        @Override
        protected void onBoundsChange(Rect bounds) {
            super.onBoundsChange(bounds);
            mLastTop = Integer.MIN_VALUE;
            mLastBottom = Integer.MIN_VALUE;
        }

        private void ensureShader(Rect bounds) {
            if (bounds.top == mLastTop && bounds.bottom == mLastBottom) {
                return;
            }
            mLastTop = bounds.top;
            mLastBottom = bounds.bottom;
            float y0 = mBottomToTop ? bounds.bottom : bounds.top;
            float y1 = mBottomToTop ? bounds.top : bounds.bottom;
            mPaint.setShader(new LinearGradient(0f, y0, 0f, y1, mWhiteStopColors, mPositions, Shader.TileMode.CLAMP));
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            Rect bounds = getBounds();
            if (bounds.isEmpty() || Color.alpha(mTone) == 0) {
                return;
            }
            ensureShader(bounds);
            canvas.drawRect(bounds, mPaint);
        }

        @Override
        public void setAlpha(int alpha) {
            mPaint.setAlpha(alpha);
            invalidateSelf();
        }

        @Override
        public void setColorFilter(@Nullable ColorFilter colorFilter) {
            mPaint.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /**
     * Paints both the bottom metadata gradient and top edge gradient in a single View
     * when {@code hero_scrim_top} is merged into {@code hero_scrim_vertical}.
     */
    private static final class CombinedVerticalScrimDrawable extends Drawable {
        private final TintedVerticalScrimDrawable mTopScrim;
        private final TintedVerticalScrimDrawable mBottomScrim;
        private int mTopScrimHeightPx;

        CombinedVerticalScrimDrawable(
                TintedVerticalScrimDrawable topScrim, TintedVerticalScrimDrawable bottomScrim, int initialTopHeightPx) {
            mTopScrim = topScrim;
            mBottomScrim = bottomScrim;
            mTopScrimHeightPx = Math.max(0, initialTopHeightPx);
        }

        void setTone(int tone, @Nullable ColorFilter toneFilter) {
            mTopScrim.setTone(tone, toneFilter);
            mBottomScrim.setTone(tone, toneFilter);
        }

        void setTopScrimHeight(int heightPx) {
            int clamped = Math.max(0, heightPx);
            if (mTopScrimHeightPx != clamped) {
                mTopScrimHeightPx = clamped;
                updateChildBounds(getBounds());
                invalidateSelf();
            }
        }

        @Override
        protected void onBoundsChange(Rect bounds) {
            super.onBoundsChange(bounds);
            updateChildBounds(bounds);
        }

        private void updateChildBounds(Rect bounds) {
            if (bounds == null || bounds.isEmpty()) {
                return;
            }
            mBottomScrim.setBounds(bounds);
            mTopScrim.setBounds(
                    bounds.left,
                    bounds.top,
                    bounds.right,
                    Math.min(bounds.bottom, bounds.top + mTopScrimHeightPx));
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            if (getBounds().isEmpty()) {
                return;
            }
            mBottomScrim.draw(canvas);
            if (mTopScrimHeightPx > 0) {
                mTopScrim.draw(canvas);
            }
        }

        @Override
        public void setAlpha(int alpha) {
            mTopScrim.setAlpha(alpha);
            mBottomScrim.setAlpha(alpha);
            invalidateSelf();
        }

        @Override
        public void setColorFilter(@Nullable ColorFilter colorFilter) {
            mTopScrim.setColorFilter(colorFilter);
            mBottomScrim.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private static final class HeroViewHolder extends RowPresenter.ViewHolder
            implements HeroPreviewController.Listener {
        private final FrameLayout mWrapper;
        private final View mRowAlignmentAnchor;
        private final FrameLayout mCard;
        private final FrameLayout mMediaContainer;
        private final ImageView mArtwork;
        private final PlayerView mPlayerView;
        private final View mScrimHorizontal;
        private final View mScrimTop;
        private final View mScrimVertical;
        private final LinearLayout mContentColumn;
        private final TextView mTitle;
        private final TextView mChannel;
        private final TextView mStats;
        private final LinearLayout mDotsContainer;

        private static final int[] TOP_SCRIM_WHITE_COLORS = {
                Color.argb(TOP_SCRIM_MAX_ALPHA, 255, 255, 255),
                Color.TRANSPARENT
        };
        private static final float[] TOP_SCRIM_POSITIONS = {0f, 1f};
        private static final int[] BOTTOM_SCRIM_WHITE_COLORS = {
                Color.argb(BOTTOM_SCRIM_END_ALPHA, 255, 255, 255),
                Color.argb(BOTTOM_SCRIM_MID_ALPHA, 255, 255, 255),
                Color.TRANSPARENT
        };
        private static final float[] BOTTOM_SCRIM_POSITIONS = {0f, 0.5f, 1f};

        private final HeroPreviewController mPreviewController;
        private final Handler mMainHandler = new Handler(Looper.getMainLooper());
        private final EasedHorizontalScrimDrawable mHorizontalScrimDrawable = new EasedHorizontalScrimDrawable();
        private final TintedVerticalScrimDrawable mTopScrimDrawable =
                new TintedVerticalScrimDrawable(TOP_SCRIM_WHITE_COLORS, TOP_SCRIM_POSITIONS, false);
        private final TintedVerticalScrimDrawable mBottomScrimDrawable =
                new TintedVerticalScrimDrawable(BOTTOM_SCRIM_WHITE_COLORS, BOTTOM_SCRIM_POSITIONS, true);
        private final CombinedVerticalScrimDrawable mCombinedVerticalScrimDrawable;
        private final LruCache<String, Integer> mToneCache = new LruCache<>(16);
        private final int[] mTempLoc = new int[2];
        private final Rect mTempVisibleRect = new Rect();
        private final List<FrameLayout> mDotTracks = new ArrayList<>();
        private final List<View> mDotFills = new ArrayList<>();

        private HeroSpotlightRow mRow;
        private View mActiveDotProgressFill;
        private ImageView mPrevArrowView;
        private ImageView mNextArrowView;
        private GradientDrawable mDotsContainerBg;
        private int mRenderedDotCount = -1;
        private int mLastActiveDotIndex = -1;
        private final boolean mTvRedesign;
        private int mActiveDotWidthPx;
        private int mLastCardWidth = -1;
        private int mLastCardHeight = -1;
        private int mPendingMediaWidth = -1;
        private float mMediaStartFraction = 0.35f;

        private boolean mIsTouchInteracting;
        private boolean mIsRecyclerDragging;
        private boolean mScrollListenerAttached;
        private boolean mHostDrivesScroll;
        private boolean mSwipedHorizontal;
        private boolean mGeometryUpdatePosted;
        private boolean mGeometryMeasured;
        private boolean mMediaWidthUpdatePosted;
        private int mGeometryRetryCount;
        private float mTouchDownX;
        private float mTouchDownY;

        private int mScreenBg;
        private int mFallbackTone;
        private int mOutlineColor;
        private int mHairlineColor;
        private int mPrimaryColor;
        private int mOnSurfaceColor;
        private int mDotInactiveColor;
        private int mDotActiveTrackColor;
        private int mDotsScrimBg;
        private float mCornerRadius;
        private float mPillRadius;
        private int mFocusStrokePx;
        private int mHairlineStrokePx;
        private float mFocusedScale = 1f;

        private int mBrowsePaddingStartPx;
        private int mBrowseRowsMarginTopPx;
        private int mBaselineCardHeightPx;
        private int mBaselineWrapperPaddingBottomPx;
        private int mHorizontalInsetPx;

        private int mCurrentTone;
        private int mTargetTone;
        private int mLastFilterTone = Color.TRANSPARENT;
        private ColorFilter mCachedToneFilter;
        private ValueAnimator mToneAnimator;
        private ObjectAnimator mTitleAlphaAnim;
        private ObjectAnimator mChannelAlphaAnim;
        private ObjectAnimator mStatsAlphaAnim;
        private String mActiveImageKey;

        private WeakReference<View> mObservedTitleBar = new WeakReference<>(null);

        private final ViewTreeObserver.OnScrollChangedListener mScrollChangedListener =
                this::updateViewportVisibility;

        private final View.OnLayoutChangeListener mWrapperLayoutListener =
                (v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                    if ((right - left) != (oldRight - oldLeft)) {
                        scheduleGeometryUpdate();
                    }
                };

        private final View.OnLayoutChangeListener mTitleBarLayoutListener =
                (v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                    if ((right - left) != (oldRight - oldLeft)
                            || (bottom - top) != (oldBottom - oldTop)
                            || top != oldTop) {
                        scheduleGeometryUpdate();
                    }
                };

        private final Runnable mGeometryUpdateRunnable = () -> {
            mGeometryUpdatePosted = false;
            updateDynamicHeroGeometry();
        };

        private final Runnable mMediaWidthRunnable = this::applyPendingMediaWidth;

        private void applyPendingMediaWidth() {
            mMediaWidthUpdatePosted = false;
            if (!ViewCompat.isAttachedToWindow(mMediaContainer) || mPendingMediaWidth <= 0) {
                return;
            }
            ViewGroup.LayoutParams mediaLp = mMediaContainer.getLayoutParams();
            if (mediaLp != null && mediaLp.width != mPendingMediaWidth) {
                mediaLp.width = mPendingMediaWidth;
                mMediaContainer.setLayoutParams(mediaLp);
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        HeroViewHolder(View itemView) {
            super(itemView);
            mWrapper = (FrameLayout) itemView;
            mBaselineWrapperPaddingBottomPx = mWrapper.getPaddingBottom();
            mRowAlignmentAnchor = itemView.findViewById(R.id.row_content);
            mCard = itemView.findViewById(R.id.hero_spotlight_card);
            mMediaContainer = itemView.findViewById(R.id.hero_media_container);
            mArtwork = itemView.findViewById(R.id.hero_artwork);
            mPlayerView = itemView.findViewById(R.id.hero_player_view);
            mScrimHorizontal = itemView.findViewById(R.id.hero_scrim_horizontal);
            mScrimTop = itemView.findViewById(R.id.hero_scrim_top);
            mScrimVertical = itemView.findViewById(R.id.hero_scrim_vertical);
            mContentColumn = itemView.findViewById(R.id.hero_content_column);
            mTitle = itemView.findViewById(R.id.hero_title);
            mChannel = itemView.findViewById(R.id.hero_channel);
            mStats = itemView.findViewById(R.id.hero_stats);
            mDotsContainer = itemView.findViewById(R.id.hero_dots_container);

            mMediaContainer.setClipChildren(true);
            mMediaContainer.setClipToPadding(true);
            mTvRedesign = ViewUtil.isTvRedesignEnabled(itemView.getContext());

            mPreviewController = new HeroPreviewController(itemView.getContext(), mPlayerView, this);
            mScrimHorizontal.setBackground(mHorizontalScrimDrawable);
            if (mScrimTop != null) {
                mCombinedVerticalScrimDrawable = null;
                mScrimTop.setBackground(mTopScrimDrawable);
                if (mScrimVertical != null) {
                    mScrimVertical.setBackground(mBottomScrimDrawable);
                }
            } else {
                int initialTopScrimPx = Math.round(44f * itemView.getResources().getDisplayMetrics().density);
                mCombinedVerticalScrimDrawable = new CombinedVerticalScrimDrawable(
                        mTopScrimDrawable, mBottomScrimDrawable, initialTopScrimPx);
                if (mScrimVertical != null) {
                    mScrimVertical.setBackground(mCombinedVerticalScrimDrawable);
                }
            }

            applyThemeTokens();
            mTargetTone = mFallbackTone;
            applyToneImmediate(mFallbackTone);
            applyCardFocusHighlight(false);

            // Single focusable/clickable card matching VideoCardPresenter & FocusHighlightHelper
            mCard.setOnFocusChangeListener((v, hasFocus) -> {
                v.setSelected(hasFocus);
                applyCardFocusHighlight(hasFocus);
                if (hasFocus && !mGeometryMeasured) {
                    scheduleGeometryUpdate();
                }
                if (hasFocus && mRow != null && mRow.getListener() != null && mRow.getCurrentVideo() != null) {
                    mRow.getListener().onVideoHighlighted(mRow.getCurrentVideo());
                }
            });

            mCard.setOnClickListener(v -> triggerWatch());

            // D-pad Left/Right manual item cycling while preserving Left -> Sidebar at index 0
            mCard.setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() != KeyEvent.ACTION_DOWN || mRow == null || mRow.getVideos().size() <= 1) {
                    return false;
                }
                boolean isRtl = ViewCompat.getLayoutDirection(mCard) == ViewCompat.LAYOUT_DIRECTION_RTL;
                boolean isTowardEnd = (!isRtl && keyCode == KeyEvent.KEYCODE_DPAD_RIGHT)
                        || (isRtl && keyCode == KeyEvent.KEYCODE_DPAD_LEFT);
                boolean isTowardStart = (!isRtl && keyCode == KeyEvent.KEYCODE_DPAD_LEFT)
                        || (isRtl && keyCode == KeyEvent.KEYCODE_DPAD_RIGHT);

                if (isTowardEnd) {
                    advanceSlide(1, true);
                    return true;
                }
                if (isTowardStart && mRow.getSelectedIndex() > 0) {
                    advanceSlide(-1, true);
                    return true;
                }
                return false;
            });

            final int touchSlop = ViewConfiguration.get(itemView.getContext()).getScaledTouchSlop();
            final float density = itemView.getResources().getDisplayMetrics().density;
            final float swipeThresholdPx = Math.max(touchSlop * 2f, 40f * density);

            mCard.setOnTouchListener((v, event) -> {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        mTouchDownX = event.getX();
                        mTouchDownY = event.getY();
                        mSwipedHorizontal = false;
                        setTouchInteracting(true);
                        break;
                    case MotionEvent.ACTION_MOVE: {
                        float dx = event.getX() - mTouchDownX;
                        float dy = event.getY() - mTouchDownY;
                        if (!mSwipedHorizontal && Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.2f) {
                            mSwipedHorizontal = true;
                            if (mCard.getParent() != null) {
                                mCard.getParent().requestDisallowInterceptTouchEvent(true);
                            }
                        }
                        break;
                    }
                    case MotionEvent.ACTION_UP: {
                        setTouchInteracting(false);
                        float dx = event.getX() - mTouchDownX;
                        if (mSwipedHorizontal) {
                            mSwipedHorizontal = false;
                            if (Math.abs(dx) >= swipeThresholdPx && mRow != null && mRow.getVideos().size() > 1) {
                                boolean isRtl = ViewCompat.getLayoutDirection(mCard) == ViewCompat.LAYOUT_DIRECTION_RTL;
                                int delta = (dx < 0f) ^ isRtl ? 1 : -1;
                                advanceSlide(delta, true);
                            }
                            return true;
                        }
                        break;
                    }
                    case MotionEvent.ACTION_CANCEL:
                        mSwipedHorizontal = false;
                        setTouchInteracting(false);
                        break;
                }
                return false;
            });

            ViewCompat.setAccessibilityDelegate(mCard, new AccessibilityDelegateCompat() {
                @Override
                public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfoCompat info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.setClassName(Button.class.getName());
                }
            });

            mCard.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                int w = right - left;
                int h = bottom - top;
                adaptResponsiveLayout(w, h);
                if (left != oldLeft || top != oldTop || right != oldRight || bottom != oldBottom) {
                    updateViewportVisibility();
                }
            });

            mWrapper.addOnLayoutChangeListener(mWrapperLayoutListener);

            ViewCompat.setOnApplyWindowInsetsListener(mWrapper, (v, insets) -> {
                scheduleGeometryUpdate();
                return insets;
            });

            mCard.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(View v) {
                    attachScrollObserver();
                    if (mPendingMediaWidth > 0 && !mMediaWidthUpdatePosted) {
                        ViewGroup.LayoutParams mediaLp = mMediaContainer.getLayoutParams();
                        if (mediaLp != null && mediaLp.width != mPendingMediaWidth) {
                            mMediaWidthUpdatePosted = true;
                            mMediaContainer.post(mMediaWidthRunnable);
                        }
                    }
                    scheduleGeometryUpdate();
                    updateViewportVisibility();
                }

                @Override
                public void onViewDetachedFromWindow(View v) {
                    detachScrollObserver();
                    detachTitleBarObserver();
                    mCard.removeCallbacks(mGeometryUpdateRunnable);
                    mMediaContainer.removeCallbacks(mMediaWidthRunnable);
                    mGeometryUpdatePosted = false;
                    mGeometryMeasured = false;
                    mGeometryRetryCount = 0;
                    mMediaWidthUpdatePosted = false;
                    M3Motion.cancelFocusAnimations(mCard);
                    mPreviewController.setHeroVisible(false);
                }
            });
        }

        private void applyThemeTokens() {
            Context ctx = mCard.getContext();
            mScreenBg = ViewUtil.getThemeColor(ctx, R.attr.m3Surface, R.color.m3_grey_surface);
            // Fallback tone on extraction failure matches the theme's surface color
            mFallbackTone = mScreenBg;
            mOutlineColor = ViewUtil.getThemeColor(ctx, R.attr.m3Outline, R.color.m3_grey_outline);
            mHairlineColor = ViewUtil.getThemeColor(ctx, R.attr.m3OutlineVariant, R.color.m3_grey_outline_variant);
            mPrimaryColor = ViewUtil.getThemeColor(ctx, R.attr.m3Primary, R.color.m3_grey_primary);
            mOnSurfaceColor = ViewUtil.getThemeColor(ctx, R.attr.m3OnSurface, R.color.m3_on_surface);
            int onSurfaceVariant = ViewUtil.getTvOnSurfaceVariantColor(ctx);
            mDotInactiveColor = ColorUtils.setAlphaComponent(onSurfaceVariant, mTvRedesign ? 170 : 115);
            mDotActiveTrackColor = ColorUtils.setAlphaComponent(mPrimaryColor, 90);
            mDotsScrimBg = ContextCompat.getColor(ctx, R.color.m3_scrim_mid);

            mCornerRadius = ctx.getResources().getDimension(
                    mTvRedesign ? R.dimen.m3_hero_corner_radius : R.dimen.lb_rounded_rect_corner_radius);
            mPillRadius = ctx.getResources().getDimension(R.dimen.m3_pill_corner_radius);
            mFocusStrokePx = ViewUtil.getTvFocusStrokePx(ctx);
            mHairlineStrokePx = ctx.getResources().getDimensionPixelSize(R.dimen.m3_hairline_stroke_width);

            mBrowsePaddingStartPx = resolveThemeDimensionPixelSize(
                    ctx, R.attr.browsePaddingStart, R.dimen.lb_browse_padding_start);
            mBrowseRowsMarginTopPx = resolveThemeDimensionPixelSize(
                    ctx, R.attr.browseRowsMarginTop, R.dimen.lb_browse_rows_margin_top);
            mBaselineCardHeightPx = ctx.getResources().getDimensionPixelSize(
                    mTvRedesign ? R.dimen.tv_hero_spotlight_baseline_height : R.dimen.hero_spotlight_baseline_height);
            mHorizontalInsetPx = mBrowsePaddingStartPx;

            int estimatedCardWidth = Math.max(1,
                    ctx.getResources().getDisplayMetrics().widthPixels - (mHorizontalInsetPx * 2));
            mFocusedScale = computeClampedFocusScale(estimatedCardWidth, mHorizontalInsetPx);

            ViewUtil.applyRoundedOutline(mCard, mCornerRadius);

            mTitle.setTextColor(mOnSurfaceColor);
            mChannel.setTextColor(ColorUtils.setAlphaComponent(mOnSurfaceColor, 232));
            mStats.setTextColor(onSurfaceVariant);
        }

        private static int resolveThemeDimensionPixelSize(
                @NonNull Context ctx, @AttrRes int attrRes, @DimenRes int fallbackRes) {
            TypedValue tv = new TypedValue();
            if (ctx.getTheme().resolveAttribute(attrRes, tv, true)) {
                if (tv.type == TypedValue.TYPE_DIMENSION) {
                    return TypedValue.complexToDimensionPixelSize(tv.data, ctx.getResources().getDisplayMetrics());
                }
                if (tv.resourceId != 0) {
                    return ctx.getResources().getDimensionPixelSize(tv.resourceId);
                }
            }
            return ctx.getResources().getDimensionPixelSize(fallbackRes);
        }

        private float computeClampedFocusScale(int cardWidth, int horizontalInsetPx) {
            if (cardWidth <= 0) {
                return 1f;
            }
            Context ctx = mCard.getContext();
            float density = ctx.getResources().getDisplayMetrics().density;
            float baseZoom = ctx.getResources().getFraction(R.fraction.lb_focus_zoom_factor_small, 1, 1);
            float refCardWidth = ctx.getResources().getDimension(R.dimen.card_width);
            // Match standard video card radial growth per side while preventing edge/sidebar clipping
            float refExpansionPerSide = refCardWidth * Math.max(0f, baseZoom - 1f) * 0.5f;
            float safeMarginPx = mFocusStrokePx + (4f * density);
            float maxAllowedExpansion = Math.max(0f, horizontalInsetPx - safeMarginPx);
            float expansionPerSide = Math.min(refExpansionPerSide, maxAllowedExpansion);
            return Math.min(baseZoom, 1f + (2f * expansionPerSide) / (float) cardWidth);
        }

        private void scheduleGeometryUpdate() {
            mGeometryRetryCount = 0;
            if (!ViewCompat.isAttachedToWindow(mCard) || mGeometryUpdatePosted) {
                return;
            }
            mGeometryUpdatePosted = true;
            mCard.post(mGeometryUpdateRunnable);
        }

        private boolean scheduleGeometryRetry() {
            if (!ViewCompat.isAttachedToWindow(mCard) || mGeometryUpdatePosted
                    || mGeometryRetryCount >= MAX_GEOMETRY_RETRIES) {
                return false;
            }
            mGeometryRetryCount++;
            mGeometryUpdatePosted = true;
            mCard.postOnAnimation(mGeometryUpdateRunnable);
            return true;
        }

        private void detachTitleBarObserver() {
            View oldTitle = mObservedTitleBar.get();
            if (oldTitle != null) {
                oldTitle.removeOnLayoutChangeListener(mTitleBarLayoutListener);
            }
            mObservedTitleBar.clear();
        }

        private void updateDynamicHeroGeometry() {
            if (!ViewCompat.isAttachedToWindow(mCard)) {
                return;
            }
            if (mWrapper.getWidth() <= 0) {
                scheduleGeometryRetry();
                return;
            }

            View gridView = findEnclosingGridView(mWrapper);
            if (gridView == null || gridView.getHeight() <= 0) {
                scheduleGeometryRetry();
                return;
            }
            if (!ViewCompat.isLaidOut(gridView)
                    || gridView.getAlpha() < 0.99f
                    || Math.abs(gridView.getTranslationY()) >= 1f
                    || Math.abs(gridView.getScaleY() - 1f) >= 0.01f) {
                scheduleGeometryRetry();
                return;
            }
            if (gridView instanceof RecyclerView) {
                RecyclerView recyclerView = (RecyclerView) gridView;
                if (recyclerView.isComputingLayout()
                        || recyclerView.hasPendingAdapterUpdates()
                        || recyclerView.getScrollState() != RecyclerView.SCROLL_STATE_IDLE) {
                    scheduleGeometryRetry();
                    return;
                }
            }

            WindowInsetsCompat rootInsets = ViewCompat.getRootWindowInsets(mWrapper);
            Insets safeInsets = rootInsets != null
                    ? rootInsets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout())
                    : Insets.NONE;

            // Keep left and right insets identical and centered in the collapsed-sidebar content area
            int maxSafeHorizontal = mWrapper.getWidth() / 4;
            int horizontalInset = Math.min(
                    maxSafeHorizontal,
                    Math.max(mBrowsePaddingStartPx, Math.max(safeInsets.left, safeInsets.right)));
            if (mHorizontalInsetPx != horizontalInset
                    || mWrapper.getPaddingStart() != horizontalInset
                    || mWrapper.getPaddingEnd() != horizontalInset) {
                mHorizontalInsetPx = horizontalInset;
                mWrapper.setPaddingRelative(
                        horizontalInset,
                        mWrapper.getPaddingTop(),
                        horizontalInset,
                        mWrapper.getPaddingBottom());
                if (mCard.getWidth() > 0) {
                    updateFocusScaleForWidth(mCard.getWidth());
                }
            }

            View browseFrame = findAncestorById(mWrapper, R.id.browse_frame);
            View searchRoot = browseFrame != null ? browseFrame : mWrapper.getRootView();
            View titleBar = searchRoot != null ? searchRoot.findViewById(R.id.browse_title_group) : null;

            if (titleBar != null && mObservedTitleBar.get() != titleBar) {
                detachTitleBarObserver();
                titleBar.addOnLayoutChangeListener(mTitleBarLayoutListener);
                mObservedTitleBar = new WeakReference<>(titleBar);
            }

            // Retry while the title bar is hidden on initial load (TitleHelper toggles
            // INVISIBLE -> VISIBLE without firing OnLayoutChangeListener). Fall back to
            // its laid-out content bounds if retries are exhausted while INVISIBLE.
            boolean titleBarInvisibleFallback = false;
            if (titleBar != null && titleBar.getVisibility() != View.VISIBLE) {
                if (!mGeometryMeasured && isHeroVisibleInViewport()) {
                    if (scheduleGeometryRetry()) {
                        return;
                    }
                    if (titleBar.getVisibility() == View.INVISIBLE
                            && ViewCompat.isLaidOut(titleBar)
                            && titleBar.getHeight() > 0) {
                        titleBarInvisibleFallback = true;
                    } else {
                        return;
                    }
                } else {
                    mGeometryRetryCount = 0;
                    return;
                }
            }
            if (titleBar == null
                    || !ViewCompat.isLaidOut(titleBar)
                    || titleBar.getHeight() <= 0
                    || (!titleBarInvisibleFallback
                            && (titleBar.getAlpha() < 0.99f
                                    || Math.abs(titleBar.getTranslationY()) >= 1f
                                    || Math.abs(titleBar.getScaleY() - 1f) >= 0.01f))) {
                scheduleGeometryRetry();
                return;
            }

            int lowestElementBottom = titleBarInvisibleFallback
                    ? 0 : findLowestVisibleElementBottomInWindow(titleBar, mTempLoc);
            if (!titleBarInvisibleFallback && lowestElementBottom <= 0) {
                scheduleGeometryRetry();
                return;
            }
            mGeometryMeasured = !titleBarInvisibleFallback;
            mGeometryRetryCount = 0;

            titleBar.getLocationInWindow(mTempLoc);
            int titleBarTopInWindow = mTempLoc[1];
            int titleBarContentBottom = titleBarTopInWindow
                    + Math.max(titleBar.getPaddingTop(), titleBar.getHeight() - titleBar.getPaddingBottom());
            int topBarBottomInWindow = Math.max(
                    Math.max(lowestElementBottom, titleBarContentBottom),
                    safeInsets.top + titleBar.getPaddingTop());

            gridView.getLocationInWindow(mTempLoc);
            int gridTopInWindow = mTempLoc[1];

            int belowRowTopInsetPx = 0;
            if (gridView instanceof RecyclerView) {
                RecyclerView recyclerView = (RecyclerView) gridView;
                int heroPos = recyclerView.getChildAdapterPosition(mWrapper);
                RecyclerView.ViewHolder nextHolder = heroPos >= 0
                        ? recyclerView.findViewHolderForAdapterPosition(heroPos + 1) : null;
                if (nextHolder != null && nextHolder.itemView != null) {
                    if (ViewCompat.isLaidOut(nextHolder.itemView) && nextHolder.itemView.getHeight() > 0) {
                        belowRowTopInsetPx = findHighestVisibleElementTopOffset(nextHolder.itemView);
                    } else {
                        belowRowTopInsetPx = nextHolder.itemView.getPaddingTop();
                        scheduleGeometryRetry();
                    }
                }
            }

            float density = mCard.getResources().getDisplayMetrics().density;
            int baseGapPx = Math.round(HERO_VERTICAL_GAP_DP * density);
            int minCardHeightPx = Math.round(MIN_CARD_HEIGHT_DP * density);
            int maxCardHeightPx = Math.min(
                    Math.max(minCardHeightPx, gridView.getHeight() - baseGapPx),
                    mBaselineCardHeightPx + Math.round(112f * density));

            // Center hero vertically between the top bar's lowest visible element and the
            // highest visible element of the row below, while keeping the wrapper's bottom
            // edge anchored so rows below never jump.
            int topBarBottomInGrid = Math.max(0, topBarBottomInWindow - gridTopInWindow);
            int fixedWrapperBottomInGrid = mBrowseRowsMarginTopPx
                    + mBaselineCardHeightPx + mBaselineWrapperPaddingBottomPx;
            int nextContentTopInGrid = fixedWrapperBottomInGrid + belowRowTopInsetPx;
            int availableSpan = nextContentTopInGrid - topBarBottomInGrid;
            int targetGapPx = Math.max(baseGapPx, belowRowTopInsetPx);
            int targetCardHeight = Math.min(
                    maxCardHeightPx,
                    Math.max(minCardHeightPx, availableSpan - (2 * targetGapPx)));
            int symmetricGap = Math.max(belowRowTopInsetPx, (availableSpan - targetCardHeight) / 2);
            int actualCardTopInGrid = topBarBottomInGrid + symmetricGap;
            int actualCardBottomInGrid = actualCardTopInGrid + targetCardHeight;
            if (actualCardBottomInGrid > fixedWrapperBottomInGrid) {
                actualCardBottomInGrid = fixedWrapperBottomInGrid;
                actualCardTopInGrid = Math.max(topBarBottomInGrid, actualCardBottomInGrid - targetCardHeight);
            }
            int newWrapperPaddingBottom = Math.max(0, fixedWrapperBottomInGrid - actualCardBottomInGrid);

            int newCardTopMargin = actualCardTopInGrid > mBrowseRowsMarginTopPx
                    ? (actualCardTopInGrid - mBrowseRowsMarginTopPx) : 0;
            int newAnchorTopMargin = actualCardTopInGrid < mBrowseRowsMarginTopPx
                    ? (mBrowseRowsMarginTopPx - actualCardTopInGrid) : 0;

            boolean changed = false;
            if (Math.abs(mWrapper.getPaddingBottom() - newWrapperPaddingBottom) > 1) {
                mWrapper.setPaddingRelative(
                        mWrapper.getPaddingStart(),
                        mWrapper.getPaddingTop(),
                        mWrapper.getPaddingEnd(),
                        newWrapperPaddingBottom);
                changed = true;
            }
            ViewGroup.LayoutParams rawCardLp = mCard.getLayoutParams();
            if (rawCardLp instanceof FrameLayout.LayoutParams) {
                FrameLayout.LayoutParams cardLp = (FrameLayout.LayoutParams) rawCardLp;
                if (Math.abs(cardLp.height - targetCardHeight) > 1
                        || Math.abs(cardLp.topMargin - newCardTopMargin) > 1) {
                    cardLp.height = targetCardHeight;
                    cardLp.topMargin = newCardTopMargin;
                    mCard.setLayoutParams(cardLp);
                    changed = true;
                }
            }
            if (mRowAlignmentAnchor != null) {
                ViewGroup.LayoutParams rawAnchorLp = mRowAlignmentAnchor.getLayoutParams();
                if (rawAnchorLp instanceof FrameLayout.LayoutParams) {
                    FrameLayout.LayoutParams anchorLp = (FrameLayout.LayoutParams) rawAnchorLp;
                    if (Math.abs(anchorLp.topMargin - newAnchorTopMargin) > 1) {
                        anchorLp.topMargin = newAnchorTopMargin;
                        mRowAlignmentAnchor.setLayoutParams(anchorLp);
                        changed = true;
                    }
                }
            }
            if (changed) {
                mWrapper.requestLayout();
            }
        }

        @Nullable
        private static View findEnclosingGridView(@NonNull View view) {
            ViewParent parent = view.getParent();
            View fallback = parent instanceof View ? (View) parent : null;
            while (parent instanceof View) {
                View parentView = (View) parent;
                if (parentView instanceof RecyclerView) {
                    return parentView;
                }
                parent = parentView.getParent();
            }
            return fallback;
        }

        @Nullable
        private static View findAncestorById(@NonNull View view, int id) {
            ViewParent parent = view.getParent();
            while (parent instanceof View) {
                View parentView = (View) parent;
                if (parentView.getId() == id) {
                    return parentView;
                }
                parent = parentView.getParent();
            }
            return null;
        }

        private static int findLowestVisibleElementBottomInWindow(@NonNull View root, @NonNull int[] loc) {
            if (root.getVisibility() != View.VISIBLE || root.getAlpha() <= 0.05f
                    || root.getWidth() <= 0 || root.getHeight() <= 0) {
                return 0;
            }
            if (root instanceof ViewGroup && !(root instanceof M3ClockView)) {
                ViewGroup vg = (ViewGroup) root;
                int maxBottom = 0;
                for (int i = 0; i < vg.getChildCount(); i++) {
                    int childBottom = findLowestVisibleElementBottomInWindow(vg.getChildAt(i), loc);
                    if (childBottom > maxBottom) {
                        maxBottom = childBottom;
                    }
                }
                return maxBottom;
            }
            if (root instanceof ImageView && ((ImageView) root).getDrawable() == null) {
                return 0;
            }
            if (root instanceof TextView && TextUtils.isEmpty(((TextView) root).getText())) {
                return 0;
            }
            root.getLocationInWindow(loc);
            return loc[1] + Math.round(root.getHeight() * root.getScaleY());
        }

        private static int findHighestVisibleElementTopOffset(@NonNull View rowRoot) {
            int minTop = findHighestVisibleElementTopOffset(rowRoot, 0);
            return minTop == Integer.MAX_VALUE ? 0 : Math.max(0, minTop);
        }

        private static int findHighestVisibleElementTopOffset(@NonNull View view, int topInRow) {
            // Do not skip alpha<=0.05f here: DefaultItemAnimator.animateAdd and M3Motion
            // initial entrance animations fade inserted rows (e.g. ShelfChipRow) from alpha 0,
            // while their resting vertical layout offset is already valid.
            if (view.getVisibility() != View.VISIBLE
                    || view.getWidth() <= 0 || view.getHeight() <= 0) {
                return Integer.MAX_VALUE;
            }
            if (view instanceof TextView) {
                return TextUtils.isEmpty(((TextView) view).getText()) ? Integer.MAX_VALUE : topInRow;
            }
            if (view instanceof ImageView) {
                return ((ImageView) view).getDrawable() == null ? Integer.MAX_VALUE : topInRow;
            }
            if (view.getBackground() != null && !(view instanceof RecyclerView)) {
                return topInRow;
            }
            if (view instanceof ViewGroup) {
                ViewGroup vg = (ViewGroup) view;
                int minTop = Integer.MAX_VALUE;
                for (int i = 0; i < vg.getChildCount(); i++) {
                    View child = vg.getChildAt(i);
                    int childTop = topInRow + child.getTop() - vg.getScrollY();
                    int found = findHighestVisibleElementTopOffset(child, childTop);
                    if (found < minTop) {
                        minTop = found;
                    }
                }
                return minTop;
            }
            return Integer.MAX_VALUE;
        }

        private void updateFocusScaleForWidth(int cardWidth) {
            float updatedScale = computeClampedFocusScale(cardWidth, mHorizontalInsetPx);
            if (Math.abs(updatedScale - mFocusedScale) > 0.002f) {
                mFocusedScale = updatedScale;
                if (mCard.hasFocus() && Math.abs(mCard.getScaleX() - mFocusedScale) > 0.002f) {
                    M3Motion.animateFocusScale(mCard, true, mFocusedScale);
                }
            }
        }

        private void applyCardFocusHighlight(boolean focused) {
            if (mToneAnimator != null) {
                mToneAnimator.cancel();
                mToneAnimator = null;
            }
            M3Motion.animateFocusScale(mCard, focused, mFocusedScale);
            if (mTvRedesign) {
                M3Motion.applyTvFocusElevation(mCard, focused);
            } else {
                M3Motion.animateFocusElevation(mCard, focused, M3Motion.ELEVATION_REST_DP, M3Motion.ELEVATION_FOCUSED_DP);
            }
            M3Motion.applyCardFocusTransition(
                    mCard,
                    focused,
                    mCurrentTone,
                    mTargetTone,
                    focused ? mHairlineColor : mOutlineColor,
                    focused ? mOutlineColor : mHairlineColor,
                    focused ? mHairlineStrokePx : mFocusStrokePx,
                    focused ? mFocusStrokePx : mHairlineStrokePx,
                    mCornerRadius,
                    null);
            if (mTvRedesign) {
                updateDotsContainerAppearance(focused);
                updateSlideArrowVisibility(focused);
            }
        }

        private void attachScrollObserver() {
            if (!mHostDrivesScroll && !mScrollListenerAttached && mCard.getViewTreeObserver().isAlive()) {
                mCard.getViewTreeObserver().addOnScrollChangedListener(mScrollChangedListener);
                mScrollListenerAttached = true;
            }
        }

        private void detachScrollObserver() {
            if (mScrollListenerAttached && mCard.getViewTreeObserver().isAlive()) {
                mCard.getViewTreeObserver().removeOnScrollChangedListener(mScrollChangedListener);
            }
            mScrollListenerAttached = false;
        }

        void onHostScrollChanged() {
            if (!mHostDrivesScroll) {
                mHostDrivesScroll = true;
                detachScrollObserver();
            }
            updateViewportVisibility();
        }

        void onHostScrollIdle() {
            updateViewportVisibility();
            if (!mGeometryMeasured && ViewCompat.isAttachedToWindow(mCard)) {
                scheduleGeometryUpdate();
            }
        }

        private void adaptResponsiveLayout(int cardWidth, int cardHeight) {
            if (cardWidth <= 0 || cardHeight <= 0 || (cardWidth == mLastCardWidth && cardHeight == mLastCardHeight)) {
                return;
            }
            mLastCardWidth = cardWidth;
            mLastCardHeight = cardHeight;
            updateFocusScaleForWidth(cardWidth);

            Context ctx = mCard.getContext();
            float density = ctx.getResources().getDisplayMetrics().density;

            // Keep 16:9 content filling its container via center-crop / ZOOM without letterboxing
            int ideal16by9Width = Math.round(cardHeight * (16f / 9f));
            int targetMediaWidth = Math.min(cardWidth, Math.max(ideal16by9Width, Math.round(cardWidth * 0.65f)));
            ViewGroup.LayoutParams mediaLp = mMediaContainer.getLayoutParams();
            if (mediaLp != null && mediaLp.width != targetMediaWidth) {
                mPendingMediaWidth = targetMediaWidth;
                if (!mMediaWidthUpdatePosted) {
                    mMediaWidthUpdatePosted = true;
                    mMediaContainer.post(mMediaWidthRunnable);
                }
            }
            mMediaStartFraction = Math.max(0f, (float) (cardWidth - targetMediaWidth) / (float) cardWidth);

            boolean compact = cardWidth < Math.round(520 * density);
            int padH = Math.round((compact ? 18 : 28) * density);
            mContentColumn.setPaddingRelative(
                    padH, mContentColumn.getPaddingTop(), padH, mContentColumn.getPaddingBottom());

            int maxTextWidth = compact
                    ? Math.max(0, cardWidth - (padH * 2))
                    : Math.min(Math.round(460 * density), Math.round(cardWidth * 0.60f));
            mTitle.setMaxWidth(maxTextWidth);
            mChannel.setMaxWidth(maxTextWidth);
            mStats.setMaxWidth(maxTextWidth);

            // Scale top scrim proportionally with card height so the fade-to-tone at the top
            // edge stays visually consistent when the card grows upward beyond its baseline.
            // Baseline: 44dp scrim at 256dp card height (~17.2%). Cap at 72dp to avoid overdraw.
            float baselineCardHeightPx = mBaselineCardHeightPx > 0
                    ? mBaselineCardHeightPx : Math.round(256f * density);
            int topScrimTarget = Math.round(
                    Math.min(72f * density, (44f * density) * ((float) cardHeight / baselineCardHeightPx)));
            if (mScrimTop != null) {
                ViewGroup.LayoutParams topScrimLp = mScrimTop.getLayoutParams();
                if (topScrimLp != null && topScrimLp.height != topScrimTarget) {
                    topScrimLp.height = topScrimTarget;
                    mScrimTop.setLayoutParams(topScrimLp);
                }
            } else if (mCombinedVerticalScrimDrawable != null) {
                mCombinedVerticalScrimDrawable.setTopScrimHeight(topScrimTarget);
            }

            boolean isRtl = ViewCompat.getLayoutDirection(mCard) == ViewCompat.LAYOUT_DIRECTION_RTL;
            mHorizontalScrimDrawable.setScrimParams(mCurrentTone, getToneFilter(mCurrentTone), mMediaStartFraction, isRtl);
        }

        @Nullable
        private ColorFilter getToneFilter(int tone) {
            if (Color.alpha(tone) == 0) {
                return null;
            }
            int opaqueTone = tone | 0xFF000000;
            if (mCachedToneFilter == null || mLastFilterTone != opaqueTone) {
                mLastFilterTone = opaqueTone;
                mCachedToneFilter = new PorterDuffColorFilter(opaqueTone, PorterDuff.Mode.SRC_IN);
            }
            return mCachedToneFilter;
        }

        private void animateToBannerTone(int targetTone) {
            if (mToneAnimator != null) {
                mToneAnimator.cancel();
                mToneAnimator = null;
            }
            mTargetTone = targetTone;
            if (mCurrentTone == targetTone || !M3Motion.areAnimationsEnabled(mCard.getContext())
                    || !ViewCompat.isAttachedToWindow(mCard)) {
                applyToneImmediate(targetTone);
                return;
            }
            final int startTone = mCurrentTone;
            ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
            // Color crossfade = effects: M3E slow effects spring (never overshoots).
            animator.setDuration(M3Motion.SPRING_SLOW_EFFECTS_MS);
            animator.setInterpolator(M3Motion.slowEffects());
            animator.addUpdateListener(anim -> {
                float t = (float) anim.getAnimatedValue();
                applyToneVisuals(ColorUtils.blendARGB(startTone, targetTone, t));
            });
            animator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    if (mToneAnimator == animation) {
                        mToneAnimator = null;
                        applyToneImmediate(targetTone);
                    }
                }

                @Override
                public void onAnimationCancel(Animator animation) {
                    if (mToneAnimator == animation) {
                        mToneAnimator = null;
                    }
                }
            });
            mToneAnimator = animator;
            animator.start();
        }

        private void applyToneImmediate(int tone) {
            applyToneVisuals(tone);
            mPlayerView.setShutterBackgroundColor(tone);
        }

        private void applyToneVisuals(int tone) {
            mCurrentTone = tone;

            Drawable bg = mCard.getBackground();
            if (bg instanceof GradientDrawable) {
                ((GradientDrawable) bg).setColor(tone);
            } else {
                mCard.setBackground(ViewUtil.createRoundedDrawable(tone, 0, 0, mCornerRadius));
            }

            ColorFilter toneFilter = getToneFilter(tone);
            boolean isRtl = ViewCompat.getLayoutDirection(mCard) == ViewCompat.LAYOUT_DIRECTION_RTL;
            mHorizontalScrimDrawable.setScrimParams(tone, toneFilter, mMediaStartFraction, isRtl);

            if (mCombinedVerticalScrimDrawable != null) {
                mCombinedVerticalScrimDrawable.setTone(tone, toneFilter);
            } else {
                mTopScrimDrawable.setTone(tone, toneFilter);
                mBottomScrimDrawable.setTone(tone, toneFilter);
            }
        }

        private void cancelToneAnimation() {
            if (mToneAnimator != null) {
                mToneAnimator.cancel();
                mToneAnimator = null;
            }
        }

        void bind(@NonNull HeroSpotlightRow row) {
            mRow = row;
            mPlayerView.setShutterBackgroundColor(mTargetTone);
            if (ViewCompat.isAttachedToWindow(mCard)) {
                attachScrollObserver();
            }
            updateViewportVisibility();
            renderCurrentSlide(false, 0);
        }

        void refreshPlaylist() {
            if (mRow == null) {
                return;
            }
            List<Video> videos = mRow.getVideos();
            if (videos.isEmpty()) {
                return;
            }
            renderDots(videos.size(), mRow.getSelectedIndex());
            onPlaybackProgress(mPreviewController.getPlaybackProgressFraction());
            Video nextVideo = videos.size() > 1
                    ? videos.get((mRow.getSelectedIndex() + 1) % videos.size())
                    : null;
            mPreviewController.updateNextVideo(nextVideo);
        }

        void unbind() {
            detachScrollObserver();
            detachTitleBarObserver();
            mCard.removeCallbacks(mGeometryUpdateRunnable);
            mMediaContainer.removeCallbacks(mMediaWidthRunnable);
            mMainHandler.removeCallbacksAndMessages(null);
            mGeometryUpdatePosted = false;
            mGeometryMeasured = false;
            mGeometryRetryCount = 0;
            mMediaWidthUpdatePosted = false;
            cancelToneAnimation();
            cancelTextSlideAnimations();
            M3Motion.cancelFocusAnimations(mCard);
            mPreviewController.release();
            Context ctx = mCard.getContext().getApplicationContext();
            Glide.with(ctx).clear(mArtwork);
            mActiveImageKey = null;
            mRow = null;
        }

        void setHostResumed(boolean resumed) {
            mPreviewController.setResumed(resumed);
        }

        void onHostStop() {
            cancelToneAnimation();
            mMainHandler.removeCallbacksAndMessages(null);
            mPreviewController.release();
        }

        void onHostDestroy() {
            detachScrollObserver();
            detachTitleBarObserver();
            mCard.removeCallbacks(mGeometryUpdateRunnable);
            mMediaContainer.removeCallbacks(mMediaWidthRunnable);
            mMainHandler.removeCallbacksAndMessages(null);
            mGeometryUpdatePosted = false;
            mGeometryMeasured = false;
            mGeometryRetryCount = 0;
            mMediaWidthUpdatePosted = false;
            ViewCompat.setOnApplyWindowInsetsListener(mWrapper, null);
            cancelToneAnimation();
            cancelTextSlideAnimations();
            M3Motion.cancelFocusAnimations(mCard);
            mPreviewController.release();
        }

        boolean hasHeroFocus() {
            return mCard.hasFocus();
        }

        void restoreFocusIfNeeded() {
            if (ViewCompat.isAttachedToWindow(mCard) && mCard.isFocusable() && !mCard.hasFocus()) {
                mCard.requestFocus();
            }
        }

        void setRecyclerDragging(boolean dragging) {
            mIsRecyclerDragging = dragging;
            mPreviewController.setUserInteracting(mIsTouchInteracting || mIsRecyclerDragging);
        }

        private void setTouchInteracting(boolean interacting) {
            mIsTouchInteracting = interacting;
            mPreviewController.setUserInteracting(mIsTouchInteracting || mIsRecyclerDragging);
        }

        void updateViewportVisibility() {
            boolean visible = isHeroVisibleInViewport();
            if (visible && !mGeometryMeasured) {
                scheduleGeometryUpdate();
            }
            mPreviewController.setHeroVisible(visible);
        }

        private boolean isHeroVisibleInViewport() {
            if (!ViewCompat.isAttachedToWindow(mCard) || mCard.getVisibility() != View.VISIBLE || mCard.getHeight() <= 0) {
                return false;
            }
            if (!mCard.getGlobalVisibleRect(mTempVisibleRect)) {
                return false;
            }
            return mTempVisibleRect.height() >= mCard.getHeight() * 0.25f;
        }

        private void triggerWatch() {
            if (mRow != null && mRow.getListener() != null && mRow.getCurrentVideo() != null) {
                long previewPosMs = mPreviewController.getCurrentPositionMs();
                // Release hardware decoder before launching PlaybackActivity without permanently
                // latching mIsResumed=false if an in-place item (playlist/channel) doesn't pause host.
                mPreviewController.release();
                mRow.getListener().onWatchClicked(mRow.getCurrentVideo(), previewPosMs);
            }
        }

        @Override
        public void onAutoAdvance() {
            if (mRow != null && mRow.getVideos().size() > 1 && ViewCompat.isAttachedToWindow(mCard)) {
                advanceSlide(1, true);
            }
        }

        @Override
        public void onPlaybackProgress(float fraction) {
            if (mActiveDotProgressFill == null || mActiveDotWidthPx <= 0) {
                return;
            }
            float clamped = Math.max(0f, Math.min(1f, fraction));
            boolean isRtl = ViewCompat.getLayoutDirection(mDotsContainer) == ViewCompat.LAYOUT_DIRECTION_RTL;
            float width = mActiveDotProgressFill.getWidth() > 0
                    ? mActiveDotProgressFill.getWidth() : mActiveDotWidthPx;
            mActiveDotProgressFill.setPivotX(isRtl ? width : 0f);
            mActiveDotProgressFill.setScaleX(clamped);
        }

        private void cancelTextSlideAnimations() {
            if (mTitleAlphaAnim != null) {
                mTitleAlphaAnim.cancel();
                mTitleAlphaAnim = null;
            }
            if (mChannelAlphaAnim != null) {
                mChannelAlphaAnim.cancel();
                mChannelAlphaAnim = null;
            }
            if (mStatsAlphaAnim != null) {
                mStatsAlphaAnim.cancel();
                mStatsAlphaAnim = null;
            }
            mTitle.animate().cancel();
            mChannel.animate().cancel();
            mStats.animate().cancel();
            mTitle.setAlpha(1f);
            mTitle.setTranslationX(0f);
            mChannel.setAlpha(1f);
            mChannel.setTranslationX(0f);
            mStats.setAlpha(1f);
            mStats.setTranslationX(0f);
        }

        @Nullable
        private ObjectAnimator animateHeroTextEnter(
                @Nullable View view,
                float startTranslationX,
                @Nullable ObjectAnimator prevAlphaAnim) {
            if (prevAlphaAnim != null) {
                prevAlphaAnim.cancel();
            }
            if (view == null) {
                return null;
            }
            view.animate().cancel();
            if (view.getVisibility() != View.VISIBLE
                    || !M3Motion.areAnimationsEnabled(view.getContext())
                    || !ViewCompat.isAttachedToWindow(view)) {
                view.setAlpha(1f);
                view.setTranslationX(0f);
                return null;
            }
            view.setAlpha(0f);
            view.setTranslationX(startTranslationX);
            view.animate()
                    .translationX(0f)
                    .setDuration(M3Motion.SPRING_DEFAULT_SPATIAL_MS)
                    .setInterpolator(M3Motion.defaultSpatial())
                    .start();
            ObjectAnimator alphaAnim = ObjectAnimator.ofFloat(view, View.ALPHA, 0f, 1f);
            alphaAnim.setDuration(M3Motion.SPRING_DEFAULT_EFFECTS_MS);
            alphaAnim.setInterpolator(M3Motion.defaultEffects());
            alphaAnim.start();
            return alphaAnim;
        }

        private void advanceSlide(int delta, boolean animate) {
            if (mRow == null || mRow.getVideos().isEmpty()) {
                return;
            }
            mRow.setSelectedIndex(mRow.getSelectedIndex() + delta);
            renderCurrentSlide(animate, delta);
            if (mRow.getListener() != null && mRow.getCurrentVideo() != null) {
                mRow.getListener().onVideoHighlighted(mRow.getCurrentVideo());
            }
        }

        private void renderCurrentSlide(boolean animate, int slideDirection) {
            if (mRow == null) {
                return;
            }
            List<Video> videos = mRow.getVideos();
            Video video = mRow.getCurrentVideo();
            if (video == null) {
                return;
            }
            Context ctx = mCard.getContext();
            final boolean isRtl = ViewCompat.getLayoutDirection(mCard) == ViewCompat.LAYOUT_DIRECTION_RTL;

            String title = video.getTitleFull() != null ? video.getTitleFull() : video.getTitle();
            String channel = video.getAuthor();
            String stats = extractStatsText(video, channel);

            mTitle.setText(title);
            mChannel.setText(channel);
            mChannel.setVisibility(TextUtils.isEmpty(channel) ? View.GONE : View.VISIBLE);
            mStats.setText(stats);
            mStats.setVisibility(TextUtils.isEmpty(stats) ? View.GONE : View.VISIBLE);

            // Single accessibility label combining title and channel (button role exposed via delegate)
            if (!TextUtils.isEmpty(title) && !TextUtils.isEmpty(channel)) {
                mCard.setContentDescription(title + ", " + channel);
            } else {
                mCard.setContentDescription(title);
            }

            if (animate) {
                int dir = slideDirection < 0 ? -1 : 1;
                float rtlSign = isRtl ? -1f : 1f;
                float slidePx = M3Motion.SLIDE_OFFSET_DP
                        * ctx.getResources().getDisplayMetrics().density
                        * dir
                        * rtlSign;
                mTitleAlphaAnim = animateHeroTextEnter(mTitle, slidePx, mTitleAlphaAnim);
                mChannelAlphaAnim = animateHeroTextEnter(mChannel, slidePx, mChannelAlphaAnim);
                mStatsAlphaAnim = animateHeroTextEnter(mStats, slidePx, mStatsAlphaAnim);
            } else {
                cancelTextSlideAnimations();
            }

            // Apply cached swatch immediately if available; otherwise load bitmap & sample swatch
            int thumbQuality = MainUIData.instance(ctx).getThumbQuality();
            final String primaryUrl = !TextUtils.isEmpty(video.bgImageUrl)
                    ? video.bgImageUrl
                    : ClickbaitRemover.updateThumbnail(video, thumbQuality);
            final String baseCacheKey = !TextUtils.isEmpty(video.videoId) ? video.videoId : primaryUrl;
            final String cacheKey = !TextUtils.isEmpty(baseCacheKey)
                    ? baseCacheKey + (isRtl ? "_rtl" : "_ltr")
                    : null;
            mActiveImageKey = cacheKey;

            Integer cachedTone = !TextUtils.isEmpty(cacheKey) ? mToneCache.get(cacheKey) : null;
            if (cachedTone != null) {
                animateToBannerTone(cachedTone);
            }

            if (!(ctx instanceof Activity) || (Build.VERSION.SDK_INT < 17 || !((Activity) ctx).isDestroyed())) {
                int targetW = mMediaContainer != null && mMediaContainer.getWidth() > 0
                        ? mMediaContainer.getWidth()
                        : mArtwork.getWidth();
                int targetH = mMediaContainer != null && mMediaContainer.getHeight() > 0
                        ? mMediaContainer.getHeight()
                        : mArtwork.getHeight();
                com.bumptech.glide.RequestBuilder<Drawable> heroReq = Glide.with(ctx)
                        .load(primaryUrl)
                        .apply(GLIDE_HERO_OPTIONS);
                com.bumptech.glide.RequestBuilder<Drawable> fallbackReq = Glide.with(ctx)
                        .load(video.getCardImageUrl())
                        .apply(GLIDE_HERO_OPTIONS)
                        .transition(ViewUtil.glideCrossFade(ctx, M3Motion.DURATION_SLOW_MS))
                        .error(R.drawable.card_placeholder);
                if (targetW > 0 && targetH > 0) {
                    heroReq = heroReq.override(targetW, targetH);
                    fallbackReq = fallbackReq.override(targetW, targetH);
                }
                heroReq
                        .listener(new RequestListener<Drawable>() {
                            @Override
                            public boolean onLoadFailed(
                                    @Nullable GlideException e,
                                    Object model,
                                    Target<Drawable> target,
                                    boolean isFirstResource) {
                                if (TextUtils.equals(cacheKey, mActiveImageKey) && cachedTone == null) {
                                    animateToBannerTone(mFallbackTone);
                                }
                                return false;
                            }

                            @Override
                            public boolean onResourceReady(
                                    Drawable resource,
                                    Object model,
                                    Target<Drawable> target,
                                    DataSource dataSource,
                                    boolean isFirstResource) {
                                if (!TextUtils.equals(cacheKey, mActiveImageKey)) {
                                    return false;
                                }
                                if (cachedTone == null) {
                                    if (resource instanceof BitmapDrawable) {
                                        final Bitmap bitmap = ((BitmapDrawable) resource).getBitmap();
                                        final int[] sampledPixels = extractEdgeStripSample(bitmap, isRtl);
                                        if (sampledPixels != null && sampledPixels.length > 0) {
                                            final WeakReference<HeroViewHolder> holderRef =
                                                    new WeakReference<>(HeroViewHolder.this);
                                            final int screenBg = mScreenBg;
                                            final int fallbackTone = mFallbackTone;
                                            sToneExecutor.execute(() -> {
                                                int derived = extractMutedBannerTone(
                                                        sampledPixels, screenBg, fallbackTone);
                                                HeroViewHolder vh = holderRef.get();
                                                if (vh == null) {
                                                    return;
                                                }
                                                vh.mMainHandler.post(() -> {
                                                    HeroViewHolder mainVh = holderRef.get();
                                                    if (mainVh == null
                                                            || mainVh.mRow == null
                                                            || !TextUtils.equals(cacheKey, mainVh.mActiveImageKey)) {
                                                        return;
                                                    }
                                                    if (!TextUtils.isEmpty(cacheKey)) {
                                                        mainVh.mToneCache.put(cacheKey, derived);
                                                    }
                                                    mainVh.animateToBannerTone(derived);
                                                });
                                            });
                                        } else {
                                            animateToBannerTone(mFallbackTone);
                                        }
                                    } else {
                                        animateToBannerTone(mFallbackTone);
                                    }
                                }
                                return false;
                            }
                        })
                        .transition(ViewUtil.glideCrossFade(ctx, M3Motion.DURATION_SLOW_MS))
                        .error(fallbackReq)
                        .into(mArtwork);
            }

            renderDots(videos.size(), mRow.getSelectedIndex());

            Video nextVideo = null;
            if (videos.size() > 1) {
                int nextIdx = (mRow.getSelectedIndex() + 1) % videos.size();
                nextVideo = videos.get(nextIdx);
            }
            mPreviewController.bindVideo(video, nextVideo);
        }

        private static String extractStatsText(@NonNull Video video, @Nullable String channel) {
            CharSequence rawSeq = video.getSecondTitleFull() != null ? video.getSecondTitleFull() : video.getSecondTitle();
            String raw = rawSeq != null ? rawSeq.toString().trim() : "";
            if (raw.isEmpty()) {
                return "";
            }
            if (TextUtils.isEmpty(channel)) {
                return raw;
            }
            String[] parts = raw.split(Video.TERTIARY_TEXT_DELIM);
            List<String> kept = new ArrayList<>(parts.length);
            for (String part : parts) {
                String trimmed = part != null ? part.trim() : "";
                if (!trimmed.isEmpty() && !trimmed.equalsIgnoreCase(channel.trim())) {
                    kept.add(trimmed);
                }
            }
            return TextUtils.join("  " + Video.TERTIARY_TEXT_DELIM + "  ", kept);
        }

        @Nullable
        private static int[] extractEdgeStripSample(@Nullable Bitmap bitmap, boolean sampleEndEdge) {
            if (bitmap == null || bitmap.isRecycled()) {
                return null;
            }
            int width = bitmap.getWidth();
            int height = bitmap.getHeight();
            if (width <= 0 || height <= 0) {
                return null;
            }

            // Copy a compact immutable edge-strip sample on the main thread so background
            // HSL extraction is 100% immune to Glide BitmapPool recycling.
            int stripWidth = Math.max(1, Math.round(width * TONE_EDGE_STRIP_FRACTION));
            int startX = sampleEndEdge ? Math.max(0, width - stripWidth) : 0;
            int endX = Math.min(width, startX + stripWidth);
            int spanX = Math.max(1, endX - startX);
            int cols = Math.min(8, spanX);
            int rows = Math.min(16, height);
            int[] pixels = new int[cols * rows];
            int idx = 0;

            try {
                for (int r = 0; r < rows; r++) {
                    int y = Math.min(height - 1, (int) (((r + 0.5f) * height) / rows));
                    for (int c = 0; c < cols; c++) {
                        int x = Math.min(endX - 1, startX + (int) (((c + 0.5f) * spanX) / cols));
                        pixels[idx++] = bitmap.getPixel(x, y);
                    }
                }
                return pixels;
            } catch (RuntimeException ignored) {
                return null;
            }
        }

        private static int extractMutedBannerTone(
                @Nullable int[] sampledPixels, int screenBg, int fallbackTone) {
            if (sampledPixels == null || sampledPixels.length == 0) {
                return fallbackTone;
            }

            long mutedSumR = 0;
            long mutedSumG = 0;
            long mutedSumB = 0;
            long mutedWeight = 0;

            long allSumR = 0;
            long allSumG = 0;
            long allSumB = 0;
            long allCount = 0;

            float[] hsl = new float[3];

            for (int px : sampledPixels) {
                if (Color.alpha(px) < 128) {
                    continue;
                }
                int r = Color.red(px);
                int g = Color.green(px);
                int b = Color.blue(px);
                allSumR += r;
                allSumG += g;
                allSumB += b;
                allCount++;

                ColorUtils.colorToHSL(px, hsl);
                // Prefer dark/muted edge mid-tones and avoid neon highlights
                if (hsl[1] >= 0.08f && hsl[2] >= 0.05f && hsl[2] <= 0.72f) {
                    int weight = Math.max(1, Math.round((1f - hsl[2]) * 10f));
                    mutedSumR += (long) r * weight;
                    mutedSumG += (long) g * weight;
                    mutedSumB += (long) b * weight;
                    mutedWeight += weight;
                }
            }

            int baseColor;
            if (mutedWeight > 0) {
                baseColor = Color.rgb(
                        (int) (mutedSumR / mutedWeight),
                        (int) (mutedSumG / mutedWeight),
                        (int) (mutedSumB / mutedWeight));
            } else if (allCount > 0) {
                baseColor = Color.rgb(
                        (int) (allSumR / allCount),
                        (int) (allSumG / allCount),
                        (int) (allSumB / allCount));
            } else {
                return fallbackTone;
            }

            // Clamp HSL saturation and lightness strictly dark/muted, then blend heavily toward theme surface
            ColorUtils.colorToHSL(baseColor, hsl);
            hsl[1] = Math.min(TONE_MAX_SATURATION, Math.max(TONE_MIN_SATURATION, hsl[1] * TONE_SATURATION_SCALE));
            hsl[2] = Math.min(TONE_MAX_LIGHTNESS, Math.max(TONE_MIN_LIGHTNESS, hsl[2] * TONE_LIGHTNESS_SCALE));
            int mutedTone = ColorUtils.HSLToColor(hsl);
            return ColorUtils.blendARGB(mutedTone, screenBg, TONE_SURFACE_BLEND_RATIO);
        }

        private void updateDotsContainerAppearance(boolean focused) {
            if (!mTvRedesign || mDotsContainer == null) {
                return;
            }
            int strokeColor = focused
                    ? ColorUtils.setAlphaComponent(mOutlineColor, 160)
                    : ColorUtils.setAlphaComponent(mHairlineColor, 140);
            if (mDotsContainerBg == null) {
                mDotsContainerBg = ViewUtil.createRoundedDrawable(
                        mDotsScrimBg, strokeColor, mHairlineStrokePx, mPillRadius);
                mDotsContainer.setBackground(mDotsContainerBg);
            } else {
                mDotsContainerBg.setStroke(mHairlineStrokePx, strokeColor);
                if (mDotsContainer.getBackground() != mDotsContainerBg) {
                    mDotsContainer.setBackground(mDotsContainerBg);
                }
            }
        }

        private void updateSlideArrowVisibility(boolean focused) {
            if (!mTvRedesign) {
                return;
            }
            boolean showArrows = focused && mRow != null && mRow.getVideos().size() > 1;
            int activeIndex = mRow != null ? mRow.getSelectedIndex() : 0;
            if (mPrevArrowView != null) {
                mPrevArrowView.setVisibility(showArrows ? View.VISIBLE : View.GONE);
                mPrevArrowView.setAlpha(activeIndex > 0 ? 0.9f : 0.3f);
            }
            if (mNextArrowView != null) {
                mNextArrowView.setVisibility(showArrows ? View.VISIBLE : View.GONE);
                mNextArrowView.setAlpha(0.9f);
            }
        }

        private void renderDots(int count, int activeIndex) {
            if (count <= 1) {
                mDotsContainer.removeAllViews();
                mDotTracks.clear();
                mDotFills.clear();
                mActiveDotProgressFill = null;
                mPrevArrowView = null;
                mNextArrowView = null;
                mActiveDotWidthPx = 0;
                mRenderedDotCount = count;
                mLastActiveDotIndex = -1;
                mDotsContainer.setVisibility(View.GONE);
                return;
            }

            mDotsContainer.setVisibility(View.VISIBLE);
            if (mTvRedesign) {
                updateDotsContainerAppearance(mCard.hasFocus());
            } else {
                mDotsContainer.setBackground(null);
            }

            Context ctx = mDotsContainer.getContext();
            float density = ctx.getResources().getDisplayMetrics().density;
            boolean isRtl = ViewCompat.getLayoutDirection(mDotsContainer) == ViewCompat.LAYOUT_DIRECTION_RTL;
            int activeW = Math.round(26 * density);
            int inactiveW = Math.round(7 * density);
            int dotH = Math.round(7 * density);

            if (count != mRenderedDotCount || mDotTracks.size() != count) {
                mDotsContainer.removeAllViews();
                mDotTracks.clear();
                mDotFills.clear();
                mActiveDotProgressFill = null;
                mPrevArrowView = null;
                mNextArrowView = null;
                mRenderedDotCount = count;
                mLastActiveDotIndex = -1;

                if (mTvRedesign) {
                    int arrowSizePx = Math.round(14 * density);
                    int arrowGapPx = Math.round(6 * density);

                    mPrevArrowView = createSlideArrow(ctx, arrowSizePx, mOnSurfaceColor, isRtl ? 0f : 180f, v -> {
                        if (mRow != null && mRow.getSelectedIndex() > 0) {
                            advanceSlide(-1, true);
                        }
                    });
                    LinearLayout.LayoutParams prevLp = new LinearLayout.LayoutParams(arrowSizePx, arrowSizePx);
                    prevLp.setMarginEnd(arrowGapPx);
                    mDotsContainer.addView(mPrevArrowView, prevLp);
                }

                for (int i = 0; i < count; i++) {
                    final int idx = i;
                    FrameLayout pillTrack = new FrameLayout(ctx);
                    pillTrack.setBackground(ViewUtil.createRoundedDrawable(mDotInactiveColor, 0, 0, mPillRadius));
                    ViewUtil.applyRoundedOutline(pillTrack, mPillRadius);
                    pillTrack.setFocusable(false);
                    pillTrack.setContentDescription(ctx.getString(R.string.hero_page_indicator, idx + 1, count));
                    pillTrack.setOnClickListener(v -> {
                        if (mRow != null) {
                            int prevIdx = mRow.getSelectedIndex();
                            mRow.setSelectedIndex(idx);
                            renderCurrentSlide(true, idx >= prevIdx ? 1 : -1);
                            if (mRow.getListener() != null && mRow.getCurrentVideo() != null) {
                                mRow.getListener().onVideoHighlighted(mRow.getCurrentVideo());
                            }
                        }
                    });

                    View fill = new View(ctx);
                    fill.setBackground(ViewUtil.createRoundedDrawable(mPrimaryColor, 0, 0, mPillRadius));
                    fill.setVisibility(View.GONE);
                    pillTrack.addView(fill, new FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(inactiveW, dotH);
                    if (i > 0) {
                        lp.setMarginStart(Math.round(6 * density));
                    }
                    mDotsContainer.addView(pillTrack, lp);
                    mDotTracks.add(pillTrack);
                    mDotFills.add(fill);
                }

                if (mTvRedesign) {
                    int arrowSizePx = Math.round(14 * density);
                    int arrowGapPx = Math.round(6 * density);

                    mNextArrowView = createSlideArrow(
                            ctx, arrowSizePx, mOnSurfaceColor, isRtl ? 180f : 0f, v -> advanceSlide(1, true));
                    LinearLayout.LayoutParams nextLp = new LinearLayout.LayoutParams(arrowSizePx, arrowSizePx);
                    nextLp.setMarginStart(arrowGapPx);
                    mDotsContainer.addView(mNextArrowView, nextLp);
                }
            }

            boolean activeChanged = mLastActiveDotIndex != activeIndex;
            mLastActiveDotIndex = activeIndex;
            mActiveDotProgressFill = null;
            mActiveDotWidthPx = activeW;

            for (int i = 0; i < count; i++) {
                boolean active = i == activeIndex;
                FrameLayout track = mDotTracks.get(i);
                View fill = mDotFills.get(i);
                int targetW = active ? activeW : inactiveW;

                ViewGroup.LayoutParams rawLp = track.getLayoutParams();
                if (rawLp instanceof LinearLayout.LayoutParams && rawLp.width != targetW) {
                    rawLp.width = targetW;
                    track.setLayoutParams(rawLp);
                }
                Drawable trackBg = track.getBackground();
                if (trackBg instanceof GradientDrawable) {
                    ((GradientDrawable) trackBg).setColor(active ? mDotActiveTrackColor : mDotInactiveColor);
                }

                if (active) {
                    fill.setVisibility(View.VISIBLE);
                    fill.setPivotX(isRtl ? targetW : 0f);
                    fill.setScaleX(0f);
                    mActiveDotProgressFill = fill;
                    if (activeChanged) {
                        M3Motion.animateFadeIn(track, M3Motion.DURATION_FAST_MS);
                    }
                } else {
                    fill.setVisibility(View.GONE);
                    fill.setScaleX(0f);
                }
            }

            if (mTvRedesign) {
                updateSlideArrowVisibility(mCard.hasFocus());
            }
        }

        private static ImageView createSlideArrow(
                Context ctx,
                int sizePx,
                int tintColor,
                float rotationDeg,
                View.OnClickListener clickListener) {
            ImageView arrow = new ImageView(ctx);
            arrow.setImageDrawable(ContextCompat.getDrawable(ctx, R.drawable.ic_m3_chevron_right));
            arrow.setScaleType(ImageView.ScaleType.FIT_CENTER);
            arrow.setRotation(rotationDeg);
            arrow.setFocusable(false);
            arrow.setFocusableInTouchMode(false);
            arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            M3Motion.setImageTint(arrow, tintColor);
            arrow.setOnClickListener(clickListener);
            return arrow;
        }
    }
}
