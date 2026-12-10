package com.liskovsoft.smartyoutubetv2.tv.ui.mod.leanback.headers;

import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.View.OnLayoutChangeListener;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.leanback.app.HeadersSupportFragment;
import androidx.leanback.widget.ItemBridgeAdapter;
import androidx.leanback.widget.Row;
import androidx.leanback.widget.RowHeaderPresenter;
import androidx.leanback.widget.VerticalGridView;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.helpers.KeyHelpers;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

public class ExtendedHeadersSupportFragment extends HeadersSupportFragment {
    private static final float TOP_BAR_CLEARANCE_DP = 88f;
    private static final float TV_HEADER_TOP_PADDING_DP = 8f;
    private static final float CLASSIC_HEADER_TOP_PADDING_DP = 4f;

    public interface OnHeaderLongPressedListener {
        /**
         * Called when a header item has been long pressed.
         *
         * @param viewHolder Row ViewHolder object corresponding to the selected Header.
         * @param row Row object corresponding to the selected Header.
         */
        void onHeaderLongPressed(RowHeaderPresenter.ViewHolder viewHolder, Row row);
    }

    private OnHeaderLongPressedListener mOnHeaderLongPressedListener;
    private int mHeaderTopMarginPx;
    private boolean mTvRedesign;

    public ExtendedHeadersSupportFragment() {
        Helpers.setField(this, "mAdapterListener", mCustomAdapterListener);
    }

    public void setOnHeaderLongPressedListener(OnHeaderLongPressedListener listener) {
        mOnHeaderLongPressedListener = listener;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        mTvRedesign = ViewUtil.isTvRedesignEnabled(view.getContext());
        float density = view.getResources().getDisplayMetrics().density;
        mHeaderTopMarginPx = Math.round(TOP_BAR_CLEARANCE_DP * density);

        if (view instanceof ViewGroup) {
            // Clip browse_headers to its own bounds (y >= mHeaderTopMarginPx) so scrolled items
            // never slide behind or over NavigateTitleView's top bar orbs while keeping horizontal
            // focus scale unclipped inside browse_headers' own start/end padding.
            ((ViewGroup) view).setClipChildren(true);
        }

        VerticalGridView listView = getVerticalGridView();
        if (listView != null) {
            ViewGroup.LayoutParams lp = listView.getLayoutParams();
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                if (mlp.topMargin != mHeaderTopMarginPx) {
                    mlp.topMargin = mHeaderTopMarginPx;
                    listView.setLayoutParams(mlp);
                }
            }
            listView.setClipChildren(false);
            listView.setClipToPadding(false);

            int topPadPx = Math.round((mTvRedesign ? TV_HEADER_TOP_PADDING_DP : CLASSIC_HEADER_TOP_PADDING_DP) * density);
            int bottomPadPx = mTvRedesign
                    ? Math.max(listView.getPaddingBottom(), view.getResources().getDimensionPixelSize(R.dimen.tv_safe_margin_vertical))
                    : listView.getPaddingBottom();
            listView.setPaddingRelative(
                    listView.getPaddingStart(),
                    Math.max(listView.getPaddingTop(), topPadPx),
                    listView.getPaddingEnd(),
                    bottomPadPx);
        }
    }

    @Override
    public void setAlignment(int windowAlignOffsetTop) {
        VerticalGridView listView = getVerticalGridView();
        if (listView != null && mHeaderTopMarginPx > 0) {
            int minLocalOffset = listView.getPaddingTop();
            int adjustedOffset = mTvRedesign
                    ? minLocalOffset
                    : Math.max(minLocalOffset, windowAlignOffsetTop - mHeaderTopMarginPx);
            super.setAlignment(adjustedOffset);
            if (mTvRedesign) {
                listView.setWindowAlignment(VerticalGridView.WINDOW_ALIGN_BOTH_EDGE);
            }
            return;
        }
        super.setAlignment(windowAlignOffsetTop);
    }

    private final ItemBridgeAdapter.AdapterListener mCustomAdapterListener =
            new ItemBridgeAdapter.AdapterListener() {
                @Override
                public void onCreate(final ItemBridgeAdapter.ViewHolder viewHolder) {
                    ItemBridgeAdapter.Wrapper wrapper = (ItemBridgeAdapter.Wrapper) Helpers.getField(ExtendedHeadersSupportFragment.this, "mWrapper");
                    OnLayoutChangeListener layoutChangeListener = (OnLayoutChangeListener) Helpers.getField(ExtendedHeadersSupportFragment.this, "sLayoutChangeListener");

                    View headerView = viewHolder.getViewHolder().view;
                    headerView.setOnClickListener(v -> {
                        OnHeaderClickedListener onHeaderClickedListener =
                                (OnHeaderClickedListener) Helpers.getField(ExtendedHeadersSupportFragment.this, "mOnHeaderClickedListener");
                        if (onHeaderClickedListener != null) {
                            onHeaderClickedListener.onHeaderClicked(
                                    (RowHeaderPresenter.ViewHolder) viewHolder.getViewHolder(),
                                    (Row) viewHolder.getItem());
                        }
                    });

                    // NEW CODE
                    headerView.setOnLongClickListener(v -> {
                        if (mOnHeaderLongPressedListener != null) {
                            mOnHeaderLongPressedListener.onHeaderLongPressed(
                                    (RowHeaderPresenter.ViewHolder) viewHolder.getViewHolder(),
                                    (Row) viewHolder.getItem());
                            return true; // don't provoke single click event
                        }

                        return false; // work as usual
                    });

                    // NEW CODE
                    headerView.setOnKeyListener((v, keyCode, event) -> {
                        if (mOnHeaderLongPressedListener != null) {
                            if (KeyHelpers.isMenuKey(keyCode)) {
                                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                                    mOnHeaderLongPressedListener.onHeaderLongPressed(
                                            (RowHeaderPresenter.ViewHolder) viewHolder.getViewHolder(),
                                            (Row) viewHolder.getItem());
                                }
                            }
                        }

                        return false; // enable navigation events
                    });

                    if (wrapper != null) {
                        viewHolder.itemView.addOnLayoutChangeListener(layoutChangeListener);
                    } else {
                        headerView.addOnLayoutChangeListener(layoutChangeListener);
                    }
                }

            };
}
