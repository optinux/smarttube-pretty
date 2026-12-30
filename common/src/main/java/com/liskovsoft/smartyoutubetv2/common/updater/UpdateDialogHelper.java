package com.liskovsoft.smartyoutubetv2.common.updater;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.utils.ThemePaletteHelper;

import java.util.List;
import java.util.Locale;

/**
 * TV-friendly Material 3 styled dialogs for checking updates, update prompts with bounded
 * scrollable release notes, stepped download/verify/install progress, and install permission.
 */
public final class UpdateDialogHelper {
    private static final int MAX_DIALOG_WIDTH_DP = 580;
    private static final int COMPACT_DIALOG_WIDTH_DP = 520;
    private static final int MAX_MODAL_CHANGELOG_ITEMS = 20;
    private static final int MAX_MODAL_CHARS_PER_LINE = 160;
    private static final long SPEED_SAMPLE_MIN_MS = 400L;

    public static final class ProgressDialogController {
        private static final int STEP_DOWNLOAD = 1;
        private static final int STEP_VERIFY = 2;
        private static final int STEP_INSTALL = 3;

        private final Context mContext;
        private final AlertDialog mDialog;
        private final TextView mTitleView;
        private final TextView mStepDownload;
        private final TextView mStepVerify;
        private final TextView mStepInstall;
        private final TextView mStatusView;
        private final ProgressBar mProgressBar;
        private final TextView mDetailView;
        private final View mActionsRow;
        private final Button mSecondaryBtn;
        private final Button mPrimaryBtn;

        private int mCurrentStep = STEP_DOWNLOAD;
        private boolean mActionHandled;
        private long mLastSpeedSampleMs;
        private long mLastSpeedSampleBytes;
        private double mSmoothedBytesPerSec;

        private ProgressDialogController(
                Context context,
                AlertDialog dialog,
                TextView titleView,
                TextView stepDownload,
                TextView stepVerify,
                TextView stepInstall,
                TextView statusView,
                ProgressBar progressBar,
                TextView detailView,
                View actionsRow,
                Button secondaryBtn,
                Button primaryBtn) {
            mContext = context;
            mDialog = dialog;
            mTitleView = titleView;
            mStepDownload = stepDownload;
            mStepVerify = stepVerify;
            mStepInstall = stepInstall;
            mStatusView = statusView;
            mProgressBar = progressBar;
            mDetailView = detailView;
            mActionsRow = actionsRow;
            mSecondaryBtn = secondaryBtn;
            mPrimaryBtn = primaryBtn;
        }

        public boolean isShowing() {
            return mDialog != null && mDialog.isShowing();
        }

        public void updateProgress(long downloadedBytes, long totalBytes, int percent) {
            if (!isShowing() || mCurrentStep > STEP_DOWNLOAD) {
                return;
            }
            applyStepState(STEP_DOWNLOAD);
            mProgressBar.setVisibility(View.VISIBLE);
            mDetailView.setVisibility(View.VISIBLE);
            mStatusView.setText(R.string.update_downloading);

            long now = SystemClock.elapsedRealtime();
            if (mLastSpeedSampleMs == 0L) {
                mLastSpeedSampleMs = now;
                mLastSpeedSampleBytes = downloadedBytes;
            } else {
                long elapsedMs = now - mLastSpeedSampleMs;
                if (elapsedMs >= SPEED_SAMPLE_MIN_MS && downloadedBytes >= mLastSpeedSampleBytes) {
                    double instant = ((downloadedBytes - mLastSpeedSampleBytes) * 1000.0) / elapsedMs;
                    mSmoothedBytesPerSec = mSmoothedBytesPerSec <= 0.0
                            ? instant
                            : (mSmoothedBytesPerSec * 0.65) + (instant * 0.35);
                    mLastSpeedSampleMs = now;
                    mLastSpeedSampleBytes = downloadedBytes;
                }
            }

            String speedText = UpdateChangelogFormatter.formatSpeed(mSmoothedBytesPerSec);
            if (totalBytes > 0 && percent >= 0) {
                mProgressBar.setIndeterminate(false);
                mProgressBar.setProgress(percent);
                String base = String.format(
                        Locale.US,
                        "%d%%  •  %s / %s",
                        percent,
                        UpdateChangelogFormatter.formatBytes(downloadedBytes),
                        UpdateChangelogFormatter.formatBytes(totalBytes)
                );
                mDetailView.setText(speedText.isEmpty() ? base : base + "  •  " + speedText);
            } else {
                mProgressBar.setIndeterminate(true);
                String base = UpdateChangelogFormatter.formatBytes(downloadedBytes);
                mDetailView.setText(speedText.isEmpty() ? base : base + "  •  " + speedText);
            }
        }

        public void showVerifying() {
            if (!isShowing()) {
                return;
            }
            mCurrentStep = STEP_VERIFY;
            applyStepState(STEP_VERIFY);
            mDialog.setCancelable(false);
            mActionsRow.setVisibility(View.GONE);
            mProgressBar.setVisibility(View.VISIBLE);
            mProgressBar.setIndeterminate(true);
            mStatusView.setText(R.string.update_verifying);
            mDetailView.setVisibility(View.VISIBLE);
            mDetailView.setText(R.string.update_verifying_detail);
        }

        public void showPreparingInstall() {
            if (!isShowing()) {
                return;
            }
            mCurrentStep = STEP_INSTALL;
            applyStepState(STEP_INSTALL);
            mDialog.setCancelable(false);
            mActionsRow.setVisibility(View.GONE);
            mProgressBar.setVisibility(View.VISIBLE);
            mProgressBar.setIndeterminate(true);
            mStatusView.setText(R.string.update_preparing_install);
            mDetailView.setVisibility(View.VISIBLE);
            mDetailView.setText(R.string.update_preparing_install_detail);
        }

        public void showError(String errorMessage, Runnable onRetry, Runnable onClose) {
            if (!isShowing()) {
                return;
            }
            mActionHandled = false;
            mTitleView.setText(R.string.update_error);
            mStatusView.setText(errorMessage != null && !errorMessage.trim().isEmpty()
                    ? errorMessage
                    : mContext.getString(R.string.update_error));
            mProgressBar.setVisibility(View.GONE);
            mProgressBar.setIndeterminate(false);
            mDetailView.setVisibility(View.GONE);

            mDialog.setCancelable(true);
            mDialog.setOnCancelListener(d -> {
                if (!mActionHandled) {
                    mActionHandled = true;
                    if (onClose != null) {
                        onClose.run();
                    }
                }
            });

            mActionsRow.setVisibility(View.VISIBLE);
            mSecondaryBtn.setVisibility(View.VISIBLE);
            mSecondaryBtn.setText(R.string.update_close);
            mSecondaryBtn.setOnClickListener(v -> {
                if (!mActionHandled) {
                    mActionHandled = true;
                    dismiss();
                    if (onClose != null) {
                        onClose.run();
                    }
                }
            });

            mPrimaryBtn.setVisibility(View.VISIBLE);
            mPrimaryBtn.setText(R.string.update_retry);
            mPrimaryBtn.setOnClickListener(v -> {
                if (!mActionHandled) {
                    mActionHandled = true;
                    dismiss();
                    if (onRetry != null) {
                        onRetry.run();
                    }
                }
            });
            mPrimaryBtn.requestFocus();
        }

        public void dismiss() {
            if (mDialog != null && mDialog.isShowing()) {
                try {
                    mDialog.dismiss();
                } catch (IllegalArgumentException ignored) {
                    // Activity may already be torn down.
                }
            }
        }

        private void applyStepState(int activeStep) {
            styleStepPill(mContext, mStepDownload, R.string.update_step_download, activeStep > STEP_DOWNLOAD, activeStep == STEP_DOWNLOAD);
            styleStepPill(mContext, mStepVerify, R.string.update_step_verify, activeStep > STEP_VERIFY, activeStep == STEP_VERIFY);
            styleStepPill(mContext, mStepInstall, R.string.update_step_install, false, activeStep == STEP_INSTALL);
        }
    }

    private UpdateDialogHelper() {}

    public static AlertDialog showCheckingDialog(Activity activity, Runnable onCancel) {
        if (!isActivityUsable(activity)) {
            return null;
        }

        View view = LayoutInflater.from(activity).inflate(R.layout.update_progress_dialog, null, false);
        TextView titleView = view.findViewById(R.id.update_progress_title);
        TextView subtitleView = view.findViewById(R.id.update_progress_subtitle);
        View stepsRow = view.findViewById(R.id.update_steps_row);
        TextView statusView = view.findViewById(R.id.update_progress_status);
        ProgressBar progressBar = view.findViewById(R.id.update_progress_bar);
        TextView detailView = view.findViewById(R.id.update_progress_detail);
        Button secondaryBtn = view.findViewById(R.id.update_progress_btn_secondary);
        Button primaryBtn = view.findViewById(R.id.update_progress_btn_primary);

        titleView.setText(R.string.update_checking);
        subtitleView.setVisibility(View.GONE);
        stepsRow.setVisibility(View.GONE);
        statusView.setVisibility(View.GONE);
        detailView.setVisibility(View.GONE);
        primaryBtn.setVisibility(View.GONE);

        applyPaletteToText(activity, titleView, false);
        applyProgressBarTint(activity, progressBar);
        progressBar.setIndeterminate(true);

        ThemePaletteHelper.styleDialogButton(activity, secondaryBtn, false);
        secondaryBtn.setText(android.R.string.cancel);

        final boolean[] cancelled = {false};
        AlertDialog dialog = new AlertDialog.Builder(activity, R.style.AppDialog)
                .setView(view)
                .setCancelable(true)
                .create();

        dialog.setOnCancelListener(d -> {
            if (!cancelled[0]) {
                cancelled[0] = true;
                if (onCancel != null) {
                    onCancel.run();
                }
            }
        });

        secondaryBtn.setOnClickListener(v -> {
            if (!cancelled[0]) {
                cancelled[0] = true;
                safeDismiss(dialog);
                if (onCancel != null) {
                    onCancel.run();
                }
            }
        });

        dialog.show();
        ThemePaletteHelper.applyDialogWindowSurface(activity, dialog);
        applyTvDialogBounds(activity, dialog, COMPACT_DIALOG_WIDTH_DP);
        secondaryBtn.requestFocus();
        return dialog;
    }

    public static AlertDialog showUpdateAvailableDialog(
            Activity activity,
            UpdateManifest manifest,
            boolean requiresUpgrade,
            boolean alreadyDownloaded,
            boolean allowSkip,
            Runnable onInstall,
            Runnable onSkip,
            Runnable onLater) {
        if (!isActivityUsable(activity)) {
            return null;
        }

        View view = LayoutInflater.from(activity).inflate(R.layout.update_available_dialog, null, false);
        TextView titleView = view.findViewById(R.id.update_dialog_title);
        TextView versionBadge = view.findViewById(R.id.update_dialog_version_badge);
        TextView sizeBadge = view.findViewById(R.id.update_dialog_size_badge);
        TextView requiredBanner = view.findViewById(R.id.update_dialog_required_banner);
        View changelogCard = view.findViewById(R.id.update_changelog_card);
        TextView changelogLabel = view.findViewById(R.id.update_changelog_label);
        TextView scrollHint = view.findViewById(R.id.update_changelog_scroll_hint);
        MaxHeightScrollView scrollView = view.findViewById(R.id.update_changelog_scroll);
        TextView changelogBody = view.findViewById(R.id.update_changelog_body);
        Button skipBtn = view.findViewById(R.id.update_btn_skip);
        View btnSpacer = view.findViewById(R.id.update_btn_spacer);
        Button laterBtn = view.findViewById(R.id.update_btn_later);
        Button installBtn = view.findViewById(R.id.update_btn_install);

        ThemePaletteHelper.M3Palette palette = ThemePaletteHelper.getActivePalette(activity);
        int onSurface = resolveOnSurface(activity, palette);
        int onSurfaceVariant = resolveOnSurfaceVariant(activity, palette);
        int primaryContainer = resolvePrimaryContainer(activity, palette);
        int onPrimaryContainer = resolveOnPrimaryContainer(activity, palette);
        int surfaceContainer = resolveSurfaceContainer(activity, palette);
        int surfaceContainerHighest = resolveSurfaceContainerHighest(activity, palette);
        int outlineVariant = resolveOutlineVariant(activity, palette);
        int outline = resolveOutline(activity, palette);
        float density = activity.getResources().getDisplayMetrics().density;

        titleView.setText(requiresUpgrade ? R.string.update_required_title : R.string.update_available_title);
        titleView.setTextColor(onSurface);

        // Version delta pill: "33.02 → 33.07" (or "v33.07" when current version is unavailable/identical).
        versionBadge.setText(formatVersionTransition(activity, manifest.getVersionName()));
        versionBadge.setTextColor(onPrimaryContainer);
        versionBadge.setBackground(createRoundedRect(primaryContainer, 0, Color.TRANSPARENT, 999f * density));

        // Download size or cached ready status pill.
        if (alreadyDownloaded) {
            sizeBadge.setVisibility(View.VISIBLE);
            sizeBadge.setText(R.string.update_ready_to_install);
            sizeBadge.setTextColor(onPrimaryContainer);
            sizeBadge.setBackground(createRoundedRect(primaryContainer, 0, Color.TRANSPARENT, 999f * density));
        } else if (manifest.getSizeBytes() > 0) {
            sizeBadge.setVisibility(View.VISIBLE);
            sizeBadge.setText(UpdateChangelogFormatter.formatBytes(manifest.getSizeBytes()));
            sizeBadge.setTextColor(onSurfaceVariant);
            sizeBadge.setBackground(createRoundedRect(surfaceContainerHighest, 0, Color.TRANSPARENT, 999f * density));
        } else {
            sizeBadge.setVisibility(View.GONE);
        }

        if (requiresUpgrade) {
            int errorContainer = palette != null ? palette.errorContainer : 0xFF93000A;
            int onErrorContainer = palette != null ? palette.onErrorContainer : 0xFFFFDAD6;
            requiredBanner.setVisibility(View.VISIBLE);
            requiredBanner.setTextColor(onErrorContainer);
            requiredBanner.setBackground(createRoundedRect(errorContainer, 0, Color.TRANSPARENT, 12f * density));
        } else {
            requiredBanner.setVisibility(View.GONE);
        }

        // Bounded scrollable release notes card.
        List<String> formattedChanges = UpdateChangelogFormatter.formatForDisplay(
                manifest.getChangelog(),
                MAX_MODAL_CHANGELOG_ITEMS,
                MAX_MODAL_CHARS_PER_LINE,
                activity.getString(R.string.update_changelog_fallback)
        );
        if (!formattedChanges.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < formattedChanges.size(); i++) {
                if (i > 0) {
                    sb.append("\n");
                }
                sb.append("• ").append(formattedChanges.get(i));
            }
            changelogCard.setVisibility(View.VISIBLE);
            changelogLabel.setTextColor(onSurfaceVariant);
            scrollHint.setTextColor(onSurfaceVariant);
            changelogBody.setTextColor(onSurface);
            changelogBody.setText(sb.toString());

            final GradientDrawable cardBg = createRoundedRect(
                    surfaceContainer, Math.max(1, Math.round(1f * density)), outlineVariant, 16f * density);
            changelogCard.setBackground(cardBg);

            int screenH = activity.getResources().getDisplayMetrics().heightPixels;
            int maxScrollH = Math.max(dp(activity, 96), Math.min(dp(activity, 185), Math.round(screenH * 0.32f)));
            scrollView.setMaxHeightPx(maxScrollH);
            scrollView.setFocusable(false);
            scrollView.setFocusableInTouchMode(false);
            scrollView.post(() -> {
                boolean canScroll = scrollView.canScrollVertically(1) || scrollView.canScrollVertically(-1);
                scrollHint.setVisibility(canScroll ? View.VISIBLE : View.GONE);
                scrollView.setFocusable(canScroll);
                if (canScroll) {
                    int restStroke = Math.max(1, Math.round(1f * density));
                    int focusStroke = Math.round(3f * density);
                    scrollView.setNextFocusDownId(R.id.update_btn_install);
                    installBtn.setNextFocusUpId(R.id.update_changelog_scroll);
                    laterBtn.setNextFocusUpId(R.id.update_changelog_scroll);
                    skipBtn.setNextFocusUpId(R.id.update_changelog_scroll);
                    scrollView.setOnFocusChangeListener((v, hasFocus) ->
                            cardBg.setStroke(hasFocus ? focusStroke : restStroke, hasFocus ? outline : outlineVariant));
                    scrollView.setOnKeyListener((v, keyCode, event) -> {
                        if (event.getAction() != KeyEvent.ACTION_DOWN) {
                            return false;
                        }
                        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                            installBtn.requestFocus();
                            return true;
                        }
                        if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN && !scrollView.canScrollVertically(1)) {
                            installBtn.requestFocus();
                            return true;
                        }
                        return false;
                    });
                } else {
                    installBtn.setNextFocusUpId(View.NO_ID);
                    laterBtn.setNextFocusUpId(View.NO_ID);
                    skipBtn.setNextFocusUpId(View.NO_ID);
                }
            });
        } else {
            changelogCard.setVisibility(View.GONE);
        }

        // Action buttons.
        ThemePaletteHelper.styleDialogButton(activity, installBtn, true);
        ThemePaletteHelper.styleDialogButton(activity, laterBtn, false);
        ThemePaletteHelper.styleDialogButton(activity, skipBtn, false);

        installBtn.setText(alreadyDownloaded ? R.string.update_install_now : R.string.update_now);
        if (requiresUpgrade) {
            laterBtn.setVisibility(View.GONE);
            skipBtn.setVisibility(View.GONE);
            btnSpacer.setVisibility(View.GONE);
        } else {
            laterBtn.setVisibility(View.VISIBLE);
            boolean showSkip = allowSkip;
            skipBtn.setVisibility(showSkip ? View.VISIBLE : View.GONE);
            btnSpacer.setVisibility(showSkip ? View.VISIBLE : View.GONE);
        }

        final boolean[] actionTaken = {false};
        AlertDialog dialog = new AlertDialog.Builder(activity, R.style.AppDialog)
                .setView(view)
                .setCancelable(!requiresUpgrade)
                .create();

        dialog.setOnCancelListener(d -> {
            if (!actionTaken[0]) {
                actionTaken[0] = true;
                if (onLater != null) {
                    onLater.run();
                }
            }
        });

        installBtn.setOnClickListener(v -> {
            if (!actionTaken[0]) {
                actionTaken[0] = true;
                safeDismiss(dialog);
                if (onInstall != null) {
                    onInstall.run();
                }
            }
        });

        laterBtn.setOnClickListener(v -> {
            if (!actionTaken[0]) {
                actionTaken[0] = true;
                safeDismiss(dialog);
                if (onLater != null) {
                    onLater.run();
                }
            }
        });

        skipBtn.setOnClickListener(v -> {
            if (!actionTaken[0]) {
                actionTaken[0] = true;
                safeDismiss(dialog);
                if (onSkip != null) {
                    onSkip.run();
                }
            }
        });

        dialog.show();
        ThemePaletteHelper.applyDialogWindowSurface(activity, dialog);
        applyTvDialogBounds(activity, dialog, MAX_DIALOG_WIDTH_DP);
        installBtn.requestFocus();
        return dialog;
    }

    public static ProgressDialogController showDownloadProgressDialog(
            Activity activity,
            UpdateManifest manifest,
            boolean alreadyDownloaded,
            Runnable onCancel) {
        if (!isActivityUsable(activity)) {
            return null;
        }

        View view = LayoutInflater.from(activity).inflate(R.layout.update_progress_dialog, null, false);
        TextView titleView = view.findViewById(R.id.update_progress_title);
        TextView subtitleView = view.findViewById(R.id.update_progress_subtitle);
        TextView stepDownload = view.findViewById(R.id.update_step_download);
        TextView stepSep1 = view.findViewById(R.id.update_step_sep_1);
        TextView stepVerify = view.findViewById(R.id.update_step_verify);
        TextView stepSep2 = view.findViewById(R.id.update_step_sep_2);
        TextView stepInstall = view.findViewById(R.id.update_step_install);
        TextView statusView = view.findViewById(R.id.update_progress_status);
        ProgressBar progressBar = view.findViewById(R.id.update_progress_bar);
        TextView detailView = view.findViewById(R.id.update_progress_detail);
        View actionsRow = view.findViewById(R.id.update_progress_actions);
        Button secondaryBtn = view.findViewById(R.id.update_progress_btn_secondary);
        Button primaryBtn = view.findViewById(R.id.update_progress_btn_primary);

        titleView.setText(activity.getString(R.string.update_updating_title, activity.getString(R.string.app_name)));
        subtitleView.setText(formatVersionTransition(activity, manifest.getVersionName()));

        applyPaletteToText(activity, titleView, false);
        applyPaletteToText(activity, subtitleView, true);
        applyPaletteToText(activity, stepSep1, true);
        applyPaletteToText(activity, stepSep2, true);
        applyPaletteToText(activity, statusView, false);
        applyPaletteToText(activity, detailView, true);
        if (Build.VERSION.SDK_INT >= 21) {
            detailView.setFontFeatureSettings("tnum");
        }
        applyProgressBarTint(activity, progressBar);

        ThemePaletteHelper.styleDialogButton(activity, secondaryBtn, false);
        ThemePaletteHelper.styleDialogButton(activity, primaryBtn, true);
        primaryBtn.setVisibility(View.GONE);
        secondaryBtn.setText(android.R.string.cancel);

        final boolean[] cancelHandled = {false};
        AlertDialog dialog = new AlertDialog.Builder(activity, R.style.AppDialog)
                .setView(view)
                .setCancelable(!alreadyDownloaded)
                .create();

        dialog.setOnCancelListener(d -> {
            if (!cancelHandled[0]) {
                cancelHandled[0] = true;
                if (onCancel != null) {
                    onCancel.run();
                }
            }
        });

        secondaryBtn.setOnClickListener(v -> {
            if (!cancelHandled[0]) {
                cancelHandled[0] = true;
                safeDismiss(dialog);
                if (onCancel != null) {
                    onCancel.run();
                }
            }
        });

        dialog.show();
        ThemePaletteHelper.applyDialogWindowSurface(activity, dialog);
        applyTvDialogBounds(activity, dialog, COMPACT_DIALOG_WIDTH_DP);

        ProgressDialogController controller = new ProgressDialogController(
                activity,
                dialog,
                titleView,
                stepDownload,
                stepVerify,
                stepInstall,
                statusView,
                progressBar,
                detailView,
                actionsRow,
                secondaryBtn,
                primaryBtn
        );

        if (alreadyDownloaded) {
            controller.showVerifying();
        } else {
            controller.applyStepState(ProgressDialogController.STEP_DOWNLOAD);
            statusView.setText(R.string.update_downloading);
            if (manifest.getSizeBytes() > 0) {
                progressBar.setIndeterminate(false);
                progressBar.setProgress(0);
                detailView.setText(String.format(
                        Locale.US,
                        "0%%  •  0 B / %s",
                        UpdateChangelogFormatter.formatBytes(manifest.getSizeBytes())
                ));
            } else {
                progressBar.setIndeterminate(true);
                detailView.setText(R.string.update_starting_download);
            }
            secondaryBtn.requestFocus();
        }

        return controller;
    }

    public static AlertDialog showInstallPermissionDialog(
            Activity activity,
            boolean wasDenied,
            Runnable onOpenSettings,
            Runnable onCancel) {
        if (!isActivityUsable(activity)) {
            return null;
        }

        final boolean[] actionTaken = {false};
        AlertDialog dialog = new AlertDialog.Builder(activity, R.style.AppDialog)
                .setTitle(R.string.update_install_permission_title)
                .setMessage(wasDenied ? R.string.update_install_permission_retry_desc : R.string.update_install_permission_desc)
                .setPositiveButton(R.string.update_open_settings, (d, which) -> {
                    if (!actionTaken[0]) {
                        actionTaken[0] = true;
                        if (onOpenSettings != null) {
                            onOpenSettings.run();
                        }
                    }
                })
                .setNegativeButton(android.R.string.cancel, (d, which) -> {
                    if (!actionTaken[0]) {
                        actionTaken[0] = true;
                        if (onCancel != null) {
                            onCancel.run();
                        }
                    }
                })
                .create();

        dialog.setOnCancelListener(d -> {
            if (!actionTaken[0]) {
                actionTaken[0] = true;
                if (onCancel != null) {
                    onCancel.run();
                }
            }
        });

        dialog.show();
        ThemePaletteHelper.applyDialogWindowSurface(activity, dialog);
        applyTvDialogBounds(activity, dialog, COMPACT_DIALOG_WIDTH_DP);
        Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (positive != null) {
            positive.requestFocus();
        }
        return dialog;
    }

    public static AlertDialog showCheckErrorDialog(
            Activity activity,
            String detail,
            Runnable onRetry,
            Runnable onClose) {
        if (!isActivityUsable(activity)) {
            return null;
        }

        final boolean[] actionTaken = {false};
        String message = detail != null && !detail.trim().isEmpty()
                ? detail
                : activity.getString(R.string.update_error);

        AlertDialog dialog = new AlertDialog.Builder(activity, R.style.AppDialog)
                .setTitle(R.string.update_error)
                .setMessage(message)
                .setPositiveButton(R.string.update_retry, (d, which) -> {
                    if (!actionTaken[0]) {
                        actionTaken[0] = true;
                        if (onRetry != null) {
                            onRetry.run();
                        }
                    }
                })
                .setNegativeButton(R.string.update_close, (d, which) -> {
                    if (!actionTaken[0]) {
                        actionTaken[0] = true;
                        if (onClose != null) {
                            onClose.run();
                        }
                    }
                })
                .create();

        dialog.setOnCancelListener(d -> {
            if (!actionTaken[0]) {
                actionTaken[0] = true;
                if (onClose != null) {
                    onClose.run();
                }
            }
        });

        dialog.show();
        ThemePaletteHelper.applyDialogWindowSurface(activity, dialog);
        applyTvDialogBounds(activity, dialog, COMPACT_DIALOG_WIDTH_DP);
        Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (positive != null) {
            positive.requestFocus();
        }
        return dialog;
    }

    static String formatVersionTransition(Context context, String newVersionName) {
        String current = UpdateVerifier.getInstalledVersionName(context);
        if (current != null && !current.trim().isEmpty() && !current.trim().equals(newVersionName)) {
            return current.trim() + "  →  " + newVersionName;
        }
        return "v" + newVersionName;
    }

    private static void styleStepPill(Context context, TextView pill, int labelRes, boolean completed, boolean active) {
        ThemePaletteHelper.M3Palette palette = ThemePaletteHelper.getActivePalette(context);
        float density = context.getResources().getDisplayMetrics().density;
        String label = context.getString(labelRes);

        int bgColor;
        int textColor;
        if (active) {
            bgColor = resolvePrimary(context, palette);
            textColor = resolveOnPrimary(context, palette);
            pill.setText(label);
        } else if (completed) {
            bgColor = resolvePrimaryContainer(context, palette);
            textColor = resolveOnPrimaryContainer(context, palette);
            pill.setText("✓ " + label);
        } else {
            bgColor = resolveSurfaceContainer(context, palette);
            textColor = resolveOnSurfaceVariant(context, palette);
            pill.setText(label);
        }

        pill.setTextColor(textColor);
        pill.setBackground(createRoundedRect(bgColor, 0, Color.TRANSPARENT, 999f * density));
    }

    private static void applyTvDialogBounds(Activity activity, AlertDialog dialog, int maxWidthDp) {
        Window window = dialog.getWindow();
        if (window == null) {
            return;
        }
        DisplayMetrics dm = activity.getResources().getDisplayMetrics();
        int targetWidth = Math.min(dp(activity, maxWidthDp), dm.widthPixels - dp(activity, 48));
        if (targetWidth > 0) {
            window.setLayout(targetWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private static void applyPaletteToText(Context context, TextView textView, boolean variant) {
        ThemePaletteHelper.M3Palette palette = ThemePaletteHelper.getActivePalette(context);
        textView.setTextColor(variant ? resolveOnSurfaceVariant(context, palette) : resolveOnSurface(context, palette));
    }

    private static void applyProgressBarTint(Context context, ProgressBar progressBar) {
        ThemePaletteHelper.M3Palette palette = ThemePaletteHelper.getActivePalette(context);
        int progressColor = palette != null
                ? palette.progressPrimary
                : resolveThemeColor(context, "m3Primary", ContextCompat.getColor(context, R.color.dialog_text_color));
        int trackColor = resolveSurfaceContainerHighest(context, palette);
        if (Build.VERSION.SDK_INT >= 21) {
            ColorStateList tint = ColorStateList.valueOf(progressColor);
            progressBar.setProgressTintList(tint);
            progressBar.setIndeterminateTintList(tint);
            progressBar.setProgressBackgroundTintList(ColorStateList.valueOf(trackColor));
        } else if (progressBar.getProgressDrawable() != null) {
            progressBar.getProgressDrawable().setColorFilter(progressColor, PorterDuff.Mode.SRC_IN);
        }
    }

    private static boolean isActivityUsable(Activity activity) {
        if (activity == null || activity.isFinishing()) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= 17 && activity.isDestroyed()) {
            return false;
        }
        return true;
    }

    private static void safeDismiss(AlertDialog dialog) {
        if (dialog != null && dialog.isShowing()) {
            try {
                dialog.dismiss();
            } catch (IllegalArgumentException ignored) {
                // Activity may already be torn down.
            }
        }
    }

    private static GradientDrawable createRoundedRect(int fillColor, int strokeWidthPx, int strokeColor, float radiusPx) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setCornerRadius(radiusPx);
        drawable.setColor(fillColor);
        if (strokeWidthPx > 0) {
            drawable.setStroke(strokeWidthPx, strokeColor);
        }
        return drawable;
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static int resolveOnSurface(Context context, ThemePaletteHelper.M3Palette palette) {
        return palette != null && palette.overrideSurfaces
                ? palette.onSurface
                : resolveThemeColor(context, "m3OnSurface", ContextCompat.getColor(context, R.color.dialog_text_color));
    }

    private static int resolveOnSurfaceVariant(Context context, ThemePaletteHelper.M3Palette palette) {
        return palette != null && palette.overrideSurfaces
                ? palette.onSurfaceVariant
                : resolveThemeColor(context, "m3OnSurfaceVariant", ContextCompat.getColor(context, R.color.dialog_text_variant_color));
    }

    private static int resolvePrimary(Context context, ThemePaletteHelper.M3Palette palette) {
        return palette != null
                ? palette.primary
                : resolveThemeColor(context, "m3Primary", 0xFFFF897D);
    }

    private static int resolveOnPrimary(Context context, ThemePaletteHelper.M3Palette palette) {
        return palette != null
                ? palette.onPrimary
                : resolveThemeColor(context, "m3OnPrimary", 0xFF410E0B);
    }

    private static int resolvePrimaryContainer(Context context, ThemePaletteHelper.M3Palette palette) {
        return palette != null
                ? palette.primaryContainer
                : resolveThemeColor(context, "m3PrimaryContainer", 0xFF5B1D1D);
    }

    private static int resolveOnPrimaryContainer(Context context, ThemePaletteHelper.M3Palette palette) {
        return palette != null
                ? palette.onPrimaryContainer
                : resolveThemeColor(context, "m3OnPrimaryContainer", 0xFFFFDAD6);
    }

    private static int resolveSurfaceContainer(Context context, ThemePaletteHelper.M3Palette palette) {
        return palette != null && palette.overrideSurfaces
                ? palette.surfaceContainer
                : resolveThemeColor(context, "m3SurfaceContainer", 0xFF171A22);
    }

    private static int resolveSurfaceContainerHighest(Context context, ThemePaletteHelper.M3Palette palette) {
        return palette != null && palette.overrideSurfaces
                ? palette.surfaceContainerHighest
                : resolveThemeColor(context, "m3SurfaceContainerHighest", 0xFF282E3A);
    }

    private static int resolveOutlineVariant(Context context, ThemePaletteHelper.M3Palette palette) {
        return palette != null && palette.overrideSurfaces
                ? palette.outlineVariant
                : resolveThemeColor(context, "m3OutlineVariant", 0xFF343A48);
    }

    private static int resolveOutline(Context context, ThemePaletteHelper.M3Palette palette) {
        return palette != null
                ? palette.outline
                : resolveThemeColor(context, "m3Outline", 0xFFF4C2BD);
    }

    private static int resolveThemeColor(Context context, String attrName, int fallback) {
        if (context == null) {
            return fallback;
        }
        int attrId = context.getResources().getIdentifier(attrName, "attr", context.getPackageName());
        if (attrId != 0) {
            TypedValue out = new TypedValue();
            if (context.getTheme().resolveAttribute(attrId, out, true)) {
                if (out.resourceId != 0) {
                    return ContextCompat.getColor(context, out.resourceId);
                }
                return out.data;
            }
        }
        return fallback;
    }
}
