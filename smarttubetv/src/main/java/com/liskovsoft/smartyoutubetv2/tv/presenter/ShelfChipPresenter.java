package com.liskovsoft.smartyoutubetv2.tv.presenter;

import android.content.Context;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.leanback.widget.RowPresenter;

import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.common.utils.ThemePaletteHelper;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.m3e.M3ChipBarView;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

/**
 * Renders an M3 Expressive horizontal quick-jump chip strip inside MultipleRowsFragment.
 */
public class ShelfChipPresenter extends RowPresenter {
    public ShelfChipPresenter() {
        setSelectEffectEnabled(false);
    }

    @Override
    protected ViewHolder createRowViewHolder(ViewGroup parent) {
        Context ctx = parent.getContext();
        float density = ctx.getResources().getDisplayMetrics().density;

        FrameLayout wrapper = new FrameLayout(ctx);
        wrapper.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        boolean tvRedesign = ViewUtil.isTvRedesignEnabled(ctx);
        int padStart = ctx.getResources().getDimensionPixelSize(
                tvRedesign ? R.dimen.tv_safe_margin_horizontal : R.dimen.lb_browse_padding_start);
        int padEnd = ctx.getResources().getDimensionPixelSize(
                tvRedesign ? R.dimen.tv_safe_margin_horizontal : R.dimen.lb_browse_padding_end);
        wrapper.setPaddingRelative(
                padStart,
                Math.round((tvRedesign ? 6 : 2) * density),
                padEnd,
                Math.round((tvRedesign ? 12 : 10) * density));
        wrapper.setClipChildren(false);
        wrapper.setClipToPadding(false);

        M3ChipBarView chipBar = new M3ChipBarView(ctx);
        chipBar.setId(R.id.m3_shelf_chip_bar);
        wrapper.addView(chipBar, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT));

        return new ChipViewHolder(wrapper, chipBar);
    }

    @Override
    protected void onBindRowViewHolder(ViewHolder vh, Object item) {
        super.onBindRowViewHolder(vh, item);
        if (!(vh instanceof ChipViewHolder) || !(item instanceof ShelfChipRow)) {
            return;
        }
        ChipViewHolder chipVh = (ChipViewHolder) vh;
        ShelfChipRow row = (ShelfChipRow) item;
        chipVh.row = row;
        int themeSignature = computeThemeSignature(chipVh.chipBar.getContext());
        if (chipVh.lastThemeSignature != themeSignature) {
            chipVh.lastThemeSignature = themeSignature;
            chipVh.chipBar.refreshThemeColors();
        }
        chipVh.chipBar.setChips(row.getChips(), row.getSelectedIndex());
    }

    private static int computeThemeSignature(Context ctx) {
        MainUIData uiData = MainUIData.instance(ctx);
        MainUIData.ColorScheme scheme = uiData.getColorScheme();
        ThemePaletteHelper.M3Palette palette = ThemePaletteHelper.getActivePalette(ctx);
        int sig = scheme != null ? scheme.hashCode() : 0;
        sig = 31 * sig + uiData.getAccentColor();
        sig = 31 * sig + System.identityHashCode(palette);
        sig = 31 * sig + (ViewUtil.isTvRedesignEnabled(ctx) ? 1 : 0);
        return sig;
    }

    @Override
    protected void onUnbindRowViewHolder(ViewHolder vh) {
        if (vh instanceof ChipViewHolder) {
            ((ChipViewHolder) vh).row = null;
        }
        super.onUnbindRowViewHolder(vh);
    }

    private static final class ChipViewHolder extends ViewHolder {
        final M3ChipBarView chipBar;
        ShelfChipRow row;
        int lastThemeSignature;

        ChipViewHolder(FrameLayout wrapper, M3ChipBarView chipBar) {
            super(wrapper);
            this.chipBar = chipBar;
            this.lastThemeSignature = computeThemeSignature(wrapper.getContext());
            this.chipBar.setOnChipSelectedListener((index, chipItem) -> {
                if (row != null) {
                    row.setSelectedIndex(index);
                    if (row.getListener() != null) {
                        row.getListener().onShelfChipClicked(chipItem.id);
                    }
                }
            });
        }
    }
}
