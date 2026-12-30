package com.liskovsoft.smartyoutubetv2.common.misc.hybrid;

import com.liskovsoft.mediaserviceinterfaces.ChannelGroupService;
import com.liskovsoft.mediaserviceinterfaces.CommentsService;
import com.liskovsoft.mediaserviceinterfaces.ContentService;
import com.liskovsoft.mediaserviceinterfaces.LiveChatService;
import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.mediaserviceinterfaces.NotificationsService;
import com.liskovsoft.mediaserviceinterfaces.RemoteControlService;
import com.liskovsoft.mediaserviceinterfaces.ServiceManager;
import com.liskovsoft.mediaserviceinterfaces.SignInService;
import com.liskovsoft.smartyoutubetv2.rustcore.RustCoreBridge;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;

/**
 * Decorator around {@link ServiceManager} that routes SponsorBlock, DeArrow, and RYD calls
 * through {@link HybridMediaItemService} while keeping {@code MediaServiceCore} untouched.
 */
public final class HybridServiceManager implements ServiceManager {
    private static volatile HybridServiceManager sInstance;
    private final ServiceManager mDelegate;
    private final HybridMediaItemService mMediaItemService;

    HybridServiceManager(ServiceManager delegate) {
        mDelegate = delegate;
        mMediaItemService = new HybridMediaItemService(delegate.getMediaItemService());
    }

    public static HybridServiceManager instance() {
        if (sInstance == null) {
            synchronized (HybridServiceManager.class) {
                if (sInstance == null) {
                    sInstance = new HybridServiceManager(YouTubeServiceManager.instance());
                }
            }
        }
        return sInstance;
    }

    @Override
    public SignInService getSignInService() {
        return mDelegate.getSignInService();
    }

    @Override
    public RemoteControlService getRemoteControlService() {
        return mDelegate.getRemoteControlService();
    }

    @Override
    public ContentService getContentService() {
        return mDelegate.getContentService();
    }

    @Override
    public MediaItemService getMediaItemService() {
        return mMediaItemService;
    }

    @Override
    public LiveChatService getLiveChatService() {
        return mDelegate.getLiveChatService();
    }

    @Override
    public CommentsService getCommentsService() {
        return mDelegate.getCommentsService();
    }

    @Override
    public NotificationsService getNotificationsService() {
        return mDelegate.getNotificationsService();
    }

    @Override
    public ChannelGroupService getChannelGroupService() {
        return mDelegate.getChannelGroupService();
    }

    @Override
    public void invalidateCache() {
        RustCoreBridge.clearMediaExtensionsCache();
        mDelegate.invalidateCache();
    }

    @Override
    public void invalidateFormatCache() {
        mDelegate.invalidateFormatCache();
    }

    @Override
    public void warmUpCacheIfNeeded() {
        mDelegate.warmUpCacheIfNeeded();
    }

    @Override
    public void switchNextClient() {
        mDelegate.switchNextClient();
    }

    @Override
    public void switchNextClientNow() {
        mDelegate.switchNextClientNow();
    }

    @Override
    public void switchNextSubsFormat() {
        mDelegate.switchNextSubsFormat();
    }

    @Override
    public void reloadPlayerResponse(String videoId, String reloadPlaybackToken) {
        mDelegate.reloadPlayerResponse(videoId, reloadPlaybackToken);
    }

    @Override
    public void allowRestrictedVideos(boolean allow) {
        mDelegate.allowRestrictedVideos(allow);
    }
}
