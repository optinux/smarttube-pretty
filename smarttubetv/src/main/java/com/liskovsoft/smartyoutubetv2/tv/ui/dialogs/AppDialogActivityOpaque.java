package com.liskovsoft.smartyoutubetv2.tv.ui.dialogs;

import android.graphics.drawable.ColorDrawable;

import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

// Android 8 fallback
public class AppDialogActivityOpaque extends AppDialogActivity {
    @Override
    protected void initTheme() {
        int settingsThemeResId = MainUIData.instance(this).getColorScheme().settingsThemeResId;
        if (settingsThemeResId > 0) {
            setTheme(settingsThemeResId);
        }
        // Preserve windowIsTranslucent=false on Android 8
        getTheme().applyStyle(R.style.App_Theme_Overlay_Opaque, true);
        ViewUtil.applyTvRedesignThemeOverlay(this, false);
        int surfaceColor = ViewUtil.getThemeColor(this, R.attr.m3Surface, R.color.m3_grey_surface);
        getWindow().setBackgroundDrawable(new ColorDrawable(surfaceColor));
    }
}
