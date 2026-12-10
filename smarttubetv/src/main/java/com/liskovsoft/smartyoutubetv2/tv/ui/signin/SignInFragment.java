package com.liskovsoft.smartyoutubetv2.tv.ui.signin;

import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.leanback.app.GuidedStepSupportFragment;
import androidx.leanback.widget.GuidanceStylist;
import androidx.leanback.widget.GuidedAction;
import androidx.leanback.widget.GuidedActionsStylist;
import androidx.leanback.widget.VerticalGridView;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.SignInPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.SignInView;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.guided.M3GuidedActionsStylist;
import com.liskovsoft.smartyoutubetv2.tv.util.M3Motion;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

import java.util.List;

public class SignInFragment extends GuidedStepSupportFragment implements SignInView {
    private static final String TAG = SignInFragment.class.getSimpleName();
    private static final int CONTINUE = 2;
    private static final int OPEN_BROWSER = 3;
    private SignInPresenter mSignInPresenter;
    private String mFullSignInUrl;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        mSignInPresenter = SignInPresenter.instance(getContext());
        mSignInPresenter.setView(this);
    }

    @Override
    public void onActivityCreated(@Nullable Bundle savedInstanceState) {
        super.onActivityCreated(savedInstanceState);

        styleGuidanceViews();
        if (ViewUtil.isTvRedesignEnabled(getContext())
                && savedInstanceState == null && getActions() != null && !getActions().isEmpty()) {
            setSelectedActionPosition(0);
        }
        mSignInPresenter.onViewInitialized();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (ViewUtil.isTvRedesignEnabled(getContext())) {
            ensureInitialActionFocus();
        }
    }

    private void ensureInitialActionFocus() {
        if (getGuidedActionsStylist() == null || getActions() == null || getActions().isEmpty()) {
            return;
        }
        VerticalGridView actionsGrid = getGuidedActionsStylist().getActionsGridView();
        if (actionsGrid == null) {
            return;
        }
        if (getSelectedActionPosition() < 0) {
            setSelectedActionPosition(0);
        }
        actionsGrid.post(() -> {
            if (!isAdded() || actionsGrid.getFocusedChild() != null) {
                return;
            }
            int pos = Math.max(0, Math.min(getSelectedActionPosition(), getActions().size() - 1));
            actionsGrid.setSelectedPosition(pos);
            actionsGrid.requestFocus();
        });
    }

    @Override
    public GuidedActionsStylist onCreateActionsStylist() {
        return new M3GuidedActionsStylist();
    }

    private void styleGuidanceViews() {
        if (getContext() == null || getGuidanceStylist() == null) {
            return;
        }

        boolean tvRedesign = ViewUtil.isTvRedesignEnabled(getContext());
        float density = getResources().getDisplayMetrics().density;
        int safeHorizontal = getResources().getDimensionPixelSize(R.dimen.tv_safe_margin_horizontal);
        int safeVertical = getResources().getDimensionPixelSize(R.dimen.tv_safe_margin_vertical);
        int innerGap = Math.round(32 * density);

        TextView titleView = getGuidanceStylist().getTitleView();
        if (titleView != null) {
            titleView.setTextColor(ViewUtil.getThemeColor(
                    getContext(), R.attr.m3OnSurface, R.color.m3_on_surface));
            titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            if (tvRedesign) {
                titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
            }
        }

        TextView descriptionView = getGuidanceStylist().getDescriptionView();
        if (descriptionView != null) {
            descriptionView.setTextColor(ViewUtil.getTvOnSurfaceVariantColor(getContext()));
            descriptionView.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            if (tvRedesign) {
                descriptionView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            }
        }

        ImageView iconView = getGuidanceStylist().getIconView();
        if (iconView != null) {
            int qrSize = Math.round(140 * density);
            ViewGroup.LayoutParams iconLp = iconView.getLayoutParams();
            if (iconLp != null) {
                iconLp.width = qrSize;
                iconLp.height = qrSize;
                iconView.setLayoutParams(iconLp);
            }
            iconView.setAdjustViewBounds(true);
            iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            float radiusPx = getResources().getDimension(R.dimen.m3_card_large_corner_radius);
            int padPx = Math.round(14 * density);
            int outlineColor = ViewUtil.getThemeColor(
                    getContext(), R.attr.m3OutlineVariant, R.color.m3_grey_outline_variant);
            int strokePx = getResources().getDimensionPixelSize(R.dimen.m3_hairline_stroke_width);
            iconView.setPadding(padPx, padPx, padPx, padPx);
            iconView.setBackground(ViewUtil.createRoundedDrawable(Color.WHITE, outlineColor, strokePx, radiusPx));
            ViewUtil.applyRoundedOutline(iconView, radiusPx);
        }

        if (getView() != null) {
            View root = getView();
            if (tvRedesign) {
                View guidanceContainer = root.findViewById(R.id.guidance_container);
                if (guidanceContainer != null) {
                    guidanceContainer.setPaddingRelative(safeHorizontal, safeVertical, innerGap, safeVertical);
                    if (guidanceContainer instanceof ViewGroup) {
                        ((ViewGroup) guidanceContainer).setClipToPadding(false);
                        ((ViewGroup) guidanceContainer).setClipChildren(false);
                    }
                }
            }
            View bg = root.findViewById(R.id.guidedstep_background);
            if (bg != null) {
                bg.setBackgroundColor(ViewUtil.getThemeColor(
                        getContext(), R.attr.m3Surface, R.color.m3_grey_surface));
            }
            View actionsBg = root.findViewById(R.id.action_fragment_background);
            if (actionsBg != null) {
                actionsBg.setBackgroundColor(ViewUtil.getThemeColor(
                        getContext(), R.attr.m3SurfaceContainerLow, R.color.m3_grey_surface_container_low));
            }
            M3Motion.animateEnter(root, 0f, 12f * density);
        }

        if (tvRedesign) {
            VerticalGridView actionsGrid = getGuidedActionsStylist() != null
                    ? getGuidedActionsStylist().getActionsGridView()
                    : null;
            if (actionsGrid != null) {
                int actionStart = Math.round(20 * density);
                actionsGrid.setPaddingRelative(actionStart, safeVertical, safeHorizontal, safeVertical);
                actionsGrid.setClipToPadding(false);
                actionsGrid.setClipChildren(false);
            }
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        mSignInPresenter.onViewDestroyed();
    }

    @Override
    public void showCode(String userCode, String signInUrl) {
        setTitle(userCode, signInUrl, null);
    }

    @Override
    public void showCode(String userCode, String signInUrl, String fullSignInUrl) {
        setTitle(userCode, signInUrl, fullSignInUrl);
    }

    private void setTitle(String userCode, String signInUrl, String fullSignInUrl) {
        if (getContext() == null || getGuidanceStylist() == null || TextUtils.isEmpty(userCode)) {
            return;
        }

        TextView titleView = getGuidanceStylist().getTitleView();
        if (titleView != null) {
            titleView.setText(userCode);
        }

        mFullSignInUrl = fullSignInUrl != null ? fullSignInUrl : signInUrl;

        ImageView iconView = getGuidanceStylist().getIconView();
        if (iconView != null) {
            Glide.with(getContext())
                    .load(Utils.toQrCodeLink(mFullSignInUrl))
                    .placeholder(R.drawable.activate_account_qrcode)
                    .apply(ViewUtil.glideOptions())
                    .error(R.drawable.activate_account_qrcode)
                    .listener(mErrorListener)
                    .transition(ViewUtil.glideCrossFade(getContext()))
                    .into(iconView);
        }

        String description = getString(R.string.signin_view_description, signInUrl);
        int start = signInUrl != null ? description.indexOf(signInUrl) : -1;
        CharSequence coloredDescription = description;
        if (start >= 0) {
            int end = start + signInUrl.length();
            int accentColor = ViewUtil.getThemeColor(
                    getContext(), R.attr.m3Primary, R.color.m3_grey_primary);
            coloredDescription = Utils.color(description, accentColor, start, end);
        }

        TextView descView = getGuidanceStylist().getDescriptionView();
        if (descView != null) {
            descView.setText(coloredDescription);
        }
    }

    @Override
    public void close() {
        if (getActivity() != null) {
            getActivity().finish();
        }
    }

    @Override
    @NonNull
    public GuidanceStylist.Guidance onCreateGuidance(@NonNull Bundle savedInstanceState) {
        String title = getString(R.string.signin_view_title);
        String description = getString(R.string.signin_view_description, "");
        Drawable icon = getContext() != null
                ? ContextCompat.getDrawable(getContext(), R.drawable.activate_account_qrcode)
                : null;
        return new GuidanceStylist.Guidance(title, description, "", icon);
    }

    @Override
    public void onCreateActions(@NonNull List<GuidedAction> actions, Bundle savedInstanceState) {
        GuidedAction login = new GuidedAction.Builder()
                .id(CONTINUE)
                .title(getString(R.string.signin_view_action_text))
                .build();
        GuidedAction openBrowser = new GuidedAction.Builder()
                .id(OPEN_BROWSER)
                .title(getString(R.string.login_from_browser))
                .build();
        actions.add(login);
        actions.add(openBrowser);
    }

    @Override
    public void onGuidedActionClicked(GuidedAction action) {
        if (action.getId() == CONTINUE) {
            mSignInPresenter.onActionClicked();
        } else if (action.getId() == OPEN_BROWSER) {
            if (mFullSignInUrl != null) {
                Utils.openLinkExt(getContext(), mFullSignInUrl);
            }
        }
    }

    private final RequestListener<Drawable> mErrorListener = new RequestListener<Drawable>() {
        @Override
        public boolean onLoadFailed(@Nullable GlideException e, Object model, Target<Drawable> target, boolean isFirstResource) {
            Log.e(TAG, "Glide load failed: " + e);
            return false;
        }

        @Override
        public boolean onResourceReady(Drawable resource, Object model, Target<Drawable> target, DataSource dataSource, boolean isFirstResource) {
            return false;
        }
    };
}
