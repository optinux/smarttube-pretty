package com.liskovsoft.smartyoutubetv2.tv.ui.channel;

import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.leanback.widget.RowPresenter.ViewHolder;

import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.ChannelPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.interfaces.VideoGroupPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.ChannelView;
import com.liskovsoft.smartyoutubetv2.common.misc.CrashRestorer;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.tv.presenter.ChannelHeaderPresenter;
import com.liskovsoft.smartyoutubetv2.tv.presenter.ChannelHeaderPresenter.ChannelHeaderCallback;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.video.MultipleRowsFragment;
import com.liskovsoft.smartyoutubetv2.tv.ui.mod.leanback.misc.ProgressBarManager;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;
import com.liskovsoft.googlecommon.common.helpers.YouTubeHelper;

public class ChannelFragment extends MultipleRowsFragment implements ChannelView {
    private static final String TAG = ChannelFragment.class.getSimpleName();
    private ChannelPresenter mChannelPresenter;
    private ProgressBarManager mProgressBarManager;
    private boolean mIsFragmentCreated;
    private boolean mHasChannelHeader;
    private boolean mInitialContentFocused;
    private CrashRestorer mCrashRestorer;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(null); // Real restore takes place in the presenter

        if (getContext() == null) {
            return;
        }

        mCrashRestorer = new CrashRestorer(getContext(), savedInstanceState);
        mIsFragmentCreated = true;
        mChannelPresenter = ChannelPresenter.instance(getContext());
        mChannelPresenter.setView(this);

        mProgressBarManager = new ProgressBarManager();
        MainUIData mainUIData = MainUIData.instance(getContext());
        mHasChannelHeader = mainUIData.isChannelSearchBarEnabled()
                && (ViewUtil.isTvRedesignEnabled(getContext()) || !mainUIData.isUserFriendlyUiEnabled());
        if (mHasChannelHeader) {
            addHeader(new ChannelHeaderCallback() {
                @Override
                public void onSearchSettingsClicked() {
                    mChannelPresenter.onSearchSettingsClicked();
                }

                @Override
                public boolean onSearchSubmit(String query) {
                    return mChannelPresenter.onSearchSubmit(query);
                }

                @Override
                public String getChannelTitle() {
                    if (mChannelPresenter.getChannel() == null) {
                        return Helpers.startsWith(mChannelPresenter.getChannelId(), "@") ? mChannelPresenter.getChannelId() : null;
                    }

                    String author = mChannelPresenter.getChannel().getAuthor();
                    String title = mChannelPresenter.getChannel().getTitle();
                    String subs = mChannelPresenter.getChannel().subscriberCount;

                    return Helpers.toString(YouTubeHelper.createInfo(Helpers.firstNonNull(author, title), subs));
                }

                @Override
                public String getChannelName() {
                    if (!ViewUtil.isTvRedesignEnabled(getContext())) {
                        return getChannelTitle();
                    }

                    if (mChannelPresenter.getChannel() == null) {
                        return Helpers.startsWith(mChannelPresenter.getChannelId(), "@") ? mChannelPresenter.getChannelId() : null;
                    }

                    String author = mChannelPresenter.getChannel().getAuthor();
                    String title = mChannelPresenter.getChannel().getTitle();
                    return Helpers.firstNonNull(author, title);
                }

                @Override
                public String getChannelMetadata() {
                    if (!ViewUtil.isTvRedesignEnabled(getContext()) || mChannelPresenter.getChannel() == null) {
                        return null;
                    }

                    return mChannelPresenter.getChannel().subscriberCount;
                }
            });
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);

        // Called when the activity is paused
        mCrashRestorer.persistHeaderIndex(outState, getPosition());
    }

    @Override
    public void onActivityCreated(@Nullable Bundle savedInstanceState) {
        super.onActivityCreated(savedInstanceState);

        if (getActivity() == null) {
            return;
        }

        // Don't move to onCreateView
        mProgressBarManager.setRootView((ViewGroup) getActivity().findViewById(android.R.id.content).getRootView());

        mChannelPresenter.onViewInitialized();
        
        // Restore state after crash
        mCrashRestorer.restoreHeader((idx, video) -> {
            setPosition(idx);
        });
        mCrashRestorer.restorePlayback();
    }

    @Override
    protected VideoGroupPresenter getMainPresenter() {
        return ChannelPresenter.instance(getContext());
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        mChannelPresenter.onViewDestroyed();
    }

    public void onFinish() {
        mChannelPresenter.onFinish();
    }

    @Override
    public void onResume() {
        super.onResume();

        if (!mIsFragmentCreated) {
            mChannelPresenter.onViewResumed();
        }

        mIsFragmentCreated = false;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (ViewUtil.isTvRedesignEnabled(getContext()) && getVerticalGridView() != null) {
            getVerticalGridView().setClipChildren(false);
            getVerticalGridView().setClipToPadding(false);
        }
    }

    @Override
    public void clear() {
        mInitialContentFocused = false;
        super.clear();
    }

    @Override
    public void update(VideoGroup group) {
        super.update(group);
        if (ViewUtil.isTvRedesignEnabled(getContext())) {
            refreshChannelHeaderText();
            focusInitialContentIfNeeded();
        }
    }

    private void refreshChannelHeaderText() {
        if (!mHasChannelHeader || getAdapter() == null || getAdapter().size() == 0) {
            return;
        }
        Object first = getAdapter().get(0);
        if (!(first instanceof ChannelHeaderCallback)) {
            return;
        }
        ViewHolder headerVh = getRowViewHolder(0);
        if (headerVh != null && headerVh.view != null) {
            ChannelHeaderCallback cb = (ChannelHeaderCallback) first;
            ChannelHeaderPresenter.bindHeaderText(headerVh.view, cb.getChannelName(), cb.getChannelMetadata());
        }
    }

    private void focusInitialContentIfNeeded() {
        if (mInitialContentFocused || getAdapter() == null) {
            return;
        }
        int firstContentRow = mHasChannelHeader ? 1 : 0;
        if (getAdapter().size() <= firstContentRow) {
            return;
        }
        mInitialContentFocused = true;
        setSelectedPosition(firstContentRow, false);
        if (getVerticalGridView() != null) {
            getVerticalGridView().post(() -> {
                if (!isAdded() || getVerticalGridView() == null) {
                    return;
                }
                View focused = getVerticalGridView().findFocus();
                ViewHolder headerVh = mHasChannelHeader ? getRowViewHolder(0) : null;
                boolean headerFocused = focused != null && headerVh != null && headerVh.view != null
                        && isDescendantOf(focused, headerVh.view);
                if (focused == null || headerFocused) {
                    setSelectedPosition(firstContentRow, false);
                    ViewHolder contentVh = getRowViewHolder(firstContentRow);
                    if (contentVh != null && contentVh.view != null) {
                        contentVh.view.requestFocus();
                    }
                }
            });
        }
    }

    private static boolean isDescendantOf(View child, View ancestor) {
        ViewParent parent = child.getParent();
        while (parent != null) {
            if (parent == ancestor) {
                return true;
            }
            parent = parent.getParent();
        }
        return false;
    }

    @Override
    public void showProgressBar(boolean show) {
        if (show) {
            mProgressBarManager.show();
        } else {
            mProgressBarManager.hide();
        }
    }
}
