/*
 * Copyright (C) 2015 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License
 */

package com.liskovsoft.smartyoutubetv2.tv.ui.mod.leanback.preference;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Checkable;
import android.widget.CompoundButton;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.collection.ArraySet;
import androidx.core.widget.CompoundButtonCompat;
import androidx.leanback.widget.VerticalGridView;
import androidx.preference.DialogPreference;
import androidx.preference.ListPreference;
import androidx.preference.MultiSelectListPreference;
import androidx.recyclerview.widget.RecyclerView;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.smartyoutubetv2.tv.ui.dialogs.AppDialogFragment;
import com.liskovsoft.smartyoutubetv2.tv.ui.mod.clickable.LinkifyCompat;
import com.liskovsoft.smartyoutubetv2.tv.ui.mod.clickable.LinkifyCompat.LinkifyClickHandler;
import com.liskovsoft.smartyoutubetv2.tv.util.M3Motion;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public class LeanbackListPreferenceDialogFragment extends LeanbackPreferenceDialogFragment {

    private static final Typeface TYPEFACE_MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private static final Typeface TYPEFACE_BOLD = Typeface.create("sans-serif-medium", Typeface.BOLD);

    private static final String SAVE_STATE_IS_MULTI =
            "LeanbackListPreferenceDialogFragment.isMulti";
    private static final String SAVE_STATE_ENTRIES = "LeanbackListPreferenceDialogFragment.entries";
    private static final String SAVE_STATE_ENTRY_VALUES =
            "LeanbackListPreferenceDialogFragment.entryValues";
    private static final String SAVE_STATE_TITLE = "LeanbackListPreferenceDialogFragment.title";
    private static final String SAVE_STATE_MESSAGE = "LeanbackListPreferenceDialogFragment.message";
    private static final String SAVE_STATE_INITIAL_SELECTIONS =
            "LeanbackListPreferenceDialogFragment.initialSelections";
    private static final String SAVE_STATE_INITIAL_SELECTION =
            "LeanbackListPreferenceDialogFragment.initialSelection";

    private boolean mMulti;
    protected CharSequence[] mEntries;
    protected CharSequence[] mEntryValues;
    private CharSequence mDialogTitle;
    private CharSequence mDialogMessage;
    private int mDialogLayoutRes;
    protected Set<String> mInitialSelections;
    protected String mInitialSelection;
    protected boolean mIsTransparent;

    public static LeanbackListPreferenceDialogFragment newInstanceSingle(String key) {
        final Bundle args = new Bundle(1);
        args.putString(ARG_KEY, key);

        final LeanbackListPreferenceDialogFragment
                fragment = new LeanbackListPreferenceDialogFragment();
        fragment.setArguments(args);

        return fragment;
    }

    public static LeanbackListPreferenceDialogFragment newInstanceMulti(String key) {
        final Bundle args = new Bundle(1);
        args.putString(ARG_KEY, key);

        final LeanbackListPreferenceDialogFragment
                fragment = new LeanbackListPreferenceDialogFragment();
        fragment.setArguments(args);

        return fragment;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (savedInstanceState == null) {
            final DialogPreference preference = getPreference();
            mDialogTitle = preference.getDialogTitle();
            mDialogMessage = preference.getDialogMessage();
            mDialogLayoutRes = preference.getDialogLayoutResource();

            if (preference instanceof ListPreference) {
                mMulti = false;
                mEntries = ((ListPreference) preference).getEntries();
                mEntryValues = ((ListPreference) preference).getEntryValues();
                mInitialSelection = ((ListPreference) preference).getValue();
            } else if (preference instanceof MultiSelectListPreference) {
                mMulti = true;
                mEntries = ((MultiSelectListPreference) preference).getEntries();
                mEntryValues = ((MultiSelectListPreference) preference).getEntryValues();
                mInitialSelections = ((MultiSelectListPreference) preference).getValues();
            } else {
                throw new IllegalArgumentException("Preference must be a ListPreference or "
                        + "MultiSelectListPreference");
            }
        } else {
            mDialogTitle = savedInstanceState.getCharSequence(SAVE_STATE_TITLE);
            mDialogMessage = savedInstanceState.getCharSequence(SAVE_STATE_MESSAGE);
            mMulti = savedInstanceState.getBoolean(SAVE_STATE_IS_MULTI);
            mEntries = savedInstanceState.getCharSequenceArray(SAVE_STATE_ENTRIES);
            mEntryValues = savedInstanceState.getCharSequenceArray(SAVE_STATE_ENTRY_VALUES);
            if (mMulti) {
                final String[] initialSelections = savedInstanceState.getStringArray(
                        SAVE_STATE_INITIAL_SELECTIONS);
                mInitialSelections = new ArraySet<>(
                        initialSelections != null ? initialSelections.length : 0);
                if (initialSelections != null) {
                    Collections.addAll(mInitialSelections, initialSelections);
                }
            } else {
                mInitialSelection = savedInstanceState.getString(SAVE_STATE_INITIAL_SELECTION);
            }
        }
    }

    @Override
    public void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putCharSequence(SAVE_STATE_TITLE, mDialogTitle);
        outState.putCharSequence(SAVE_STATE_MESSAGE, mDialogMessage);
        outState.putBoolean(SAVE_STATE_IS_MULTI, mMulti);
        outState.putCharSequenceArray(SAVE_STATE_ENTRIES, mEntries);
        outState.putCharSequenceArray(SAVE_STATE_ENTRY_VALUES, mEntryValues);
        if (mMulti) {
            outState.putStringArray(SAVE_STATE_INITIAL_SELECTIONS,
                    mInitialSelections.toArray(new String[mInitialSelections.size()]));
        } else {
            outState.putString(SAVE_STATE_INITIAL_SELECTION, mInitialSelection);
        }
    }

    @SuppressLint("WrongConstant")
    @Override
    public @Nullable View onCreateView(LayoutInflater inflater, ViewGroup container,
            Bundle savedInstanceState) {
        final View view = inflater.inflate(androidx.leanback.preference.R.layout.leanback_list_preference_fragment, container,
                false);
        final VerticalGridView verticalGridView =
                (VerticalGridView) view.findViewById(android.R.id.list);

        verticalGridView.setWindowAlignment(VerticalGridView.WINDOW_ALIGN_BOTH_EDGE);
        verticalGridView.setFocusScrollStrategy(VerticalGridView.FOCUS_SCROLL_ALIGNED);
        verticalGridView.setAdapter(onCreateAdapter());
        verticalGridView.requestFocus();

        final CharSequence title = mDialogTitle;
        if (!TextUtils.isEmpty(title)) {
            final TextView titleView = (TextView) view.findViewById(androidx.leanback.preference.R.id.decor_title);
            if (titleView != null) {
                titleView.setText(title);
            }
        }

        final CharSequence message = mDialogMessage;
        if (!TextUtils.isEmpty(message)) {
            final TextView messageView = (TextView) view.findViewById(android.R.id.message);

            // Modified. Make textView focusable and clickable.
            //messageView.setAutoLinkMask(Linkify.WEB_URLS);
            //messageView.setMovementMethod(LinkMovementMethod.getInstance()); // allow to move if no links in desc
            //messageView.setLinksClickable(true); // NOTE: don't prevent click actions

            if (messageView != null) {
                messageView.setFocusable(true);
                messageView.setVisibility(View.VISIBLE);
                if (ViewUtil.isTvRedesignEnabled(messageView.getContext())) {
                    messageView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
                    messageView.setTextColor(ViewUtil.getThemeColor(
                            messageView.getContext(),
                            com.liskovsoft.smartyoutubetv2.tv.R.attr.m3OnSurface,
                            com.liskovsoft.smartyoutubetv2.tv.R.color.m3_on_surface));
                    messageView.setLinkTextColor(ViewUtil.getThemeColor(
                            messageView.getContext(),
                            com.liskovsoft.smartyoutubetv2.tv.R.attr.m3Primary,
                            com.liskovsoft.smartyoutubetv2.tv.R.color.m3_grey_primary));
                }
                messageView.setText(message);

                LinkifyCompat.addLinks(messageView, LinkifyCompat.WEB_URLS | LinkifyCompat.TIME_CODES, new LinkifyClickHandler() {
                    private final Context context = messageView.getContext();

                    @Override
                    public void onUrlClick(String link) {
                        Utils.openUrlInternally(context, Uri.parse(link));
                    }

                    @Override
                    public void onTimeClick(String timeCode) {
                        PlaybackPresenter.instance(context).setPosition(timeCode);
                    }
                });
            }

            // Modified. Remove other views.
            ViewGroup parent = (ViewGroup) verticalGridView.getParent();
            if (parent != null) {
                parent.removeView(verticalGridView);
            }
        }

        View parentView = getParentFragment() != null ? getParentFragment().getView() : null;
        if (mIsTransparent) {
            ViewUtil.enableTransparentDialog(getActivity(), parentView);
            ViewUtil.enableTransparentDialog(getActivity(), view);
        } else {
            AppDialogFragment.applyM3SideSheetStyling(getActivity(), parentView, view);
        }

        return view;
    }

    public void enableTransparent(boolean enable) {
        mIsTransparent = enable;
    }

    public RecyclerView.Adapter<ViewHolder> onCreateAdapter() {
        //final DialogPreference preference = getPreference();
        if (mMulti) {
            return new AdapterMulti(mEntries, mEntryValues, mInitialSelections);
        } else {
            return new AdapterSingle(mEntries, mEntryValues, mInitialSelection);
        }
    }

    public class AdapterSingle extends RecyclerView.Adapter<ViewHolder>
            implements ViewHolder.OnItemClickListener {

        private final CharSequence[] mEntries;
        protected final CharSequence[] mEntryValues;
        protected CharSequence mSelectedValue;

        public AdapterSingle(CharSequence[] entries, CharSequence[] entryValues,
                CharSequence selectedValue) {
            mEntries = entries;
            mEntryValues = entryValues;
            mSelectedValue = selectedValue;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            Context context = parent.getContext();
            final LayoutInflater inflater = LayoutInflater.from(context);
            final View view = inflater.inflate(androidx.leanback.preference.R.layout.leanback_list_preference_item_single,
                    parent, false);
            ViewHolder holder = new ViewHolder(view, this);
            applyDynamicButtonTint(context, holder.getWidgetView());
            applyListItemTitleStyle(context, holder.getTitleView());
            return holder;
        }

        @Override
        public void onBindViewHolder(ViewHolder holder, int position) {
            boolean checked = mEntryValues[position].equals(mSelectedValue);
            holder.getWidgetView().setChecked(checked);
            holder.getTitleView().setText(mEntries[position]);
            applySelectionStyle(holder, checked, mIsTransparent);
        }

        @Override
        public int getItemCount() {
            return mEntries.length;
        }
        
        @Override
        public void onItemClick(ViewHolder viewHolder) {
            final int index = viewHolder.getAdapterPosition();
            if (index == RecyclerView.NO_POSITION) {
                return;
            }
            final CharSequence prevSelected = mSelectedValue;
            final CharSequence entry = mEntryValues[index];
            final ListPreference preference = (ListPreference) getPreference();
            if (index >= 0 && preference != null) {
                String value = mEntryValues[index].toString();
                if (preference.callChangeListener(value)) {
                    preference.setValue(value);
                    mSelectedValue = entry;
                }
            }

            if (getFragmentManager() != null) {
                getFragmentManager().popBackStack();
            }

            int prevIndex = -1;
            if (prevSelected != null) {
                for (int i = 0; i < mEntryValues.length; i++) {
                    if (prevSelected.equals(mEntryValues[i])) {
                        prevIndex = i;
                        break;
                    }
                }
            }
            if (prevIndex >= 0 && prevIndex != index) {
                notifyItemChanged(prevIndex);
            }
            notifyItemChanged(index);
        }
    }

    public class AdapterMulti extends RecyclerView.Adapter<ViewHolder>
            implements ViewHolder.OnItemClickListener {

        private final CharSequence[] mEntries;
        private final CharSequence[] mEntryValues;
        protected final Set<String> mSelections;

        public AdapterMulti(CharSequence[] entries, CharSequence[] entryValues,
                Set<String> initialSelections) {
            mEntries = entries;
            mEntryValues = entryValues;
            mSelections = new HashSet<>(initialSelections);
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            Context context = parent.getContext();
            final LayoutInflater inflater = LayoutInflater.from(context);
            final View view = inflater.inflate(androidx.leanback.preference.R.layout.leanback_list_preference_item_multi, parent,
                    false);
            ViewHolder holder = new ViewHolder(view, this);
            applyDynamicButtonTint(context, holder.getWidgetView());
            applyListItemTitleStyle(context, holder.getTitleView());
            return holder;
        }

        @Override
        public void onBindViewHolder(ViewHolder holder, int position) {
            boolean checked = mSelections.contains(mEntryValues[position].toString());
            holder.getWidgetView().setChecked(checked);
            holder.getTitleView().setText(mEntries[position]);
            applySelectionStyle(holder, checked, mIsTransparent);
        }

        @Override
        public int getItemCount() {
            return mEntries.length;
        }

        @Override
        public void onItemClick(ViewHolder viewHolder) {
            final int index = viewHolder.getAdapterPosition();
            if (index == RecyclerView.NO_POSITION) {
                return;
            }
            final String entry = mEntryValues[index].toString();
            if (mSelections.contains(entry)) {
                mSelections.remove(entry);
            } else {
                mSelections.add(entry);
            }
            final MultiSelectListPreference multiSelectListPreference
                    = (MultiSelectListPreference) getPreference();
            // Pass copies of the set to callChangeListener and setValues to avoid mutations
            // MOD: npe fix
            if (multiSelectListPreference != null && multiSelectListPreference.callChangeListener(new HashSet<>(mSelections))) {
                multiSelectListPreference.setValues(new HashSet<>(mSelections));
                mInitialSelections = mSelections;
            } else {
                // Change refused, back it out
                if (mSelections.contains(entry)) {
                    mSelections.remove(entry);
                } else {
                    mSelections.add(entry);
                }
            }

            notifyItemChanged(index);
        }
    }

    protected static void applyListItemTitleStyle(Context context, @Nullable TextView titleView) {
        if (context == null || titleView == null || !ViewUtil.isTvRedesignEnabled(context)) {
            return;
        }
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        titleView.setTypeface(TYPEFACE_MEDIUM);
        titleView.setTextColor(ViewUtil.getThemeColor(
                context,
                com.liskovsoft.smartyoutubetv2.tv.R.attr.m3OnSurface,
                com.liskovsoft.smartyoutubetv2.tv.R.color.m3_on_surface));
    }

    protected static void applySelectionStyle(@Nullable ViewHolder holder, boolean checked, boolean isTransparent) {
        if (holder == null || holder.itemView == null) {
            return;
        }
        Context context = holder.itemView.getContext();
        if (context == null || !ViewUtil.isTvRedesignEnabled(context)) {
            return;
        }
        View row = holder.itemView;
        row.setActivated(checked);

        boolean focused = row.hasFocus();
        TextView titleView = holder.getTitleView();
        int onSurface = ViewUtil.getThemeColor(
                context,
                com.liskovsoft.smartyoutubetv2.tv.R.attr.m3OnSurface,
                com.liskovsoft.smartyoutubetv2.tv.R.color.m3_on_surface);
        int onSecondaryContainer = ViewUtil.getThemeColor(
                context,
                com.liskovsoft.smartyoutubetv2.tv.R.attr.m3OnSecondaryContainer,
                com.liskovsoft.smartyoutubetv2.tv.R.color.m3_grey_on_secondary_container);
        int onPrimaryContainer = ViewUtil.getThemeColor(
                context,
                com.liskovsoft.smartyoutubetv2.tv.R.attr.m3OnPrimaryContainer,
                com.liskovsoft.smartyoutubetv2.tv.R.color.m3_grey_on_primary_container);

        if (titleView != null) {
            titleView.setTypeface(checked ? TYPEFACE_BOLD : TYPEFACE_MEDIUM);
            if (isTransparent) {
                titleView.setTextColor(checked ? onPrimaryContainer : onSurface);
            } else {
                titleView.setTextColor(checked ? onPrimaryContainer : (focused ? onSecondaryContainer : onSurface));
            }
        }

        if (isTransparent) {
            return;
        }

        int primaryContainer = ViewUtil.getThemeColor(
                context,
                com.liskovsoft.smartyoutubetv2.tv.R.attr.m3PrimaryContainer,
                com.liskovsoft.smartyoutubetv2.tv.R.color.m3_grey_primary_container);
        int surfaceContainer = ViewUtil.getThemeColor(
                context,
                com.liskovsoft.smartyoutubetv2.tv.R.attr.m3SurfaceContainer,
                com.liskovsoft.smartyoutubetv2.tv.R.color.m3_grey_surface_container);
        int secondaryContainer = ViewUtil.getThemeColor(
                context,
                com.liskovsoft.smartyoutubetv2.tv.R.attr.m3SecondaryContainer,
                com.liskovsoft.smartyoutubetv2.tv.R.color.m3_grey_secondary_container);
        int outline = ViewUtil.getThemeColor(
                context,
                com.liskovsoft.smartyoutubetv2.tv.R.attr.m3Outline,
                com.liskovsoft.smartyoutubetv2.tv.R.color.m3_grey_outline);
        int strokeWidthPx = ViewUtil.getTvFocusStrokePx(context);
        float outerItemRadius = context.getResources().getDimension(
                com.liskovsoft.smartyoutubetv2.tv.R.dimen.m3_card_corner_radius);

        int targetFill = checked ? primaryContainer : (focused ? secondaryContainer : surfaceContainer);
        int targetStroke = focused ? outline : Color.TRANSPARENT;
        int targetStrokePx = focused ? strokeWidthPx : 0;

        M3Motion.applyCardFocusTransition(
                row,
                focused,
                targetFill,
                targetFill,
                targetStroke,
                targetStroke,
                targetStrokePx,
                targetStrokePx,
                outerItemRadius,
                null,
                null);
    }

    protected static void applyDynamicButtonTint(Context context, Checkable widgetView) {
        if (context == null || !(widgetView instanceof CompoundButton)) {
            return;
        }
        int primary = ViewUtil.getThemeColor(
                context,
                com.liskovsoft.smartyoutubetv2.tv.R.attr.m3Primary,
                com.liskovsoft.smartyoutubetv2.tv.R.color.m3_grey_primary);
        int onSurfaceVariant = ViewUtil.getTvOnSurfaceVariantColor(context);
        ColorStateList tint = new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                new int[]{primary, onSurfaceVariant});
        CompoundButtonCompat.setButtonTintList((CompoundButton) widgetView, tint);
    }

    public static class ViewHolder extends RecyclerView.ViewHolder implements View.OnClickListener {

        public interface OnItemClickListener {
            void onItemClick(ViewHolder viewHolder);
        }

        private final Checkable mWidgetView;
        private final TextView mTitleView;
        private final ViewGroup mContainer;
        private final OnItemClickListener mListener;

        public ViewHolder(@NonNull View view, @NonNull OnItemClickListener listener) {
            super(view);
            mWidgetView = (Checkable) view.findViewById(androidx.leanback.preference.R.id.button);
            mContainer = (ViewGroup) view.findViewById(androidx.leanback.preference.R.id.container);
            mTitleView = (TextView) view.findViewById(android.R.id.title);
            mContainer.setOnClickListener(this);
            mListener = listener;
        }

        public Checkable getWidgetView() {
            return mWidgetView;
        }

        public TextView getTitleView() {
            return mTitleView;
        }

        public ViewGroup getContainer() {
            return mContainer;
        }

        @Override
        public void onClick(View v) {
            mListener.onItemClick(this);
        }
    }
}
