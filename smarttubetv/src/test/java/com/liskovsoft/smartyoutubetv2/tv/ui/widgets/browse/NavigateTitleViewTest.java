package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.browse;

import android.app.Activity;
import android.app.Application;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import androidx.leanback.widget.SearchOrbView;

import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.smartyoutubetv2.tv.R;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;

import java.lang.reflect.Field;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class NavigateTitleViewTest {
    private ActivityController<Activity> mActivityController;
    private Activity mActivity;

    @Before
    public void setUp() throws Exception {
        resetSingleton(MainUIData.class, "sInstance");
        resetSingleton(GeneralData.class, "sInstance");
        resetSingleton(AppPrefs.class, "sInstance");

        mActivityController = Robolectric.buildActivity(Activity.class);
        mActivity = mActivityController.get();
        mActivity.setTheme(R.style.App_Theme_Leanback_Browse);
        mActivityController.create().start().resume().visible();
    }

    @After
    public void tearDown() throws Exception {
        Utils.sHandler.removeCallbacksAndMessages(null);
        if (mActivityController != null) {
            mActivityController.pause().stop().destroy();
        }
        resetSingleton(MainUIData.class, "sInstance");
        resetSingleton(GeneralData.class, "sInstance");
        resetSingleton(AppPrefs.class, "sInstance");
    }

    @Test
    public void focusSearchSkipsDisabledLanguageOrbInDefaultLtrBar() {
        NavigateTitleView titleView = inflateTitleView(false);
        View accountOrb = titleView.findViewById(R.id.account_orb);
        View languageOrb = titleView.findViewById(R.id.language_orb);
        View exitPip = titleView.findViewById(R.id.exit_pip);

        setInteractiveState(titleView.findViewById(R.id.title_orb), true, View.VISIBLE);
        setInteractiveState(accountOrb, true, View.VISIBLE);
        setInteractiveState(languageOrb, false, View.GONE);
        setInteractiveState(exitPip, true, View.VISIBLE);

        assertSame(exitPip, titleView.focusSearch(accountOrb, View.FOCUS_RIGHT));
        assertSame(accountOrb, titleView.focusSearch(exitPip, View.FOCUS_LEFT));
    }

    @Test
    public void focusSearchSkipsMultipleDisabledIntermediateOrbs() {
        NavigateTitleView titleView = inflateTitleView(false);
        View titleOrb = titleView.findViewById(R.id.title_orb);
        View accountOrb = titleView.findViewById(R.id.account_orb);
        View languageOrb = titleView.findViewById(R.id.language_orb);
        View exitPip = titleView.findViewById(R.id.exit_pip);

        setInteractiveState(titleOrb, true, View.VISIBLE);
        setInteractiveState(accountOrb, false, View.GONE);
        setInteractiveState(languageOrb, false, View.GONE);
        setInteractiveState(exitPip, true, View.VISIBLE);

        assertSame(exitPip, titleView.focusSearch(titleOrb, View.FOCUS_RIGHT));
        assertSame(titleOrb, titleView.focusSearch(exitPip, View.FOCUS_LEFT));
    }

    @Test
    public void focusSearchDoesNotReturnInactivePipButton() {
        NavigateTitleView titleView = inflateTitleView(false);
        View accountOrb = titleView.findViewById(R.id.account_orb);
        View languageOrb = titleView.findViewById(R.id.language_orb);
        View exitPip = titleView.findViewById(R.id.exit_pip);

        setInteractiveState(titleView.findViewById(R.id.title_orb), true, View.VISIBLE);
        setInteractiveState(accountOrb, true, View.VISIBLE);
        setInteractiveState(languageOrb, false, View.GONE);
        setInteractiveState(exitPip, false, View.GONE);

        assertNotSame(exitPip, titleView.focusSearch(accountOrb, View.FOCUS_RIGHT));
    }

    @Test
    public void focusSearchSkipsDisabledLanguageOrbInRtlBar() {
        NavigateTitleView titleView = inflateTitleView(true);
        View accountOrb = titleView.findViewById(R.id.account_orb);
        View languageOrb = titleView.findViewById(R.id.language_orb);
        View exitPip = titleView.findViewById(R.id.exit_pip);

        setInteractiveState(titleView.findViewById(R.id.title_orb), true, View.VISIBLE);
        setInteractiveState(accountOrb, true, View.VISIBLE);
        setInteractiveState(languageOrb, false, View.GONE);
        setInteractiveState(exitPip, true, View.VISIBLE);

        assertSame(exitPip, titleView.focusSearch(accountOrb, View.FOCUS_LEFT));
        assertSame(accountOrb, titleView.focusSearch(exitPip, View.FOCUS_RIGHT));
    }

    @Test
    public void pipTitleMatchesTopBarOrbSizingInTvRedesignMode() {
        MainUIData.instance(mActivity).setTvRedesignEnabled(true);
        NavigateTitleView titleView = inflateTitleView(false);
        titleView.setSettingsMode(false, false);

        SearchOrbView exitPip = titleView.findViewById(R.id.exit_pip);
        TextView pipTitle = titleView.findViewById(R.id.pip_title);
        int expectedHeightPx = Math.round(48f * mActivity.getResources().getDisplayMetrics().density);
        float expectedRadius = mActivity.getResources().getDimension(R.dimen.m3_pill_corner_radius);

        assertEquals(expectedHeightPx, exitPip.getLayoutParams().height);
        assertEquals(expectedHeightPx, pipTitle.getLayoutParams().height);
        assertEquals(expectedHeightPx, pipTitle.getMinHeight());
        assertEquals(expectedHeightPx, pipTitle.getMinWidth());
        assertEquals(Gravity.CENTER_VERTICAL | Gravity.START, pipTitle.getGravity());
        assertFalse(pipTitle.isFocusable());
        assertFalse(pipTitle.isClickable());
        assertTrue(pipTitle.getBackground() instanceof GradientDrawable);
        assertEquals(expectedRadius, ((GradientDrawable) pipTitle.getBackground()).getCornerRadius(), 0.01f);
    }

    @Test
    public void pipTitleMatchesClassicOrbSizingWhenTvRedesignDisabled() {
        MainUIData.instance(mActivity).setTvRedesignEnabled(false);
        NavigateTitleView titleView = inflateTitleView(false);
        titleView.setSettingsMode(false, false);

        TextView pipTitle = titleView.findViewById(R.id.pip_title);
        int expectedHeightPx = mActivity.getResources().getDimensionPixelSize(R.dimen.lb_search_orb_size);
        float expectedRadius = mActivity.getResources().getDimension(R.dimen.m3_pill_corner_radius);

        assertEquals(expectedHeightPx, pipTitle.getLayoutParams().height);
        assertEquals(expectedHeightPx, pipTitle.getMinHeight());
        assertEquals(expectedHeightPx, pipTitle.getMinWidth());
        assertEquals(Gravity.CENTER_VERTICAL | Gravity.START, pipTitle.getGravity());
        assertFalse(pipTitle.isFocusable());
        assertFalse(pipTitle.isClickable());
        assertTrue(pipTitle.getBackground() instanceof GradientDrawable);
        assertEquals(expectedRadius, ((GradientDrawable) pipTitle.getBackground()).getCornerRadius(), 0.01f);
    }

    private NavigateTitleView inflateTitleView(boolean rtlChain) {
        NavigateTitleView titleView = (NavigateTitleView) LayoutInflater.from(mActivity)
                .inflate(R.layout.lb_browse_title, null, false);
        if (rtlChain) {
            View titleOrb = titleView.findViewById(R.id.title_orb);
            View accountOrb = titleView.findViewById(R.id.account_orb);
            View languageOrb = titleView.findViewById(R.id.language_orb);
            View exitPip = titleView.findViewById(R.id.exit_pip);

            titleOrb.setNextFocusLeftId(R.id.account_orb);
            titleOrb.setNextFocusRightId(View.NO_ID);
            accountOrb.setNextFocusRightId(R.id.title_orb);
            accountOrb.setNextFocusLeftId(R.id.language_orb);
            languageOrb.setNextFocusRightId(R.id.account_orb);
            languageOrb.setNextFocusLeftId(R.id.exit_pip);
            exitPip.setNextFocusRightId(R.id.language_orb);
            exitPip.setNextFocusLeftId(View.NO_ID);
        }
        mActivity.setContentView(titleView);
        return titleView;
    }

    private static void setInteractiveState(View view, boolean interactive, int visibility) {
        view.setVisibility(visibility);
        view.setFocusable(interactive);
        view.setFocusableInTouchMode(interactive);
        view.setClickable(interactive);
        view.setEnabled(interactive);
    }

    private static void resetSingleton(Class<?> type, String fieldName) throws Exception {
        Field field = type.getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(null, null);
    }
}
