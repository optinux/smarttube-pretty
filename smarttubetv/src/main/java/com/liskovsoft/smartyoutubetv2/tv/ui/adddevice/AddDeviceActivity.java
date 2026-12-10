package com.liskovsoft.smartyoutubetv2.tv.ui.adddevice;

import android.os.Bundle;
import androidx.leanback.app.GuidedStepSupportFragment;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.tv.ui.common.LeanbackActivity;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

public class AddDeviceActivity extends LeanbackActivity {
    @Override
    protected void initTheme() {
        int guidedThemeResId = MainUIData.instance(this).getColorScheme().guidedStepThemeResId;
        if (guidedThemeResId > 0) {
            setTheme(guidedThemeResId);
        }
        ViewUtil.applyTvRedesignThemeOverlay(this, false);
        applyDynamicWindowBackground();
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (null == savedInstanceState) {
            GuidedStepSupportFragment.addAsRoot(this, new AddDeviceFragment(), android.R.id.content);
        }
    }
}
