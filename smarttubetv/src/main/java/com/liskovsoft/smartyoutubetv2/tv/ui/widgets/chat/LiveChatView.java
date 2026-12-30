package com.liskovsoft.smartyoutubetv2.tv.ui.widgets.chat;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import androidx.annotation.Nullable;
import androidx.core.view.MarginLayoutParamsCompat;
import com.bumptech.glide.Glide;
import com.liskovsoft.mediaserviceinterfaces.data.ChatItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.ChatReceiver;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerTweaksData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;
import com.stfalcon.chatkit.messages.MessagesListAdapter;

import java.util.ArrayList;
import java.util.List;

public class LiveChatView extends com.stfalcon.chatkit.messages.MessagesList {
    private static final String SENDER_ID = LiveChatView.class.getSimpleName();
    private static final long BATCH_FLUSH_MS = 150L;
    private ChatReceiver mChatReceiver;
    private MessagesListAdapter<ChatItemMessage> mAdapter;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final List<ChatItem> mPendingItems = new ArrayList<>();
    private final Runnable mFlushPendingRunnable = this::flushPendingItems;
    private int mAvatarSizePx;

    public LiveChatView(Context context) {
        super(context);
        init();
    }

    public LiveChatView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public LiveChatView(Context context, @Nullable AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
        init();
    }

    private void init() {
        setFocusable(false);
        setItemAnimator(null);
        mAvatarSizePx = Math.max(1, Math.round(36f * getResources().getDisplayMetrics().density));
    }

    public void setChatReceiver(ChatReceiver chatReceiver) {
        mHandler.removeCallbacks(mFlushPendingRunnable);
        mPendingItems.clear();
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
                    Glide.with(imageView)
                            .load(url)
                            .apply(ViewUtil.glideStaticOptions())
                            .override(mAvatarSizePx, mAvatarSizePx)
                            .circleCrop() // resize image
                            .into(imageView));
            mAdapter.setMaxItemsCount(20);
            setAdapter(mAdapter);
        }

        mChatReceiver.setCallback(this::enqueueChatItem);
    }

    private void enqueueChatItem(ChatItem chatItem) {
        if (chatItem == null) {
            return;
        }
        mPendingItems.add(chatItem);
        if (mPendingItems.size() == 1) {
            mHandler.postDelayed(mFlushPendingRunnable, BATCH_FLUSH_MS);
        }
    }

    private void flushPendingItems() {
        if (mAdapter == null || mPendingItems.isEmpty()) {
            mPendingItems.clear();
            return;
        }
        List<ChatItemMessage> batch = new ArrayList<>(mPendingItems.size());
        for (int i = 0; i < mPendingItems.size(); i++) {
            batch.add(ChatItemMessage.from(mPendingItems.get(i)));
        }
        mAdapter.addBatchToStart(batch, true);
        mPendingItems.clear();
    }

    @Override
    protected void onDetachedFromWindow() {
        mHandler.removeCallbacks(mFlushPendingRunnable);
        mPendingItems.clear();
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
