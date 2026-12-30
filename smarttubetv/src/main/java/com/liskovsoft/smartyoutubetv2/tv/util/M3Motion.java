package com.liskovsoft.smartyoutubetv2.tv.util;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build.VERSION;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.animation.Interpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.util.WeakHashMap;

import com.liskovsoft.sharedutils.motion.MotionSpec;
import com.liskovsoft.smartyoutubetv2.tv.R;

/**
 * Android View animation helpers backed by {@link MotionSpec} (the single source of truth).
 * Spatial motion (scale, corner shape) follows M3 Expressive spatial springs, which settle with a
 * subtle overshoot; effects (color, opacity, elevation) use non-overshooting effects springs.
 * All animations are interruptible, hardware-accelerated and honor reduced-motion settings.
 */
public final class M3Motion {
    // Re-exported tokens from MotionSpec
    public static final long DURATION_FAST_MS = MotionSpec.DURATION_FAST_MS;
    public static final long DURATION_STANDARD_MS = MotionSpec.DURATION_STANDARD_MS;
    public static final long DURATION_SLOW_MS = MotionSpec.DURATION_SLOW_MS;

    public static final long STAGGER_STEP_MS = MotionSpec.STAGGER_STEP_MS;
    public static final int MAX_STAGGER_ITEMS = MotionSpec.MAX_STAGGER_ITEMS;
    public static final long LOADING_SHOW_DELAY_MS = MotionSpec.LOADING_SHOW_DELAY_MS;
    public static final long HIDE_DEBOUNCE_MS = MotionSpec.HIDE_DEBOUNCE_MS;

    public static final float SLIDE_OFFSET_DP = MotionSpec.SLIDE_OFFSET_DP;
    public static final float SLIDE_OFFSET_COMPACT_DP = MotionSpec.SLIDE_OFFSET_COMPACT_DP;
    public static final float FOCUS_SCALE_SUBTLE = MotionSpec.FOCUS_SCALE_SUBTLE;
    public static final float FOCUS_SCALE_DEFAULT = MotionSpec.FOCUS_SCALE_DEFAULT;
    public static final float FOCUS_SCALE_CARD = MotionSpec.FOCUS_SCALE_CARD;
    public static final float FOCUS_SCALE_ICON = MotionSpec.FOCUS_SCALE_ICON;
    public static final float FOCUS_SCALE_HERO_BUTTON = MotionSpec.FOCUS_SCALE_HERO_BUTTON;
    public static final float PRESS_SCALE = MotionSpec.PRESS_SCALE;
    public static final float DIALOG_ENTER_SCALE = MotionSpec.DIALOG_ENTER_SCALE;
    public static final float ELEVATION_REST_DP = MotionSpec.ELEVATION_REST_DP;
    public static final float ELEVATION_FOCUSED_DP = MotionSpec.ELEVATION_FOCUSED_DP;

    private static final WeakHashMap<View, PressFeedbackListener> PRESS_FEEDBACK = new WeakHashMap<>();
    private static final Object INITIAL_ANIM_PENDING = new Object();

    private M3Motion() {
    }

    public static final long SPRING_FAST_SPATIAL_MS = MotionSpec.SPRING_FAST_SPATIAL_MS;
    public static final long SPRING_DEFAULT_SPATIAL_MS = MotionSpec.SPRING_DEFAULT_SPATIAL_MS;
    public static final long SPRING_FAST_EFFECTS_MS = MotionSpec.SPRING_FAST_EFFECTS_MS;
    public static final long SPRING_DEFAULT_EFFECTS_MS = MotionSpec.SPRING_DEFAULT_EFFECTS_MS;
    public static final long SPRING_SLOW_EFFECTS_MS = MotionSpec.SPRING_SLOW_EFFECTS_MS;

    /** M3E fast spatial spring: scale / position / corner shape of small components (bounces). */
    public static Interpolator fastSpatial() {
        return MotionSpec.fastSpatial();
    }

    /** M3E default spatial spring: medium surfaces (bounces subtly). */
    public static Interpolator defaultSpatial() {
        return MotionSpec.defaultSpatial();
    }

    /** M3E fast effects spring: color / opacity / shadow on small components (never overshoots). */
    public static Interpolator fastEffects() {
        return MotionSpec.fastEffects();
    }

    /** M3E default effects spring: color / opacity on medium surfaces (never overshoots). */
    public static Interpolator defaultEffects() {
        return MotionSpec.defaultEffects();
    }

    /** M3E slow effects spring: large crossfades / scrims (never overshoots). */
    public static Interpolator slowEffects() {
        return MotionSpec.slowEffects();
    }

    public static Interpolator emphasizedDecelerate() {
        return MotionSpec.emphasizedDecelerate();
    }

    public static Interpolator accelerate() {
        return MotionSpec.accelerate();
    }

    public static boolean areAnimationsEnabled(@Nullable Context context) {
        return MotionSpec.areAnimationsEnabled(context);
    }

    public static long scaledDuration(long baseDurationMs, float normalizedDelta) {
        return MotionSpec.scaledDuration(baseDurationMs, normalizedDelta);
    }

    /**
     * Animates view focus scale on the M3 Expressive fast spatial spring (subtle settle bounce).
     */
    public static void animateFocusScale(@Nullable View view, boolean focused, float focusedScale) {
        if (view == null) {
            return;
        }
        float targetScale = focused ? focusedScale : 1.0f;
        view.animate().cancel();
        if (!areAnimationsEnabled(view.getContext()) || !ViewCompat.isAttachedToWindow(view)) {
            view.setScaleX(targetScale);
            view.setScaleY(targetScale);
            return;
        }
        view.animate()
                .scaleX(targetScale)
                .scaleY(targetScale)
                .setDuration(SPRING_FAST_SPATIAL_MS)
                .setInterpolator(fastSpatial())
                .start();
    }

    /**
     * Animates TV focus elevation between {@link #ELEVATION_REST_DP} and {@link #ELEVATION_FOCUSED_DP}.
     */
    public static void applyTvFocusElevation(@Nullable View view, boolean focused) {
        if (view == null || !ViewUtil.isTvRedesignEnabled(view.getContext())) {
            return;
        }
        animateFocusElevation(view, focused, ELEVATION_REST_DP, ELEVATION_FOCUSED_DP);
    }

    /**
     * Tactile press feedback that briefly scales toward {@link #PRESS_SCALE} without delaying input.
     */
    public static void animatePressScale(@Nullable View view, boolean pressed, float restingScale) {
        if (view == null) {
            return;
        }
        float targetScale = pressed ? restingScale * PRESS_SCALE : restingScale;
        view.animate().cancel();
        if (!areAnimationsEnabled(view.getContext()) || !ViewCompat.isAttachedToWindow(view)) {
            view.setScaleX(targetScale);
            view.setScaleY(targetScale);
            return;
        }
        view.animate()
                .scaleX(targetScale)
                .scaleY(targetScale)
                // Press dips fast without overshoot; release springs back with the expressive bounce.
                .setDuration(pressed ? DURATION_FAST_MS : SPRING_FAST_SPATIAL_MS)
                .setInterpolator(pressed ? fastEffects() : fastSpatial())
                .start();
    }

    /**
     * Attaches non-blocking D-pad center/enter and touch press feedback without duplicating listeners.
     */
    public static void attachPressFeedback(@Nullable View view, float focusedScale) {
        if (view == null) {
            return;
        }
        PressFeedbackListener existing = PRESS_FEEDBACK.get(view);
        if (existing != null) {
            existing.focusedScale = focusedScale;
            return;
        }
        PressFeedbackListener listener = new PressFeedbackListener(focusedScale);
        PRESS_FEEDBACK.put(view, listener);
        view.setOnTouchListener(listener);
        ensureKeyListenerSlot(view);
    }

    /**
     * Installs or clears a single replaceable secondary {@link View.OnKeyListener} (e.g. from a
     * recycled ViewHolder presenter) without overwriting press feedback or chained listeners.
     */
    public static void setSecondaryKeyListener(@Nullable View view, @Nullable View.OnKeyListener secondary) {
        if (view == null) {
            return;
        }
        Object existing = view.getTag(R.id.m3_chained_key_listener_tag);
        if (secondary == null) {
            if (existing instanceof KeyListenerSlot) {
                ((KeyListenerSlot) existing).secondary = null;
            }
            return;
        }
        ensureKeyListenerSlot(view).secondary = secondary;
    }

    /**
     * Chains an {@link View.OnKeyListener} onto a view without overwriting an existing listener
     * (e.g. preserving press feedback or D-pad navigation handlers).
     */
    public static void chainOnKeyListener(@Nullable View view, @Nullable View.OnKeyListener next) {
        if (view == null || next == null) {
            return;
        }
        KeyListenerSlot slot = ensureKeyListenerSlot(view);
        if (next == PRESS_FEEDBACK.get(view) || slot.chained == next) {
            return;
        }
        final View.OnKeyListener prev = slot.chained;
        slot.chained = prev == null
                ? next
                : (v, keyCode, event) -> next.onKey(v, keyCode, event) || prev.onKey(v, keyCode, event);
    }

    private static KeyListenerSlot ensureKeyListenerSlot(View view) {
        Object tag = view.getTag(R.id.m3_chained_key_listener_tag);
        if (tag instanceof KeyListenerSlot) {
            return (KeyListenerSlot) tag;
        }
        KeyListenerSlot slot = new KeyListenerSlot();
        if (tag instanceof View.OnKeyListener) {
            slot.chained = (View.OnKeyListener) tag;
        }
        view.setTag(R.id.m3_chained_key_listener_tag, slot);
        view.setOnKeyListener(slot);
        return slot;
    }

    private static final class KeyListenerSlot implements View.OnKeyListener {
        @Nullable View.OnKeyListener secondary;
        @Nullable View.OnKeyListener chained;

        @Override
        public boolean onKey(View v, int keyCode, KeyEvent event) {
            boolean handled = false;
            PressFeedbackListener press = PRESS_FEEDBACK.get(v);
            if (press != null) {
                handled = press.onKey(v, keyCode, event);
            }
            if (!handled && secondary != null) {
                handled = secondary.onKey(v, keyCode, event);
            }
            if (!handled && chained != null) {
                handled = chained.onKey(v, keyCode, event);
            }
            return handled;
        }
    }

    private static final class PressFeedbackListener implements View.OnTouchListener, View.OnKeyListener {
        float focusedScale;

        PressFeedbackListener(float focusedScale) {
            this.focusedScale = focusedScale;
        }

        @Override
        public boolean onTouch(View v, MotionEvent event) {
            int action = event.getActionMasked();
            float baseScale = v.hasFocus() ? focusedScale : 1.0f;
            if (action == MotionEvent.ACTION_DOWN) {
                animatePressScale(v, true, baseScale);
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                animatePressScale(v, false, baseScale);
            }
            return false;
        }

        @Override
        public boolean onKey(View v, int keyCode, KeyEvent event) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
                float baseScale = v.hasFocus() ? focusedScale : 1.0f;
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    animatePressScale(v, true, baseScale);
                } else if (event.getAction() == KeyEvent.ACTION_UP) {
                    animatePressScale(v, false, baseScale);
                }
            }
            return false;
        }
    }

    /**
     * Smooth entrance fade + subtle spatial slide using the standard tier and emphasized-decelerate curve.
     */
    public static void animateEnter(@Nullable View view, float startTranslationX, float startTranslationY) {
        animateEnterInternal(view, startTranslationX, startTranslationY, DURATION_STANDARD_MS, 0L);
    }

    /**
     * Staggered first-appearance animation (fade + small upward slide), capped at {@link #MAX_STAGGER_ITEMS}.
     */
    public static void animateEnterStaggered(
            @Nullable View view,
            int itemIndex,
            float startTranslationX,
            float startTranslationY) {
        if (view == null) {
            return;
        }
        if (itemIndex >= MAX_STAGGER_ITEMS || !areAnimationsEnabled(view.getContext())) {
            view.animate().cancel();
            view.setAlpha(1f);
            view.setTranslationX(0f);
            view.setTranslationY(0f);
            return;
        }
        animateEnterInternal(
                view,
                startTranslationX,
                startTranslationY,
                DURATION_STANDARD_MS,
                MotionSpec.staggerDelayMs(itemIndex));
    }

    /**
     * Animates initially visible RecyclerView children (capped at {@link #MAX_STAGGER_ITEMS})
     * once on first non-empty data appearance. Subsequent scroll or pagination updates skip.
     */
    public static void animateInitialVisibleChildren(@Nullable RecyclerView rv) {
        if (rv == null) {
            return;
        }
        Object tag = rv.getTag(R.id.m3_initial_animated_tag);
        if (Boolean.TRUE.equals(tag) || tag == INITIAL_ANIM_PENDING) {
            return;
        }
        if (!areAnimationsEnabled(rv.getContext())) {
            rv.setTag(R.id.m3_initial_animated_tag, Boolean.TRUE);
            return;
        }
        rv.setTag(R.id.m3_initial_animated_tag, INITIAL_ANIM_PENDING);
        rv.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                rv.getViewTreeObserver().removeOnPreDrawListener(this);
                if (Boolean.TRUE.equals(rv.getTag(R.id.m3_initial_animated_tag))) {
                    return true;
                }
                int count = rv.getChildCount();
                if (count <= 0) {
                    if (rv.getTag(R.id.m3_initial_animated_tag) == INITIAL_ANIM_PENDING) {
                        rv.setTag(R.id.m3_initial_animated_tag, null);
                    }
                    return true;
                }
                rv.setTag(R.id.m3_initial_animated_tag, Boolean.TRUE);
                if (!areAnimationsEnabled(rv.getContext())) {
                    return true;
                }
                float slidePx = SLIDE_OFFSET_DP * rv.getResources().getDisplayMetrics().density;
                int limit = Math.min(count, MAX_STAGGER_ITEMS);
                for (int i = 0; i < limit; i++) {
                    animateEnterStaggered(rv.getChildAt(i), i, 0f, slidePx);
                }
                return true;
            }
        });
    }

    private static void animateEnterInternal(
            @Nullable View view,
            float startTranslationX,
            float startTranslationY,
            long durationMs,
            long startDelayMs) {
        if (view == null) {
            return;
        }
        view.animate().cancel();
        if (!areAnimationsEnabled(view.getContext())) {
            view.setAlpha(1f);
            view.setTranslationX(0f);
            view.setTranslationY(0f);
            return;
        }
        view.setAlpha(0f);
        view.setTranslationX(startTranslationX);
        view.setTranslationY(startTranslationY);
        view.animate()
                .alpha(1f)
                .translationX(0f)
                .translationY(0f)
                .setStartDelay(startDelayMs)
                .setDuration(durationMs)
                .setInterpolator(emphasizedDecelerate())
                .start();
    }

    /**
     * Smooth exit fade + optional slide using the fast tier and accelerate curve.
     */
    public static void animateExit(
            @Nullable View view,
            float endTranslationX,
            float endTranslationY,
            @Nullable Runnable onEnd) {
        if (view == null) {
            if (onEnd != null) {
                onEnd.run();
            }
            return;
        }
        view.animate().cancel();
        if (!areAnimationsEnabled(view.getContext()) || !ViewCompat.isAttachedToWindow(view)) {
            view.setAlpha(1f);
            view.setTranslationX(0f);
            view.setTranslationY(0f);
            if (onEnd != null) {
                onEnd.run();
            }
            return;
        }
        view.animate()
                .alpha(0f)
                .translationX(endTranslationX)
                .translationY(endTranslationY)
                .setDuration(DURATION_FAST_MS)
                .setInterpolator(accelerate())
                .withEndAction(() -> {
                    view.setAlpha(1f);
                    view.setTranslationX(0f);
                    view.setTranslationY(0f);
                    if (onEnd != null) {
                        onEnd.run();
                    }
                })
                .start();
    }

    /**
     * Subtle fade + scale reveal for icon state changes (e.g. toggles, checkmarks).
     * Scale rides fastSpatial (gentle bounce); alpha rides fastEffects (never overshoots).
     */
    public static void animateIconReveal(@Nullable View view) {
        if (view == null) {
            return;
        }
        view.animate().cancel();
        if (!areAnimationsEnabled(view.getContext()) || !ViewCompat.isAttachedToWindow(view)) {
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
                .setDuration(SPRING_FAST_SPATIAL_MS)
                .setInterpolator(fastSpatial())
                .start();
        cancelTagAnimator(view, R.id.m3_alpha_animator);
        android.animation.ObjectAnimator alphaAnim = android.animation.ObjectAnimator.ofFloat(view, View.ALPHA, 0f, 1f);
        alphaAnim.setDuration(SPRING_FAST_EFFECTS_MS);
        alphaAnim.setInterpolator(fastEffects());
        view.setTag(R.id.m3_alpha_animator, alphaAnim);
        alphaAnim.start();
    }

    /**
     * Subtle crossfade/scale refresh when an in-place text value (like a setting pill) changes.
     */
    public static void animateTextSwap(@Nullable TextView textView, @Nullable CharSequence newText) {
        if (textView == null) {
            return;
        }
        if (android.text.TextUtils.equals(textView.getText(), newText)) {
            return;
        }
        textView.setText(newText);
        textView.animate().cancel();
        cancelTagAnimator(textView, R.id.m3_alpha_animator);
        if (!areAnimationsEnabled(textView.getContext()) || !ViewCompat.isAttachedToWindow(textView)) {
            textView.setAlpha(1f);
            textView.setScaleX(1f);
            textView.setScaleY(1f);
            return;
        }
        textView.setAlpha(0.45f);
        textView.setScaleX(0.94f);
        textView.setScaleY(0.94f);
        textView.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(SPRING_FAST_SPATIAL_MS)
                .setInterpolator(fastSpatial())
                .start();
        android.animation.ObjectAnimator alphaAnim = android.animation.ObjectAnimator.ofFloat(textView, View.ALPHA, 0.45f, 1f);
        alphaAnim.setDuration(SPRING_FAST_EFFECTS_MS);
        alphaAnim.setInterpolator(fastEffects());
        textView.setTag(R.id.m3_alpha_animator, alphaAnim);
        alphaAnim.start();
    }

    /**
     * Smooth image alpha reveal for newly loaded thumbnails.
     * Picks the matching non-overshooting M3E effects spring tier for the requested duration.
     */
    public static void animateFadeIn(@Nullable View view, long durationMs) {
        if (view == null) {
            return;
        }
        view.animate().cancel();
        if (!areAnimationsEnabled(view.getContext()) || !ViewCompat.isAttachedToWindow(view)) {
            view.setAlpha(1f);
            return;
        }
        Interpolator curve = durationMs <= 160L
                ? fastEffects()
                : (durationMs <= 250L ? defaultEffects() : slowEffects());
        view.setAlpha(0f);
        view.animate()
                .alpha(1f)
                .setDuration(durationMs)
                .setInterpolator(curve)
                .start();
    }

    /**
     * Cancels running focus color/scale/elevation/corner animators on recycled or unbound views.
     */
    public static void cancelFocusAnimations(@Nullable View view) {
        if (view == null) {
            return;
        }
        view.animate().cancel();
        cancelTagAnimator(view, R.id.m3_focus_color_animator);
        cancelTagAnimator(view, R.id.m3_elevation_animator);
        cancelTagAnimator(view, R.id.m3_corner_morph_animator);
        cancelTagAnimator(view, R.id.m3_alpha_animator);
        view.setTag(R.id.m3_focus_state_tag, null);
        view.setTag(R.id.m3_live_surface_state_tag, null);
    }

    /**
     * Cancels focus animators and resets scale back to resting 1.0x when recycling ViewHolders.
     */
    public static void resetOnUnbind(@Nullable View view) {
        if (view == null) {
            return;
        }
        cancelFocusAnimations(view);
        view.setScaleX(1.0f);
        view.setScaleY(1.0f);
        view.setAlpha(1.0f);
        view.setTranslationX(0f);
        view.setTranslationY(0f);
        if (VERSION.SDK_INT >= 21) {
            view.setElevation(0f);
        }
    }

    private static void cancelTagAnimator(View view, int tagId) {
        Object animObj = view.getTag(tagId);
        if (animObj instanceof ValueAnimator) {
            ((ValueAnimator) animObj).cancel();
            view.setTag(tagId, null);
        }
    }

    /**
     * Builds an 8-element corner radii array for segmented grouped list items
     * (rounded outer ends, tight inner corners).
     */
    public static float[] buildSegmentedRadii(
            float outerRadiusPx,
            float innerRadiusPx,
            boolean isFirst,
            boolean isLast) {
        float top = isFirst ? outerRadiusPx : innerRadiusPx;
        float bottom = isLast ? outerRadiusPx : innerRadiusPx;
        return new float[]{top, top, top, top, bottom, bottom, bottom, bottom};
    }

    /**
     * Reusable per-view live animation state for seamless mid-flight retargeting without visual snaps.
     */
    private static final class LiveSurfaceState {
        boolean hasSurface;
        int fillColor;
        int strokeColor;
        int strokePx;
        boolean hasCornerRadius;
        float cornerRadiusPx;
    }

    private static LiveSurfaceState getOrCreateLiveState(View view) {
        Object existing = view.getTag(R.id.m3_live_surface_state_tag);
        if (existing instanceof LiveSurfaceState) {
            return (LiveSurfaceState) existing;
        }
        LiveSurfaceState state = new LiveSurfaceState();
        view.setTag(R.id.m3_live_surface_state_tag, state);
        return state;
    }

    /**
     * Returns the view's live animated corner radius if tracked, or {@code fallbackPx} otherwise.
     */
    public static float getCurrentCornerRadius(@Nullable View view, float fallbackPx) {
        if (view == null) {
            return fallbackPx;
        }
        Object existing = view.getTag(R.id.m3_live_surface_state_tag);
        if (existing instanceof LiveSurfaceState && ((LiveSurfaceState) existing).hasCornerRadius) {
            return ((LiveSurfaceState) existing).cornerRadiusPx;
        }
        return fallbackPx;
    }

    /**
     * Morphs corner radius on the M3 Expressive fast spatial spring.
     * Interrupting an in-flight morph smoothly retargets from the live animated radius.
     */
    public static void animateCornerMorph(
            @Nullable View view,
            @Nullable GradientDrawable drawable,
            float fromRadiusPx,
            float toRadiusPx) {
        if (view == null || drawable == null) {
            return;
        }
        LiveSurfaceState state = getOrCreateLiveState(view);
        float startRadius = state.hasCornerRadius ? state.cornerRadiusPx : fromRadiusPx;
        cancelTagAnimator(view, R.id.m3_corner_morph_animator);
        cancelTagAnimator(view, R.id.m3_alpha_animator);
        float clampedTarget = Math.max(0f, toRadiusPx);
        if (Math.abs(startRadius - clampedTarget) < 0.5f
                || !areAnimationsEnabled(view.getContext())
                || !ViewCompat.isAttachedToWindow(view)) {
            state.hasCornerRadius = true;
            state.cornerRadiusPx = clampedTarget;
            drawable.setCornerRadius(clampedTarget);
            if (view instanceof FrameLayout && ((FrameLayout) view).getForeground() instanceof GradientDrawable) {
                ((GradientDrawable) ((FrameLayout) view).getForeground()).setCornerRadius(clampedTarget);
            }
            return;
        }
        ValueAnimator anim = ValueAnimator.ofFloat(startRadius, clampedTarget);
        // Shape morph is spatial motion: M3E fast spatial spring.
        anim.setDuration(SPRING_FAST_SPATIAL_MS);
        anim.setInterpolator(fastSpatial());
        anim.addUpdateListener(a -> {
            float r = Math.max(0f, (float) a.getAnimatedValue());
            state.hasCornerRadius = true;
            state.cornerRadiusPx = r;
            drawable.setCornerRadius(r);
            if (view instanceof FrameLayout && ((FrameLayout) view).getForeground() instanceof GradientDrawable) {
                ((GradientDrawable) ((FrameLayout) view).getForeground()).setCornerRadius(r);
            }
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (view.getTag(R.id.m3_corner_morph_animator) == animation) {
                    view.setTag(R.id.m3_corner_morph_animator, null);
                }
            }
        });
        view.setTag(R.id.m3_corner_morph_animator, anim);
        anim.start();
    }

    /**
     * Animates tactile Z elevation using the fast tier (API 21+, no-op on older platforms).
     */
    public static void animateFocusElevation(@Nullable View view, boolean focused, float baseDp, float focusedDp) {
        if (view == null || VERSION.SDK_INT < 21) {
            return;
        }
        float density = view.getResources().getDisplayMetrics().density;
        float targetPx = (focused ? focusedDp : baseDp) * density;
        cancelTagAnimator(view, R.id.m3_elevation_animator);
        if (!areAnimationsEnabled(view.getContext()) || !ViewCompat.isAttachedToWindow(view)) {
            view.setElevation(targetPx);
            return;
        }
        float startPx = view.getElevation();
        if (Math.abs(startPx - targetPx) < 0.5f) {
            view.setElevation(targetPx);
            return;
        }
        ValueAnimator elevAnim = ValueAnimator.ofFloat(startPx, targetPx);
        elevAnim.setDuration(SPRING_FAST_EFFECTS_MS);
        elevAnim.setInterpolator(fastEffects());
        elevAnim.addUpdateListener(a -> view.setElevation((float) a.getAnimatedValue()));
        elevAnim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (view.getTag(R.id.m3_elevation_animator) == animation) {
                    view.setTag(R.id.m3_elevation_animator, null);
                }
            }
        });
        view.setTag(R.id.m3_elevation_animator, elevAnim);
        elevAnim.start();
    }

    /**
     * Applies a safe ImageView tint cleanly across API levels without mutating shared drawable state globally.
     */
    public static void setImageTint(@Nullable ImageView imageView, int color) {
        if (imageView == null) {
            return;
        }
        if (VERSION.SDK_INT >= 21) {
            ColorStateList current = imageView.getImageTintList();
            if (current != null && !current.isStateful() && current.getDefaultColor() == color) {
                return;
            }
            imageView.setImageTintList(ColorStateList.valueOf(color));
        } else {
            imageView.setColorFilter(color, PorterDuff.Mode.SRC_IN);
        }
    }

    /**
     * Smoothly animates a card's fill color, focus ring foreground, and arbitrary per-frame callback
     * using the fast tier and standard easing. Snaps immediately on initial bind or when detached.
     * Pass {@code cornerRadiusPx < 0} when corner radius is driven separately (e.g. via {@link #animateCornerMorph}).
     */
    public static void applyCardFocusTransition(
            @Nullable View view,
            boolean focused,
            int fromFillColor,
            int toFillColor,
            int fromStrokeColor,
            int toStrokeColor,
            int fromStrokePx,
            int toStrokePx,
            float cornerRadiusPx,
            @Nullable FocusFractionListener frameListener) {
        applyCardFocusTransition(
                view, focused, fromFillColor, toFillColor, fromStrokeColor, toStrokeColor,
                fromStrokePx, toStrokePx, cornerRadiusPx, null, frameListener);
    }

    /**
     * Smoothly animates a card or segmented list row supporting optional 8-element per-corner radii.
     */
    public static void applyCardFocusTransition(
            @Nullable View view,
            boolean focused,
            int fromFillColor,
            int toFillColor,
            int fromStrokeColor,
            int toStrokeColor,
            int fromStrokePx,
            int toStrokePx,
            float cornerRadiusPx,
            @Nullable float[] cornerRadiiPx,
            @Nullable FocusFractionListener frameListener) {
        if (view == null) {
            return;
        }

        if (cornerRadiiPx != null) {
            view.setTag(R.id.m3_segmented_radii_tag, cornerRadiiPx);
        } else if (cornerRadiusPx >= 0f) {
            Object tagRadii = view.getTag(R.id.m3_segmented_radii_tag);
            if (tagRadii instanceof float[]) {
                cornerRadiiPx = (float[]) tagRadii;
            }
        }
        final float[] resolvedRadii = cornerRadiiPx;

        final LiveSurfaceState liveState = getOrCreateLiveState(view);
        boolean wasAnimating = view.getTag(R.id.m3_focus_color_animator) instanceof ValueAnimator;
        cancelTagAnimator(view, R.id.m3_focus_color_animator);

        Boolean prevState = (Boolean) view.getTag(R.id.m3_focus_state_tag);
        view.setTag(R.id.m3_focus_state_tag, focused);

        boolean shouldAnimate = prevState != null
                && prevState != focused
                && ViewCompat.isAttachedToWindow(view)
                && areAnimationsEnabled(view.getContext());

        if (!shouldAnimate) {
            int prevStrokePx = liveState.hasSurface ? liveState.strokePx : -1;
            liveState.hasSurface = true;
            liveState.fillColor = toFillColor;
            liveState.strokeColor = toStrokeColor;
            liveState.strokePx = toStrokePx;
            if (cornerRadiusPx >= 0f) {
                liveState.hasCornerRadius = true;
                liveState.cornerRadiusPx = cornerRadiusPx;
            }
            applySurfaceStep(view, toFillColor, toStrokeColor, toStrokePx, prevStrokePx, cornerRadiusPx, resolvedRadii, true);
            if (frameListener != null) {
                frameListener.onFraction(1f, toFillColor);
            }
            return;
        }

        // Retarget smoothly from live interpolated colors/stroke if interrupting an in-flight animation.
        final int startFill = (wasAnimating && liveState.hasSurface) ? liveState.fillColor : fromFillColor;
        final int startStrokeColor = (wasAnimating && liveState.hasSurface) ? liveState.strokeColor : fromStrokeColor;
        final int startStrokePx = (wasAnimating && liveState.hasSurface) ? liveState.strokePx : fromStrokePx;

        prepareSurfaceRadii(view, cornerRadiusPx, resolvedRadii);

        ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        // Color + stroke are effects: never overshoot (M3E fast effects spring).
        animator.setDuration(SPRING_FAST_EFFECTS_MS);
        animator.setInterpolator(fastEffects());
        animator.addUpdateListener(anim -> {
            float t = (float) anim.getAnimatedValue();
            int fill = ColorUtils.blendARGB(startFill, toFillColor, t);
            int strokeColor = ColorUtils.blendARGB(startStrokeColor, toStrokeColor, t);
            int strokePx = Math.round(startStrokePx + (toStrokePx - startStrokePx) * t);
            int prevStrokePx = liveState.hasSurface ? liveState.strokePx : -1;
            liveState.hasSurface = true;
            liveState.fillColor = fill;
            liveState.strokeColor = strokeColor;
            liveState.strokePx = strokePx;
            applySurfaceStep(view, fill, strokeColor, strokePx, prevStrokePx, cornerRadiusPx, resolvedRadii, false);
            if (frameListener != null) {
                frameListener.onFraction(t, fill);
            }
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (view.getTag(R.id.m3_focus_color_animator) == animation) {
                    view.setTag(R.id.m3_focus_color_animator, null);
                }
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                if (view.getTag(R.id.m3_focus_color_animator) == animation) {
                    view.setTag(R.id.m3_focus_color_animator, null);
                }
            }
        });
        view.setTag(R.id.m3_focus_color_animator, animator);
        animator.start();
    }

    private static void prepareSurfaceRadii(
            View view,
            float cornerRadiusPx,
            @Nullable float[] cornerRadiiPx) {
        if (cornerRadiusPx < 0f && (cornerRadiiPx == null || cornerRadiiPx.length != 8)) {
            return;
        }
        Drawable bg = view.getBackground();
        if (bg instanceof GradientDrawable) {
            applyShapeRadii((GradientDrawable) bg, cornerRadiusPx, cornerRadiiPx);
        }
        if (view instanceof FrameLayout) {
            Drawable fg = ((FrameLayout) view).getForeground();
            if (fg instanceof GradientDrawable) {
                applyShapeRadii((GradientDrawable) fg, cornerRadiusPx, cornerRadiiPx);
            }
        }
    }

    private static void applySurfaceStep(
            View view,
            int fillColor,
            int strokeColor,
            int strokePx,
            int prevStrokePx,
            float cornerRadiusPx,
            @Nullable float[] cornerRadiiPx,
            boolean updateRadii) {
        float fallbackCornerRadius = cornerRadiusPx;
        if (fallbackCornerRadius < 0f && (cornerRadiiPx == null || cornerRadiiPx.length != 8)) {
            Object morphAnim = view.getTag(R.id.m3_corner_morph_animator);
            if (morphAnim instanceof ValueAnimator) {
                Object val = ((ValueAnimator) morphAnim).getAnimatedValue();
                if (val instanceof Float) {
                    fallbackCornerRadius = Math.max(0f, (Float) val);
                }
            }
        }

        Drawable existingBg = view.getBackground();
        GradientDrawable bg = ensureGradientDrawable(existingBg, null, fallbackCornerRadius, cornerRadiiPx);
        bg.setColor(fillColor);
        if (updateRadii) {
            applyShapeRadii(bg, cornerRadiusPx, cornerRadiiPx);
        }
        if (existingBg != bg) {
            if (view instanceof FrameLayout) {
                bg.setStroke(0, Color.TRANSPARENT);
            }
            view.setBackground(bg);
        }

        if (view instanceof FrameLayout) {
            FrameLayout fl = (FrameLayout) view;
            if (strokePx > 0 && Color.alpha(strokeColor) > 0) {
                Drawable currentFg = fl.getForeground();
                Object cachedFgObj = fl.getTag(R.id.m3_focus_fg_drawable);
                Drawable sourceFg = currentFg instanceof GradientDrawable
                        ? currentFg
                        : (cachedFgObj instanceof GradientDrawable ? (GradientDrawable) cachedFgObj : null);
                GradientDrawable fg = ensureGradientDrawable(sourceFg, bg, fallbackCornerRadius, cornerRadiiPx);
                if (sourceFg != fg) {
                    fg.setColor(Color.TRANSPARENT);
                }
                if (updateRadii || currentFg != fg) {
                    applyShapeRadii(fg, cornerRadiusPx, cornerRadiiPx);
                }
                fg.setStroke(strokePx, strokeColor);
                if (cachedFgObj != fg) {
                    fl.setTag(R.id.m3_focus_fg_drawable, fg);
                }
                if (currentFg != fg) {
                    fl.setForeground(fg);
                }
            } else if (fl.getForeground() != null) {
                if (fl.getForeground() instanceof GradientDrawable) {
                    fl.setTag(R.id.m3_focus_fg_drawable, fl.getForeground());
                }
                fl.setForeground(null);
            }
        } else if (strokePx > 0 && Color.alpha(strokeColor) > 0) {
            bg.setStroke(strokePx, strokeColor);
        } else if (existingBg != bg) {
            bg.setStroke(0, Color.TRANSPARENT);
        } else if (prevStrokePx != 0) {
            bg.setStroke(0, Color.TRANSPARENT);
        }
    }

    private static void applyShapeRadii(
            GradientDrawable drawable,
            float cornerRadiusPx,
            @Nullable float[] cornerRadiiPx) {
        if (cornerRadiiPx != null && cornerRadiiPx.length == 8) {
            drawable.setCornerRadii(cornerRadiiPx);
        } else if (cornerRadiusPx >= 0f) {
            drawable.setCornerRadius(cornerRadiusPx);
        }
    }

    private static GradientDrawable ensureGradientDrawable(
            @Nullable Drawable existing,
            @Nullable Drawable fallbackSource,
            float cornerRadiusPx,
            @Nullable float[] cornerRadiiPx) {
        if (existing instanceof GradientDrawable) {
            return (GradientDrawable) existing;
        }
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        if (cornerRadiiPx != null && cornerRadiiPx.length == 8) {
            drawable.setCornerRadii(cornerRadiiPx);
        } else if (cornerRadiusPx >= 0f) {
            drawable.setCornerRadius(cornerRadiusPx);
        } else if (VERSION.SDK_INT >= 24 && fallbackSource instanceof GradientDrawable) {
            GradientDrawable src = (GradientDrawable) fallbackSource;
            float[] srcRadii = src.getCornerRadii();
            if (srcRadii != null && srcRadii.length == 8) {
                drawable.setCornerRadii(srcRadii.clone());
            } else {
                drawable.setCornerRadius(Math.max(0f, src.getCornerRadius()));
            }
        }
        return drawable;
    }

    public interface FocusFractionListener {
        void onFraction(float fraction, int currentFillColor);
    }
}
