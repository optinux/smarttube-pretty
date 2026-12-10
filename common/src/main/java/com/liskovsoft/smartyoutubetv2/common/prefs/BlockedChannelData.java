package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.annotation.SuppressLint;
import android.content.Context;
import android.util.Pair;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.ProfileChangeListener;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.TreeSet;

public class BlockedChannelData implements ProfileChangeListener {
    private static final String BLOCKED_CHANNEL_DATA = "blocked_channel_data";
    @SuppressLint("StaticFieldLeak")
    private static BlockedChannelData sInstance;
    private final AppPrefs mPrefs;
    private final TreeSet<Channel> mChannels =
            new TreeSet<>((channel1, channel2) -> Helpers.compareToIgnoreCase(channel1.channelName, channel2.channelName));
    private volatile Set<String> mChannelIds = Collections.emptySet();
    private volatile Set<String> mChannelNamesLower = Collections.emptySet();
    private final Runnable mPersistStateInt = this::persistStateInt;
    private final List<BlockedChannelListener> mListeners = new ArrayList<>();

    private static class Channel {
        public String channelId;
        public String channelName;

        public Channel(String channelId, String channelName) {
            this.channelId = channelId;
            this.channelName = channelName;
        }

        public static Channel fromString(String specs) {
            String[] split = Helpers.splitObj(specs);

            if (split == null || split.length != 2) {
                return null;
            }

            return new Channel(Helpers.parseStr(split[0]), Helpers.parseStr(split[1]));
        }

        @Override
        public boolean equals(@Nullable Object obj) {
            if (obj instanceof Channel) {
                Channel channel = (Channel) obj;

                if (channelName != null && channel.channelName != null) {
                    // The possible combinations:
                    // <author_name1> and <author_name2>
                    // <author_name1>, <author_name2>
                    // <author_name1> and more...
                    //return channelName.contains(channel.channelName) || channel.channelName.contains(channelName);
                    return Helpers.equals(channelName, channel.channelName);
                }

                if (channelId != null && channel.channelId != null) {
                    return Helpers.equals(channelId, channel.channelId);
                }
            }

            return super.equals(obj);
        }

        @NonNull
        @Override
        public String toString() {
            return Helpers.mergeObj(channelId, channelName);
        }
    }

    public interface BlockedChannelListener {
        void onChanged();
    }

    private BlockedChannelData(Context context) {
        mPrefs = AppPrefs.instance(context);
        mPrefs.addListener(this);
        restoreState();
    }

    public static BlockedChannelData instance(Context context) {
        if (sInstance == null) {
            sInstance = new BlockedChannelData(context.getApplicationContext());
        }

        return sInstance;
    }

    /**
     * Add a channel to the block list
     */
    public synchronized void addChannel(String channelId, String channelName) {
        if (Helpers.allNulls(channelId, channelName)) {
            return;
        }

        Channel channel = new Channel(channelId, channelName);
        mChannels.remove(channel);
        mChannels.add(channel);
        rebuildIndex();

        persistState();
        notifyListeners();
    }

    /**
     * Remove a channel from the list
     */
    public synchronized void removeChannel(String channelId, String channelName) {
        if (Helpers.allNulls(channelId, channelName) || mChannels.isEmpty()) {
            return;
        }

        if (channelName != null) {
            mChannels.remove(new Channel(channelId, channelName));
        }
        if (channelId != null) {
            Helpers.removeIf(mChannels, item -> item != null && Helpers.equals(item.channelId, channelId));
        }
        rebuildIndex();

        persistState();
        notifyListeners();
    }

    /**
     * Check if a channel is blocked
     */
    public boolean containsChannel(String channelId, String channelName) {
        if (channelId == null && channelName == null) {
            return false;
        }

        Set<String> ids = mChannelIds;
        if (channelId != null && !ids.isEmpty() && ids.contains(channelId)) {
            return true;
        }

        Set<String> names = mChannelNamesLower;
        return channelName != null && !names.isEmpty() && names.contains(channelName.toLowerCase(Locale.ROOT));
    }

    /**
     * Get all blocked channels with their names
     *
     * @return List of channelId -> channel name
     */
    public List<Pair<String, String>> getChannelIdsWithNames() {
        List<Pair<String, String>> result = new ArrayList<>();

        for (Channel item : mChannels) {
            result.add(new Pair<>(item.channelId, item.channelName));
        }

        return result;
    }

    /**
     * Get the count of blacklisted channels
     *
     * @return Number of blacklisted channels
     */
    public int getChannelCount() {
        return mChannels.size();
    }

    public boolean isEmpty() {
        return mChannels.isEmpty();
    }

    /**
     * Clear all blacklisted channels
     */
    public synchronized void clear() {
        mChannels.clear();
        mChannelIds = Collections.emptySet();
        mChannelNamesLower = Collections.emptySet();
        persistState();
    }

    private synchronized void restoreState() {
        String data = mPrefs.getProfileData(BLOCKED_CHANNEL_DATA);

        String[] split = Helpers.splitData(data);

        mChannels.clear();
        mChannels.addAll(Helpers.parseList(split, 0, Channel::fromString));
        // null

        restoreOldData(split);
        rebuildIndex();
    }

    private void rebuildIndex() {
        if (mChannels.isEmpty()) {
            mChannelIds = Collections.emptySet();
            mChannelNamesLower = Collections.emptySet();
            return;
        }

        Set<String> ids = new HashSet<>(mChannels.size());
        Set<String> names = new HashSet<>(mChannels.size());
        for (Channel item : mChannels) {
            if (item != null) {
                if (item.channelId != null) {
                    ids.add(item.channelId);
                }
                if (item.channelName != null) {
                    names.add(item.channelName.toLowerCase(Locale.ROOT));
                }
            }
        }
        mChannelIds = ids;
        mChannelNamesLower = names;
    }

    private void restoreOldData(String[] split) {
        Map<String, String> channelIdsWithNames = Helpers.parseMap(split, 1, Helpers::parseStr, Helpers::parseStr);

        if (!channelIdsWithNames.isEmpty()) {
            for (Entry<String, String> entry : channelIdsWithNames.entrySet()) {
                Channel channel = new Channel(entry.getKey(), entry.getValue());
                if (!mChannels.contains(channel)) {
                    mChannels.add(channel);
                }
            }
        }
    }

    public void persistNow() {
        Utils.post(mPersistStateInt);
    }

    private void persistState() {
        Utils.postDelayed(mPersistStateInt, 10_000);
    }

    private void persistStateInt() {
        // Convert Set to List for persistence
        mPrefs.setProfileData(BLOCKED_CHANNEL_DATA, Helpers.mergeData(
                mChannels, null));
    }

    public void addListener(BlockedChannelListener listener) {
        if (!mListeners.contains(listener)) {
            mListeners.add(listener);
        }
    }

    public void removeListener(BlockedChannelListener listener) {
        mListeners.remove(listener);
    }

    private void notifyListeners() {
        for (BlockedChannelListener listener : mListeners) {
            listener.onChanged();
        }
    }

    @Override
    public void onProfileChanged() {
        restoreState();
    }
}