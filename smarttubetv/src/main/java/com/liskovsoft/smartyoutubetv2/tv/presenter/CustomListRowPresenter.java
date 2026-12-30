package com.liskovsoft.smartyoutubetv2.tv.presenter;

import android.content.Context;
import android.view.ViewGroup;
import androidx.leanback.widget.HorizontalGridView;
import androidx.leanback.widget.ListRowPresenter;
import androidx.leanback.widget.RowPresenter;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

public class CustomListRowPresenter extends ListRowPresenter {
    public CustomListRowPresenter() {
        super(ViewUtil.FOCUS_ZOOM_FACTOR, ViewUtil.FOCUS_DIMMER_ENABLED);
        setSelectEffectEnabled(ViewUtil.ROW_SELECT_EFFECT_ENABLED);
    }

    @Override
    protected void initializeRowViewHolder(RowPresenter.ViewHolder holder) {
        super.initializeRowViewHolder(holder);
        if (holder.view == null || !ViewUtil.isTvRedesignEnabled(holder.view.getContext())) {
            return;
        }
        if (holder.view instanceof ViewGroup) {
            ViewGroup rowView = (ViewGroup) holder.view;
            rowView.setClipChildren(false);
            rowView.setClipToPadding(false);
        }
        if (holder instanceof ListRowPresenter.ViewHolder) {
            HorizontalGridView gridView = ((ListRowPresenter.ViewHolder) holder).getGridView();
            if (gridView != null) {
                Context ctx = gridView.getContext();
                int gutterPx = ctx.getResources().getDimensionPixelSize(R.dimen.tv_grid_gutter);
                int safeHorizontalPx = ctx.getResources().getDimensionPixelSize(R.dimen.tv_safe_margin_horizontal);
                float density = ctx.getResources().getDisplayMetrics().density;
                int topPaddingPx = Math.round(12f * density);
                int bottomPaddingPx = Math.round(14f * density);
                gridView.setInitialPrefetchItemCount(6);
                gridView.setItemSpacing(gutterPx);
                gridView.setPaddingRelative(
                        Math.max(gridView.getPaddingStart(), safeHorizontalPx),
                        Math.max(gridView.getPaddingTop(), topPaddingPx),
                        Math.max(gridView.getPaddingEnd(), safeHorizontalPx),
                        Math.max(gridView.getPaddingBottom(), bottomPaddingPx));
                gridView.setClipChildren(false);
                gridView.setClipToPadding(false);
            }
        }
    }
}
