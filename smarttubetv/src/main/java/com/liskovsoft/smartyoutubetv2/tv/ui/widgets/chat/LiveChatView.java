package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.chat;

import android.content.Context;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import androidx.annotation.Nullable;
import androidx.core.view.MarginLayoutParamsCompat;
import com.bumptech.glide.Glide;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.ChatReceiver;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerTweaksData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;
import com.stfalcon.chatkit.messages.MessagesListAdapter;

public class LiveChatView extends com.stfalcon.chatkit.messages.MessagesList {
    private static final String SENDER_ID = LiveChatView.class.getSimpleName();
    private ChatReceiver mChatReceiver;
    private MessagesListAdapter<ChatItemMessage> mAdapter;

    public LiveChatView(Context context) {
        super(context);
    }

    public LiveChatView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    public LiveChatView(Context context, @Nullable AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
    }

    @Override
    public void requestLayout() {
        super.requestLayout();
        setFocusable(false);
    }

    public void setChatReceiver(ChatReceiver chatReceiver) {
        if (mChatReceiver != null) {
            mChatReceiver.setCallback(null);
            mChatReceiver = null;
        }

        if (mAdapter != null) {
            mAdapter.clear();
        }

        mChatReceiver = chatReceiver;

        if (mChatReceiver == null) {
            setVisibility(View.GONE);
            return;
        }

        alignChat();

        setVisibility(View.VISIBLE);

        if (mAdapter == null) {
            ViewUtil.applyM3MessagesListStyle(this, true);
            mAdapter = new MessagesListAdapter<>(SENDER_ID, (imageView, url, payload) ->
                    Glide.with(getContext())
                            .load(url)
                            .apply(ViewUtil.glideOptions())
                            .circleCrop() // resize image
                            .into(imageView));
            mAdapter.setMaxItemsCount(20);
            setAdapter(mAdapter);
        }

        mChatReceiver.setCallback(chatItem -> mAdapter.addToStart(ChatItemMessage.from(chatItem), true));
    }

    @Override
    protected void onDetachedFromWindow() {
        if (mChatReceiver != null) {
            mChatReceiver.setCallback(null);
            mChatReceiver = null;
        }
        super.onDetachedFromWindow();
    }

    private void alignChat() {
        if (!(getParent() instanceof ViewGroup)) {
            return;
        }
        ViewGroup parent = (ViewGroup) getParent();
        if (!(parent.getLayoutParams() instanceof FrameLayout.LayoutParams)) {
            return;
        }

        Context context = getContext();
        boolean isLeft = PlayerTweaksData.instance(context).isChatPlacedLeft();
        boolean tvRedesign = ViewUtil.isTvRedesignEnabled(context);
        int safeHorizontal = tvRedesign
                ? getResources().getDimensionPixelSize(R.dimen.tv_safe_margin_horizontal_min)
                : 0;
        int safeVertical = tvRedesign
                ? getResources().getDimensionPixelSize(R.dimen.tv_safe_margin_vertical)
                : 0;

        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) parent.getLayoutParams();
        lp.gravity = isLeft ? Gravity.START : Gravity.END;
        MarginLayoutParamsCompat.setMarginStart(lp, isLeft ? safeHorizontal : 0);
        MarginLayoutParamsCompat.setMarginEnd(lp, isLeft ? 0 : safeHorizontal);

        PlayerData playerData = PlayerData.instance(context);
        boolean hasTopRightOverlay = playerData.isGlobalClockEnabled() || playerData.isGlobalEndingTimeEnabled();
        int topOffset = 0;
        if (!isLeft && hasTopRightOverlay) {
            View root = parent.getRootView();
            View overlayWrapper = root != null ? root.findViewById(R.id.player_overlay_wrapper) : null;
            int overlayHeight = overlayWrapper != null ? overlayWrapper.getHeight() : 0;
            if (overlayHeight <= 0) {
                int lines = (playerData.isGlobalClockEnabled() ? 1 : 0)
                        + (playerData.isGlobalEndingTimeEnabled() ? 1 : 0);
                overlayHeight = Math.round((lines * 28 + 16) * getResources().getDisplayMetrics().density);
            }
            topOffset = safeVertical + overlayHeight;
        }
        lp.topMargin = topOffset;
        parent.setLayoutParams(lp);
    }
}
