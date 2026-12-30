package com.liskovsoft.smartyoutubetv2.common.utils;

import android.app.WallpaperColors;
import android.app.WallpaperManager;
import android.content.Context;
import android.graphics.Color;
import android.os.Build;
import android.os.SystemClock;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;

/**
 * Computes Material You dynamic tonal palettes (API 31+ Monet system colors, API 27+ WallpaperColors,
 * or fallback tonal generation) and custom accent color overrides for the TV UI.
 */
public final class ThemePaletteHelper {
    // M3 Baseline Lavender fallback when device has no wallpaper/Monet colors
    private static final int FALLBACK_MATERIAL_YOU_SEED = 0xFFD0BCFF;

    public static final class M3Palette {
        public final boolean overrideSurfaces;
        public int surface;
        public int surfaceContainerLow;
        public int surfaceContainer;
        public int surfaceContainerHigh;
        public int surfaceContainerHighest;
        public int primary;
        public int onPrimary;
        public int primaryContainer;
        public int onPrimaryContainer;
        public int secondaryContainer;
        public int onSecondaryContainer;
        public int tertiary = 0xFFE5C185;
        public int onTertiary = 0xFF422C00;
        public int tertiaryContainer = 0xFF5C4110;
        public int onTertiaryContainer = 0xFFFFDFAA;
        public int inverseSurface = 0xFFE6E8EE;
        public int inverseOnSurface = 0xFF1A1D24;
        public int inversePrimary = 0xFFB42723;
        public int onSurface;
        public int onSurfaceVariant;
        public int outline;
        public int outlineVariant;
        public int error = 0xFFFFB4AB;
        public int onError = 0xFF690005;
        public int errorContainer = 0xFF93000A;
        public int onErrorContainer = 0xFFFFDAD6;
        public int orbBackground;
        public int orbFocusedBackground;
        public int orbIconColor;
        public int progressPrimary;

        M3Palette(boolean overrideSurfaces) {
            this.overrideSurfaces = overrideSurfaces;
        }
    }

    private static final long SYSTEM_SEED_CACHE_TTL_MS = 10_000L;
    private static final ThreadLocal<android.util.TypedValue> THREAD_TYPED_VALUE = new ThreadLocal<android.util.TypedValue>() {
        @Override
        protected android.util.TypedValue initialValue() {
            return new android.util.TypedValue();
        }
    };
    private static MainUIData.ColorScheme sCachedScheme;
    private static int sCachedAccentColor = 0;
    private static int sCachedSystemSeed = 0;
    private static long sCachedSystemSeedTimeMs = 0L;
    private static M3Palette sCachedPalette;

    private ThemePaletteHelper() {
    }

    public static synchronized void invalidateCache() {
        sCachedPalette = null;
        sCachedScheme = null;
        sCachedSystemSeedTimeMs = 0L;
    }

    /**
     * Returns an active dynamic palette when Material You or a custom accent color is enabled,
     * or {@code null} when the static XML color scheme should be used as-is.
     */
    @Nullable
    public static synchronized M3Palette getActivePalette(Context context) {
        if (context == null) {
            return null;
        }

        MainUIData uiData = MainUIData.instance(context);
        MainUIData.ColorScheme scheme = uiData.getColorScheme();
        boolean isMaterialYou = scheme != null && scheme.isMaterialYou;
        int customAccent = uiData.getAccentColor();

        if (!isMaterialYou && customAccent == 0) {
            return null;
        }

        boolean needsSystemSeed = isMaterialYou && customAccent == 0;
        long now = SystemClock.elapsedRealtime();
        if (sCachedPalette != null
                && sCachedScheme == scheme
                && sCachedAccentColor == customAccent
                && (!needsSystemSeed || (now - sCachedSystemSeedTimeMs) < SYSTEM_SEED_CACHE_TTL_MS)) {
            return sCachedPalette;
        }

        int systemSeed = needsSystemSeed ? getSystemSeedKey(context) : 0;
        if (needsSystemSeed) {
            sCachedSystemSeedTimeMs = now;
        }

        if (sCachedPalette != null
                && sCachedScheme == scheme
                && sCachedAccentColor == customAccent
                && sCachedSystemSeed == systemSeed) {
            return sCachedPalette;
        }

        M3Palette palette;
        if (isMaterialYou) {
            palette = buildMaterialYouPalette(context, scheme.isOled, systemSeed);
            if (customAccent != 0) {
                applySurfaceTokens(palette, customAccent, scheme.isOled);
                applyAccentTokens(palette, customAccent);
                palette.orbBackground = palette.surfaceContainerHigh;
                palette.orbFocusedBackground = palette.primaryContainer;
                palette.orbIconColor = palette.onSurface;
            }
        } else {
            palette = new M3Palette(false);
            applyAccentTokens(palette, customAccent);
            palette.orbFocusedBackground = palette.primaryContainer;
        }

        sCachedScheme = scheme;
        sCachedAccentColor = customAccent;
        sCachedSystemSeed = systemSeed;
        sCachedPalette = palette;
        return palette;
    }

    private static int getSystemSeedKey(Context context) {
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                return ContextCompat.getColor(context, android.R.color.system_accent1_200)
                        ^ ContextCompat.getColor(context, android.R.color.system_neutral1_900);
            } catch (Exception ignored) {
            }
        }
        return extractWallpaperSeed(context);
    }

    private static M3Palette buildMaterialYouPalette(Context context, boolean isOled, int wallpaperSeed) {
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                M3Palette palette = new M3Palette(true);
                int n1_900 = ContextCompat.getColor(context, android.R.color.system_neutral1_900);
                int n1_100 = ContextCompat.getColor(context, android.R.color.system_neutral1_100);
                int n2_200 = ContextCompat.getColor(context, android.R.color.system_neutral2_200);
                int n2_700 = ContextCompat.getColor(context, android.R.color.system_neutral2_700);
                int n2_800 = ContextCompat.getColor(context, android.R.color.system_neutral2_800);

                int a1_100 = ContextCompat.getColor(context, android.R.color.system_accent1_100);
                int a1_200 = ContextCompat.getColor(context, android.R.color.system_accent1_200);
                int a1_300 = ContextCompat.getColor(context, android.R.color.system_accent1_300);
                int a1_700 = ContextCompat.getColor(context, android.R.color.system_accent1_700);
                int a1_800 = ContextCompat.getColor(context, android.R.color.system_accent1_800);
                int a2_100 = ContextCompat.getColor(context, android.R.color.system_accent2_100);
                int a2_700 = ContextCompat.getColor(context, android.R.color.system_accent2_700);
                int a3_100 = ContextCompat.getColor(context, android.R.color.system_accent3_100);
                int a3_200 = ContextCompat.getColor(context, android.R.color.system_accent3_200);
                int a3_700 = ContextCompat.getColor(context, android.R.color.system_accent3_700);
                int a3_800 = ContextCompat.getColor(context, android.R.color.system_accent3_800);
                int a1_600 = ContextCompat.getColor(context, android.R.color.system_accent1_600);

                if (isOled) {
                    palette.surface = Color.BLACK;
                    palette.surfaceContainerLow = ColorUtils.blendARGB(Color.BLACK, n1_900, 0.38f);
                    palette.surfaceContainer = ColorUtils.blendARGB(Color.BLACK, n1_900, 0.72f);
                    palette.surfaceContainerHigh = n1_900;
                    palette.surfaceContainerHighest = n2_800;
                } else {
                    palette.surface = ColorUtils.blendARGB(n1_900, Color.BLACK, 0.35f);
                    palette.surfaceContainerLow = n1_900;
                    palette.surfaceContainer = ColorUtils.blendARGB(n1_900, n2_800, 0.40f);
                    palette.surfaceContainerHigh = ColorUtils.blendARGB(n1_900, n2_800, 0.78f);
                    palette.surfaceContainerHighest = n2_800;
                }

                palette.primary = a1_200;
                palette.onPrimary = a1_800;
                palette.primaryContainer = a1_700;
                palette.onPrimaryContainer = a1_100;
                palette.secondaryContainer = a2_700;
                palette.onSecondaryContainer = a2_100;
                palette.tertiary = a3_200;
                palette.onTertiary = a3_800;
                palette.tertiaryContainer = a3_700;
                palette.onTertiaryContainer = a3_100;
                palette.inverseSurface = n1_100;
                palette.inverseOnSurface = n1_900;
                palette.inversePrimary = a1_600;
                palette.onSurface = n1_100;
                palette.onSurfaceVariant = n2_200;
                palette.outline = ColorUtils.blendARGB(n1_100, a1_200, 0.45f);
                palette.outlineVariant = n2_700;
                palette.orbBackground = palette.surfaceContainerHigh;
                palette.orbFocusedBackground = a1_700;
                palette.orbIconColor = n1_100;
                palette.progressPrimary = a1_300;
                return palette;
            } catch (Exception ignored) {
            }
        }

        int seed = Build.VERSION.SDK_INT >= 31 ? extractWallpaperSeed(context) : wallpaperSeed;
        M3Palette palette = new M3Palette(true);
        applySurfaceTokens(palette, seed, isOled);
        applyAccentTokens(palette, seed);
        palette.orbBackground = palette.surfaceContainerHigh;
        palette.orbFocusedBackground = palette.primaryContainer;
        palette.orbIconColor = palette.onSurface;
        return palette;
    }

    private static int extractWallpaperSeed(Context context) {
        if (Build.VERSION.SDK_INT >= 27) {
            try {
                WallpaperManager wm = WallpaperManager.getInstance(context);
                if (wm != null) {
                    WallpaperColors colors = wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM);
                    if (colors != null) {
                        return colors.getPrimaryColor().toArgb();
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return FALLBACK_MATERIAL_YOU_SEED;
    }

    private static void applySurfaceTokens(M3Palette palette, int seedColor, boolean isOled) {
        float[] hsl = new float[3];
        ColorUtils.colorToHSL(seedColor | 0xFF000000, hsl);
        float hue = hsl[0];
        float tintSat = hsl[1] < 0.08f ? 0.02f : clamp(hsl[1] * 0.22f, 0.05f, 0.18f);

        if (isOled) {
            palette.surface = Color.BLACK;
            palette.surfaceContainerLow = hslColor(hue, tintSat, 0.05f);
            palette.surfaceContainer = hslColor(hue, tintSat, 0.09f);
            palette.surfaceContainerHigh = hslColor(hue, tintSat, 0.13f);
            palette.surfaceContainerHighest = hslColor(hue, tintSat, 0.17f);
        } else {
            palette.surface = hslColor(hue, tintSat, 0.07f);
            palette.surfaceContainerLow = hslColor(hue, tintSat, 0.10f);
            palette.surfaceContainer = hslColor(hue, tintSat, 0.13f);
            palette.surfaceContainerHigh = hslColor(hue, tintSat, 0.17f);
            palette.surfaceContainerHighest = hslColor(hue, tintSat, 0.22f);
        }

        palette.onSurface = 0xFFECEDF2;
        palette.onSurfaceVariant = hslColor(hue, clamp(tintSat * 0.85f, 0.03f, 0.14f), 0.72f);
        palette.inverseSurface = hslColor(hue, clamp(tintSat * 0.45f, 0.02f, 0.08f), 0.91f);
        palette.inverseOnSurface = hslColor(hue, tintSat, 0.12f);
        palette.outlineVariant = hslColor(hue, tintSat, 0.24f);
    }

    public static void applyAccentTokens(M3Palette palette, int seedColor) {
        int opaqueSeed = seedColor | 0xFF000000;
        float[] hsl = new float[3];
        ColorUtils.colorToHSL(opaqueSeed, hsl);

        if (hsl[1] < 0.08f) {
            // Monochrome / neutral accent
            palette.primary = 0xFFE2E2E8;
            palette.onPrimary = 0xFF16161A;
            palette.primaryContainer = 0xFF383842;
            palette.onPrimaryContainer = 0xFFFFFFFF;
            palette.secondaryContainer = 0xFF2D2D35;
            palette.onSecondaryContainer = 0xFFF2F2F7;
            palette.tertiary = 0xFFC8C8D4;
            palette.onTertiary = 0xFF26262E;
            palette.tertiaryContainer = 0xFF3E3E4A;
            palette.onTertiaryContainer = 0xFFECECF5;
            palette.inversePrimary = 0xFF484852;
            palette.outline = 0xFFD4D4DD;
            palette.progressPrimary = 0xFFE2E2E8;
            return;
        }

        float hue = hsl[0];
        float sat = clamp(hsl[1], 0.42f, 0.88f);
        float tertiaryHue = (hue + 60f) % 360f;
        float tertiarySat = clamp(sat * 0.65f, 0.28f, 0.68f);

        // Normalize tones by WCAG relative luminance (HCT-inspired) so Yellow/Cyan aren't blinding
        // and Blue/Violet aren't dim compared to Red/Coral presets.
        palette.primary = hslColorForLuminance(hue, sat, 0.48f);
        palette.onPrimary = hslColorForLuminance(hue, clamp(sat, 0.35f, 0.72f), 0.032f);
        palette.primaryContainer = hslColorForLuminance(hue, clamp(sat * 0.78f, 0.32f, 0.75f), 0.068f);
        palette.onPrimaryContainer = hslColorForLuminance(hue, clamp(sat * 0.85f, 0.35f, 0.88f), 0.72f);
        palette.secondaryContainer = hslColorForLuminance(hue, clamp(sat * 0.36f, 0.14f, 0.36f), 0.055f);
        palette.onSecondaryContainer = hslColorForLuminance(hue, clamp(sat * 0.42f, 0.14f, 0.48f), 0.78f);
        palette.tertiary = hslColorForLuminance(tertiaryHue, tertiarySat, 0.50f);
        palette.onTertiary = hslColorForLuminance(tertiaryHue, clamp(tertiarySat, 0.30f, 0.65f), 0.035f);
        palette.tertiaryContainer = hslColorForLuminance(tertiaryHue, clamp(tertiarySat * 0.75f, 0.24f, 0.60f), 0.070f);
        palette.onTertiaryContainer = hslColorForLuminance(tertiaryHue, clamp(tertiarySat * 0.85f, 0.30f, 0.78f), 0.76f);
        palette.inversePrimary = hslColorForLuminance(hue, clamp(sat * 0.85f, 0.35f, 0.78f), 0.14f);
        int baseOnSurface = palette.onSurface != 0 ? palette.onSurface : 0xFFECEDF2;
        palette.outline = ColorUtils.blendARGB(baseOnSurface, palette.primary, 0.45f);
        palette.progressPrimary = hslColorForLuminance(hue, clamp(hsl[1], 0.55f, 0.94f), 0.38f);
    }

    /**
     * Generates a readable swatch color for displaying in UI controls.
     */
    public static int toDisplayAccent(int color) {
        if (color == 0) {
            return 0;
        }
        return color | 0xFF000000;
    }

    public static String formatHex(int color) {
        return String.format("#%06X", (0xFFFFFF & color));
    }

    private static int sAttrSurfaceContainerHigh = -1;
    private static int sAttrOutlineVariant = -1;
    private static int sAttrPrimary = -1;
    private static int sAttrOnPrimary = -1;
    private static int sAttrPrimaryContainer = -1;
    private static int sAttrOnPrimaryContainer = -1;
    private static int sAttrSecondaryContainer = -1;
    private static int sAttrOnSecondaryContainer = -1;
    private static int sAttrOutline = -1;
    private static int sAttrOnSurface = -1;
    private static final android.graphics.Typeface DIALOG_BTN_MEDIUM =
            android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL);
    private static final android.graphics.Typeface DIALOG_BTN_BOLD =
            android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD);

    /**
     * Applies a consistent Material 3 Expressive 28dp rounded surface, crisp 1dp outlineVariant border,
     * button emphasis hierarchy (Filled positive pill + Text/Tonal secondary pills), and spatial
     * spring entrance to an AppCompat AlertDialog window.
     */
    public static void applyDialogWindowSurface(Context context, android.app.Dialog dialog) {
        if (context == null || dialog == null || dialog.getWindow() == null) {
            return;
        }
        int surfaceColor = resolveDialogSurfaceColor(context);
        int borderColor = resolveThemeColorCached(context, "m3OutlineVariant", 0xFF343A48);
        float density = context.getResources().getDisplayMetrics().density;
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(28f * density);
        bg.setColor(surfaceColor);
        bg.setStroke(Math.max(1, Math.round(1f * density)), borderColor);
        dialog.getWindow().setBackgroundDrawable(bg);

        if (dialog instanceof androidx.appcompat.app.AlertDialog) {
            styleAlertDialogButtons(context, (androidx.appcompat.app.AlertDialog) dialog, density);
        }

        // M3 Expressive dialog entrance: subtle spatial scale (0.96 -> 1.0) + effects alpha fade.
        android.view.View decor = dialog.getWindow().getDecorView();
        if (decor != null && com.liskovsoft.sharedutils.motion.MotionSpec.areAnimationsEnabled(context)) {
            decor.setAlpha(0f);
            decor.setScaleX(com.liskovsoft.sharedutils.motion.MotionSpec.DIALOG_ENTER_SCALE);
            decor.setScaleY(com.liskovsoft.sharedutils.motion.MotionSpec.DIALOG_ENTER_SCALE);
            decor.animate()
                    .alpha(1f)
                    .setDuration(com.liskovsoft.sharedutils.motion.MotionSpec.SPRING_DEFAULT_EFFECTS_MS)
                    .setInterpolator(com.liskovsoft.sharedutils.motion.MotionSpec.defaultEffects())
                    .start();
            android.animation.ObjectAnimator sx = android.animation.ObjectAnimator.ofFloat(decor, android.view.View.SCALE_X, 1f);
            android.animation.ObjectAnimator sy = android.animation.ObjectAnimator.ofFloat(decor, android.view.View.SCALE_Y, 1f);
            android.animation.AnimatorSet set = new android.animation.AnimatorSet();
            set.playTogether(sx, sy);
            set.setDuration(com.liskovsoft.sharedutils.motion.MotionSpec.SPRING_DEFAULT_SPATIAL_MS);
            set.setInterpolator(com.liskovsoft.sharedutils.motion.MotionSpec.defaultSpatial());
            set.start();
        }
    }

    private static void styleAlertDialogButtons(Context context, androidx.appcompat.app.AlertDialog dialog, float density) {
        int primary = resolveThemeColorCached(context, "m3Primary", 0xFFFF897D);
        int onPrimary = resolveThemeColorCached(context, "m3OnPrimary", 0xFF410E0B);
        int primaryContainer = resolveThemeColorCached(context, "m3PrimaryContainer", 0xFF5B1D1D);
        int onPrimaryContainer = resolveThemeColorCached(context, "m3OnPrimaryContainer", 0xFFFFDAD6);
        int secondaryContainer = resolveThemeColorCached(context, "m3SecondaryContainer", 0xFF2D3340);
        int onSecondaryContainer = resolveThemeColorCached(context, "m3OnSecondaryContainer", 0xFFF2F4F8);
        int outline = resolveThemeColorCached(context, "m3Outline", 0xFFF4C2BD);
        int onSurface = resolveThemeColorCached(context, "m3OnSurface", 0xFFECEDF2);

        styleSingleDialogButton(
                dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE),
                true, primaryContainer, onPrimaryContainer, primary, onPrimary, outline, density);
        styleSingleDialogButton(
                dialog.getButton(android.content.DialogInterface.BUTTON_NEGATIVE),
                false, Color.TRANSPARENT, onSurface, secondaryContainer, onSecondaryContainer, outline, density);
        styleSingleDialogButton(
                dialog.getButton(android.content.DialogInterface.BUTTON_NEUTRAL),
                false, Color.TRANSPARENT, primary, secondaryContainer, onSecondaryContainer, outline, density);
    }

    /**
     * Styles a custom dialog action button with the same Material 3 Expressive pill/focus treatment
     * used for standard AlertDialog buttons. Safe to call on buttons that start {@code View.GONE}.
     */
    public static void styleDialogButton(Context context, @Nullable android.widget.Button btn, boolean isPrimary) {
        if (context == null || btn == null) {
            return;
        }
        float density = context.getResources().getDisplayMetrics().density;
        int primary = resolveThemeColorCached(context, "m3Primary", 0xFFFF897D);
        int onPrimary = resolveThemeColorCached(context, "m3OnPrimary", 0xFF410E0B);
        int primaryContainer = resolveThemeColorCached(context, "m3PrimaryContainer", 0xFF5B1D1D);
        int onPrimaryContainer = resolveThemeColorCached(context, "m3OnPrimaryContainer", 0xFFFFDAD6);
        int secondaryContainer = resolveThemeColorCached(context, "m3SecondaryContainer", 0xFF2D3340);
        int onSecondaryContainer = resolveThemeColorCached(context, "m3OnSecondaryContainer", 0xFFF2F4F8);
        int outline = resolveThemeColorCached(context, "m3Outline", 0xFFF4C2BD);
        int onSurface = resolveThemeColorCached(context, "m3OnSurface", 0xFFECEDF2);

        if (isPrimary) {
            styleDialogButtonInternal(
                    btn, true, primaryContainer, onPrimaryContainer, primary, onPrimary, outline, density);
        } else {
            styleDialogButtonInternal(
                    btn, false, Color.TRANSPARENT, onSurface, secondaryContainer, onSecondaryContainer, outline, density);
        }
    }

    private static void styleSingleDialogButton(
            @Nullable android.widget.Button btn,
            boolean isPrimary,
            int restFill,
            int restText,
            int focusedFill,
            int focusedText,
            int outlineColor,
            float density) {
        if (btn == null || btn.getVisibility() != android.view.View.VISIBLE) {
            return;
        }
        styleDialogButtonInternal(btn, isPrimary, restFill, restText, focusedFill, focusedText, outlineColor, density);
    }

    private static void styleDialogButtonInternal(
            android.widget.Button btn,
            boolean isPrimary,
            int restFill,
            int restText,
            int focusedFill,
            int focusedText,
            int outlineColor,
            float density) {
        btn.setAllCaps(false);
        btn.setMinHeight(Math.round(48f * density));
        btn.setMinimumHeight(Math.round(48f * density));
        int padH = Math.round(18f * density);
        int padV = Math.round(10f * density);
        btn.setPaddingRelative(padH, padV, padH, padV);
        btn.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f);
        if (Build.VERSION.SDK_INT >= 21) {
            btn.setLetterSpacing(0.007f);
        }
        btn.setTypeface(isPrimary ? DIALOG_BTN_BOLD : DIALOG_BTN_MEDIUM);

        float pillRadius = 999f * density;
        float focusedRadius = 12f * density;
        int strokePx = Math.round(3f * density);

        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        boolean initialFocus = btn.hasFocus();
        bg.setCornerRadius(initialFocus ? focusedRadius : pillRadius);
        bg.setColor(initialFocus ? focusedFill : restFill);
        bg.setStroke(initialFocus ? strokePx : 0, initialFocus ? outlineColor : Color.TRANSPARENT);
        btn.setBackground(bg);
        btn.setTextColor(initialFocus ? focusedText : restText);

        android.view.View.OnFocusChangeListener prev = btn.getOnFocusChangeListener();
        btn.setOnFocusChangeListener((v, hasFocus) -> {
            if (prev != null) {
                prev.onFocusChange(v, hasFocus);
            }
            bg.setColor(hasFocus ? focusedFill : restFill);
            bg.setStroke(hasFocus ? strokePx : 0, hasFocus ? outlineColor : Color.TRANSPARENT);
            bg.setCornerRadius(hasFocus ? focusedRadius : pillRadius);
            btn.setTextColor(hasFocus ? focusedText : restText);
            btn.setTypeface((isPrimary || hasFocus) ? DIALOG_BTN_BOLD : DIALOG_BTN_MEDIUM);
            float targetScale = hasFocus ? com.liskovsoft.sharedutils.motion.MotionSpec.FOCUS_SCALE_DEFAULT : 1.0f;
            v.animate().cancel();
            if (com.liskovsoft.sharedutils.motion.MotionSpec.areAnimationsEnabled(v.getContext())) {
                v.animate()
                        .scaleX(targetScale)
                        .scaleY(targetScale)
                        .setDuration(com.liskovsoft.sharedutils.motion.MotionSpec.SPRING_FAST_SPATIAL_MS)
                        .setInterpolator(com.liskovsoft.sharedutils.motion.MotionSpec.fastSpatial())
                        .start();
            } else {
                v.setScaleX(targetScale);
                v.setScaleY(targetScale);
            }
        });
    }

    private static int resolveDialogSurfaceColor(Context context) {
        M3Palette active = getActivePalette(context);
        if (active != null && active.overrideSurfaces) {
            return active.surfaceContainerHigh;
        }
        return resolveThemeColorCached(context, "m3SurfaceContainerHigh", 0xFF1D212A);
    }

    private static int resolveThemeColorCached(Context context, String attrName, int fallback) {
        M3Palette active = getActivePalette(context);
        if (active != null) {
            if ("m3Primary".equals(attrName)) return active.primary;
            if ("m3OnPrimary".equals(attrName)) return active.onPrimary;
            if ("m3PrimaryContainer".equals(attrName)) return active.primaryContainer;
            if ("m3OnPrimaryContainer".equals(attrName)) return active.onPrimaryContainer;
            if ("m3SecondaryContainer".equals(attrName)) return active.secondaryContainer;
            if ("m3OnSecondaryContainer".equals(attrName)) return active.onSecondaryContainer;
            if ("m3Outline".equals(attrName)) return active.outline;
            if (active.overrideSurfaces) {
                if ("m3SurfaceContainerHigh".equals(attrName)) return active.surfaceContainerHigh;
                if ("m3OutlineVariant".equals(attrName)) return active.outlineVariant;
                if ("m3OnSurface".equals(attrName)) return active.onSurface;
            }
        }
        int attrId = getCachedAttrId(context, attrName);
        if (attrId != 0) {
            android.util.TypedValue out = THREAD_TYPED_VALUE.get();
            if (out == null) {
                out = new android.util.TypedValue();
                THREAD_TYPED_VALUE.set(out);
            }
            if (context.getTheme().resolveAttribute(attrId, out, true)) {
                if (out.resourceId != 0) {
                    return ContextCompat.getColor(context, out.resourceId);
                }
                return out.data;
            }
        }
        return fallback;
    }

    private static int getCachedAttrId(Context context, String name) {
        int cached;
        switch (name) {
            case "m3SurfaceContainerHigh": cached = sAttrSurfaceContainerHigh; break;
            case "m3OutlineVariant": cached = sAttrOutlineVariant; break;
            case "m3Primary": cached = sAttrPrimary; break;
            case "m3OnPrimary": cached = sAttrOnPrimary; break;
            case "m3PrimaryContainer": cached = sAttrPrimaryContainer; break;
            case "m3OnPrimaryContainer": cached = sAttrOnPrimaryContainer; break;
            case "m3SecondaryContainer": cached = sAttrSecondaryContainer; break;
            case "m3OnSecondaryContainer": cached = sAttrOnSecondaryContainer; break;
            case "m3Outline": cached = sAttrOutline; break;
            case "m3OnSurface": cached = sAttrOnSurface; break;
            default: return context.getResources().getIdentifier(name, "attr", context.getPackageName());
        }
        if (cached == -1) {
            cached = context.getResources().getIdentifier(name, "attr", context.getPackageName());
            switch (name) {
                case "m3SurfaceContainerHigh": sAttrSurfaceContainerHigh = cached; break;
                case "m3OutlineVariant": sAttrOutlineVariant = cached; break;
                case "m3Primary": sAttrPrimary = cached; break;
                case "m3OnPrimary": sAttrOnPrimary = cached; break;
                case "m3PrimaryContainer": sAttrPrimaryContainer = cached; break;
                case "m3OnPrimaryContainer": sAttrOnPrimaryContainer = cached; break;
                case "m3SecondaryContainer": sAttrSecondaryContainer = cached; break;
                case "m3OnSecondaryContainer": sAttrOnSecondaryContainer = cached; break;
                case "m3Outline": sAttrOutline = cached; break;
                case "m3OnSurface": sAttrOnSurface = cached; break;
            }
        }
        return cached;
    }

    private static int hslColor(float h, float s, float l) {
        return ColorUtils.HSLToColor(new float[]{h, s, l});
    }

    private static int hslColorForLuminance(float h, float s, float targetRelLuminance) {
        float low = 0.0f;
        float high = 1.0f;
        int best = hslColor(h, s, 0.5f);
        for (int i = 0; i < 12; i++) {
            float mid = (low + high) * 0.5f;
            best = hslColor(h, s, mid);
            double lum = ColorUtils.calculateLuminance(best);
            if (lum < targetRelLuminance) {
                low = mid;
            } else {
                high = mid;
            }
        }
        return best;
    }

    private static float clamp(float val, float min, float max) {
        return Math.max(min, Math.min(max, val));
    }
}
