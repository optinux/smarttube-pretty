package com.liskovsoft.smartyoutubetv2.tv.ui.dialogs;

import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

// Android 8 fallback
public class AppDialogActivityOpaque extends AppDialogActivity {
    @Override
    protected void initTheme() {
        // Preserve App.Theme.Leanback.Preferences.Opaque (windowIsTranslucent=false) on Android 8
        ViewUtil.applyTvRedesignThemeOverlay(this, false);
    }
}
