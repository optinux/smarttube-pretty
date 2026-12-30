package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.annotation.SuppressLint;
import android.content.Context;
import android.text.TextUtils;

import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.sharedutils.helpers.FileHelpers;
import com.liskovsoft.sharedutils.misc.WeakHashSet;
import com.liskovsoft.sharedutils.prefs.SharedPreferencesBase;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.service.SidebarService;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.AccountChangeListener;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class AppPrefs extends SharedPreferencesBase implements AccountChangeListener {
    private static final String TAG = AppPrefs.class.getSimpleName();
    private static final String PREFS_DIR = "app_prefs";
    @SuppressLint("StaticFieldLeak")
    private static AppPrefs sInstance;
    private static final String ANONYMOUS_PROFILE_NAME = "anonymous";
    private static final String MULTI_PROFILES = "multi_profiles";
    private static final String STATE_UPDATER_DATA = "state_updater_data";
    private static final String CHANNEL_GROUP_DATA = "channel_group_data";
    private static final String SIDEBAR_DATA = "sidebar_data";
    private static final String VIEW_MANAGER_DATA = "view_manager_data";
    private static final String WEB_PROXY_URI = "web_proxy_uri";
    private static final String WEB_PROXY_ENABLED = "web_proxy_enabled";
    private static final String LAST_PROFILE_NAME = "last_profile_name";
    private String mBootResolution;
    private final WeakHashSet<ProfileChangeListener> mListeners = new WeakHashSet<>();
    private static final Charset UTF_8 = Charset.forName("UTF-8");
    private final ExecutorService mWriteExecutor = Executors.newSingleThreadExecutor();
    private final ConcurrentHashMap<String, PendingWrite> mPendingData = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, CachedValue> mWrittenDataHashes = new ConcurrentHashMap<>();
    private volatile int mWriteEpoch;
    private volatile boolean mWritesSuspended;

    private static final class PendingWrite {
        final String data;

        PendingWrite(String data) {
            this.data = data;
        }
    }

    private static final class CachedValue {
        final boolean isNull;
        final int hash;
        final int length;

        CachedValue(String data) {
            if (data == null) {
                this.isNull = true;
                this.hash = 0;
                this.length = 0;
            } else {
                this.isNull = false;
                this.hash = data.hashCode();
                this.length = data.length();
            }
        }

        boolean matches(String data) {
            if (data == null) {
                return isNull;
            }
            return !isNull && hash == data.hashCode() && length == data.length();
        }
    }

    public interface ProfileChangeListener {
        void onProfileChanged();
    }

    private AppPrefs(Context context) {
        //super(context, R.xml.app_prefs); // IndexOutOfBoundsException on Google Streamer
        super(context);

        initProfiles();
    }

    private void initProfiles() {
        MediaServiceManager.instance().addAccountListener(this);
    }

    @Override
    public void onAccountChanged(Account account) {
        if (getContext() != null) {
            SidebarService.instance(getContext()).persistIfPending();
        }
        selectProfile(account);
        onProfileChanged();
    }

    public static AppPrefs instance(Context context) {
        if (sInstance == null) {
            sInstance = new AppPrefs(context);
        }

        return sInstance;
    }

    public boolean isMultiProfilesEnabled() {
        return getBoolean(MULTI_PROFILES, false);
    }

    public void enableMultiProfiles(boolean enabled) {
        if (isMultiProfilesEnabled() == enabled) {
            return;
        }

        putBoolean(MULTI_PROFILES, enabled);
        onProfileChanged();
        //selectAccount(enabled ? MediaServiceManager.instance().getSelectedAccount() : null);
    }

    public String getBootResolution() {
        return mBootResolution;
    }

    public void setBootResolution(String resolution) {
        mBootResolution = resolution;
    }

    public String getStateUpdaterData() {
        // Always use multiple profiles for the history
        return getDataAsync(getProfileKey(STATE_UPDATER_DATA, true));
    }

    public void setStateUpdaterData(String data) {
        // Always use multiple profiles for the history
        setDataAsync(getProfileKey(STATE_UPDATER_DATA, true), data);
    }

    public String getChannelGroupData() {
        // Always use multiple profiles
        return getDataAsync(getProfileKey(CHANNEL_GROUP_DATA,  true));
    }

    public void setChannelGroupData(String data) {
        // Always use multiple profiles
        setDataAsync(getProfileKey(CHANNEL_GROUP_DATA,  true), data);
    }

    public String getSidebarData() {
        // Always use multiple profiles
        return getDataAsync(getProfileKey(SIDEBAR_DATA,  true));
    }

    public void setSidebarData(String data) {
        // Always use multiple profiles
        setDataAsync(getProfileKey(SIDEBAR_DATA,  true), data);
    }

    public String getProfileData(String key) {
        return getDataAsync(getProfileKey(key, isMultiProfilesEnabled()));
    }

    public void setProfileData(String key, String data) {
        setDataAsync(getProfileKey(key, isMultiProfilesEnabled()), data);
    }

    private File getStorageFileLocal(String key) {
        if (key == null || getContext() == null) {
            return null;
        }

        return new File(FileHelpers.getFilesDir(getContext()), PREFS_DIR + "/" + key);
    }

    private String getDataAsync(String key) {
        if (key == null) {
            return null;
        }

        PendingWrite pending = mPendingData.get(key);
        if (pending != null) {
            return pending.data;
        }

        File source = getStorageFileLocal(key);
        String data = FileHelpers.getFileContents(source);

        // Migrate from SharedPreferences to plain files
        if (data == null) {
            data = getString(key, null);
            if (data != null) {
                putString(key, null);
                setDataAsync(key, data);
            }
        }

        return data;
    }

    private synchronized void setDataAsync(String key, String data) {
        if (key == null || mWritesSuspended) {
            return;
        }

        CachedValue written = mWrittenDataHashes.get(key);
        PendingWrite currentPending = mPendingData.get(key);
        if (currentPending == null && written != null && written.matches(data)) {
            return;
        }

        final PendingWrite pending = new PendingWrite(data);
        final int epoch = mWriteEpoch;
        mPendingData.put(key, pending);

        mWriteExecutor.execute(() -> {
            try {
                if (mWritesSuspended || epoch != mWriteEpoch || mPendingData.get(key) != pending) {
                    return; // Superseded or cancelled by restore/clear
                }
                File destination = getStorageFileLocal(key);
                if (destination != null && writeStringAtomically(data, destination)) {
                    if (!mWritesSuspended && epoch == mWriteEpoch) {
                        mWrittenDataHashes.put(key, new CachedValue(data));
                    }
                }
            } finally {
                mPendingData.remove(key, pending);
            }
        });
    }

    private static boolean writeStringAtomically(String data, File destination) {
        if (data == null) {
            if (destination.exists()) {
                return destination.delete() || !destination.exists();
            }
            return true;
        }

        File parent = destination.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            return false;
        }

        File tempFile = new File(destination.getPath() + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tempFile)) {
            fos.write(data.getBytes(UTF_8));
            fos.flush();
            fos.getFD().sync();
        } catch (IOException e) {
            //noinspection ResultOfMethodCallIgnored
            tempFile.delete();
            return false;
        }

        if (tempFile.renameTo(destination)) {
            return true;
        }
        // Fallback for filesystems that fail atomic rename over an existing file.
        if (destination.exists() && !destination.delete()) {
            //noinspection ResultOfMethodCallIgnored
            tempFile.delete();
            return false;
        }
        if (tempFile.renameTo(destination)) {
            return true;
        }
        //noinspection ResultOfMethodCallIgnored
        tempFile.delete();
        return false;
    }

    public synchronized void prepareForRestore() {
        mWritesSuspended = true;
        mWriteEpoch++;
        mPendingData.clear();
        mWrittenDataHashes.clear();
        flush();
    }

    public synchronized void resumeWrites() {
        mWritesSuspended = false;
    }

    @Override
    public synchronized void clear() {
        mWriteEpoch++;
        mPendingData.clear();
        mWrittenDataHashes.clear();
        super.clear();
        if (getContext() != null) {
            FileHelpers.delete(new File(FileHelpers.getFilesDir(getContext()), PREFS_DIR));
        }
    }

    public void flush() {
        try {
            mWriteExecutor.submit(() -> {}).get(5, TimeUnit.SECONDS);
        } catch (Exception ignored) {
            // Best-effort flush before backup or exit
        }
    }

    //public String getData(String key) {
    //    // Don't sync hash here. Hashes won't match.
    //    return getString(key, null);
    //}
    //
    //public void setData(String key, String data) {
    //    if (checkData(key, data)) {
    //        putString(key, data);
    //    }
    //}

    public String getWebProxyUri() {
        return getString(WEB_PROXY_URI, "");
    }

    public void setWebProxyUri(String uri) {
        putString(WEB_PROXY_URI, uri);
    }

    public boolean isWebProxyEnabled() {
        return getBoolean(WEB_PROXY_ENABLED, false);
    }

    public void setWebProxyEnabled(boolean enabled) {
        putBoolean(WEB_PROXY_ENABLED, enabled);
    }

    private String getProfileName() {
        return getString(LAST_PROFILE_NAME, null);
    }

    private void setProfileName(String profileName) {
        putString(LAST_PROFILE_NAME, profileName);
    }

    private void selectProfile(Account account) {
        String profileName = account != null && account.getName() != null ? account.getName().replace(" ", "_") : ANONYMOUS_PROFILE_NAME;

        setProfileName(profileName);
    }

    private void onProfileChanged() {
        mListeners.forEach(ProfileChangeListener::onProfileChanged);
    }

    public void addListener(ProfileChangeListener listener) {
        if (!mListeners.contains(listener)) {
            if (listener instanceof GeneralData) {
                mListeners.add(0, listener); // data classes should be called before regular listeners
            } else if (listener instanceof SidebarService) {
                mListeners.add(mListeners.isEmpty() ? 0 : 1, listener); // data classes should be called before regular listeners
            } else {
                mListeners.add(listener);
            }
        }
    }

    public void removeListener(ProfileChangeListener listener) {
        mListeners.remove(listener);
    }

    //private String getProfileKey(String key) {
    //    String profileName = getProfileName();
    //    if (!TextUtils.isEmpty(profileName)) {
    //        key = profileName + "_" + key;
    //    }
    //
    //    return key;
    //}

    private String getProfileKey(String key, boolean isMultiProfilesEnabled) {
        String profileName = getProfileName();
        if (!TextUtils.isEmpty(profileName) && isMultiProfilesEnabled) {
            key = profileName + "_" + key;
        }

        return key;
    }
    
    @Override
    protected String getPrefsDir() {
        return PREFS_DIR;
    }
}
