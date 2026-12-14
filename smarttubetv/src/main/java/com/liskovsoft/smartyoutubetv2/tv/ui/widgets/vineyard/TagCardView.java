package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.vineyard;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Outline;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.os.Build;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.RequiresApi;
import androidx.core.content.ContextCompat;
import androidx.leanback.widget.BaseCardView;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

public class TagCardView extends BaseCardView {
    private static final Typeface TYPEFACE_MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private static final Typeface TYPEFACE_BOLD = Typeface.create("sans-serif-medium", Typeface.BOLD);

    TextView mTagNameText;
    ImageView mResultImage;

    public TagCardView(Context context, int styleResId) {
        super(new ContextThemeWrapper(context, styleResId), null, 0);
        buildLoadingCardView(styleResId);
    }

    public TagCardView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(getStyledContext(context, attrs, defStyleAttr), attrs, defStyleAttr);
        buildLoadingCardView(getImageCardViewStyle(context, attrs, defStyleAttr));
    }

    private void buildLoadingCardView(int styleResId) {
        setFocusable(false);
        setFocusableInTouchMode(false);
        setCardType(CARD_TYPE_MAIN_ONLY);

        Context context = getContext();
        boolean tvRedesign = ViewUtil.isTvRedesignEnabled(context);
        int bgColor = ViewUtil.getThemeColor(context, R.attr.m3SurfaceContainerHigh, R.color.m3_grey_surface_container_high);

        if (tvRedesign) {
            float density = context.getResources().getDisplayMetrics().density;
            int minHeightPx = Math.round(44 * density);
            int padHPx = Math.round(16 * density);
            int padVPx = Math.round(10 * density);
            setMinimumHeight(minHeightPx);

            int hairlineColor = ViewUtil.getThemeColor(context, R.attr.m3OutlineVariant, R.color.m3_grey_outline_variant);
            int hairlineStrokePx = getResources().getDimensionPixelSize(R.dimen.m3_hairline_stroke_width);
            float pillRadius = 22f * density;
            setBackground(ViewUtil.createRoundedDrawable(bgColor, hairlineColor, hairlineStrokePx, pillRadius));
            if (Build.VERSION.SDK_INT >= 21) {
                OutlineCompat.applyBackgroundOutline(this);
            }

            LayoutInflater inflater = LayoutInflater.from(context);
            View view = inflater.inflate(R.layout.view_tag_card, this);
            if (getChildCount() > 0) {
                View contentRoot = getChildAt(0);
                contentRoot.setMinimumHeight(minHeightPx);
                contentRoot.setPaddingRelative(padHPx, padVPx, padHPx, padVPx);
            }

            mTagNameText = view.findViewById(R.id.text_tag_name);
            mResultImage = view.findViewById(R.id.image_icon);
            if (mTagNameText != null) {
                mTagNameText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                mTagNameText.setTypeface(TYPEFACE_MEDIUM);
                mTagNameText.setIncludeFontPadding(false);
                mTagNameText.setSingleLine(true);
                mTagNameText.setEllipsize(TextUtils.TruncateAt.END);
                mTagNameText.setTextColor(ViewUtil.getThemeColor(context, R.attr.m3OnSurface, R.color.m3_on_surface));
            }
        } else {
            float pillRadius = getResources().getDimension(R.dimen.m3_pill_corner_radius);
            setBackground(ViewUtil.createRoundedDrawable(bgColor, 0, 0, pillRadius));
            ViewUtil.applyRoundedOutline(this, pillRadius);

            LayoutInflater inflater = LayoutInflater.from(context);
            View view = inflater.inflate(R.layout.view_tag_card, this);

            mTagNameText = view.findViewById(R.id.text_tag_name);
            mResultImage = view.findViewById(R.id.image_icon);
            if (mTagNameText != null) {
                mTagNameText.setTypeface(TYPEFACE_MEDIUM);
                mTagNameText.setTextColor(ViewUtil.getThemeColor(context, R.attr.m3OnSurface, R.color.m3_on_surface));
            }
        }
        
        TypedArray cardAttrs =
                getContext().obtainStyledAttributes(
                        styleResId, R.styleable.lbImageCardView);
        cardAttrs.recycle();
    }

    public void setCardText(String string) {
        mTagNameText.setText(string);
    }

    public void setCardIcon(int resource) {
        mResultImage.setVisibility(View.VISIBLE);
        mResultImage.setImageDrawable(ContextCompat.getDrawable(getContext(), resource));
        if (mTagNameText != null) {
            mResultImage.setColorFilter(mTagNameText.getCurrentTextColor(), PorterDuff.Mode.SRC_IN);
        }
    }

    private static Context getStyledContext(Context context, AttributeSet attrs, int defStyleAttr) {
        int style = getImageCardViewStyle(context, attrs, defStyleAttr);
        return new ContextThemeWrapper(context, style);
    }

    private static int getImageCardViewStyle(Context context, AttributeSet attrs, int defStyleAttr) {
        // Read style attribute defined in XML layout.
        int style = null == attrs ? 0 : attrs.getStyleAttribute();
        if (0 == style) {
            // Not found? Read global ImageCardView style from Theme attribute.
            TypedArray styledAttrs =
                    context.obtainStyledAttributes(
                            R.styleable.LeanbackTheme);
            style = styledAttrs.getResourceId(
                    R.styleable.LeanbackTheme_imageCardViewStyle, 0);
            styledAttrs.recycle();
        }
        return style;
    }

    public TagCardView(Context context) {
        this(context, null);
    }

    public TagCardView(Context context, AttributeSet attrs) {
        this(context, attrs, R.attr.imageCardViewStyle);
    }

    @Override
    public boolean hasOverlappingRendering() {
        return false;
    }

    public void setTextEmphasized(boolean emphasized) {
        if (mTagNameText != null) {
            Typeface target = emphasized ? TYPEFACE_BOLD : TYPEFACE_MEDIUM;
            if (mTagNameText.getTypeface() != target) {
                mTagNameText.setTypeface(target);
            }
        }
    }

    public void setTextColor(int color) {
        if (mTagNameText != null) {
            mTagNameText.setTextColor(color);
        }
        if (mResultImage != null && mResultImage.getVisibility() == View.VISIBLE) {
            mResultImage.setColorFilter(color, PorterDuff.Mode.SRC_IN);
        }
    }

    @RequiresApi(21)
    private static final class OutlineCompat {
        private static final ViewOutlineProvider BACKGROUND_DELEGATE = new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                ViewOutlineProvider.BACKGROUND.getOutline(view, outline);
            }
        };

        static void applyBackgroundOutline(View view) {
            view.setOutlineProvider(BACKGROUND_DELEGATE);
            view.setClipToOutline(false);
        }
    }
}
