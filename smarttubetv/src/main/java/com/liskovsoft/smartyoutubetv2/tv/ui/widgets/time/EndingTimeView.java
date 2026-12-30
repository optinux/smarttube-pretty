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
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.misc.TickleManager;
import com.liskovsoft.smartyoutubetv2.common.misc.TickleManager.TickleListener;
import com.liskovsoft.smartyoutubetv2.common.prefs.common.DataChangeBase.OnDataChange;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

@SuppressLint("AppCompatCustomView")
public class EndingTimeView extends TextView implements TickleListener, OnDataChange {
    private TickleManager mTickleManager;
    private PlayerData mPlayerData;
    private boolean mAttached;
    private boolean mRegistered;

    public EndingTimeView(Context context) {
        super(context);
        init();
    }

    public EndingTimeView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public EndingTimeView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        if (Build.VERSION.SDK_INT >= 21 && ViewUtil.isTvRedesignEnabled(getContext())) {
            setFontFeatureSettings("tnum");
        }
        mTickleManager = TickleManager.instance();
        mPlayerData = PlayerData.instance(getContext());
    }

    private void updateListener() {
        boolean shouldListen = mAttached && getWindowVisibility() == VISIBLE && isShown();
        if (shouldListen && !mRegistered) {
            mRegistered = true;
            mTickleManager.addListener(this);
            mPlayerData.setOnChange(this);
        } else if (!shouldListen && mRegistered) {
            mRegistered = false;
            mTickleManager.removeListener(this);
            mPlayerData.removeOnChange(this);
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
        if (mTickleManager != null && mPlayerData != null) {
            updateListener();
        }
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (mTickleManager != null && mPlayerData != null) {
            updateListener();
        }
    }

    @Override
    public void onDataChange() {
        update();
    }

    @Override
    public void onTickle() {
        update();
    }

    public void update() {
        if (isShown()) {
            String endingTime = getEndingTime();
            CharSequence newText = !TextUtils.isEmpty(endingTime) ? String.format("%s %s", Helpers.HOURGLASS, endingTime) : null;
            if (!TextUtils.equals(getText(), newText)) {
                setText(newText);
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

    private String getEndingTime() {
        PlaybackView playbackView = PlaybackPresenter.instance(getContext()).getView();

        long remainingTimeMs = 0;

        if (playbackView != null && playbackView.getVideo() != null && !playbackView.getVideo().isLive) {
            remainingTimeMs = playbackView.getDurationMs() - playbackView.getPositionMs();
            remainingTimeMs = applySpeedCorrection(remainingTimeMs);
        }

        if (remainingTimeMs == 0) {
            return null;
        }

        return DateHelper.toShortTime(System.currentTimeMillis() + remainingTimeMs);
    }

    private long applySpeedCorrection(long timeMs) {
        timeMs = (long) (timeMs / mPlayerData.getSpeed());

        return timeMs >= 0 ? timeMs : 0;
    }
}
