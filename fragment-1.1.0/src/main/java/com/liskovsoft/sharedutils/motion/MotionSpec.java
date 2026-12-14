package com.liskovsoft.sharedutils.motion;

import android.animation.ValueAnimator;
import android.content.Context;
import android.os.Build.VERSION;
import android.provider.Settings;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;

import androidx.annotation.Nullable;

/**
 * Single source of truth for application-wide motion timing, easing curves,
 * shared distances/scales, and reduced-motion accessibility checks.
 *
 * Legacy easing tiers ({@link #standard()}, {@link #emphasizedDecelerate()}, {@link #accelerate()})
 * never overshoot and remain for screen transitions. New spatial motion (scale, position, size,
 * corner shape) uses the M3 Expressive spring tokens ({@link #fastSpatial()} etc.), which bounce
 * subtly; color / opacity / shadow always use the non-overshooting effects tokens.
 */
public final class MotionSpec {
    // 3 duration tiers
    public static final long DURATION_FAST_MS = 150L;      // micro feedback: focus, press, border/tint, compact reveal
    public static final long DURATION_STANDARD_MS = 240L;  // baseline transitions: play/pause morph, dialogs, detail swap, screens
    public static final long DURATION_SLOW_MS = 380L;      // large surfaces: hero preview/artwork crossfade, banner tone

    // Shared delays & stagger caps
    public static final long STAGGER_STEP_MS = 35L;
    public static final int MAX_STAGGER_ITEMS = 6;
    public static final long LOADING_SHOW_DELAY_MS = 300L;
    public static final long HIDE_DEBOUNCE_MS = 50L;
    public static final long MIN_INTERRUPTED_DURATION_MS = 80L;

    // Shared spatial distances & scales
    public static final float SLIDE_OFFSET_DP = 12f;
    public static final float SLIDE_OFFSET_COMPACT_DP = 8f;
    public static final float FOCUS_SCALE_SUBTLE = 1.015f;
    public static final float FOCUS_SCALE_DEFAULT = 1.04f;
    public static final float FOCUS_SCALE_CARD = 1.05f;
    public static final float FOCUS_SCALE_ICON = 1.08f;
    public static final float FOCUS_SCALE_HERO_BUTTON = 1.10f;
    public static final float PRESS_SCALE = 0.96f;
    public static final float DIALOG_ENTER_SCALE = 0.96f;
    public static final float ICON_PULSE_DIP = 0.08f;
    public static final float ELEVATION_REST_DP = 2f;
    public static final float ELEVATION_FOCUSED_DP = 6f;

    // 3 named easing curves (no bounce / no overshoot)
    private static final Interpolator STANDARD_INTERPOLATOR = createStandardInterpolator();
    private static final Interpolator EMPHASIZED_DECELERATE_INTERPOLATOR = createEmphasizedDecelerateInterpolator();
    private static final Interpolator ACCELERATE_INTERPOLATOR = createAccelerateInterpolator();

    // M3 Expressive motion physics (md.sys.motion.spring.*), Expressive scheme.
    // Springs are expressed with Material's sanctioned cubic-bezier + duration equivalents so they run on
    // the existing (render-thread friendly) ViewPropertyAnimator / TimeAnimator paths with zero extra
    // per-frame allocations. Spatial curves overshoot (y1 > 1) = the expressive bounce; effects curves
    // never exceed 1 and MUST be used for color / opacity / elevation-shadow.
    public static final long SPRING_FAST_SPATIAL_MS = 350L;     // spring.fast.spatial    (damping 0.6, stiffness 800)
    public static final long SPRING_DEFAULT_SPATIAL_MS = 500L;  // spring.default.spatial (damping 0.8, stiffness 380)
    public static final long SPRING_SLOW_SPATIAL_MS = 650L;     // spring.slow.spatial    (damping 0.8, stiffness 200)
    public static final long SPRING_FAST_EFFECTS_MS = 150L;     // spring.fast.effects    (damping 1.0, stiffness 3800)
    public static final long SPRING_DEFAULT_EFFECTS_MS = 200L;  // spring.default.effects (damping 1.0, stiffness 1600)
    public static final long SPRING_SLOW_EFFECTS_MS = 300L;     // spring.slow.effects    (damping 1.0, stiffness 800)

    private static final Interpolator FAST_SPATIAL = createCurve(0.42f, 1.67f, 0.21f, 0.90f, 1.5f);
    private static final Interpolator DEFAULT_SPATIAL = createCurve(0.38f, 1.21f, 0.22f, 1.00f, 1.5f);
    private static final Interpolator SLOW_SPATIAL = createCurve(0.39f, 1.29f, 0.35f, 0.98f, 1.5f);
    private static final Interpolator FAST_EFFECTS = createCurve(0.31f, 0.94f, 0.34f, 1.00f, 1.5f);
    private static final Interpolator DEFAULT_EFFECTS = createCurve(0.34f, 0.80f, 0.34f, 1.00f, 1.5f);
    private static final Interpolator SLOW_EFFECTS = createCurve(0.34f, 0.88f, 0.34f, 1.00f, 1.5f);

    // Reduced-motion cache: avoids a ContentResolver/Binder settings query on every focus change.
    private static final long ANIM_SETTING_CACHE_MS = 1000L;
    private static volatile boolean sAnimEnabledCached = true;
    private static volatile long sAnimEnabledCheckedAt = Long.MIN_VALUE;

    private MotionSpec() {
    }

    /** Small components (focus scale, press, chips, icon buttons, corner morph). Overshoots. */
    public static Interpolator fastSpatial() {
        return FAST_SPATIAL;
    }

    /** Medium components (panels, docks, hero slide moves). Overshoots slightly. */
    public static Interpolator defaultSpatial() {
        return DEFAULT_SPATIAL;
    }

    /** Full-screen / large surfaces. Overshoots slightly. */
    public static Interpolator slowSpatial() {
        return SLOW_SPATIAL;
    }

    /** Color / opacity / shadow on small components. Never overshoots. */
    public static Interpolator fastEffects() {
        return FAST_EFFECTS;
    }

    /** Color / opacity on medium surfaces. Never overshoots. */
    public static Interpolator defaultEffects() {
        return DEFAULT_EFFECTS;
    }

    /** Color / opacity on large surfaces (crossfades, scrims). Never overshoots. */
    public static Interpolator slowEffects() {
        return SLOW_EFFECTS;
    }

    private static Interpolator createCurve(float x1, float y1, float x2, float y2, float fallbackFactor) {
        if (VERSION.SDK_INT >= 21) {
            return new PathInterpolator(x1, y1, x2, y2);
        }
        return new DecelerateInterpolator(fallbackFactor);
    }

    /**
     * In-place transitions (focus, morphs, toggles, color/tint, selection indicator).
     * Derived from the Play/Pause curve with overshoot clamped so it never bounces.
     */
    public static Interpolator standard() {
        return STANDARD_INTERPOLATOR;
    }

    /**
     * Entering elements (screens, dialogs, detail panels, first-appearance rows/cards).
     */
    public static Interpolator emphasizedDecelerate() {
        return EMPHASIZED_DECELERATE_INTERPOLATOR;
    }

    /**
     * Exiting elements (overlay hide, dialogs/panels leaving, fade-out).
     */
    public static Interpolator accelerate() {
        return ACCELERATE_INTERPOLATOR;
    }

    private static Interpolator createStandardInterpolator() {
        if (VERSION.SDK_INT >= 21) {
            return new PathInterpolator(0.22f, 0.95f, 0.22f, 1.00f);
        }
        return new DecelerateInterpolator(1.5f);
    }

    private static Interpolator createEmphasizedDecelerateInterpolator() {
        if (VERSION.SDK_INT >= 21) {
            return new PathInterpolator(0.05f, 0.70f, 0.10f, 1.00f);
        }
        return new DecelerateInterpolator(1.8f);
    }

    private static Interpolator createAccelerateInterpolator() {
        if (VERSION.SDK_INT >= 21) {
            return new PathInterpolator(0.30f, 0.00f, 0.80f, 0.15f);
        }
        return new AccelerateInterpolator(1.4f);
    }

    /**
     * Central reduced-motion check honoring system "Remove animations" / animator duration scale = 0.
     */
    public static boolean areAnimationsEnabled(@Nullable Context context) {
        if (VERSION.SDK_INT >= 26) {
            // Cheap static check that already reflects the global animator duration scale.
            return ValueAnimator.areAnimatorsEnabled();
        }
        if (context == null) {
            return sAnimEnabledCached;
        }
        long now = android.os.SystemClock.uptimeMillis();
        if (now - sAnimEnabledCheckedAt < ANIM_SETTING_CACHE_MS) {
            return sAnimEnabledCached;
        }
        boolean enabled = true;
        try {
            enabled = Settings.Global.getFloat(
                    context.getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1.0f) > 0f;
        } catch (Exception ignored) {
        }
        sAnimEnabledCached = enabled;
        sAnimEnabledCheckedAt = now;
        return enabled;
    }

    /**
     * Scales duration proportionally when reversing/retargeting an in-flight animation.
     */
    public static long scaledDuration(long baseDurationMs, float normalizedDelta) {
        float clamped = Math.max(0f, Math.min(1f, Math.abs(normalizedDelta)));
        return Math.max(MIN_INTERRUPTED_DURATION_MS, Math.round(baseDurationMs * clamped));
    }

    /**
     * Returns stagger delay in ms for item index, capped at {@link #MAX_STAGGER_ITEMS}.
     */
    public static long staggerDelayMs(int index) {
        if (index <= 0) {
            return 0L;
        }
        int capped = Math.min(index, MAX_STAGGER_ITEMS);
        return capped * STAGGER_STEP_MS;
    }
}
