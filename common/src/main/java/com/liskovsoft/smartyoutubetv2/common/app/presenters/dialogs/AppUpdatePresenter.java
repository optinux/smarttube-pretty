package com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

import androidx.appcompat.app.AlertDialog;

import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.errors.ErrorFragmentData;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.base.BasePresenter;
import com.liskovsoft.smartyoutubetv2.common.misc.MotherActivity;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.updater.UpdateChangelogFormatter;
import com.liskovsoft.smartyoutubetv2.common.updater.UpdateDialogHelper;
import com.liskovsoft.smartyoutubetv2.common.updater.UpdateDownloader;
import com.liskovsoft.smartyoutubetv2.common.updater.UpdateInstaller;
import com.liskovsoft.smartyoutubetv2.common.updater.UpdateManager;
import com.liskovsoft.smartyoutubetv2.common.updater.UpdateManifest;
import com.liskovsoft.smartyoutubetv2.common.updater.UpdatePrefs;
import com.liskovsoft.smartyoutubetv2.common.updater.UpdateVerifier;
import com.liskovsoft.smartyoutubetv2.common.utils.LoadingManager;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class AppUpdatePresenter extends BasePresenter<Void> implements MotherActivity.OnResult {
    private static final int REQUEST_CODE_INSTALL_PERMISSION = 4202;
    private static final long INSTALL_CONFIRM_TIMEOUT_MS = 8_000L;
    private static final int MAX_SIDEBAR_CHANGELOG_ITEMS = 3;
    private static final int MAX_SIDEBAR_CHARS_PER_LINE = 68;

    @SuppressLint("StaticFieldLeak")
    private static AppUpdatePresenter sInstance;

    private final UpdateManager mUpdateManager;
    private final Handler mMainHandler = new Handler(Looper.getMainLooper());

    private AlertDialog mCheckingDialog;
    private AlertDialog mActiveDialog;
    private UpdateDialogHelper.ProgressDialogController mProgressDialog;
    private UpdateDownloader.DownloadHandle mActiveDownload;
    private File mPendingApkFile;
    private UpdateManifest mPendingManifest;
    private boolean mPendingAlreadyDownloaded;
    private boolean mPendingRequiresUpgrade;
    private boolean mIsForceCheck;
    private boolean mForceCheckCancelled;
    private int mCheckToken;
    private int mDownloadToken;
    private final Runnable mInstallConfirmTimeoutRunnable = () -> {
        if (mProgressDialog != null && mProgressDialog.isShowing()
                && mPendingApkFile != null && mPendingManifest != null) {
            File retryApk = mPendingApkFile;
            UpdateManifest retryManifest = mPendingManifest;
            Context ctx = getContext();
            String detail = ctx != null ? ctx.getString(R.string.update_install_failed) : null;
            mProgressDialog.showError(
                    detail,
                    () -> retryInstallWithProgress(retryApk, retryManifest),
                    AppUpdatePresenter::unhold
            );
        } else if (mProgressDialog != null) {
            mProgressDialog.dismiss();
            mProgressDialog = null;
        }
    };

    public AppUpdatePresenter(Context context) {
        super(context);
        mUpdateManager = UpdateManager.instance(context);
        mUpdateManager.setInstallListener(new UpdateManager.InstallListener() {
            @Override
            public void onInstallConfirmationLaunched() {
                cancelInstallConfirmTimeout();
                dismissProgressDialog();
            }

            @Override
            public void onInstallSucceeded() {
                cancelInstallConfirmTimeout();
                dismissProgressDialog();
                Context ctx = getContext();
                if (ctx != null) {
                    BrowsePresenter.instance(ctx).unpinErrorItem(ctx.getString(R.string.update_found));
                }
                clearPendingInstallState();
                unhold();
            }

            @Override
            public void onInstallCancelled() {
                cancelInstallConfirmTimeout();
                dismissProgressDialog();
                Context ctx = getContext();
                if (mPendingRequiresUpgrade && mPendingManifest != null && ctx != null) {
                    MessageHelpers.showMessage(ctx, R.string.update_install_cancelled);
                    showUpdatePrompt(mPendingManifest, true, mPendingAlreadyDownloaded, false);
                    return;
                }
                clearPendingInstallState();
                if (ctx != null) {
                    MessageHelpers.showMessage(ctx, R.string.update_install_cancelled);
                }
                unhold();
            }

            @Override
            public void onInstallFailed(String message) {
                cancelInstallConfirmTimeout();
                Context ctx = getContext();
                String detail = message != null && !message.trim().isEmpty()
                        ? message
                        : (ctx != null ? ctx.getString(R.string.update_install_failed) : null);

                if (mProgressDialog != null && mProgressDialog.isShowing()
                        && mPendingApkFile != null && mPendingManifest != null) {
                    File retryApk = mPendingApkFile;
                    UpdateManifest retryManifest = mPendingManifest;
                    mProgressDialog.showError(
                            detail,
                            () -> retryInstallWithProgress(retryApk, retryManifest),
                            AppUpdatePresenter::unhold
                    );
                } else {
                    dismissProgressDialog();
                    clearPendingInstallState();
                    if (ctx != null && detail != null) {
                        MessageHelpers.showLongMessage(ctx, detail);
                    }
                    unhold();
                }
            }
        });
    }

    public static AppUpdatePresenter instance(Context context) {
        if (sInstance == null) {
            sInstance = new AppUpdatePresenter(context);
        }
        sInstance.setContext(context);
        return sInstance;
    }

    public static void unhold() {
        if (sInstance != null) {
            sInstance.mCheckToken++;
            sInstance.mDownloadToken++;
            sInstance.cancelInstallConfirmTimeout();
            if (sInstance.mActiveDownload != null) {
                sInstance.mActiveDownload.cancel();
                sInstance.mActiveDownload = null;
            }
            sInstance.dismissActiveDialog();
            sInstance.dismissCheckingDialog();
            sInstance.dismissProgressDialog();
            sInstance.mUpdateManager.setInstallListener(null);
            sInstance = null;
        }
    }

    public void start(boolean forceCheck) {
        if (getContext() == null) {
            return;
        }

        if (!mUpdateManager.isConfigured()) {
            if (forceCheck) {
                MessageHelpers.showMessage(getContext(), R.string.update_not_found);
            }
            onFinish();
            return;
        }

        mIsForceCheck = forceCheck;
        mForceCheckCancelled = false;
        final boolean isForce = forceCheck;
        final int checkToken = ++mCheckToken;

        if (isForce) {
            dismissActiveDialog();
            dismissCheckingDialog();
            Activity activity = resolveActivity();
            if (activity != null) {
                mCheckingDialog = UpdateDialogHelper.showCheckingDialog(activity, () -> {
                    mForceCheckCancelled = true;
                    unhold();
                });
            }
            if (mCheckingDialog == null) {
                LoadingManager.showLoading(getContext(), true);
            }
        }

        mUpdateManager.checkForUpdates(isForce, new UpdateManager.CheckCallback() {
            @Override
            public void onUpdateAvailable(UpdateManifest manifest, boolean requiresUpgrade, boolean alreadyDownloaded) {
                if (checkToken != mCheckToken) {
                    return;
                }
                Context ctx = getContext();
                if (ctx == null) {
                    return;
                }
                if (isForce) {
                    dismissCheckingDialog();
                    if (mForceCheckCancelled) {
                        return;
                    }
                    LoadingManager.showLoading(ctx, false);
                    showUpdatePrompt(manifest, requiresUpgrade, alreadyDownloaded, false);
                } else if (requiresUpgrade || GeneralData.instance(ctx).isOldUpdateNotificationsEnabled()) {
                    showUpdatePrompt(manifest, requiresUpgrade, alreadyDownloaded, true);
                } else {
                    pinUpdateSection(manifest, alreadyDownloaded);
                }
            }

            @Override
            public void onUpToDate() {
                if (checkToken != mCheckToken) {
                    return;
                }
                Context ctx = getContext();
                if (isForce && ctx != null) {
                    dismissCheckingDialog();
                    if (!mForceCheckCancelled) {
                        LoadingManager.showLoading(ctx, false);
                        String currentVersion = UpdateVerifier.getInstalledVersionName(ctx);
                        if (currentVersion != null && !currentVersion.trim().isEmpty()) {
                            MessageHelpers.showMessage(
                                    ctx,
                                    ctx.getString(R.string.update_up_to_date_version, currentVersion.trim())
                            );
                        } else {
                            MessageHelpers.showMessage(ctx, R.string.update_not_found);
                        }
                    }
                }
                onFinish();
            }

            @Override
            public void onError(Exception error) {
                if (checkToken != mCheckToken) {
                    return;
                }
                Context ctx = getContext();
                if (isForce && ctx != null) {
                    dismissCheckingDialog();
                    if (!mForceCheckCancelled) {
                        LoadingManager.showLoading(ctx, false);
                        String detail = error.getCause() != null ? error.getCause().getMessage() : error.getMessage();
                        Activity activity = resolveActivity();
                        if (activity != null) {
                            dismissActiveDialog();
                            mActiveDialog = UpdateDialogHelper.showCheckErrorDialog(
                                    activity,
                                    detail,
                                    () -> AppUpdatePresenter.instance(ctx).start(true),
                                    AppUpdatePresenter::unhold
                            );
                            return;
                        }
                        MessageHelpers.showMessage(
                                ctx,
                                String.format("%s: %s", ctx.getString(R.string.update_error), detail)
                        );
                    }
                }
                onFinish();
            }
        });
    }

    private void openPinnedUpdatePrompt(UpdateManifest manifest, boolean alreadyDownloaded) {
        mIsForceCheck = true;
        mForceCheckCancelled = false;
        showUpdatePrompt(manifest, false, alreadyDownloaded, true);
    }

    private void showUpdatePrompt(
            UpdateManifest manifest,
            boolean requiresUpgrade,
            boolean alreadyDownloaded,
            boolean allowSkip) {
        Context ctx = getContext();
        if (ctx == null) {
            return;
        }
        if (!mIsForceCheck && (getViewManager().isPlayerInForeground() || !Utils.isAppInForegroundFixed())) {
            return;
        }

        mPendingRequiresUpgrade = requiresUpgrade;
        Activity activity = resolveActivity();
        if (activity != null) {
            dismissActiveDialog();
            mActiveDialog = UpdateDialogHelper.showUpdateAvailableDialog(
                    activity,
                    manifest,
                    requiresUpgrade,
                    alreadyDownloaded,
                    allowSkip,
                    () -> beginUpdateFlow(manifest, alreadyDownloaded),
                    () -> skipVersion(manifest),
                    AppUpdatePresenter::unhold
            );
            return;
        }

        // Fallback to Leanback dialog when no foreground Activity reference is available.
        final boolean[] installChosen = {false};
        AppDialogPresenter dialogPresenter = AppDialogPresenter.instance(ctx);
        dialogPresenter.appendSingleButton(UiOptionItem.from(
                ctx.getString(alreadyDownloaded ? R.string.update_install_now : R.string.update_now),
                optionItem -> {
                    installChosen[0] = true;
                    dialogPresenter.closeDialog();
                    beginUpdateFlow(manifest, alreadyDownloaded);
                },
                false
        ));
        List<String> changelogLines = UpdateChangelogFormatter.formatForDisplay(
                manifest.getChangelog(),
                20,
                160,
                ctx.getString(R.string.update_changelog_fallback)
        );
        if (!changelogLines.isEmpty()) {
            List<OptionItem> changelogOptions = new ArrayList<>();
            for (String line : changelogLines) {
                changelogOptions.add(UiOptionItem.from(line));
            }
            dialogPresenter.appendStringsCategory(ctx.getString(R.string.update_whats_new), changelogOptions);
        }
        dialogPresenter.showDialog(
                String.format("%s %s", ctx.getString(R.string.app_name), manifest.getVersionName()),
                () -> {
                    if (requiresUpgrade && !installChosen[0]) {
                        mMainHandler.post(() -> showUpdatePrompt(manifest, true, alreadyDownloaded, false));
                    } else if (!installChosen[0]) {
                        unhold();
                    }
                }
        );
    }

    private void skipVersion(UpdateManifest manifest) {
        Context ctx = getContext();
        if (ctx != null && manifest != null) {
            UpdatePrefs.instance(ctx).setSkippedVersionCode(manifest.getVersionCode());
            BrowsePresenter.instance(ctx).unpinErrorItem(ctx.getString(R.string.update_found));
            MessageHelpers.showMessage(ctx, ctx.getString(R.string.update_version_skipped, manifest.getVersionName()));
        }
        unhold();
    }

    private void pinUpdateSection(UpdateManifest manifest, boolean alreadyDownloaded) {
        Context ctx = getContext();
        if (ctx == null) {
            return;
        }

        final String summaryMessage = buildSidebarUpdateSummary(ctx, manifest, alreadyDownloaded);

        BrowsePresenter.instance(ctx).pinItem(
                ctx.getString(R.string.update_found),
                R.drawable.action_info,
                new ErrorFragmentData() {
                    @Override
                    public void onAction() {
                        Context actionCtx = getContext() != null ? getContext() : ctx;
                        AppUpdatePresenter.instance(actionCtx).openPinnedUpdatePrompt(manifest, alreadyDownloaded);
                    }

                    @Override
                    public String getMessage() {
                        return summaryMessage;
                    }

                    @Override
                    public String getActionText() {
                        Context actionCtx = getContext() != null ? getContext() : ctx;
                        return actionCtx.getString(R.string.update_review_and_install);
                    }
                }
        );
    }

    private static String buildSidebarUpdateSummary(Context ctx, UpdateManifest manifest, boolean alreadyDownloaded) {
        StringBuilder builder = new StringBuilder();
        builder.append(ctx.getString(R.string.update_available_title_version, manifest.getVersionName())).append("\n");

        String current = UpdateVerifier.getInstalledVersionName(ctx);
        if (current != null && !current.trim().isEmpty() && !current.trim().equals(manifest.getVersionName())) {
            builder.append(current.trim()).append(" → ").append(manifest.getVersionName());
        } else {
            builder.append("v").append(manifest.getVersionName());
        }
        if (alreadyDownloaded) {
            builder.append("  •  ").append(ctx.getString(R.string.update_ready_to_install));
        } else if (manifest.getSizeBytes() > 0) {
            builder.append("  •  ").append(UpdateChangelogFormatter.formatBytes(manifest.getSizeBytes()));
        }

        List<String> cleaned = UpdateChangelogFormatter.filterMeaningful(manifest.getChangelog());
        if (!cleaned.isEmpty()) {
            builder.append("\n\n");
            int count = Math.min(cleaned.size(), MAX_SIDEBAR_CHANGELOG_ITEMS);
            for (int i = 0; i < count; i++) {
                builder.append("• ")
                        .append(UpdateChangelogFormatter.truncateLine(cleaned.get(i), MAX_SIDEBAR_CHARS_PER_LINE))
                        .append("\n");
            }
            if (cleaned.size() > MAX_SIDEBAR_CHANGELOG_ITEMS) {
                builder.append(ctx.getString(R.string.update_more_changes, cleaned.size() - MAX_SIDEBAR_CHANGELOG_ITEMS));
            }
        } else if (!manifest.getChangelog().isEmpty()) {
            builder.append("\n\n• ").append(ctx.getString(R.string.update_changelog_fallback));
        }

        return builder.toString().trim();
    }

    private void beginUpdateFlow(UpdateManifest manifest, boolean alreadyDownloaded) {
        Context ctx = getContext();
        if (ctx == null) {
            return;
        }

        // Check "Install unknown apps" before downloading tens of megabytes.
        if (!UpdateInstaller.canRequestPackageInstalls(ctx)) {
            mPendingManifest = manifest;
            mPendingApkFile = null;
            mPendingAlreadyDownloaded = alreadyDownloaded;
            showInstallPermissionFlow(false);
            return;
        }

        startDownloadAndInstall(manifest, alreadyDownloaded);
    }

    private void startDownloadAndInstall(UpdateManifest manifest, boolean alreadyDownloaded) {
        if (mActiveDownload != null) {
            mActiveDownload.cancel();
            mActiveDownload = null;
        }
        final int downloadToken = ++mDownloadToken;
        dismissActiveDialog();
        dismissProgressDialog();
        Activity activity = resolveActivity();
        mProgressDialog = activity != null
                ? UpdateDialogHelper.showDownloadProgressDialog(activity, manifest, alreadyDownloaded, () -> {
                    if (mActiveDownload != null) {
                        mActiveDownload.cancel();
                    }
                })
                : null;

        if (mProgressDialog == null && getContext() != null) {
            MessageHelpers.showMessage(
                    getContext(),
                    alreadyDownloaded ? R.string.update_verifying : R.string.update_downloading
            );
        }

        mActiveDownload = mUpdateManager.downloadAndVerify(manifest, new UpdateManager.DownloadCallback() {
            @Override
            public void onProgress(long downloadedBytes, long totalBytes, int percent) {
                if (downloadToken != mDownloadToken) {
                    return;
                }
                if (mProgressDialog != null) {
                    mProgressDialog.updateProgress(downloadedBytes, totalBytes, percent);
                }
            }

            @Override
            public void onVerifying() {
                if (downloadToken != mDownloadToken) {
                    return;
                }
                if (mProgressDialog != null) {
                    mProgressDialog.showVerifying();
                }
            }

            @Override
            public void onReadyToInstall(File apkFile, UpdateManifest verifiedManifest) {
                if (downloadToken != mDownloadToken) {
                    return;
                }
                mActiveDownload = null;
                Context ctx = getContext();
                if (ctx != null && !verifiedManifest.getChangelog().isEmpty()) {
                    List<String> cleaned = UpdateChangelogFormatter.formatForDisplay(
                            verifiedManifest.getChangelog(), 30, 0, null);
                    if (!cleaned.isEmpty()) {
                        GeneralData.instance(ctx).setChangelog(cleaned);
                    }
                }

                if (ctx == null) {
                    dismissProgressDialog();
                    return;
                }

                if (!UpdateInstaller.canRequestPackageInstalls(ctx)) {
                    dismissProgressDialog();
                    mPendingApkFile = apkFile;
                    mPendingManifest = verifiedManifest;
                    mPendingAlreadyDownloaded = true;
                    showInstallPermissionFlow(false);
                    return;
                }

                mPendingApkFile = apkFile;
                mPendingManifest = verifiedManifest;
                mPendingAlreadyDownloaded = true;
                if (mProgressDialog != null) {
                    mProgressDialog.showPreparingInstall();
                }
                launchInstall(apkFile, verifiedManifest);
            }

            @Override
            public void onCancelled() {
                if (downloadToken != mDownloadToken) {
                    return;
                }
                mActiveDownload = null;
                dismissProgressDialog();
                Context ctx = getContext();
                if (ctx != null) {
                    MessageHelpers.showMessage(ctx, R.string.update_cancelled);
                }
                if (mPendingRequiresUpgrade) {
                    showUpdatePrompt(manifest, true, alreadyDownloaded, false);
                    return;
                }
                clearPendingInstallState();
                unhold();
            }

            @Override
            public void onError(Exception error) {
                if (downloadToken != mDownloadToken) {
                    return;
                }
                mActiveDownload = null;
                Context ctx = getContext();
                if (ctx == null) {
                    return;
                }
                String msg = error.getMessage() != null ? error.getMessage() : ctx.getString(R.string.update_error);
                if (mProgressDialog != null && mProgressDialog.isShowing()) {
                    mProgressDialog.showError(
                            msg,
                            () -> startDownloadAndInstall(manifest, false),
                            AppUpdatePresenter::unhold
                    );
                } else {
                    MessageHelpers.showLongMessage(ctx, msg);
                }
            }
        });
    }

    private void showInstallPermissionFlow(boolean wasDenied) {
        Context context = getContext();
        if (context == null) {
            return;
        }

        Activity activity = resolveActivity();
        if (activity instanceof MotherActivity) {
            MotherActivity motherActivity = (MotherActivity) activity;
            dismissActiveDialog();
            mActiveDialog = UpdateDialogHelper.showInstallPermissionDialog(
                    motherActivity,
                    wasDenied,
                    () -> {
                        motherActivity.addOnResult(this);
                        Intent settingsIntent = UpdateInstaller.createManageUnknownAppSourcesIntent(motherActivity);
                        motherActivity.startActivityForResult(settingsIntent, REQUEST_CODE_INSTALL_PERMISSION);
                    },
                    AppUpdatePresenter::unhold
            );
            return;
        }

        // Fallback if no MotherActivity is active.
        Intent settingsIntent = UpdateInstaller.createManageUnknownAppSourcesIntent(context);
        settingsIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(settingsIntent);
        MessageHelpers.showLongMessage(
                context,
                wasDenied ? R.string.update_install_permission_retry_desc : R.string.update_install_permission_desc
        );
    }

    private void retryInstallWithProgress(File apkFile, UpdateManifest manifest) {
        dismissProgressDialog();
        Activity activity = resolveActivity();
        if (activity != null) {
            mProgressDialog = UpdateDialogHelper.showDownloadProgressDialog(activity, manifest, true, null);
            if (mProgressDialog != null) {
                mProgressDialog.showPreparingInstall();
            }
        }
        launchInstall(apkFile, manifest);
    }

    private void launchInstall(File apkFile, UpdateManifest manifest) {
        cancelInstallConfirmTimeout();
        mUpdateManager.installApk(apkFile, manifest.getVersionCode(), new UpdateManager.InstallStartCallback() {
            @Override
            public void onPackageInstallerCommitted() {
                // Keep Step 3 visible briefly until UpdateInstallReceiver opens the confirmation dialog.
                mMainHandler.postDelayed(mInstallConfirmTimeoutRunnable, INSTALL_CONFIRM_TIMEOUT_MS);
            }

            @Override
            public void onFallbackInstallerLaunched() {
                dismissProgressDialog();
            }

            @Override
            public void onError(Exception error) {
                cancelInstallConfirmTimeout();
                Context ctx = getContext();
                String detail = ctx != null
                        ? String.format("%s: %s", ctx.getString(R.string.update_install_failed), error.getMessage())
                        : error.getMessage();
                if (mProgressDialog != null && mProgressDialog.isShowing()) {
                    mProgressDialog.showError(
                            detail,
                            () -> retryInstallWithProgress(apkFile, manifest),
                            AppUpdatePresenter::unhold
                    );
                } else if (ctx != null && detail != null) {
                    MessageHelpers.showLongMessage(ctx, detail);
                }
            }
        });
    }

    @Override
    public void onResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQUEST_CODE_INSTALL_PERMISSION) {
            return;
        }
        Context context = getContext();
        if (context == null || (mPendingApkFile == null && mPendingManifest == null)) {
            return;
        }
        if (UpdateInstaller.canRequestPackageInstalls(context)) {
            if (mPendingApkFile != null && mPendingApkFile.isFile() && mPendingManifest != null) {
                retryInstallWithProgress(mPendingApkFile, mPendingManifest);
            } else if (mPendingManifest != null) {
                startDownloadAndInstall(mPendingManifest, mPendingAlreadyDownloaded);
            }
        } else {
            showInstallPermissionFlow(true);
        }
    }

    private void clearPendingInstallState() {
        mPendingApkFile = null;
        mPendingManifest = null;
        mPendingAlreadyDownloaded = false;
        mPendingRequiresUpgrade = false;
    }

    private void cancelInstallConfirmTimeout() {
        mMainHandler.removeCallbacks(mInstallConfirmTimeoutRunnable);
    }

    private void dismissActiveDialog() {
        if (mActiveDialog != null) {
            if (mActiveDialog.isShowing()) {
                try {
                    mActiveDialog.dismiss();
                } catch (IllegalArgumentException ignored) {
                    // Activity may already be torn down.
                }
            }
            mActiveDialog = null;
        }
    }

    private void dismissCheckingDialog() {
        if (mCheckingDialog != null) {
            if (mCheckingDialog.isShowing()) {
                try {
                    mCheckingDialog.dismiss();
                } catch (IllegalArgumentException ignored) {
                    // Activity may already be torn down.
                }
            }
            mCheckingDialog = null;
        }
    }

    private void dismissProgressDialog() {
        if (mProgressDialog != null) {
            mProgressDialog.dismiss();
            mProgressDialog = null;
        }
    }

    private Activity resolveActivity() {
        Context ctx = getContext();
        if (ctx instanceof Activity && Utils.checkActivity((Activity) ctx)) {
            return (Activity) ctx;
        }
        MotherActivity current = MotherActivity.getCurrentActivity();
        if (current != null && Utils.checkActivity(current)) {
            return current;
        }
        return null;
    }
}
