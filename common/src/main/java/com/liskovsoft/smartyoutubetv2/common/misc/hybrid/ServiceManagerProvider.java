package com.liskovsoft.smartyoutubetv2.common.misc.hybrid;

import com.liskovsoft.mediaserviceinterfaces.ServiceManager;
import com.liskovsoft.smartyoutubetv2.rustcore.RustCoreBridge;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;

/**
 * Feature-flagged entry point returning {@link HybridServiceManager} when Rust media extensions
 * are enabled and available, or falling back directly to {@link YouTubeServiceManager}.
 */
public final class ServiceManagerProvider {
    private static volatile boolean sRustMediaExtensionsEnabled = RustCoreBridge.isEnabled();
    private static volatile boolean sRustDashManifestEnabled = RustCoreBridge.isEnabled();
    private static volatile boolean sRustPersistenceEnabled = RustCoreBridge.isEnabled();
    private static volatile boolean sRustChannelFilterEnabled = RustCoreBridge.isEnabled();

    private ServiceManagerProvider() {
    }

    public static boolean isRustMediaExtensionsEnabled() {
        return sRustMediaExtensionsEnabled;
    }

    public static void setRustMediaExtensionsEnabled(boolean enabled) {
        sRustMediaExtensionsEnabled = enabled;
    }

    public static boolean isRustDashManifestEnabled() {
        return sRustDashManifestEnabled;
    }

    public static void setRustDashManifestEnabled(boolean enabled) {
        sRustDashManifestEnabled = enabled;
    }

    public static boolean isRustPersistenceEnabled() {
        return sRustPersistenceEnabled;
    }

    public static void setRustPersistenceEnabled(boolean enabled) {
        sRustPersistenceEnabled = enabled;
    }

    public static boolean isRustChannelFilterEnabled() {
        return sRustChannelFilterEnabled;
    }

    public static void setRustChannelFilterEnabled(boolean enabled) {
        sRustChannelFilterEnabled = enabled;
    }

    public static ServiceManager instance() {
        if (sRustMediaExtensionsEnabled && RustCoreBridge.isAvailable()) {
            return HybridServiceManager.instance();
        }
        return YouTubeServiceManager.instance();
    }
}
