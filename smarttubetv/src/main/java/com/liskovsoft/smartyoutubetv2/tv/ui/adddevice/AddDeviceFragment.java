package com.liskovsoft.smartyoutubetv2.tv.ui.adddevice;

import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.leanback.app.GuidedStepSupportFragment;
import androidx.leanback.widget.GuidanceStylist;
import androidx.leanback.widget.GuidedAction;
import androidx.leanback.widget.GuidedActionsStylist;
import androidx.leanback.widget.VerticalGridView;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AddDevicePresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.AddDeviceView;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.guided.M3GuidedActionsStylist;
import com.liskovsoft.smartyoutubetv2.tv.util.M3Motion;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

import java.util.List;

public class AddDeviceFragment extends GuidedStepSupportFragment implements AddDeviceView {
    private static final int CONTINUE = 2;
    private AddDevicePresenter mAddDevicePresenter;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        mAddDevicePresenter = AddDevicePresenter.instance(getContext());
        mAddDevicePresenter.setView(this);
    }

    @Override
    public void onActivityCreated(@Nullable Bundle savedInstanceState) {
        super.onActivityCreated(savedInstanceState);

        styleGuidanceViews();
        if (savedInstanceState == null && getActions() != null && !getActions().isEmpty()) {
            setSelectedActionPosition(0);
        }
        mAddDevicePresenter.onViewInitialized();
    }

    @Override
    public void onResume() {
        super.onResume();
        ensureInitialActionFocus();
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
        mAddDevicePresenter.onViewDestroyed();
    }

    @Override
    public void showCode(String userCode) {
        setTitle(userCode);
    }

    private void setTitle(String userCode) {
        if (getGuidanceStylist() == null) {
            return;
        }
        TextView titleView = getGuidanceStylist().getTitleView();
        if (titleView != null) {
            titleView.setText(userCode);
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
        String description = getString(R.string.add_device_view_description);
        return new GuidanceStylist.Guidance(title, description, "", null);
    }

    @Override
    public void onCreateActions(@NonNull List<GuidedAction> actions, Bundle savedInstanceState) {
        GuidedAction login = new GuidedAction.Builder()
                .id(CONTINUE)
                .title(getString(R.string.signin_view_action_text))
                .build();
        actions.add(login);
    }

    @Override
    public void onGuidedActionClicked(GuidedAction action) {
        if (action.getId() == CONTINUE) {
            mAddDevicePresenter.onActionClicked();
        }
    }
}
