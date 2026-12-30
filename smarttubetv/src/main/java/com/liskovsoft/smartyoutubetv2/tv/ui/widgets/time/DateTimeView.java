package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.time;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Build;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.View;
import android.widget.TextView;
import androidx.annotation.NonNull;

import com.liskovsoft.sharedutils.helpers.DateHelper;
import com.liskovsoft.smartyoutubetv2.common.misc.TickleManager;
import com.liskovsoft.smartyoutubetv2.common.misc.TickleManager.TickleListener;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

/**
 * Note, same view is used inside player and in as global time view
 */
@SuppressLint("AppCompatCustomView")
public class DateTimeView extends TextView implements TickleListener {
    private TickleManager mTickleManager;
    private boolean mIsDateEnabled = true;
    private boolean mIsTimeEnabled = true;
    private boolean mAttached;
    private boolean mRegistered;

    public DateTimeView(Context context) {
        super(context);
        init();
    }

    public DateTimeView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public DateTimeView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        if (Build.VERSION.SDK_INT >= 21 && ViewUtil.isTvRedesignEnabled(getContext())) {
            setFontFeatureSettings("tnum");
        }
        mTickleManager = TickleManager.instance();
    }

    private void updateListener() {
        boolean shouldListen = mAttached && getWindowVisibility() == VISIBLE && isShown();
        if (shouldListen && !mRegistered) {
            mRegistered = true;
            mTickleManager.addListener(this);
        } else if (!shouldListen && mRegistered) {
            mRegistered = false;
            mTickleManager.removeListener(this);
        }
    }

    @Override
    public void setVisibility(int visibility) {
        super.setVisibility(visibility);
        updateListener();
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (mTickleManager != null) {
            updateListener();
        }
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (mTickleManager != null) {
            updateListener();
        }
    }

    @Override
    public void onTickle() {
        if (isShown()) {
            String time;

            if (mIsDateEnabled && !mIsTimeEnabled) {
                time = DateHelper.getCurrentDateShort();
            } else if (!mIsDateEnabled && mIsTimeEnabled) {
                time = DateHelper.getCurrentTimeShort();
            } else {
                time = DateHelper.getCurrentDateTimeShort();
            }

            if (!TextUtils.equals(getText(), time)) {
                setText(time);
            }
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        mAttached = true;
        updateListener();
    }

    @Override
    protected void onDetachedFromWindow() {
        mAttached = false;
        updateListener();
        super.onDetachedFromWindow();
    }

    /**
     * Note, same view is used inside player and in as global time view
     */
    public void showDate(boolean show) {
        mIsDateEnabled = show;
    }

    public void showTime(boolean show) {
        mIsTimeEnabled = show;
    }
}
