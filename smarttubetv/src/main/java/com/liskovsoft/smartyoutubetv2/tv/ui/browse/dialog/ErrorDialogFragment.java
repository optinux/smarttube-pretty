package com.liskovsoft.smartyoutubetv2.tv.ui.browse.dialog;

import android.animation.ObjectAnimator;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build.VERSION;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.fragment.app.Fragment;
import androidx.leanback.app.BrowseSupportFragment;
import androidx.leanback.app.BrowseSupportFragment.MainFragmentAdapter;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.common.app.models.errors.CategoryEmptyError;
import com.liskovsoft.smartyoutubetv2.common.app.models.errors.ErrorFragmentData;
import com.liskovsoft.smartyoutubetv2.common.app.models.errors.PasswordError;
import com.liskovsoft.smartyoutubetv2.common.app.models.errors.SignInError;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.mod.fragments.ErrorSupportFragment;
import com.liskovsoft.smartyoutubetv2.tv.util.M3Motion;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

public class ErrorDialogFragment extends ErrorSupportFragment implements BrowseSupportFragment.MainFragmentAdapterProvider {
    // Override style value 'lb_error_message_max_lines'
    private static final int NORMAL_MAX_LINES = 5;
    private static final int EXPANDED_MAX_LINES = 8;
    private static final float MAX_CARD_WIDTH_DP = 560f;
    private static final float MIN_CARD_WIDTH_DP = 360f;
    private static final Typeface TYPEFACE_BOLD = Typeface.create("sans-serif-medium", Typeface.BOLD);
    private static final Typeface TYPEFACE_MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private static final Typeface TYPEFACE_REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);

    private final ErrorFragmentData mDialogData;
    private View mCardContainer;
    private TextView mTitleView;
    private ObjectAnimator mEnterAlphaAnim;
    private int mComputedMaxLines = -1;
    private boolean mEnteredOnce;
    private final MainFragmentAdapter<Fragment> mMainFragmentAdapter =
            new MainFragmentAdapter<Fragment>(this) {
                @Override
                public void setEntranceTransitionState(boolean state) {
                    //setEntranceTransitionState(state);
                }
            };

    public ErrorDialogFragment() {
        // "could not find Fragment constructor" fix
        this(null);
    }

    public ErrorDialogFragment(ErrorFragmentData dialogData) {
        mDialogData = dialogData;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (ViewUtil.isTvRedesignEnabled(view.getContext())) {
            setupModernContainer(view);
        }
    }

    @Override
    public void onStart() {
        super.onStart();

        setDialogContent();
        if (!mEnteredOnce && getView() != null) {
            mEnteredOnce = true;
            View target = mCardContainer != null ? mCardContainer : getView();
            animateCardEntrance(target);
        }
    }

    @Override
    public void onDestroyView() {
        if (mEnterAlphaAnim != null) {
            mEnterAlphaAnim.cancel();
            mEnterAlphaAnim = null;
        }
        if (mCardContainer != null) {
            mCardContainer.animate().cancel();
            mCardContainer = null;
        }
        mTitleView = null;
        super.onDestroyView();
    }

    private void animateCardEntrance(@NonNull View target) {
        target.animate().cancel();
        if (!M3Motion.areAnimationsEnabled(target.getContext())) {
            target.setAlpha(1f);
            target.setScaleX(1f);
            target.setScaleY(1f);
            target.setTranslationY(0f);
            return;
        }
        float slidePx = M3Motion.SLIDE_OFFSET_DP * target.getResources().getDisplayMetrics().density;
        target.setAlpha(0f);
        target.setScaleX(M3Motion.DIALOG_ENTER_SCALE);
        target.setScaleY(M3Motion.DIALOG_ENTER_SCALE);
        target.setTranslationY(slidePx);

        target.animate()
                .scaleX(1f)
                .scaleY(1f)
                .translationY(0f)
                .setDuration(M3Motion.SPRING_DEFAULT_SPATIAL_MS)
                .setInterpolator(M3Motion.defaultSpatial())
                .start();

        if (mEnterAlphaAnim != null) {
            mEnterAlphaAnim.cancel();
        }
        mEnterAlphaAnim = ObjectAnimator.ofFloat(target, View.ALPHA, 0f, 1f);
        mEnterAlphaAnim.setDuration(M3Motion.SPRING_DEFAULT_EFFECTS_MS);
        mEnterAlphaAnim.setInterpolator(M3Motion.defaultEffects());
        mEnterAlphaAnim.start();
    }

    private void setupModernContainer(@NonNull View root) {
        Context context = root.getContext();
        float density = context.getResources().getDisplayMetrics().density;
        int safeH = context.getResources().getDimensionPixelSize(R.dimen.tv_safe_margin_horizontal);
        int safeV = context.getResources().getDimensionPixelSize(R.dimen.tv_safe_margin_vertical);

        root.setPaddingRelative(safeH, safeV, safeH, safeV);
        if (root instanceof ViewGroup) {
            ((ViewGroup) root).setClipChildren(false);
            ((ViewGroup) root).setClipToPadding(false);
        }
        root.setNextFocusLeftId(View.NO_ID);
        root.setNextFocusUpId(View.NO_ID);

        TextView messageView = (TextView) Helpers.getField(this, "mTextView");
        ImageView imageView = (ImageView) Helpers.getField(this, "mImageView");
        Button buttonView = (Button) Helpers.getField(this, "mButton");
        if (messageView == null || !(messageView.getParent() instanceof LinearLayout)) {
            return;
        }

        LinearLayout container = (LinearLayout) messageView.getParent();
        mCardContainer = container;
        int cardPadH = Math.round(32f * density);
        int cardPadV = Math.round(28f * density);
        int maxCardWidthPx = Math.round(MAX_CARD_WIDTH_DP * density);
        int minCardWidthPx = Math.round(MIN_CARD_WIDTH_DP * density);
        int surfaceColor = ViewUtil.getThemeColor(
                context, R.attr.m3SurfaceContainerHigh, R.color.m3_grey_surface_container_high);
        int outlineVariant = ViewUtil.getThemeColor(
                context, R.attr.m3OutlineVariant, R.color.m3_grey_outline_variant);
        float cardRadius = context.getResources().getDimension(R.dimen.m3_dialog_corner_radius);
        int hairlinePx = context.getResources().getDimensionPixelSize(R.dimen.m3_hairline_stroke_width);

        container.setBackground(
                ViewUtil.createRoundedDrawable(surfaceColor, outlineVariant, hairlinePx, cardRadius));
        container.setPaddingRelative(cardPadH, cardPadV, cardPadH, cardPadV);
        container.setGravity(Gravity.CENTER_HORIZONTAL);
        container.setClipChildren(false);
        container.setClipToPadding(false);

        if (imageView != null) {
            int iconSizePx = Math.round(64f * density);
            ViewGroup.LayoutParams imgLp = imageView.getLayoutParams();
            if (imgLp != null) {
                imgLp.width = iconSizePx;
                imgLp.height = iconSizePx;
                imageView.setLayoutParams(imgLp);
            }
        }

        if (mTitleView == null) {
            mTitleView = new TextView(context);
            mTitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f);
            mTitleView.setTypeface(TYPEFACE_MEDIUM);
            mTitleView.setTextColor(ViewUtil.getThemeColor(context, R.attr.m3OnSurface, R.color.m3_on_surface));
            mTitleView.setGravity(Gravity.CENTER);
            mTitleView.setMaxLines(2);
            mTitleView.setEllipsize(TextUtils.TruncateAt.END);
            mTitleView.setMaxWidth(Math.max(0, maxCardWidthPx - cardPadH * 2));
            LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            titleLp.gravity = Gravity.CENTER_HORIZONTAL;
            titleLp.topMargin = Math.round(14f * density);
            int insertIdx = container.indexOfChild(messageView);
            container.addView(mTitleView, Math.max(0, insertIdx), titleLp);
        }

        messageView.setGravity(Gravity.CENTER);
        messageView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        messageView.setLineSpacing(0f, 1.25f);
        messageView.setEllipsize(TextUtils.TruncateAt.END);
        messageView.setMaxWidth(Math.max(0, maxCardWidthPx - cardPadH * 2));
        if (messageView.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams msgLp = (ViewGroup.MarginLayoutParams) messageView.getLayoutParams();
            msgLp.topMargin = Math.round(10f * density);
            messageView.setLayoutParams(msgLp);
        }

        if (buttonView != null && buttonView.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams btnLp = (ViewGroup.MarginLayoutParams) buttonView.getLayoutParams();
            btnLp.topMargin = Math.round(20f * density);
            buttonView.setLayoutParams(btnLp);
        }

        final int[] lastAvailWidth = {-1};
        final int[] lastAvailHeight = {-1};
        root.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            int availWidth = Math.max(0, (right - left) - safeH * 2);
            int availHeight = Math.max(0, (bottom - top) - safeV * 2);
            if (availWidth <= 0 && availHeight <= 0) {
                return;
            }
            if (availWidth > 0 && availWidth != lastAvailWidth[0]) {
                lastAvailWidth[0] = availWidth;
                int cappedCardWidth = Math.min(maxCardWidthPx, availWidth);
                int maxContentWidth = Math.max(0, cappedCardWidth - cardPadH * 2);
                container.setMinimumWidth(Math.min(minCardWidthPx, cappedCardWidth));
                if (mTitleView != null) {
                    mTitleView.setMaxWidth(maxContentWidth);
                }
                messageView.setMaxWidth(maxContentWidth);
            }
            if (availHeight > 0 && availHeight != lastAvailHeight[0]) {
                lastAvailHeight[0] = availHeight;
                updateMessageMaxLines(availHeight, cardPadV, density, imageView, messageView, buttonView);
            }
        });
    }

    private void updateMessageMaxLines(
            int availHeight,
            int cardPadV,
            float density,
            @Nullable ImageView imageView,
            @NonNull TextView messageView,
            @Nullable Button buttonView) {
        boolean hasImage = imageView != null && imageView.getVisibility() == View.VISIBLE;
        boolean hasTitle = mTitleView != null && mTitleView.getVisibility() == View.VISIBLE;
        boolean hasButton = buttonView != null && buttonView.getVisibility() == View.VISIBLE;
        int reservedPx = cardPadV * 2
                + Math.round(10f * density)
                + (hasImage ? Math.round(78f * density) : 0)
                + (hasTitle ? Math.round(72f * density) : 0)
                + (hasButton ? Math.round(88f * density) : 0);
        int remainingPx = Math.max(0, availHeight - reservedPx);
        int lineHeight = Math.max(1, messageView.getLineHeight());
        int baseMaxLines = hasImage ? NORMAL_MAX_LINES : EXPANDED_MAX_LINES;
        mComputedMaxLines = Math.max(2, Math.min(baseMaxLines, remainingPx / lineHeight));
        messageView.setMaxLines(mComputedMaxLines);
    }

    private void setDialogContent() {
        if (mDialogData == null || getActivity() == null) {
            return;
        }

        Context context = getActivity();
        boolean tvRedesign = ViewUtil.isTvRedesignEnabled(context);

        boolean isSadCloud = mDialogData instanceof CategoryEmptyError || mDialogData instanceof SignInError;
        if (isSadCloud) {
            setImageDrawable(ContextCompat.getDrawable(context, R.drawable.lb_ic_sad_cloud));
        }

        ImageView mImageView = (ImageView) Helpers.getField(this, "mImageView");
        if (tvRedesign) {
            String title = resolveErrorTitle(context, mDialogData);
            String body = resolveErrorBody(mDialogData, title);
            setMessage(body);

            if (mTitleView != null) {
                mTitleView.setText(title);
                mTitleView.setVisibility(TextUtils.isEmpty(title) ? View.GONE : View.VISIBLE);
                if (mTitleView.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) mTitleView.getLayoutParams();
                    lp.topMargin = (mImageView != null && mImageView.getVisibility() == View.VISIBLE)
                            ? Math.round(14f * context.getResources().getDisplayMetrics().density)
                            : 0;
                    mTitleView.setLayoutParams(lp);
                }
            }
        } else {
            setMessage(mDialogData.getMessage());
        }

        TextView mTextView = (TextView) Helpers.getField(this, "mTextView");
        if (mTextView != null) {
            int baseMaxLines = (mImageView != null && mImageView.getVisibility() == View.GONE)
                    ? EXPANDED_MAX_LINES
                    : NORMAL_MAX_LINES;
            mTextView.setMaxLines(mComputedMaxLines > 0 ? Math.min(baseMaxLines, mComputedMaxLines) : baseMaxLines);
            mTextView.setEllipsize(TextUtils.TruncateAt.END);
            mTextView.setTextColor(tvRedesign
                    ? ViewUtil.getTvOnSurfaceVariantColor(context)
                    : ViewUtil.getThemeColor(context, R.attr.m3OnSurface, R.color.m3_on_surface));
            if (tvRedesign) {
                mTextView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
            }
            mTextView.setTypeface(TYPEFACE_REGULAR);
        }

        if (mImageView != null) {
            if (isSadCloud) {
                mImageView.setColorFilter(ViewUtil.getTvOnSurfaceVariantColor(context));
            } else {
                mImageView.clearColorFilter();
            }
        }

        Button mButton = (Button) Helpers.getField(this, "mButton");
        if (mDialogData.getActionText() != null) {
            setButtonText(mDialogData.getActionText());
            setButtonClickListener(v -> mDialogData.onAction());
            styleActionButton(context, mButton);
        } else if (mButton != null) {
            mButton.setVisibility(View.GONE);
        }
    }

    private static String resolveErrorTitle(@NonNull Context context, @NonNull ErrorFragmentData data) {
        if (data instanceof SignInError) {
            return context.getString(R.string.library_signin_subtitle);
        }
        if (data instanceof PasswordError) {
            return context.getString(R.string.enter_account_password);
        }
        String raw = data.getMessage() != null ? data.getMessage().trim() : "";
        if (!raw.isEmpty()) {
            int nl = raw.indexOf('\n');
            if (nl > 0 && nl <= 60) {
                return raw.substring(0, nl).trim();
            }
        }
        return context.getString(R.string.error_fragment_message);
    }

    private static String resolveErrorBody(@NonNull ErrorFragmentData data, @NonNull String resolvedTitle) {
        if (data instanceof PasswordError) {
            return "";
        }
        String raw = data.getMessage() != null ? data.getMessage().trim() : "";
        if (raw.isEmpty()) {
            return "";
        }
        if (!(data instanceof SignInError)) {
            int nl = raw.indexOf('\n');
            if (nl > 0 && nl <= 60 && raw.substring(0, nl).trim().equals(resolvedTitle)) {
                return raw.substring(nl + 1).trim();
            }
        }
        return raw;
    }

    private void styleActionButton(Context context, Button button) {
        if (context == null || button == null) {
            return;
        }

        float density = context.getResources().getDisplayMetrics().density;
        int defaultFill = ViewUtil.getThemeColor(
                context, R.attr.m3PrimaryContainer, R.color.m3_grey_primary_container);
        int focusedFill = ViewUtil.getThemeColor(
                context, R.attr.m3Primary, R.color.m3_grey_primary);
        int defaultText = ViewUtil.getThemeColor(
                context, R.attr.m3OnPrimaryContainer, R.color.m3_grey_on_primary_container);
        int focusedText = ViewUtil.getThemeColor(
                context, R.attr.m3OnPrimary, R.color.m3_grey_on_primary);
        int outline = ViewUtil.getThemeColor(
                context, R.attr.m3Outline, R.color.m3_grey_outline);
        float pillRadius = context.getResources().getDimension(R.dimen.m3_pill_corner_radius);
        int strokeWidthPx = ViewUtil.getTvFocusStrokePx(context);
        boolean tvRedesign = ViewUtil.isTvRedesignEnabled(context);
        float focusScale = tvRedesign ? M3Motion.FOCUS_SCALE_ICON : M3Motion.FOCUS_SCALE_CARD;

        int padH = Math.round(24 * density);
        int padV = Math.round(12 * density);
        if (tvRedesign) {
            int minHeightPx = Math.round(48 * density);
            button.setMinHeight(minHeightPx);
            button.setMinimumHeight(minHeightPx);
            button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            button.setNextFocusLeftId(View.NO_ID);
            button.setNextFocusUpId(View.NO_ID);
        }
        button.setPaddingRelative(padH, padV, padH, padV);
        button.setAllCaps(false);
        button.setTypeface(TYPEFACE_BOLD);
        if (VERSION.SDK_INT >= 21) {
            button.setLetterSpacing(0.007f);
            button.setStateListAnimator(null);
        }

        boolean initiallyFocused = button.hasFocus();
        M3Motion.cancelFocusAnimations(button);
        M3Motion.applyCardFocusTransition(
                button,
                initiallyFocused,
                initiallyFocused ? defaultFill : focusedFill,
                initiallyFocused ? focusedFill : defaultFill,
                initiallyFocused ? Color.TRANSPARENT : outline,
                initiallyFocused ? outline : Color.TRANSPARENT,
                initiallyFocused ? 0 : strokeWidthPx,
                initiallyFocused ? strokeWidthPx : 0,
                pillRadius,
                (fraction, currentFill) -> button.setTextColor(
                        ColorUtils.blendARGB(initiallyFocused ? defaultText : focusedText,
                                initiallyFocused ? focusedText : defaultText, fraction)));
        M3Motion.animateFocusScale(button, initiallyFocused, focusScale);
        M3Motion.applyTvFocusElevation(button, initiallyFocused);

        button.setOnFocusChangeListener((v, hasFocus) -> {
            int fromText = hasFocus ? defaultText : focusedText;
            int toText = hasFocus ? focusedText : defaultText;
            M3Motion.applyCardFocusTransition(
                    v,
                    hasFocus,
                    hasFocus ? defaultFill : focusedFill,
                    hasFocus ? focusedFill : defaultFill,
                    hasFocus ? Color.TRANSPARENT : outline,
                    hasFocus ? outline : Color.TRANSPARENT,
                    hasFocus ? 0 : strokeWidthPx,
                    hasFocus ? strokeWidthPx : 0,
                    pillRadius,
                    (fraction, currentFill) -> button.setTextColor(
                            ColorUtils.blendARGB(fromText, toText, fraction)));
            M3Motion.animateFocusScale(v, hasFocus, focusScale);
            M3Motion.applyTvFocusElevation(v, hasFocus);
        });
        M3Motion.attachPressFeedback(button, focusScale);
    }

    @Override
    public MainFragmentAdapter<Fragment> getMainFragmentAdapter() {
        return mMainFragmentAdapter;
    }
}
