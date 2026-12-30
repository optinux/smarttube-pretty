package com.liskovsoft.smartyoutubetv2.tv.ui.browse.settings;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.leanback.app.BrowseSupportFragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.sharedutils.locale.LocaleUtility;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.MainUISettingsPresenter;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.DeArrowData;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData.ColorScheme;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import com.liskovsoft.smartyoutubetv2.common.prefs.RemoteControlData;
import com.liskovsoft.smartyoutubetv2.common.prefs.SearchData;
import com.liskovsoft.smartyoutubetv2.common.prefs.SponsorBlockData;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.service.SidebarService;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.FormatItem;
import com.liskovsoft.smartyoutubetv2.common.utils.AccentColorPickerDialog;
import com.liskovsoft.smartyoutubetv2.common.utils.SimpleEditDialog;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.interfaces.SettingsSection;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.settings.SettingsHubHelper.RailEntry;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.m3e.M3Button;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.m3e.M3ChipBarView;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.m3e.M3ChipBarView.ChipItem;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.m3e.M3QuickToggleRow;
import com.liskovsoft.smartyoutubetv2.tv.util.M3Motion;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Material 3 Expressive Two-Pane Settings Hub.
 * Left pane presents categorized, segmented navigation items with live value summaries;
 * right pane presents interactive Quick Controls (live theme preview, accent swatches, instant switches)
 * and contextual category detail cards.
 */
public class SettingsGridFragment extends Fragment implements SettingsSection, BrowseSupportFragment.MainFragmentAdapterProvider {

    private final List<SettingsGroup> mPendingUpdates = new ArrayList<>();
    private final List<SettingsItem> mRawItems = new ArrayList<>();
    private final List<RailEntry> mRailEntries = new ArrayList<>();

    private LinearLayout mRootLayout;
    private View mPaneSpacer;
    private RecyclerView mRailList;
    private RailAdapter mRailAdapter;
    private FrameLayout mDetailPane;
    private LinearLayout mDetailContainer;
    private ScrollView mDetailScroll;
    private LinearLayout mRailPane;
    private M3Button mBackButton;
    private TextView mRailTitle;

    private static final String STATE_SELECTED_RAIL_POS = "state_selected_rail_pos";
    private static final long DETAIL_RENDER_DEBOUNCE_MS = 120L;
    private final Handler mUiHandler = new Handler(Looper.getMainLooper());
    private final Runnable mDebouncedDetailRenderRunnable = () -> renderSelectedDetail(true);
    private boolean mDetailRenderPending;
    private int mSelectedRailPosition = 0;
    private int mLastLayoutWidth = -1;
    private int mLastLayoutHeight = -1;
    private int mSafeInsetStart;
    private int mSafeInsetTop;
    private int mSafeInsetEnd;
    private int mSafeInsetBottom;
    private int mLastSafeInsetStart = -1;
    private int mLastSafeInsetTop = -1;
    private int mLastSafeInsetEnd = -1;
    private int mLastSafeInsetBottom = -1;
    private boolean mNeedsRestart;
    private int mDetailRequestToken;
    private Runnable mPendingCategoryOnFinish;
    private boolean mPasswordUnlocked;
    private boolean mWasPaused;
    private String mLastRailStateSignature;
    private String mLastQuickControlsSignature;
    private ViewTreeObserver.OnGlobalFocusChangeListener mGlobalFocusListener;
    private boolean mLastFocusInDetail;
    private WeakReference<View> mLastFocusedDetailView = new WeakReference<>(null);

    // Live preview card views for Quick Controls
    private LinearLayout mPreviewCard;
    private TextView mPreviewBadge;
    private TextView mPreviewTitle;
    private TextView mPreviewSubtitle;
    private View mPreviewThumb;
    private View mPreviewProgress;
    private LinearLayout mRestartBanner;

    private final BrowseSupportFragment.MainFragmentAdapter<Fragment> mMainFragmentAdapter =
            new BrowseSupportFragment.MainFragmentAdapter<>(this);

    @Override
    public BrowseSupportFragment.MainFragmentAdapter<Fragment> getMainFragmentAdapter() {
        return mMainFragmentAdapter;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            mSelectedRailPosition = savedInstanceState.getInt(STATE_SELECTED_RAIL_POS, 0);
        }
        if (getMainFragmentAdapter().getFragmentHost() != null) {
            getMainFragmentAdapter().getFragmentHost().notifyDataReady(getMainFragmentAdapter());
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_SELECTED_RAIL_POS, mSelectedRailPosition);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_settings_hub, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        mRootLayout = (LinearLayout) view;
        mPaneSpacer = view.findViewById(R.id.settings_pane_spacer);
        mRailPane = view.findViewById(R.id.settings_rail_pane);
        mBackButton = view.findViewById(R.id.settings_back_button);
        mRailTitle = view.findViewById(R.id.settings_rail_title);
        mRailList = view.findViewById(R.id.settings_rail_list);
        mDetailPane = view.findViewById(R.id.settings_detail_pane);
        mDetailScroll = view.findViewById(R.id.settings_detail_scroll);
        mDetailContainer = view.findViewById(R.id.settings_detail_container);

        setupBackButton();
        stylePanes();
        setupRailList();
        setupResponsiveLayout();
        setupFocusRestoration(view);
        applyPendingUpdates();

        if (getMainFragmentAdapter().getFragmentHost() != null) {
            getMainFragmentAdapter().getFragmentHost().notifyViewCreated(getMainFragmentAdapter());
            getMainFragmentAdapter().getFragmentHost().showTitleView(true);
        }

        if (savedInstanceState == null) {
            M3Motion.animateEnter(view, 14f * getResources().getDisplayMetrics().density, 0f);
        }
    }

    private void setupBackButton() {
        if (mBackButton == null) {
            return;
        }
        mBackButton.setButtonStyle(M3Button.STYLE_OUTLINED);
        mBackButton.setIconOnly(R.drawable.ic_m3_arrow_back);
        mBackButton.setNextFocusDownId(R.id.settings_rail_list);
        mBackButton.setOnClickListener(v -> {
            if (getActivity() != null) {
                getActivity().onBackPressed();
            }
        });
        mBackButton.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() != KeyEvent.ACTION_DOWN) {
                return false;
            }
            boolean isRtl = ViewCompat.getLayoutDirection(v) == ViewCompat.LAYOUT_DIRECTION_RTL;
            int towardEndKey = isRtl ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT;
            if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                return focusFirstRailItem();
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                return true;
            }
            if (keyCode == towardEndKey) {
                if (mDetailContainer != null && findFirstFocusable(mDetailContainer) != null) {
                    focusDetailPane();
                }
                return true;
            }
            return false;
        });
    }

    private void setupResponsiveLayout() {
        if (mRootLayout == null) {
            return;
        }
        mLastLayoutWidth = -1;
        mLastLayoutHeight = -1;
        mLastSafeInsetStart = -1;
        mLastSafeInsetTop = -1;
        mLastSafeInsetEnd = -1;
        mLastSafeInsetBottom = -1;
        mRootLayout.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            int width = right - left;
            int height = bottom - top;
            if (width > 0 && (width != mLastLayoutWidth || height != mLastLayoutHeight)) {
                mRootLayout.post(() -> applyResponsiveLayout(width, height));
            }
        });

        ViewCompat.setOnApplyWindowInsetsListener(mRootLayout, (v, windowInsets) -> {
            Insets safe = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            boolean isRtl = ViewCompat.getLayoutDirection(v) == ViewCompat.LAYOUT_DIRECTION_RTL;
            int insetStart = isRtl ? safe.right : safe.left;
            int insetEnd = isRtl ? safe.left : safe.right;
            if (insetStart != mSafeInsetStart || safe.top != mSafeInsetTop
                    || insetEnd != mSafeInsetEnd || safe.bottom != mSafeInsetBottom) {
                mSafeInsetStart = insetStart;
                mSafeInsetTop = safe.top;
                mSafeInsetEnd = insetEnd;
                mSafeInsetBottom = safe.bottom;
                if (mRootLayout.getWidth() > 0 && mRootLayout.getHeight() > 0) {
                    applyResponsiveLayout(mRootLayout.getWidth(), mRootLayout.getHeight());
                }
            }
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(mRootLayout);
    }

    private void applyResponsiveLayout(int widthPx, int heightPx) {
        if (!isAdded() || getContext() == null || mRootLayout == null || widthPx <= 0) {
            return;
        }
        if (widthPx == mLastLayoutWidth && heightPx == mLastLayoutHeight
                && mSafeInsetStart == mLastSafeInsetStart && mSafeInsetTop == mLastSafeInsetTop
                && mSafeInsetEnd == mLastSafeInsetEnd && mSafeInsetBottom == mLastSafeInsetBottom) {
            return;
        }
        mLastLayoutWidth = widthPx;
        mLastLayoutHeight = heightPx;
        mLastSafeInsetStart = mSafeInsetStart;
        mLastSafeInsetTop = mSafeInsetTop;
        mLastSafeInsetEnd = mSafeInsetEnd;
        mLastSafeInsetBottom = mSafeInsetBottom;

        float density = getResources().getDisplayMetrics().density;
        float widthDp = widthPx / density;
        boolean stacked = widthDp < 600f;
        boolean medium = !stacked && widthDp < 840f;

        int baseSidePad = Math.round((stacked ? 16 : medium ? 24 : 44) * density);
        int baseTopPad = Math.round((stacked ? 16 : medium ? 20 : 24) * density);
        int baseBottomPad = Math.round((stacked ? 16 : medium ? 18 : 22) * density);
        int insetEdgeGap = Math.round((stacked ? 8 : 12) * density);
        int insetSideGap = Math.round((stacked ? 8 : 16) * density);

        int startPad = Math.max(baseSidePad, mSafeInsetStart + insetSideGap);
        int endPad = Math.max(baseSidePad, mSafeInsetEnd + insetSideGap);
        int topPad = Math.max(baseTopPad, mSafeInsetTop + insetEdgeGap);
        int bottomPad = Math.max(baseBottomPad, mSafeInsetBottom + insetEdgeGap);

        if (stacked) {
            mRootLayout.setOrientation(LinearLayout.VERTICAL);

            LinearLayout.LayoutParams railLp = (LinearLayout.LayoutParams) mRailPane.getLayoutParams();
            railLp.width = ViewGroup.LayoutParams.MATCH_PARENT;
            int maxRailH = Math.max(Math.round(136 * density), Math.round((heightPx - topPad - bottomPad) * 0.36f));
            railLp.height = Math.min(Math.round(196 * density), maxRailH);
            mRailPane.setLayoutParams(railLp);

            if (mPaneSpacer != null) {
                LinearLayout.LayoutParams spLp = (LinearLayout.LayoutParams) mPaneSpacer.getLayoutParams();
                spLp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                spLp.height = Math.round(10 * density);
                mPaneSpacer.setLayoutParams(spLp);
            }

            if (mDetailPane != null) {
                LinearLayout.LayoutParams detLp = (LinearLayout.LayoutParams) mDetailPane.getLayoutParams();
                detLp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                detLp.height = 0;
                detLp.weight = 1f;
                mDetailPane.setLayoutParams(detLp);

                int outerPad = Math.round(10 * density);
                int innerPadH = Math.round(8 * density);
                int innerPadV = Math.round(4 * density);
                mDetailPane.setPadding(outerPad, outerPad, outerPad, outerPad);
                mDetailContainer.setPaddingRelative(innerPadH, innerPadV, innerPadH, innerPadV);
            }
        } else {
            int railWidthPx = Math.round((medium ? 216 : 260) * density);
            int spacerWidthPx = Math.round((medium ? 12 : 18) * density);
            int maxDetailPx = Math.round(860 * density);

            mRootLayout.setOrientation(LinearLayout.HORIZONTAL);

            LinearLayout.LayoutParams railLp = (LinearLayout.LayoutParams) mRailPane.getLayoutParams();
            railLp.width = railWidthPx;
            railLp.height = ViewGroup.LayoutParams.MATCH_PARENT;
            mRailPane.setLayoutParams(railLp);

            if (mPaneSpacer != null) {
                LinearLayout.LayoutParams spLp = (LinearLayout.LayoutParams) mPaneSpacer.getLayoutParams();
                spLp.width = spacerWidthPx;
                spLp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                mPaneSpacer.setLayoutParams(spLp);
            }

            if (mDetailPane != null) {
                int availDetailPx = widthPx - startPad - endPad - railWidthPx - spacerWidthPx;
                LinearLayout.LayoutParams detLp = (LinearLayout.LayoutParams) mDetailPane.getLayoutParams();
                detLp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                if (availDetailPx > maxDetailPx) {
                    detLp.width = maxDetailPx;
                    detLp.weight = 0f;
                } else {
                    detLp.width = 0;
                    detLp.weight = 1f;
                }
                mDetailPane.setLayoutParams(detLp);

                int outerPad = Math.round((medium ? 12 : 16) * density);
                int innerPadH = Math.round(8 * density);
                int innerPadV = Math.round(4 * density);
                mDetailPane.setPadding(outerPad, outerPad, outerPad, outerPad);
                mDetailContainer.setPaddingRelative(innerPadH, innerPadV, innerPadH, innerPadV);
            }
        }

        mRootLayout.setPaddingRelative(startPad, topPad, endPad, bottomPad);
    }

    @Override
    public void onPause() {
        super.onPause();
        mWasPaused = true;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (!mWasPaused && mDetailContainer != null && mDetailContainer.getChildCount() > 0) {
            return;
        }
        mWasPaused = false;

        String railSig = buildRailSummarySignature();
        boolean railChanged = !TextUtils.equals(railSig, mLastRailStateSignature);
        if (railChanged) {
            mLastRailStateSignature = railSig;
            if (mRailAdapter != null && mRailList != null && !mRailList.hasFocus()) {
                mRailAdapter.notifyDataSetChanged();
            }
        }

        if (mSelectedRailPosition >= 0 && mSelectedRailPosition < mRailEntries.size()) {
            RailEntry entry = mRailEntries.get(mSelectedRailPosition);
            if (entry.type == RailEntry.TYPE_QUICK_CONTROLS) {
                String qcSig = buildQuickControlsSignature();
                if (!TextUtils.equals(qcSig, mLastQuickControlsSignature)
                        || mDetailContainer == null || mDetailContainer.getChildCount() == 0) {
                    renderSelectedDetail(false);
                }
            } else if (railChanged || mDetailContainer == null || mDetailContainer.getChildCount() == 0) {
                renderSelectedDetail(false);
            }
        }
    }

    private void setupFocusRestoration(@NonNull View rootView) {
        if (rootView instanceof SettingsHubRootLayout) {
            ((SettingsHubRootLayout) rootView).setOnRestoreFocusListener((direction, previouslyFocusedRect) -> {
                if (mLastFocusInDetail && mDetailContainer != null) {
                    View last = mLastFocusedDetailView.get();
                    if (last != null && last.isAttachedToWindow() && last.isFocusable() && last.getVisibility() == View.VISIBLE) {
                        return last.requestFocus();
                    }
                    View first = findFirstFocusable(mDetailContainer);
                    if (first != null) {
                        return first.requestFocus();
                    }
                }
                if (mRailList != null && !mRailEntries.isEmpty()) {
                    int targetPos = (mSelectedRailPosition >= 0 && mSelectedRailPosition < mRailEntries.size()
                            && mRailEntries.get(mSelectedRailPosition).type != RailEntry.TYPE_HEADER)
                            ? mSelectedRailPosition
                            : findFirstFocusableRailPosition();
                    RecyclerView.ViewHolder vh = mRailList.findViewHolderForAdapterPosition(targetPos);
                    if (vh != null && vh.itemView.requestFocus()) {
                        return true;
                    }
                    if (mRailList.requestFocus()) {
                        return true;
                    }
                    // Defer focus until the rail finishes layout so the back arrow never steals initial focus.
                    mRailList.scrollToPosition(targetPos);
                    mRailList.post(() -> {
                        if (mRailList != null && isAdded()) {
                            RecyclerView.ViewHolder delayed = mRailList.findViewHolderForAdapterPosition(targetPos);
                            if (delayed != null) {
                                delayed.itemView.requestFocus();
                            }
                        }
                    });
                    return true;
                }
                return false;
            });
        }

        mGlobalFocusListener = (oldFocus, newFocus) -> {
            if (newFocus == null || mRootLayout == null) {
                return;
            }
            if (isDescendant(newFocus, mDetailContainer)) {
                mLastFocusInDetail = true;
                mLastFocusedDetailView = new WeakReference<>(newFocus);
            } else if (newFocus == mBackButton || isDescendant(newFocus, mRailList)) {
                mLastFocusInDetail = false;
            }
        };
        rootView.getViewTreeObserver().addOnGlobalFocusChangeListener(mGlobalFocusListener);
    }

    private static boolean isDescendant(@Nullable View child, @Nullable View parent) {
        if (child == null || parent == null) {
            return false;
        }
        ViewParent p = child.getParent();
        while (p != null) {
            if (p == parent) {
                return true;
            }
            p = p.getParent();
        }
        return false;
    }

    @Override
    public void onDestroyView() {
        mDetailRenderPending = false;
        mUiHandler.removeCallbacks(mDebouncedDetailRenderRunnable);
        if (mGlobalFocusListener != null && mRootLayout != null && mRootLayout.getViewTreeObserver().isAlive()) {
            mRootLayout.getViewTreeObserver().removeOnGlobalFocusChangeListener(mGlobalFocusListener);
            mGlobalFocusListener = null;
        }
        if (mRootLayout != null) {
            ViewCompat.setOnApplyWindowInsetsListener(mRootLayout, null);
        }
        if (getContext() != null) {
            AppDialogPresenter.instance(getContext()).captureNextDialog(null);
        }
        flushPendingCategoryFinish();
        super.onDestroyView();
    }

    private void stylePanes() {
        Context ctx = requireContext();
        int surfaceLow = ViewUtil.getThemeColor(ctx, R.attr.m3SurfaceContainerLow, R.color.m3_grey_surface_container_low);
        int surfaceContainer = ViewUtil.getThemeColor(ctx, R.attr.m3SurfaceContainer, R.color.m3_grey_surface_container);
        int outlineVariant = ViewUtil.getThemeColor(ctx, R.attr.m3OutlineVariant, R.color.m3_grey_outline_variant);
        int onSurface = ViewUtil.getThemeColor(ctx, R.attr.m3OnSurface, R.color.m3_on_surface);

        float railRadius = ctx.getResources().getDimension(R.dimen.m3_dialog_corner_radius);
        float detailRadius = ctx.getResources().getDimension(R.dimen.m3_dialog_corner_radius);
        int hairlinePx = ctx.getResources().getDimensionPixelSize(R.dimen.m3_hairline_stroke_width);

        mRailPane.setBackground(ViewUtil.createRoundedDrawable(surfaceLow, outlineVariant, hairlinePx, railRadius));
        ViewUtil.applyRoundedOutline(mRailPane, railRadius);
        if (mDetailPane != null) {
            if (android.os.Build.VERSION.SDK_INT >= 23) {
                mDetailPane.setBackground(ViewUtil.createRoundedDrawable(surfaceContainer, 0, 0, detailRadius));
                mDetailPane.setForeground(ViewUtil.createRoundedDrawable(Color.TRANSPARENT, outlineVariant, hairlinePx, detailRadius));
            } else {
                mDetailPane.setBackground(ViewUtil.createRoundedDrawable(surfaceContainer, outlineVariant, hairlinePx, detailRadius));
            }
            ViewUtil.applyRoundedOutline(mDetailPane, detailRadius);
        }
        mRailTitle.setTextColor(onSurface);
        if (mBackButton != null) {
            mBackButton.refreshThemeColors();
        }
    }

    private void setupRailList() {
        mRailAdapter = new RailAdapter(requireContext());
        mRailList.setLayoutManager(new LinearLayoutManager(requireContext(), RecyclerView.VERTICAL, false));
        mRailList.setItemAnimator(null);
        mRailList.setAdapter(mRailAdapter);
    }

    private void applyPendingUpdates() {
        if (mPendingUpdates.isEmpty()) {
            rebuildRail();
            return;
        }
        List<SettingsGroup> copy = new ArrayList<>(mPendingUpdates);
        mPendingUpdates.clear();
        for (SettingsGroup group : copy) {
            update(group);
        }
    }

    @Override
    public void clear() {
        mRawItems.clear();
        rebuildRail();
    }

    @Override
    public boolean isEmpty() {
        if (mRawItems.isEmpty() && !mPendingUpdates.isEmpty()) {
            return false;
        }
        return false; // Quick Controls is always available
    }

    @Override
    public void update(SettingsGroup group) {
        if (mRailList == null) {
            mPendingUpdates.add(group);
            return;
        }
        mRawItems.clear();
        if (group != null && group.getItems() != null) {
            mRawItems.addAll(group.getItems());
        }
        rebuildRail();
    }

    private void rebuildRail() {
        if (!isAdded() || getContext() == null) {
            return;
        }
        mRailEntries.clear();
        mRailEntries.addAll(SettingsHubHelper.buildRailEntries(getContext(), mRawItems));
        mLastRailStateSignature = buildRailSummarySignature();
        if (mSelectedRailPosition >= mRailEntries.size()) {
            mSelectedRailPosition = 0;
        }
        if (mRailAdapter != null) {
            mRailAdapter.notifyDataSetChanged();
        }
        renderSelectedDetail(false);
    }

    @Override
    public boolean onBackPressed() {
        if (!isAdded() || mRootLayout == null || mDetailContainer == null) {
            return false;
        }
        View focused = mRootLayout.findFocus();
        if (focused != null && isDescendant(focused, mDetailContainer)) {
            if (InlineOptionsRenderer.collapseEnclosingAccordion(focused)) {
                return true;
            }
            returnFocusToRail();
            return true;
        }
        return false;
    }

    private void onRailEntryFocused(int position) {
        if (position < 0 || position >= mRailEntries.size()) {
            return;
        }
        RailEntry entry = mRailEntries.get(position);
        if (entry.type == RailEntry.TYPE_HEADER) {
            return;
        }
        int previousPos = mSelectedRailPosition;
        boolean changed = previousPos != position;
        mSelectedRailPosition = position;
        if (changed) {
            updateRailSelectionHighlight(previousPos, position);
            mDetailRenderPending = true;
            mUiHandler.removeCallbacks(mDebouncedDetailRenderRunnable);
            mUiHandler.postDelayed(mDebouncedDetailRenderRunnable, DETAIL_RENDER_DEBOUNCE_MS);
        }
    }

    private void onRailEntryClicked(int position) {
        if (position < 0 || position >= mRailEntries.size()) {
            return;
        }
        int previousPos = mSelectedRailPosition;
        mSelectedRailPosition = position;
        if (previousPos != position) {
            updateRailSelectionHighlight(previousPos, position);
        }
        RailEntry entry = mRailEntries.get(position);
        if (entry.type == RailEntry.TYPE_QUICK_CONTROLS) {
            if (mDetailRenderPending) {
                renderSelectedDetail(false);
            }
            focusDetailPane();
        } else if (entry.type == RailEntry.TYPE_CATEGORY && entry.settingsItem != null) {
            if (isPasswordProtected()) {
                promptPasswordAndUnlock(true);
            } else {
                if (mDetailRenderPending) {
                    renderSelectedDetail(false);
                }
                focusDetailPane();
            }
        }
    }

    private void updateRailSelectionHighlight(int previousPos, int newPos) {
        if (mRailList == null) {
            return;
        }
        if (previousPos >= 0 && previousPos < mRailEntries.size() && previousPos != newPos) {
            RecyclerView.ViewHolder prevVh = mRailList.findViewHolderForAdapterPosition(previousPos);
            if (prevVh instanceof RailAdapter.ItemVH) {
                ((RailAdapter.ItemVH) prevVh).refreshSelectionState(previousPos);
            }
        }
        if (newPos >= 0 && newPos < mRailEntries.size()) {
            RecyclerView.ViewHolder newVh = mRailList.findViewHolderForAdapterPosition(newPos);
            if (newVh instanceof RailAdapter.ItemVH && !newVh.itemView.hasFocus()) {
                ((RailAdapter.ItemVH) newVh).refreshSelectionState(newPos);
            }
        }
    }

    private void focusDetailPane() {
        if (mDetailContainer == null) {
            return;
        }
        if (mDetailRenderPending) {
            renderSelectedDetail(false);
        }
        View target = findFirstFocusable(mDetailContainer);
        if (target != null) {
            target.requestFocus();
        }
    }

    private int findFirstFocusableRailPosition() {
        for (int i = 0; i < mRailEntries.size(); i++) {
            if (mRailEntries.get(i).type != RailEntry.TYPE_HEADER) {
                return i;
            }
        }
        return 0;
    }

    private boolean focusFirstRailItem() {
        if (mRailList == null || mRailEntries.isEmpty()) {
            return false;
        }
        int firstPos = findFirstFocusableRailPosition();
        RecyclerView.ViewHolder vh = mRailList.findViewHolderForAdapterPosition(firstPos);
        if (vh != null && vh.itemView.requestFocus()) {
            return true;
        }
        mRailList.scrollToPosition(firstPos);
        mRailList.post(() -> {
            if (mRailList != null && isAdded()) {
                RecyclerView.ViewHolder delayed = mRailList.findViewHolderForAdapterPosition(firstPos);
                if (delayed != null) {
                    delayed.itemView.requestFocus();
                }
            }
        });
        return true;
    }

    private void returnFocusToRail() {
        if (mRailList == null) {
            return;
        }
        RecyclerView.ViewHolder vh = mRailList.findViewHolderForAdapterPosition(mSelectedRailPosition);
        if (vh != null && vh.itemView != null) {
            vh.itemView.requestFocus();
        } else {
            mRailList.requestFocus();
        }
    }

    @Nullable
    private View findFirstFocusable(ViewGroup group) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) {
                continue;
            }
            if (child.isFocusable()) {
                return child;
            }
            if (child instanceof ViewGroup) {
                View nested = findFirstFocusable((ViewGroup) child);
                if (nested != null) {
                    return nested;
                }
            }
        }
        return null;
    }

    private void attachReturnToRailOnLeft(View view) {
        view.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                boolean isRtl = ViewCompat.getLayoutDirection(v) == ViewCompat.LAYOUT_DIRECTION_RTL;
                int towardStartKey = isRtl ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT;
                if (keyCode == towardStartKey) {
                    returnFocusToRail();
                    return true;
                }
            }
            return false;
        });
    }

    private void renderSelectedDetail(boolean animate) {
        mDetailRenderPending = false;
        mUiHandler.removeCallbacks(mDebouncedDetailRenderRunnable);
        if (!isAdded() || getContext() == null || mDetailContainer == null) {
            return;
        }
        if (mSelectedRailPosition < 0 || mSelectedRailPosition >= mRailEntries.size()) {
            return;
        }
        boolean restoreDetailFocus = !animate && mDetailContainer.hasFocus();
        mDetailRequestToken++;
        AppDialogPresenter.instance(getContext()).captureNextDialog(null);
        flushPendingCategoryFinish();

        RailEntry entry = mRailEntries.get(mSelectedRailPosition);
        mDetailContainer.removeAllViews();
        if (animate && mDetailScroll != null) {
            if (M3Motion.areAnimationsEnabled(getContext())) {
                mDetailScroll.smoothScrollTo(0, 0);
            } else {
                mDetailScroll.scrollTo(0, 0);
            }
        }

        if (entry.type == RailEntry.TYPE_QUICK_CONTROLS) {
            buildQuickControlsPane();
            if (restoreDetailFocus) {
                focusDetailPane();
            }
        } else if (entry.type == RailEntry.TYPE_CATEGORY && entry.settingsItem != null) {
            buildCategoryDetailPane(entry.settingsItem, restoreDetailFocus);
        }

        if (animate) {
            M3Motion.animateEnter(mDetailContainer, 10f * getResources().getDisplayMetrics().density, 0f);
        }
    }

    // =========================================================================
    // Mode A: Interactive Quick Controls & Live Theme Studio
    // =========================================================================

    private void buildQuickControlsPane() {
        Context ctx = requireContext();
        float density = ctx.getResources().getDisplayMetrics().density;
        MainUIData uiData = MainUIData.instance(ctx);
        GeneralData generalData = GeneralData.instance(ctx);

        int onSurface = ViewUtil.getThemeColor(ctx, R.attr.m3OnSurface, R.color.m3_on_surface);
        int onSurfaceVariant = ViewUtil.getThemeColor(ctx, R.attr.m3OnSurfaceVariant, R.color.m3_on_surface_variant);
        M3QuickToggleRow.ThemeTokens rowTokens = M3QuickToggleRow.ThemeTokens.resolve(ctx);
        boolean userFriendly = uiData.isUserFriendlyUiEnabled();

        // Header
        TextView heading = new TextView(ctx);
        heading.setText(R.string.settings_quick_controls);
        heading.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        heading.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        heading.setTextColor(onSurface);
        mDetailContainer.addView(heading);

        TextView sub = new TextView(ctx);
        sub.setText(R.string.settings_quick_controls_subtitle);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sub.setTextColor(onSurfaceVariant);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = Math.round(3 * density);
        subLp.bottomMargin = Math.round(16 * density);
        mDetailContainer.addView(sub, subLp);

        // 1. Live Theme & Card Preview Card
        buildLivePreviewCard(ctx, density);

        // 2. Restart Hint Banner (shown when layout/theme needs restart)
        buildRestartBanner(ctx, density);

        // Section: Theme & Colors
        InlineOptionsRenderer.addSectionHeader(ctx, mDetailContainer, getString(R.string.settings_qc_sec_theme), false);

        // 3. Color Scheme Cycler
        M3QuickToggleRow schemeRow = new M3QuickToggleRow(ctx, rowTokens);
        schemeRow.setIcon(R.drawable.ic_m3_palette);
        schemeRow.setTitle(getString(R.string.settings_cycle_scheme));
        schemeRow.setSubtitle(getString(R.string.settings_appearance));
        schemeRow.setSegmentedPosition(true, true);
        Runnable syncSchemeLabel = () -> {
            ColorScheme active = uiData.getColorScheme();
            schemeRow.bindValuePill(active != null ? getString(active.nameResId) : "");
        };
        syncSchemeLabel.run();
        Runnable cycleScheme = () -> {
            List<ColorScheme> schemes = uiData.getColorSchemes();
            if (schemes.isEmpty()) return;
            int idx = schemes.indexOf(uiData.getColorScheme());
            int nextIdx = (idx + 1) % schemes.size();
            uiData.setColorScheme(schemes.get(nextIdx));
            syncSchemeLabel.run();
            markNeedsRestart();
            refreshLivePreview();
        };
        schemeRow.setOnClickListener(v -> cycleScheme.run());
        schemeRow.setOnStepListener(delta -> cycleScheme.run());
        attachReturnToRailOnLeft(schemeRow);
        addSpacedRow(schemeRow, Math.round(4 * density));

        // 4. Accent Color Swatches Strip (M3ChipBarView)
        TextView accentLabel = new TextView(ctx);
        accentLabel.setText(R.string.accent_color);
        accentLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        accentLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        accentLabel.setTextColor(onSurfaceVariant);
        LinearLayout.LayoutParams accLblLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        accLblLp.topMargin = Math.round(12 * density);
        accLblLp.bottomMargin = Math.round(6 * density);
        mDetailContainer.addView(accentLabel, accLblLp);

        M3ChipBarView accentChips = new M3ChipBarView(ctx);
        List<ChipItem> swatchItems = new ArrayList<>();
        int currentAccent = uiData.getAccentColor();
        int selectedChip = 0;
        swatchItems.add(new ChipItem(0, getString(R.string.accent_color_reset)));
        int[][] accentPresets = MainUISettingsPresenter.ACCENT_PRESETS;
        for (int i = 0; i < accentPresets.length; i++) {
            int color = accentPresets[i][1];
            String name = getString(accentPresets[i][0]);
            swatchItems.add(new ChipItem(color, name, color));
            if (currentAccent == color) {
                selectedChip = i + 1;
            }
        }
        swatchItems.add(new ChipItem(-1, getString(R.string.accent_color_custom)));
        if (currentAccent != 0 && selectedChip == 0) {
            selectedChip = swatchItems.size() - 1;
        }
        accentChips.setChips(swatchItems, selectedChip);
        accentChips.setOnChipSelectedListener((index, item) -> {
            if (item.id == -1) {
                AccentColorPickerDialog.show(ctx, uiData.getAccentColor(), newColor -> {
                    uiData.setAccentColor(newColor);
                    markNeedsRestart();
                    refreshLivePreview();
                });
            } else {
                uiData.setAccentColor(item.id);
                markNeedsRestart();
                refreshLivePreview();
            }
        });
        View firstAccentChip = accentChips.getFirstChipView();
        if (firstAccentChip != null) {
            attachReturnToRailOnLeft(firstAccentChip);
        }
        int chipSideMarginPx = Math.round(3 * density);
        int chipVertMarginPx = Math.round(4 * density);
        accentChips.setPaddingRelative(0, chipVertMarginPx, 0, chipVertMarginPx);
        LinearLayout.LayoutParams chipBarLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chipBarLp.setMarginStart(chipSideMarginPx);
        chipBarLp.setMarginEnd(chipSideMarginPx);
        chipBarLp.topMargin = chipVertMarginPx;
        chipBarLp.bottomMargin = Math.round(12 * density);
        mDetailContainer.addView(accentChips, chipBarLp);

        // Section: Interface & Cards
        InlineOptionsRenderer.addSectionHeader(ctx, mDetailContainer, getString(R.string.settings_qc_sec_interface), true);

        // 5. User-friendly UI M3Switch (non-destructive simplified mode)
        M3QuickToggleRow friendlyRow = new M3QuickToggleRow(ctx, rowTokens);
        friendlyRow.setId(View.generateViewId());
        friendlyRow.setTitle(getString(R.string.user_friendly_ui));
        friendlyRow.setSubtitle(getString(R.string.user_friendly_ui_desc));
        friendlyRow.setSegmentedPosition(true, false);
        friendlyRow.bindSwitch(userFriendly, false);
        friendlyRow.setOnClickListener(v -> {
            boolean next = !uiData.isUserFriendlyUiEnabled();
            uiData.setUserFriendlyUiEnabled(next);
            uiData.persistNow();
            BrowsePresenter.instance(ctx).updateSections();
            refreshRailPreservingQuickControls();
            markNeedsRestart();
            renderSelectedDetail(false);
            if (mDetailContainer != null) {
                View target = findQuickToggleByTitle(mDetailContainer, getString(R.string.user_friendly_ui));
                if (target != null) {
                    target.requestFocus();
                }
            }
        });
        attachReturnToRailOnLeft(friendlyRow);
        addSpacedRow(friendlyRow, Math.round(4 * density));

        // 6. Card Previews segmented cycle (Off / Muted / Full)
        M3QuickToggleRow previewRow = new M3QuickToggleRow(ctx, rowTokens);
        previewRow.setTitle(getString(R.string.card_preview));
        previewRow.setSegmentedPosition(false, false);
        Runnable syncPreviewLabel = () -> {
            int mode = uiData.getCardPreviewType();
            int res = mode == MainUIData.CARD_PREVIEW_FULL ? R.string.card_preview_full
                    : mode == MainUIData.CARD_PREVIEW_MUTED ? R.string.card_preview_muted
                    : R.string.option_disabled;
            previewRow.bindValuePill(getString(res));
        };
        syncPreviewLabel.run();
        Runnable cyclePreview = () -> {
            int next = (uiData.getCardPreviewType() + 1) % 3;
            uiData.setCardPreviewType(next);
            uiData.persistNow();
            syncPreviewLabel.run();
            mLastQuickControlsSignature = buildQuickControlsSignature();
        };
        previewRow.setOnClickListener(v -> cyclePreview.run());
        previewRow.setOnStepListener(delta -> cyclePreview.run());
        attachReturnToRailOnLeft(previewRow);
        addSpacedRow(previewRow, Math.round(4 * density));

        // 7. Global Clock M3Switch
        M3QuickToggleRow clockRow = new M3QuickToggleRow(ctx, rowTokens);
        clockRow.setTitle(getString(R.string.app_corner_clock));
        clockRow.setSegmentedPosition(false, userFriendly);
        clockRow.bindSwitch(generalData.isGlobalClockEnabled(), false);
        clockRow.setOnClickListener(v -> {
            boolean next = !generalData.isGlobalClockEnabled();
            generalData.setGlobalClockEnabled(next);
            clockRow.bindSwitch(next, true);
            uiData.onDataChange();
            mLastQuickControlsSignature = buildQuickControlsSignature();
        });
        attachReturnToRailOnLeft(clockRow);
        addSpacedRow(clockRow, Math.round(4 * density));

        if (!userFriendly) {
            // 8. Rounded Card Corners M3Switch
            M3QuickToggleRow cornersRow = new M3QuickToggleRow(ctx, rowTokens);
            cornersRow.setTitle(getString(R.string.rounded_card_corners));
            cornersRow.setSegmentedPosition(false, false);
            cornersRow.bindSwitch(uiData.isUiTweakEnabled(MainUIData.UI_TWEAK_ROUNDED_CORNERS), false);
            cornersRow.setOnClickListener(v -> {
                boolean next = !uiData.isUiTweakEnabled(MainUIData.UI_TWEAK_ROUNDED_CORNERS);
                if (next) {
                    uiData.setUiTweakEnabled(MainUIData.UI_TWEAK_ROUNDED_CORNERS);
                } else {
                    uiData.setUiTweakDisabled(MainUIData.UI_TWEAK_ROUNDED_CORNERS);
                }
                uiData.persistNow();
                cornersRow.bindSwitch(next, true);
                markNeedsRestart();
                refreshLivePreview();
                mLastQuickControlsSignature = buildQuickControlsSignature();
            });
            attachReturnToRailOnLeft(cornersRow);
            addSpacedRow(cornersRow, Math.round(4 * density));

            // 8b. Redesigned Android TV UI M3Switch (defaults to on)
            M3QuickToggleRow redesignRow = new M3QuickToggleRow(ctx, rowTokens);
            redesignRow.setTitle(getString(R.string.tv_redesign_ui));
            redesignRow.setSegmentedPosition(false, false);
            redesignRow.bindSwitch(uiData.isTvRedesignEnabled(), false);
            redesignRow.setOnClickListener(v -> {
                boolean next = !uiData.isTvRedesignEnabled();
                uiData.setTvRedesignEnabled(next);
                uiData.persistNow();
                redesignRow.bindSwitch(next, true);
                markNeedsRestart();
                mLastQuickControlsSignature = buildQuickControlsSignature();
            });
            attachReturnToRailOnLeft(redesignRow);
            addSpacedRow(redesignRow, Math.round(4 * density));

            // 9. Multiline Titles M3Switch (last in Interface & Cards segmented group)
            M3QuickToggleRow multilineRow = new M3QuickToggleRow(ctx, rowTokens);
            multilineRow.setTitle(getString(R.string.card_multiline_title));
            multilineRow.setSegmentedPosition(false, true);
            multilineRow.bindSwitch(uiData.isCardMultilineTitleEnabled(), false);
            multilineRow.setOnClickListener(v -> {
                boolean next = !uiData.isCardMultilineTitleEnabled();
                uiData.setCardMultilineTitleEnabled(next);
                uiData.persistNow();
                multilineRow.bindSwitch(next, true);
                mLastQuickControlsSignature = buildQuickControlsSignature();
            });
            attachReturnToRailOnLeft(multilineRow);
            addSpacedRow(multilineRow, Math.round(4 * density));
        }

        // Section: Display Scale
        InlineOptionsRenderer.addSectionHeader(ctx, mDetailContainer, getString(R.string.settings_qc_sec_scale), true);

        if (!userFriendly) {
            // 10. Video Grid Scale stepper
            M3QuickToggleRow gridScaleRow = new M3QuickToggleRow(ctx, rowTokens);
            gridScaleRow.setTitle(getString(R.string.video_grid_scale));
            gridScaleRow.setSegmentedPosition(true, false);
            gridScaleRow.bindValuePill(String.format(Locale.US, "%.2gx", uiData.getVideoGridScale()));
            M3QuickToggleRow.OnStepListener stepGridScale = delta -> {
                float next = nextScaleStep(uiData.getVideoGridScale(), delta);
                uiData.setVideoGridScale(next);
                uiData.persistNow();
                gridScaleRow.bindValuePill(String.format(Locale.US, "%.2gx", next));
                markNeedsRestart();
                mLastQuickControlsSignature = buildQuickControlsSignature();
            };
            gridScaleRow.setOnClickListener(v -> stepGridScale.onStep(1));
            gridScaleRow.setOnStepListener(stepGridScale);
            attachReturnToRailOnLeft(gridScaleRow);
            addSpacedRow(gridScaleRow, Math.round(4 * density));
        }

        // 11. UI Scale stepper (last in segmented group)
        M3QuickToggleRow uiScaleRow = new M3QuickToggleRow(ctx, rowTokens);
        uiScaleRow.setTitle(getString(R.string.settings_ui_scale));
        uiScaleRow.setSegmentedPosition(userFriendly, true);
        uiScaleRow.bindValuePill(String.format(Locale.US, "%.2gx", uiData.getUIScale()));
        M3QuickToggleRow.OnStepListener stepUiScale = delta -> {
            float next = nextScaleStep(uiData.getUIScale(), delta);
            uiData.setUIScale(next);
            uiData.persistNow();
            uiScaleRow.bindValuePill(String.format(Locale.US, "%.2gx", next));
            markNeedsRestart();
            mLastQuickControlsSignature = buildQuickControlsSignature();
        };
        uiScaleRow.setOnClickListener(v -> stepUiScale.onStep(1));
        uiScaleRow.setOnStepListener(stepUiScale);
        attachReturnToRailOnLeft(uiScaleRow);
        addSpacedRow(uiScaleRow, Math.round(6 * density));

        if (userFriendly) {
            InlineOptionsRenderer.addInfoMessage(ctx, mDetailContainer, getString(R.string.settings_user_friendly_hint));
        }

        refreshLivePreview();
        mLastQuickControlsSignature = buildQuickControlsSignature();
    }

    private void buildLivePreviewCard(Context ctx, float density) {
        int surfaceHigh = ViewUtil.getThemeColor(ctx, R.attr.m3SurfaceContainerHigh, R.color.m3_grey_surface_container_high);
        int outlineVariant = ViewUtil.getThemeColor(ctx, R.attr.m3OutlineVariant, R.color.m3_grey_outline_variant);
        float cardRadius = ctx.getResources().getDimension(R.dimen.m3_card_large_corner_radius);
        int hairlinePx = ctx.getResources().getDimensionPixelSize(R.dimen.m3_hairline_stroke_width);

        mPreviewCard = new LinearLayout(ctx);
        mPreviewCard.setOrientation(LinearLayout.HORIZONTAL);
        mPreviewCard.setGravity(Gravity.CENTER_VERTICAL);
        mPreviewCard.setPadding(Math.round(16 * density), Math.round(14 * density), Math.round(16 * density), Math.round(14 * density));
        mPreviewCard.setBackground(ViewUtil.createRoundedDrawable(surfaceHigh, outlineVariant, hairlinePx, cardRadius));

        FrameLayout thumbWrapper = new FrameLayout(ctx);
        int thumbW = Math.round(112 * density);
        int thumbH = Math.round(63 * density);
        LinearLayout.LayoutParams thumbLp = new LinearLayout.LayoutParams(thumbW, thumbH);
        thumbLp.setMarginEnd(Math.round(14 * density));

        mPreviewThumb = new View(ctx);
        thumbWrapper.addView(mPreviewThumb, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        mPreviewProgress = new View(ctx);
        FrameLayout.LayoutParams progLp = new FrameLayout.LayoutParams(
                Math.round(92 * density), Math.round(4 * density));
        progLp.gravity = Gravity.BOTTOM | Gravity.START;
        thumbWrapper.addView(mPreviewProgress, progLp);
        mPreviewCard.addView(thumbWrapper, thumbLp);

        LinearLayout infoCol = new LinearLayout(ctx);
        infoCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);

        mPreviewBadge = new TextView(ctx);
        mPreviewBadge.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        mPreviewBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        mPreviewBadge.setText(R.string.settings_preview_label);
        mPreviewBadge.setIncludeFontPadding(false);
        mPreviewBadge.setPadding(Math.round(10 * density), Math.round(4 * density), Math.round(10 * density), Math.round(4 * density));
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeLp.bottomMargin = Math.round(6 * density);
        infoCol.addView(mPreviewBadge, badgeLp);

        mPreviewTitle = new TextView(ctx);
        mPreviewTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        mPreviewTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        mPreviewTitle.setText(R.string.settings_preview_title);
        infoCol.addView(mPreviewTitle);

        mPreviewSubtitle = new TextView(ctx);
        mPreviewSubtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        mPreviewSubtitle.setText(R.string.settings_preview_subtitle);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = Math.round(3 * density);
        infoCol.addView(mPreviewSubtitle, subLp);

        mPreviewCard.addView(infoCol, infoLp);

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = Math.round(14 * density);
        mDetailContainer.addView(mPreviewCard, cardLp);
    }

    private void buildRestartBanner(Context ctx, float density) {
        int primaryContainer = ViewUtil.getThemeColor(ctx, R.attr.m3PrimaryContainer, R.color.m3_grey_primary_container);
        int onPrimaryContainer = ViewUtil.getThemeColor(ctx, R.attr.m3OnPrimaryContainer, R.color.m3_grey_on_primary_container);
        float radius = ctx.getResources().getDimension(R.dimen.m3_card_corner_radius);

        mRestartBanner = new LinearLayout(ctx);
        mRestartBanner.setOrientation(LinearLayout.HORIZONTAL);
        mRestartBanner.setGravity(Gravity.CENTER_VERTICAL);
        mRestartBanner.setPadding(Math.round(14 * density), Math.round(10 * density), Math.round(14 * density), Math.round(10 * density));
        mRestartBanner.setBackground(ViewUtil.createRoundedDrawable(primaryContainer, 0, 0, radius));
        mRestartBanner.setVisibility(mNeedsRestart ? View.VISIBLE : View.GONE);

        TextView msg = new TextView(ctx);
        msg.setText(R.string.settings_apply_restart_hint);
        msg.setTextColor(onPrimaryContainer);
        msg.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        msg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        mRestartBanner.addView(msg, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        M3Button restartBtn = new M3Button(ctx);
        restartBtn.setButtonStyle(M3Button.STYLE_FILLED);
        restartBtn.setText(getString(R.string.settings_restart_now));
        restartBtn.setOnClickListener(v -> Utils.restartTheApp(ctx));
        attachReturnToRailOnLeft(restartBtn);
        mRestartBanner.addView(restartBtn);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Math.round(12 * density);
        mDetailContainer.addView(mRestartBanner, lp);
    }

    private void markNeedsRestart() {
        mNeedsRestart = true;
        if (mRestartBanner != null && mRestartBanner.getVisibility() != View.VISIBLE) {
            mRestartBanner.setVisibility(View.VISIBLE);
            if (getContext() != null) {
                float slidePx = M3Motion.SLIDE_OFFSET_COMPACT_DP * getResources().getDisplayMetrics().density;
                M3Motion.animateEnter(mRestartBanner, 0f, slidePx);
            }
        }
    }

    private void refreshLivePreview() {
        if (!isAdded() || getContext() == null || mPreviewCard == null) {
            return;
        }
        Context ctx = getContext();
        float density = ctx.getResources().getDisplayMetrics().density;
        MainUIData uiData = MainUIData.instance(ctx);

        int surfaceHigh = ViewUtil.getThemeColor(ctx, R.attr.m3SurfaceContainerHigh, R.color.m3_grey_surface_container_high);
        int outlineVariant = ViewUtil.getThemeColor(ctx, R.attr.m3OutlineVariant, R.color.m3_grey_outline_variant);
        int primary = ViewUtil.getThemeColor(ctx, R.attr.m3Primary, R.color.m3_grey_primary);
        int primaryContainer = ViewUtil.getThemeColor(ctx, R.attr.m3PrimaryContainer, R.color.m3_grey_primary_container);
        int onPrimaryContainer = ViewUtil.getThemeColor(ctx, R.attr.m3OnPrimaryContainer, R.color.m3_grey_on_primary_container);
        int onSurface = ViewUtil.getThemeColor(ctx, R.attr.m3OnSurface, R.color.m3_on_surface);
        int onSurfaceVariant = ViewUtil.getThemeColor(ctx, R.attr.m3OnSurfaceVariant, R.color.m3_on_surface_variant);
        M3QuickToggleRow.ThemeTokens rowTokens = M3QuickToggleRow.ThemeTokens.resolve(ctx);
        boolean userFriendly = uiData.isUserFriendlyUiEnabled();

        boolean rounded = uiData.isUiTweakEnabled(MainUIData.UI_TWEAK_ROUNDED_CORNERS);
        float cardRadius = rounded ? ctx.getResources().getDimension(R.dimen.m3_card_large_corner_radius) : 4f * density;
        float thumbRadius = rounded ? 12f * density : 2f * density;
        float pillRadius = ctx.getResources().getDimension(R.dimen.m3_pill_corner_radius);
        int hairlinePx = ctx.getResources().getDimensionPixelSize(R.dimen.m3_hairline_stroke_width);

        mPreviewCard.setBackground(ViewUtil.createRoundedDrawable(surfaceHigh, outlineVariant, hairlinePx, cardRadius));

        GradientDrawable thumbGrad = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{primaryContainer, surfaceHigh});
        thumbGrad.setCornerRadius(thumbRadius);
        mPreviewThumb.setBackground(thumbGrad);

        mPreviewProgress.setBackground(ViewUtil.createRoundedDrawable(primary, 0, 0, pillRadius));
        mPreviewBadge.setBackground(ViewUtil.createRoundedDrawable(primaryContainer, 0, 0, pillRadius));
        mPreviewBadge.setTextColor(onPrimaryContainer);
        mPreviewTitle.setTextColor(onSurface);
        mPreviewSubtitle.setTextColor(onSurfaceVariant);
        mLastQuickControlsSignature = buildQuickControlsSignature();
    }

    // =========================================================================
    // Mode B: Inline Category Settings Panel
    // =========================================================================

    private void buildCategoryDetailPane(SettingsItem item, boolean restoreFocus) {
        Context ctx = requireContext();

        if (isPasswordProtected()) {
            renderLockedDetailPane(ctx, item, restoreFocus);
            return;
        }

        if (item.onClick == null) {
            InlineOptionsRenderer.renderCategoryHeader(ctx, mDetailContainer, item, null, null);
            InlineOptionsRenderer.addInfoMessage(ctx, mDetailContainer, getString(R.string.settings_empty_options));
            return;
        }

        final int requestToken = mDetailRequestToken;
        final boolean[] deliveredSync = {false};
        final boolean[] asyncPlaceholderShown = {false};
        final TextView[] headerSubtitle = new TextView[1];

        AppDialogPresenter dialogPresenter = AppDialogPresenter.instance(ctx);
        dialogPresenter.captureNextDialog((title, categories, onFinish) -> {
            deliveredSync[0] = true;
            if (!isAdded() || getContext() == null || mDetailContainer == null || requestToken != mDetailRequestToken) {
                if (onFinish != null) {
                    onFinish.run();
                }
                return;
            }

            mPendingCategoryOnFinish = onFinish;
            mDetailContainer.removeAllViews();
            InlineOptionsRenderer.renderCategoryHeader(getContext(), mDetailContainer, item, title, headerSubtitle);
            InlineOptionsRenderer.renderCategories(
                    getContext(),
                    mDetailContainer,
                    categories != null ? categories : java.util.Collections.emptyList(),
                    new InlineOptionsRenderer.Host() {
                        @Override
                        public void attachReturnToRailOnLeft(@NonNull View view) {
                            SettingsGridFragment.this.attachReturnToRailOnLeft(view);
                        }

                        @Override
                        public void onOptionsMutated() {
                            refreshRailAndHeaderSummary(item, headerSubtitle[0]);
                        }
                    });
            if (asyncPlaceholderShown[0]) {
                float slidePx = M3Motion.SLIDE_OFFSET_COMPACT_DP * getResources().getDisplayMetrics().density;
                M3Motion.animateEnter(mDetailContainer, slidePx, 0f);
            }
            if (restoreFocus) {
                focusDetailPane();
            }
        });

        item.onClick.run();

        if (!deliveredSync[0] && isAdded() && getContext() != null && mDetailContainer != null && requestToken == mDetailRequestToken) {
            asyncPlaceholderShown[0] = true;
            InlineOptionsRenderer.renderCategoryHeader(ctx, mDetailContainer, item, null, headerSubtitle);
            InlineOptionsRenderer.addInfoMessage(ctx, mDetailContainer, getString(R.string.settings_loading_options));
        }
    }

    private void renderLockedDetailPane(Context ctx, SettingsItem item, boolean restoreFocus) {
        float density = ctx.getResources().getDisplayMetrics().density;
        int surfaceHigh = ViewUtil.getThemeColor(ctx, R.attr.m3SurfaceContainerHigh, R.color.m3_grey_surface_container_high);
        int outlineVariant = ViewUtil.getThemeColor(ctx, R.attr.m3OutlineVariant, R.color.m3_grey_outline_variant);
        int onSurface = ViewUtil.getThemeColor(ctx, R.attr.m3OnSurface, R.color.m3_on_surface);
        int onSurfaceVariant = ViewUtil.getThemeColor(ctx, R.attr.m3OnSurfaceVariant, R.color.m3_on_surface_variant);
        M3QuickToggleRow.ThemeTokens rowTokens = M3QuickToggleRow.ThemeTokens.resolve(ctx);
        float cardRadius = ctx.getResources().getDimension(R.dimen.m3_card_corner_radius);
        int hairlinePx = ctx.getResources().getDimensionPixelSize(R.dimen.m3_hairline_stroke_width);

        InlineOptionsRenderer.renderCategoryHeader(ctx, mDetailContainer, item, null, null);

        LinearLayout lockCard = new LinearLayout(ctx);
        lockCard.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(18 * density);
        lockCard.setPadding(pad, pad, pad, pad);
        lockCard.setClipChildren(false);
        lockCard.setClipToPadding(false);
        lockCard.setBackground(ViewUtil.createRoundedDrawable(surfaceHigh, outlineVariant, hairlinePx, cardRadius));

        TextView titleView = new TextView(ctx);
        titleView.setText(R.string.settings_locked_title);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        titleView.setTextColor(onSurface);
        lockCard.addView(titleView);

        TextView msgView = new TextView(ctx);
        msgView.setText(R.string.settings_locked_message);
        msgView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        msgView.setTextColor(onSurfaceVariant);
        LinearLayout.LayoutParams msgLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        msgLp.topMargin = Math.round(6 * density);
        msgLp.bottomMargin = Math.round(14 * density);
        lockCard.addView(msgView, msgLp);

        M3Button unlockBtn = new M3Button(ctx);
        unlockBtn.setButtonStyle(M3Button.STYLE_FILLED);
        unlockBtn.setIcon(R.drawable.ic_m3_chevron_right);
        unlockBtn.setText(getString(R.string.settings_unlock));
        unlockBtn.setOnClickListener(v -> promptPasswordAndUnlock(true));
        attachReturnToRailOnLeft(unlockBtn);
        lockCard.addView(unlockBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        addSpacedRow(lockCard, Math.round(14 * density));
        if (restoreFocus) {
            focusDetailPane();
        }
    }

    private boolean isPasswordProtected() {
        if (getContext() == null || mPasswordUnlocked) {
            return false;
        }
        return GeneralData.instance(getContext()).getSettingsPassword() != null;
    }

    private void promptPasswordAndUnlock(boolean focusAfterUnlock) {
        if (getContext() == null) {
            return;
        }
        String password = GeneralData.instance(getContext()).getSettingsPassword();
        if (password == null) {
            mPasswordUnlocked = true;
            renderSelectedDetail(true);
            if (focusAfterUnlock) {
                focusDetailPane();
            }
            return;
        }
        SimpleEditDialog.showPassword(
                getContext(),
                getContext().getString(R.string.enter_settings_password),
                null,
                newValue -> {
                    if (Utils.passwordMatch(password, newValue)) {
                        mPasswordUnlocked = true;
                        renderSelectedDetail(true);
                        if (focusAfterUnlock) {
                            focusDetailPane();
                        }
                        return true;
                    }
                    return false;
                });
    }

    private void refreshRailAndHeaderSummary(SettingsItem item, @Nullable TextView subtitleView) {
        if (!isAdded() || getContext() == null) {
            return;
        }
        if (subtitleView != null) {
            String summary = SettingsHubHelper.getSubtitleSummary(getContext(), item);
            if (!TextUtils.isEmpty(summary)) {
                subtitleView.setText(summary);
                subtitleView.setVisibility(View.VISIBLE);
            } else {
                subtitleView.setVisibility(View.GONE);
            }
        }
        if (mRailAdapter != null && mRailList != null && !mRailList.hasFocus()
                && mSelectedRailPosition >= 0 && mSelectedRailPosition < mRailEntries.size()) {
            mRailAdapter.notifyItemChanged(mSelectedRailPosition);
        }
        mLastRailStateSignature = buildRailSummarySignature();
    }

    private String buildRailSummarySignature() {
        if (!isAdded() || getContext() == null) {
            return "";
        }
        Context ctx = getContext();
        Account account = MediaServiceManager.instance().getSelectedAccount();
        String accountName = account != null ? account.getName() : "";
        Locale locale = LocaleUtility.getCurrentLocale(ctx);
        MainUIData uiData = MainUIData.instance(ctx);
        ColorScheme scheme = uiData.getColorScheme();
        PlayerData playerData = PlayerData.instance(ctx);
        FormatItem format = playerData.getFormat(FormatItem.TYPE_VIDEO);
        GeneralData generalData = GeneralData.instance(ctx);
        SearchData searchData = SearchData.instance(ctx);
        RemoteControlData remoteData = RemoteControlData.instance(ctx);
        SponsorBlockData sb = SponsorBlockData.instance(ctx);
        DeArrowData da = DeArrowData.instance(ctx);
        return mRawItems.size()
                + "|" + uiData.isUserFriendlyUiEnabled()
                + "|" + accountName
                + "|" + locale.getLanguage() + "_" + locale.getCountry()
                + "|" + (scheme != null ? scheme.nameResId : 0)
                + "|" + SidebarService.instance(ctx).getBootSectionId()
                + "|" + SettingsHubHelper.countActiveContentFilters(ctx)
                + "|" + searchData.getSpeechRecognizerType()
                + "|" + (format != null && format.isPreset() ? format.getHeight() : 0)
                + "|" + playerData.getSpeed()
                + "|" + playerData.getUiHideTimeoutSec()
                + "|" + playerData.isAfrEnabled()
                + "|" + (playerData.getSubtitleStyle() != null ? playerData.getSubtitleStyle().nameResId : 0)
                + "|" + sb.isSponsorBlockEnabled()
                + "|" + da.isReplaceTitlesEnabled()
                + "|" + da.isReplaceThumbnailsEnabled()
                + "|" + uiData.isUnlocalizedTitlesEnabled()
                + "|" + remoteData.isDeviceLinkEnabled()
                + "|" + remoteData.isDialEnabled()
                + "|" + SettingsHubHelper.countActiveKeyRemaps(ctx)
                + "|" + (generalData.getSettingsPassword() != null)
                + "|" + generalData.isChildModeEnabled()
                + "|" + generalData.getHistoryState()
                + "|" + generalData.getLocalDriveBackupFreqDays()
                + "|" + generalData.getGDriveBackupFreqDays();
    }

    private String buildQuickControlsSignature() {
        if (!isAdded() || getContext() == null) {
            return "";
        }
        Context ctx = getContext();
        MainUIData uiData = MainUIData.instance(ctx);
        GeneralData generalData = GeneralData.instance(ctx);
        ColorScheme scheme = uiData.getColorScheme();
        return (scheme != null ? scheme.nameResId : 0)
                + "|" + uiData.getAccentColor()
                + "|" + uiData.getCardPreviewType()
                + "|" + generalData.isGlobalClockEnabled()
                + "|" + uiData.isUiTweakEnabled(MainUIData.UI_TWEAK_ROUNDED_CORNERS)
                + "|" + uiData.isTvRedesignEnabled()
                + "|" + uiData.isUserFriendlyUiEnabled()
                + "|" + uiData.isCardMultilineTitleEnabled()
                + "|" + uiData.getVideoGridScale()
                + "|" + uiData.getUIScale()
                + "|" + mNeedsRestart;
    }

    private void refreshRailPreservingQuickControls() {
        if (!isAdded() || getContext() == null) {
            return;
        }
        mRailEntries.clear();
        mRailEntries.addAll(SettingsHubHelper.buildRailEntries(getContext(), mRawItems));
        mLastRailStateSignature = buildRailSummarySignature();
        mSelectedRailPosition = 0;
        if (mRailAdapter != null) {
            mRailAdapter.notifyDataSetChanged();
        }
    }

    @Nullable
    private View findQuickToggleByTitle(ViewGroup group, String titleText) {
        if (titleText == null) {
            return null;
        }
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof M3QuickToggleRow && child.isFocusable()) {
                if (child instanceof ViewGroup && containsText((ViewGroup) child, titleText)) {
                    return child;
                }
            }
        }
        return null;
    }

    private boolean containsText(ViewGroup group, String needle) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View c = group.getChildAt(i);
            if (c instanceof TextView && needle.equals(String.valueOf(((TextView) c).getText()))) {
                return true;
            } else if (c instanceof ViewGroup && containsText((ViewGroup) c, needle)) {
                return true;
            }
        }
        return false;
    }

    private void flushPendingCategoryFinish() {
        if (mPendingCategoryOnFinish != null) {
            Runnable callback = mPendingCategoryOnFinish;
            mPendingCategoryOnFinish = null;
            callback.run();
        }
    }

    private void addSpacedRow(View view, int bottomMarginPx) {
        int sideMarginPx = Math.round(3 * getResources().getDisplayMetrics().density);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart(sideMarginPx);
        lp.setMarginEnd(sideMarginPx);
        lp.bottomMargin = bottomMarginPx;
        mDetailContainer.addView(view, lp);
    }

    private float nextScaleStep(float current, int delta) {
        float[] steps = MainUISettingsPresenter.QUICK_SCALE_STEPS;
        if (delta < 0) {
            for (int i = steps.length - 1; i >= 0; i--) {
                if (steps[i] < current - 0.03f) {
                    return steps[i];
                }
            }
            return steps[steps.length - 1];
        }
        for (int i = 0; i < steps.length; i++) {
            if (steps[i] > current + 0.03f) {
                return steps[i];
            }
        }
        return steps[0];
    }

    // =========================================================================
    // Left Rail Adapter (Segmented M3 Expressive List)
    // =========================================================================

    private final class RailAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private final int mPrimaryColor;
        private final int mRestingBg;
        private final int mActiveBg;
        private final int mFocusedBg;
        private final int mOutline;
        private final int mOnSurface;
        private final int mOnSurfaceVariant;
        private final int mOnSecondary;
        private final int mOnPrimaryContainer;
        private final float mOuterRadius;
        private final float mInnerRadius;
        private final int mFocusStrokePx;

        private final float[] mRadiiSingle;
        private final float[] mRadiiTop;
        private final float[] mRadiiMiddle;
        private final float[] mRadiiBottom;

        RailAdapter(@NonNull Context ctx) {
            mPrimaryColor = ViewUtil.getThemeColor(ctx, R.attr.m3Primary, R.color.m3_grey_primary);
            mRestingBg = ViewUtil.getThemeColor(ctx, R.attr.m3SurfaceContainer, R.color.m3_grey_surface_container);
            mActiveBg = ViewUtil.getThemeColor(ctx, R.attr.m3PrimaryContainer, R.color.m3_grey_primary_container);
            mFocusedBg = ViewUtil.getThemeColor(ctx, R.attr.m3SecondaryContainer, R.color.m3_grey_secondary_container);
            mOutline = ViewUtil.getThemeColor(ctx, R.attr.m3Outline, R.color.m3_grey_outline);
            mOnSurface = ViewUtil.getThemeColor(ctx, R.attr.m3OnSurface, R.color.m3_on_surface);
            mOnSurfaceVariant = ViewUtil.getThemeColor(ctx, R.attr.m3OnSurfaceVariant, R.color.m3_on_surface_variant);
            mOnSecondary = ViewUtil.getThemeColor(ctx, R.attr.m3OnSecondaryContainer, R.color.m3_grey_on_secondary_container);
            mOnPrimaryContainer = ViewUtil.getThemeColor(ctx, R.attr.m3OnPrimaryContainer, R.color.m3_grey_on_primary_container);
            mOuterRadius = ctx.getResources().getDimension(R.dimen.m3_card_corner_radius);
            mInnerRadius = ctx.getResources().getDimension(R.dimen.m3_segment_inner_corner_radius);
            mFocusStrokePx = ctx.getResources().getDimensionPixelSize(R.dimen.m3_focus_stroke_width);
            mRadiiSingle = M3Motion.buildSegmentedRadii(mOuterRadius, mInnerRadius, true, true);
            mRadiiTop = M3Motion.buildSegmentedRadii(mOuterRadius, mInnerRadius, true, false);
            mRadiiMiddle = M3Motion.buildSegmentedRadii(mOuterRadius, mInnerRadius, false, false);
            mRadiiBottom = M3Motion.buildSegmentedRadii(mOuterRadius, mInnerRadius, false, true);
        }

        private float[] getSegmentedRadii(boolean isFirst, boolean isLast) {
            if (isFirst && isLast) return mRadiiSingle;
            if (isFirst) return mRadiiTop;
            if (isLast) return mRadiiBottom;
            return mRadiiMiddle;
        }

        @Override
        public void onViewRecycled(@NonNull RecyclerView.ViewHolder holder) {
            super.onViewRecycled(holder);
            M3Motion.resetOnUnbind(holder.itemView);
        }

        @Override
        public int getItemViewType(int position) {
            return mRailEntries.get(position).type;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LayoutInflater inflater = LayoutInflater.from(parent.getContext());
            if (viewType == RailEntry.TYPE_HEADER) {
                View v = inflater.inflate(R.layout.settings_hub_section_header, parent, false);
                return new HeaderVH(v);
            }
            View v = inflater.inflate(R.layout.settings_hub_rail_item, parent, false);
            return new ItemVH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            RailEntry entry = mRailEntries.get(position);

            if (holder instanceof HeaderVH) {
                TextView tv = (TextView) holder.itemView;
                tv.setText(entry.headerTitle);
                tv.setTextColor(mPrimaryColor);
                return;
            }

            if (holder instanceof ItemVH) {
                ItemVH vh = (ItemVH) holder;
                vh.bind(entry, position);
            }
        }

        @Override
        public int getItemCount() {
            return mRailEntries.size();
        }

        final class HeaderVH extends RecyclerView.ViewHolder {
            HeaderVH(View itemView) {
                super(itemView);
            }
        }

        final class ItemVH extends RecyclerView.ViewHolder {
            final ImageView icon;
            final TextView title;
            final TextView subtitle;
            final ImageView chevron;
            private float[] mBoundRadii;

            ItemVH(View itemView) {
                super(itemView);
                icon = itemView.findViewById(R.id.settings_rail_icon);
                title = itemView.findViewById(R.id.settings_rail_item_title);
                subtitle = itemView.findViewById(R.id.settings_rail_item_subtitle);
                chevron = itemView.findViewById(R.id.settings_rail_chevron);

                itemView.setOnFocusChangeListener((v, focused) -> {
                    int adapterPos = getAdapterPosition();
                    if (adapterPos == RecyclerView.NO_POSITION) {
                        return;
                    }
                    if (focused) {
                        onRailEntryFocused(adapterPos);
                    }
                    applyRailItemVisual(adapterPos, focused, true);
                    M3Motion.animateFocusScale(v, focused, M3Motion.FOCUS_SCALE_SUBTLE);
                });
                itemView.setOnClickListener(v -> {
                    int adapterPos = getAdapterPosition();
                    if (adapterPos != RecyclerView.NO_POSITION) {
                        onRailEntryClicked(adapterPos);
                    }
                });
                itemView.setOnKeyListener((v, keyCode, event) -> {
                    if (event.getAction() == KeyEvent.ACTION_DOWN) {
                        int adapterPos = getAdapterPosition();
                        boolean isRtl = ViewCompat.getLayoutDirection(v) == ViewCompat.LAYOUT_DIRECTION_RTL;
                        int towardEndKey = isRtl ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT;
                        if (keyCode == KeyEvent.KEYCODE_DPAD_UP
                                && adapterPos != RecyclerView.NO_POSITION
                                && adapterPos == findFirstFocusableRailPosition()
                                && mBackButton != null) {
                            return mBackButton.requestFocus();
                        }
                        if (keyCode == towardEndKey) {
                            focusDetailPane();
                            return true;
                        }
                    }
                    return false;
                });
            }

            void refreshSelectionState(int position) {
                if (mBoundRadii == null) {
                    return;
                }
                applyRailItemVisual(position, itemView.hasFocus(), false);
            }

            private void applyRailItemVisual(int position, boolean focused, boolean animate) {
                boolean isSelected = position == mSelectedRailPosition;
                int restingFill = isSelected ? mActiveBg : mRestingBg;
                int restingTitle = isSelected ? mOnPrimaryContainer : mOnSurface;
                int restingSub = isSelected ? ColorUtils.setAlphaComponent(mOnPrimaryContainer, 210) : mOnSurfaceVariant;

                if (!animate) {
                    M3Motion.cancelFocusAnimations(itemView);
                }
                M3Motion.applyCardFocusTransition(
                        itemView,
                        focused,
                        focused ? restingFill : mFocusedBg,
                        focused ? mFocusedBg : restingFill,
                        focused ? Color.TRANSPARENT : mOutline,
                        focused ? mOutline : Color.TRANSPARENT,
                        focused ? 0 : mFocusStrokePx,
                        focused ? mFocusStrokePx : 0,
                        mOuterRadius,
                        mBoundRadii,
                        (fraction, currentFill) -> {
                            int tColor = ColorUtils.blendARGB(restingTitle, mOnSecondary, focused ? fraction : 1f - fraction);
                            int sColor = ColorUtils.blendARGB(restingSub, ColorUtils.setAlphaComponent(mOnSecondary, 200), focused ? fraction : 1f - fraction);
                            title.setTextColor(tColor);
                            subtitle.setTextColor(sColor);
                            M3Motion.setImageTint(icon, tColor);
                            M3Motion.setImageTint(chevron, sColor);
                        });
            }

            void bind(RailEntry entry, int position) {
                Context ctx = itemView.getContext();
                mBoundRadii = getSegmentedRadii(entry.isFirstInGroup, entry.isLastInGroup);

                if (entry.type == RailEntry.TYPE_QUICK_CONTROLS) {
                    title.setText(R.string.settings_quick_controls);
                    subtitle.setText(R.string.settings_quick_controls_subtitle);
                    subtitle.setVisibility(View.VISIBLE);
                    icon.setImageDrawable(ContextCompat.getDrawable(ctx, R.drawable.ic_m3_tune));
                } else if (entry.settingsItem != null) {
                    title.setText(entry.settingsItem.title);
                    String sub = SettingsHubHelper.getSubtitleSummary(ctx, entry.settingsItem);
                    if (!TextUtils.isEmpty(sub)) {
                        subtitle.setText(sub);
                        subtitle.setVisibility(View.VISIBLE);
                    } else {
                        subtitle.setVisibility(View.GONE);
                    }
                    if (entry.settingsItem.imageResId > 0) {
                        icon.setImageDrawable(ContextCompat.getDrawable(ctx, entry.settingsItem.imageResId));
                    } else {
                        icon.setImageDrawable(null);
                    }
                }

                applyRailItemVisual(position, itemView.hasFocus(), false);

                int firstFocusablePos = findFirstFocusableRailPosition();
                itemView.setNextFocusUpId(position == firstFocusablePos ? R.id.settings_back_button : View.NO_ID);
            }
        }
    }
}
