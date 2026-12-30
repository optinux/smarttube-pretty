package com.liskovsoft.smartyoutubetv2.tv.ui.browse.settings;

import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.Build;
import android.text.SpannableStringBuilder;
import android.text.TextUtils;
import android.text.util.Linkify;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionCategory;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.mod.clickable.LinkifyCompat;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.m3e.M3QuickToggleRow;
import com.liskovsoft.smartyoutubetv2.tv.util.M3Motion;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Renders {@link OptionCategory} lists produced by SmartTube settings presenters
 * directly inside the Settings Hub right-hand detail pane using M3 Expressive controls.
 */
public final class InlineOptionsRenderer {
    public interface Host {
        void attachReturnToRailOnLeft(@NonNull View view);
        void onOptionsMutated();
    }

    private static final class SwitchBinding {
        final M3QuickToggleRow row;
        final boolean[] state;

        SwitchBinding(M3QuickToggleRow row, boolean[] state) {
            this.row = row;
            this.state = state;
        }
    }

    private static final Typeface TYPEFACE_MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private static final Typeface TYPEFACE_BOLD = Typeface.create("sans-serif-medium", Typeface.BOLD);

    private InlineOptionsRenderer() {
    }

    /**
     * If {@code focusedView} is inside an expanded accordion option list, collapses that accordion
     * and moves focus back to its header row.
     *
     * @return {@code true} if an accordion was collapsed and handled the back navigation.
     */
    public static boolean collapseEnclosingAccordion(@Nullable View focusedView) {
        if (focusedView == null) {
            return false;
        }
        ViewParent parent = focusedView.getParent();
        while (parent instanceof View) {
            View parentView = (View) parent;
            Object tag = parentView.getTag(R.id.m3_accordion_collapse_tag);
            Runnable collapseAction = tag instanceof Runnable ? (Runnable) tag : null;
            if (collapseAction != null && parentView.getVisibility() == View.VISIBLE) {
                collapseAction.run();
                return true;
            }
            parent = parentView.getParent();
        }
        return false;
    }

    public static void renderCategoryHeader(
            @NonNull Context ctx,
            @NonNull LinearLayout container,
            @NonNull SettingsItem item,
            @Nullable CharSequence overrideTitle,
            @Nullable TextView[] outSummaryHolder) {
        float density = ctx.getResources().getDisplayMetrics().density;
        int primaryContainer = ViewUtil.getThemeColor(ctx, R.attr.m3PrimaryContainer, R.color.m3_grey_primary_container);
        int onPrimaryContainer = ViewUtil.getThemeColor(ctx, R.attr.m3OnPrimaryContainer, R.color.m3_grey_on_primary_container);
        int onSurface = ViewUtil.getThemeColor(ctx, R.attr.m3OnSurface, R.color.m3_on_surface);
        int onSurfaceVariant = ViewUtil.getThemeColor(ctx, R.attr.m3OnSurfaceVariant, R.color.m3_on_surface_variant);
        int surfaceHigh = ViewUtil.getThemeColor(ctx, R.attr.m3SurfaceContainerHigh, R.color.m3_grey_surface_container_high);
        int outlineVariant = ViewUtil.getThemeColor(ctx, R.attr.m3OutlineVariant, R.color.m3_grey_outline_variant);
        float heroRadius = ctx.getResources().getDimension(R.dimen.m3_card_large_corner_radius);
        float pillRadius = ctx.getResources().getDimension(R.dimen.m3_pill_corner_radius);
        int hairlinePx = ctx.getResources().getDimensionPixelSize(R.dimen.m3_hairline_stroke_width);

        LinearLayout headerRow = new LinearLayout(ctx);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        int pad = Math.round(16 * density);
        headerRow.setPadding(pad, pad, pad, pad);
        headerRow.setBackground(ViewUtil.createRoundedDrawable(surfaceHigh, outlineVariant, hairlinePx, heroRadius));

        if (item.imageResId > 0) {
            FrameLayout iconBox = new FrameLayout(ctx);
            int boxSize = Math.round(48 * density);
            LinearLayout.LayoutParams boxLp = new LinearLayout.LayoutParams(boxSize, boxSize);
            boxLp.setMarginEnd(Math.round(16 * density));
            iconBox.setBackground(ViewUtil.createRoundedDrawable(primaryContainer, 0, 0, Math.round(14 * density)));

            ImageView icon = new ImageView(ctx);
            int iconSize = Math.round(24 * density);
            FrameLayout.LayoutParams iconLp = new FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER);
            icon.setImageDrawable(ContextCompat.getDrawable(ctx, item.imageResId));
            icon.setColorFilter(onPrimaryContainer, PorterDuff.Mode.SRC_IN);
            iconBox.addView(icon, iconLp);
            headerRow.addView(iconBox, boxLp);
        }

        LinearLayout titleCol = new LinearLayout(ctx);
        titleCol.setOrientation(LinearLayout.VERTICAL);

        TextView titleView = new TextView(ctx);
        titleView.setText(!TextUtils.isEmpty(overrideTitle) ? overrideTitle : item.title);
        titleView.setTypeface(TYPEFACE_MEDIUM);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        titleView.setTextColor(onSurface);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleCol.addView(titleView);

        String description = SettingsHubHelper.getCategoryDescription(ctx, item);
        if (!TextUtils.isEmpty(description)) {
            TextView descView = new TextView(ctx);
            descView.setText(description);
            descView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            descView.setTextColor(onSurfaceVariant);
            descView.setMaxLines(2);
            descView.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dLp.topMargin = Math.round(3 * density);
            titleCol.addView(descView, dLp);
        }

        LinearLayout.LayoutParams titleColLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleColLp.setMarginEnd(Math.round(12 * density));
        headerRow.addView(titleCol, titleColLp);

        String summary = SettingsHubHelper.getSubtitleSummary(ctx, item);
        TextView summaryBadge = new TextView(ctx);
        summaryBadge.setTypeface(TYPEFACE_BOLD);
        summaryBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        if (Build.VERSION.SDK_INT >= 21) {
            summaryBadge.setLetterSpacing(0.03f);
        }
        summaryBadge.setSingleLine(true);
        summaryBadge.setEllipsize(TextUtils.TruncateAt.END);
        summaryBadge.setMaxWidth(Math.round(180 * density));
        summaryBadge.setTextColor(onPrimaryContainer);
        summaryBadge.setBackground(ViewUtil.createRoundedDrawable(primaryContainer, 0, 0, pillRadius));
        summaryBadge.setPaddingRelative(
                Math.round(12 * density), Math.round(6 * density),
                Math.round(12 * density), Math.round(6 * density));
        if (!TextUtils.isEmpty(summary)) {
            summaryBadge.setText(summary);
            summaryBadge.setVisibility(View.VISIBLE);
        } else {
            summaryBadge.setVisibility(View.GONE);
        }
        headerRow.addView(summaryBadge, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (outSummaryHolder != null && outSummaryHolder.length > 0) {
            outSummaryHolder[0] = summaryBadge;
        }

        int sideMargin = Math.round(3 * density);
        LinearLayout.LayoutParams headerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        headerLp.setMarginStart(sideMargin);
        headerLp.setMarginEnd(sideMargin);
        headerLp.bottomMargin = Math.round(14 * density);
        container.addView(headerRow, headerLp);
    }

    public static void renderCategories(
            @NonNull Context ctx,
            @NonNull LinearLayout container,
            @NonNull List<OptionCategory> categories,
            @NonNull Host host) {
        int realCategoryCount = 0;
        for (OptionCategory cat : categories) {
            if (cat != null && cat.type != OptionCategory.TYPE_SECTION_HEADER) {
                realCategoryCount++;
            }
        }

        if (realCategoryCount == 0) {
            addInfoMessage(ctx, container, ctx.getString(R.string.settings_empty_options));
            return;
        }

        float density = ctx.getResources().getDisplayMetrics().density;
        int segmentGap = Math.round(4 * density);
        int accordionGap = Math.round(6 * density);
        int sectionGap = Math.round(12 * density);

        Map<OptionItem, SwitchBinding> switchBindings = new HashMap<>();
        M3QuickToggleRow.ThemeTokens rowTokens = M3QuickToggleRow.ThemeTokens.resolve(ctx);
        boolean renderedContent = false;

        int i = 0;
        while (i < categories.size()) {
            OptionCategory cat = categories.get(i);
            if (cat == null) {
                i++;
                continue;
            }
            if (cat.type == OptionCategory.TYPE_SECTION_HEADER) {
                if (!TextUtils.isEmpty(cat.title) && hasRealCategoryBeforeNextHeader(categories, i + 1)) {
                    addSectionHeader(ctx, container, cat.title, renderedContent);
                }
                i++;
                continue;
            }

            if (isStandaloneRowCategory(cat)) {
                int start = i;
                while (i < categories.size() && isStandaloneRowCategory(categories.get(i))) {
                    i++;
                }
                int count = i - start;
                boolean followedByHeader = isNextSectionHeader(categories, i);
                int trailingGap = followedByHeader ? Math.round(4 * density) : accordionGap;
                for (int k = 0; k < count; k++) {
                    OptionCategory c = categories.get(start + k);
                    boolean isLastInGroup = (k == count - 1);
                    M3QuickToggleRow row = buildStandaloneRow(ctx, c, switchBindings, host, rowTokens);
                    if (row != null) {
                        row.setSegmentedPosition(k == 0, isLastInGroup);
                        addSpacedRow(ctx, container, row, isLastInGroup ? trailingGap : segmentGap);
                        renderedContent = true;
                    }
                }
            } else {
                boolean followedByHeader = isNextSectionHeader(categories, i + 1);
                int itemGap = followedByHeader ? Math.round(4 * density) : accordionGap;
                renderComplexCategory(ctx, container, cat, realCategoryCount, host, rowTokens, itemGap, sectionGap, segmentGap);
                renderedContent = true;
                i++;
            }
        }
    }

    private static boolean hasRealCategoryBeforeNextHeader(@NonNull List<OptionCategory> categories, int startIndex) {
        for (int idx = startIndex; idx < categories.size(); idx++) {
            OptionCategory c = categories.get(idx);
            if (c == null) continue;
            if (c.type == OptionCategory.TYPE_SECTION_HEADER) {
                return false;
            }
            return true;
        }
        return false;
    }

    private static boolean isNextSectionHeader(@NonNull List<OptionCategory> categories, int index) {
        return index < categories.size()
                && categories.get(index) != null
                && categories.get(index).type == OptionCategory.TYPE_SECTION_HEADER;
    }

    private static boolean isStandaloneRowCategory(@Nullable OptionCategory category) {
        if (category == null || category.options == null || category.options.isEmpty()) {
            return false;
        }
        return (category.type == OptionCategory.TYPE_SINGLE_SWITCH
                || category.type == OptionCategory.TYPE_SINGLE_BUTTON)
                && category.options.size() == 1;
    }

    @Nullable
    private static M3QuickToggleRow buildStandaloneRow(
            @NonNull Context ctx,
            @NonNull OptionCategory category,
            @NonNull Map<OptionItem, SwitchBinding> switchBindings,
            @NonNull Host host,
            @NonNull M3QuickToggleRow.ThemeTokens rowTokens) {
        if (category.options == null || category.options.isEmpty()) {
            return null;
        }
        OptionItem opt = category.options.get(0);
        M3QuickToggleRow row = new M3QuickToggleRow(ctx, rowTokens);
        CharSequence title = !TextUtils.isEmpty(opt.getTitle()) ? opt.getTitle() : category.title;
        row.setTitle(title != null ? title : "");
        row.setSubtitle(opt.getDescription());
        host.attachReturnToRailOnLeft(row);

        if (category.type == OptionCategory.TYPE_SINGLE_SWITCH) {
            final boolean[] state = {opt.isSelected()};
            row.bindSwitch(state[0], false);
            switchBindings.put(opt, new SwitchBinding(row, state));
            row.setOnClickListener(v -> {
                boolean next = !state[0];
                if (next && opt.getRequired() != null) {
                    for (OptionItem req : opt.getRequired()) {
                        if (req != null) {
                            SwitchBinding reqBinding = switchBindings.get(req);
                            boolean reqChecked = reqBinding != null ? reqBinding.state[0] : req.isSelected();
                            if (!reqChecked) {
                                Toast.makeText(
                                        ctx,
                                        ctx.getString(R.string.require_checked, req.getTitle()),
                                        Toast.LENGTH_SHORT).show();
                                return;
                            }
                        }
                    }
                }
                if (next && opt.getRadio() != null) {
                    for (OptionItem sibling : opt.getRadio()) {
                        if (sibling != null && sibling != opt) {
                            SwitchBinding sb = switchBindings.get(sibling);
                            if (sb != null && sb.state[0]) {
                                sb.state[0] = false;
                                sb.row.bindSwitch(false, true);
                                sibling.onSelect(false);
                            }
                        }
                    }
                }
                state[0] = next;
                row.bindSwitch(next, true);
                opt.onSelect(next);
                host.onOptionsMutated();
            });
        } else {
            row.bindTrailingIcon(R.drawable.ic_m3_chevron_right, false);
            row.setOnClickListener(v -> {
                opt.onSelect(true);
                host.onOptionsMutated();
            });
        }
        return row;
    }

    private static void renderComplexCategory(
            @NonNull Context ctx,
            @NonNull LinearLayout container,
            @NonNull OptionCategory category,
            int totalCategories,
            @NonNull Host host,
            @NonNull M3QuickToggleRow.ThemeTokens rowTokens,
            int collapsedGap,
            int expandedGap,
            int segmentGap) {
        if (category.type == OptionCategory.TYPE_LONG_TEXT) {
            renderLongTextCategory(ctx, container, category, host, expandedGap);
            return;
        }

        List<OptionItem> options = category.options != null ? category.options : java.util.Collections.emptyList();
        if (options.isEmpty()) {
            if (!TextUtils.isEmpty(category.title)) {
                addSectionTitle(ctx, container, category.title);
            }
            addInfoMessage(ctx, container, ctx.getString(R.string.settings_empty_options));
            return;
        }

        if (category.type == OptionCategory.TYPE_RADIO_LIST) {
            boolean directExpanded = totalCategories == 1 || (totalCategories <= 3 && options.size() <= 4);
            renderRadioCategory(ctx, container, category, options, directExpanded, host, rowTokens, collapsedGap, expandedGap, segmentGap);
        } else if (category.type == OptionCategory.TYPE_CHECKBOX_LIST) {
            boolean directExpanded = totalCategories == 1 || (totalCategories <= 2 && options.size() <= 6);
            renderCheckboxCategory(ctx, container, category, options, directExpanded, host, rowTokens, collapsedGap, expandedGap, segmentGap);
        } else {
            // TYPE_STRING_LIST or fallback list of actionable items
            boolean directExpanded = totalCategories == 1 || (totalCategories <= 3 && options.size() <= 4);
            renderActionListCategory(ctx, container, category, options, directExpanded, host, rowTokens, collapsedGap, expandedGap, segmentGap);
        }
    }

    private static void renderRadioCategory(
            @NonNull Context ctx,
            @NonNull LinearLayout container,
            @NonNull OptionCategory category,
            @NonNull List<OptionItem> options,
            boolean startExpanded,
            @NonNull Host host,
            @NonNull M3QuickToggleRow.ThemeTokens rowTokens,
            int collapsedGap,
            int expandedGap,
            int segmentGap) {
        int initialIndex = -1;
        for (int i = 0; i < options.size(); i++) {
            if (options.get(i).isSelected()) {
                initialIndex = i;
                break;
            }
        }
        final int[] selectedIndex = {initialIndex};
        final List<M3QuickToggleRow> optionRows = new ArrayList<>(options.size());

        CharSequence selectedTitle = resolveSelectedTitle(ctx, options, selectedIndex[0]);
        CharSequence cleanTitle = stripRedundantValueSuffix(category.title, selectedTitle);

        boolean showAccordionHeader = !startExpanded || !TextUtils.isEmpty(cleanTitle);
        M3QuickToggleRow headerRow = null;
        if (showAccordionHeader) {
            if (startExpanded) {
                addSectionTitle(ctx, container, cleanTitle);
            } else {
                headerRow = new M3QuickToggleRow(ctx, rowTokens);
                headerRow.setTitle(cleanTitle);
                headerRow.bindExpandableValuePill(selectedTitle, false);
                headerRow.setSegmentedPosition(true, true);
                host.attachReturnToRailOnLeft(headerRow);
                addSpacedRow(ctx, container, headerRow, collapsedGap);
            }
        }

        LinearLayout listContainer = new LinearLayout(ctx);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        listContainer.setClipChildren(false);
        listContainer.setClipToPadding(false);
        listContainer.setVisibility(startExpanded ? View.VISIBLE : View.GONE);

        final M3QuickToggleRow accordionHeader = headerRow;
        final boolean[] populated = {false};
        Runnable populateOnce = () -> {
            if (populated[0]) {
                return;
            }
            populated[0] = true;
            for (int i = 0; i < options.size(); i++) {
                final int idx = i;
                OptionItem opt = options.get(i);
                M3QuickToggleRow row = new M3QuickToggleRow(ctx, rowTokens);
                row.setTitle(opt.getTitle() != null ? opt.getTitle() : "");
                row.setSubtitle(opt.getDescription());
                row.bindTrailingIcon(idx == selectedIndex[0] ? R.drawable.ic_m3_check : 0, true);
                boolean isFirst = accordionHeader == null && i == 0;
                boolean isLast = i == options.size() - 1;
                row.setSegmentedPosition(isFirst, isLast);
                host.attachReturnToRailOnLeft(row);

                row.setOnClickListener(v -> {
                    selectedIndex[0] = idx;
                    for (int j = 0; j < optionRows.size(); j++) {
                        optionRows.get(j).bindTrailingIcon(j == idx ? R.drawable.ic_m3_check : 0, true);
                    }
                    if (accordionHeader != null) {
                        accordionHeader.bindExpandableValuePill(resolveSelectedTitle(ctx, options, idx), true);
                    }
                    opt.onSelect(true);
                    host.onOptionsMutated();
                });

                optionRows.add(row);
                addSpacedRow(ctx, listContainer, row, isLast ? expandedGap : segmentGap);
            }
        };

        if (startExpanded) {
            populateOnce.run();
        }

        LinearLayout.LayoutParams listLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        container.addView(listContainer, listLp);

        if (accordionHeader != null) {
            bindAccordionToggle(ctx, accordionHeader, listContainer, populateOnce, collapsedGap, segmentGap);
        }
    }

    private static void renderCheckboxCategory(
            @NonNull Context ctx,
            @NonNull LinearLayout container,
            @NonNull OptionCategory category,
            @NonNull List<OptionItem> options,
            boolean startExpanded,
            @NonNull Host host,
            @NonNull M3QuickToggleRow.ThemeTokens rowTokens,
            int collapsedGap,
            int expandedGap,
            int segmentGap) {
        final boolean[] checkedStates = new boolean[options.size()];
        for (int i = 0; i < options.size(); i++) {
            checkedStates[i] = options.get(i).isSelected();
        }
        final List<M3QuickToggleRow> optionRows = new ArrayList<>(options.size());

        M3QuickToggleRow headerRow = null;
        if (startExpanded) {
            if (!TextUtils.isEmpty(category.title)) {
                addSectionTitle(ctx, container, category.title);
            }
        } else {
            headerRow = new M3QuickToggleRow(ctx, rowTokens);
            headerRow.setTitle(category.title != null ? category.title : "");
            headerRow.bindExpandableValuePill(formatCheckedCount(ctx, checkedStates), false);
            headerRow.setSegmentedPosition(true, true);
            host.attachReturnToRailOnLeft(headerRow);
            addSpacedRow(ctx, container, headerRow, collapsedGap);
        }

        LinearLayout listContainer = new LinearLayout(ctx);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        listContainer.setClipChildren(false);
        listContainer.setClipToPadding(false);
        listContainer.setVisibility(startExpanded ? View.VISIBLE : View.GONE);

        final M3QuickToggleRow accordionHeader = headerRow;
        final boolean[] populated = {false};
        Runnable populateOnce = () -> {
            if (populated[0]) {
                return;
            }
            populated[0] = true;
            for (int i = 0; i < options.size(); i++) {
                final int idx = i;
                OptionItem opt = options.get(i);
                M3QuickToggleRow row = new M3QuickToggleRow(ctx, rowTokens);
                row.setTitle(opt.getTitle() != null ? opt.getTitle() : "");
                row.setSubtitle(opt.getDescription());
                row.bindSwitch(checkedStates[i], false);
                boolean isFirst = accordionHeader == null && i == 0;
                boolean isLast = i == options.size() - 1;
                row.setSegmentedPosition(isFirst, isLast);
                host.attachReturnToRailOnLeft(row);

                row.setOnClickListener(v -> {
                    boolean next = !checkedStates[idx];
                    if (next && opt.getRequired() != null) {
                        for (OptionItem req : opt.getRequired()) {
                            if (req != null && !isOptionChecked(options, checkedStates, req)) {
                                Toast.makeText(
                                        ctx,
                                        ctx.getString(R.string.require_checked, req.getTitle()),
                                        Toast.LENGTH_SHORT).show();
                                return;
                            }
                        }
                    }
                    if (next && opt.getRadio() != null) {
                        for (OptionItem radioSibling : opt.getRadio()) {
                            if (radioSibling != null && radioSibling != opt) {
                                int sibIdx = options.indexOf(radioSibling);
                                if (sibIdx >= 0 && sibIdx != idx && checkedStates[sibIdx]) {
                                    checkedStates[sibIdx] = false;
                                    optionRows.get(sibIdx).bindSwitch(false, true);
                                    radioSibling.onSelect(false);
                                }
                            }
                        }
                    }
                    checkedStates[idx] = next;
                    row.bindSwitch(next, true);
                    opt.onSelect(next);
                    if (accordionHeader != null) {
                        accordionHeader.bindExpandableValuePill(formatCheckedCount(ctx, checkedStates), true);
                    }
                    host.onOptionsMutated();
                });

                optionRows.add(row);
                addSpacedRow(ctx, listContainer, row, isLast ? expandedGap : segmentGap);
            }
        };

        if (startExpanded) {
            populateOnce.run();
        }

        LinearLayout.LayoutParams listLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        container.addView(listContainer, listLp);

        if (accordionHeader != null) {
            bindAccordionToggle(ctx, accordionHeader, listContainer, populateOnce, collapsedGap, segmentGap);
        }
    }

    private static void renderActionListCategory(
            @NonNull Context ctx,
            @NonNull LinearLayout container,
            @NonNull OptionCategory category,
            @NonNull List<OptionItem> options,
            boolean startExpanded,
            @NonNull Host host,
            @NonNull M3QuickToggleRow.ThemeTokens rowTokens,
            int collapsedGap,
            int expandedGap,
            int segmentGap) {
        M3QuickToggleRow headerRow = null;
        if (startExpanded) {
            if (!TextUtils.isEmpty(category.title)) {
                addSectionTitle(ctx, container, category.title);
            }
        } else {
            headerRow = new M3QuickToggleRow(ctx, rowTokens);
            headerRow.setTitle(category.title != null ? category.title : "");
            headerRow.bindExpandableValuePill(String.valueOf(options.size()), false);
            headerRow.setSegmentedPosition(true, true);
            host.attachReturnToRailOnLeft(headerRow);
            addSpacedRow(ctx, container, headerRow, collapsedGap);
        }

        LinearLayout listContainer = new LinearLayout(ctx);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        listContainer.setClipChildren(false);
        listContainer.setClipToPadding(false);
        listContainer.setVisibility(startExpanded ? View.VISIBLE : View.GONE);

        final M3QuickToggleRow accordionHeader = headerRow;
        final boolean[] populated = {false};
        Runnable populateOnce = () -> {
            if (populated[0]) {
                return;
            }
            populated[0] = true;
            for (int i = 0; i < options.size(); i++) {
                OptionItem opt = options.get(i);
                M3QuickToggleRow row = new M3QuickToggleRow(ctx, rowTokens);
                row.setTitle(opt.getTitle() != null ? opt.getTitle() : "");
                row.setSubtitle(opt.getDescription());
                row.bindTrailingIcon(R.drawable.ic_m3_chevron_right, false);
                boolean isFirst = accordionHeader == null && i == 0;
                boolean isLast = i == options.size() - 1;
                row.setSegmentedPosition(isFirst, isLast);
                host.attachReturnToRailOnLeft(row);
                row.setOnClickListener(v -> {
                    opt.onSelect(true);
                    host.onOptionsMutated();
                });
                addSpacedRow(ctx, listContainer, row, isLast ? expandedGap : segmentGap);
            }
        };

        if (startExpanded) {
            populateOnce.run();
        }

        container.addView(listContainer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (headerRow != null) {
            bindAccordionToggle(ctx, headerRow, listContainer, populateOnce, collapsedGap, segmentGap);
        }
    }

    private static void bindAccordionToggle(
            @NonNull Context ctx,
            @NonNull M3QuickToggleRow accordionHeader,
            @NonNull LinearLayout listContainer,
            @NonNull Runnable populateOnce,
            int collapsedGap,
            int segmentGap) {
        final boolean[] expanded = {false};
        Runnable setExpandedState = () -> {
            boolean nowExpanded = expanded[0];
            if (nowExpanded) {
                populateOnce.run();
            }
            accordionHeader.setSegmentedPosition(true, !nowExpanded);
            accordionHeader.setExpandedIndicator(nowExpanded, true);
            updateRowBottomMargin(accordionHeader, nowExpanded ? segmentGap : collapsedGap);
            float slidePx = M3Motion.SLIDE_OFFSET_COMPACT_DP * ctx.getResources().getDisplayMetrics().density;
            if (nowExpanded) {
                listContainer.setVisibility(View.VISIBLE);
                M3Motion.animateEnter(listContainer, slidePx, 0f);
                listContainer.post(() -> {
                    if (expanded[0] && listContainer.getChildCount() > 0) {
                        View firstChild = listContainer.getChildAt(0);
                        int peekHeight = Math.min(listContainer.getHeight(), firstChild.getHeight() * 3);
                        Rect rect = new Rect(0, 0, listContainer.getWidth(), Math.max(1, peekHeight));
                        listContainer.requestRectangleOnScreen(rect, false);
                    }
                });
            } else {
                M3Motion.animateExit(listContainer, 0f, -slidePx * 0.5f, () -> {
                    if (!expanded[0]) {
                        listContainer.setVisibility(View.GONE);
                    }
                });
            }
        };

        listContainer.setTag(R.id.m3_accordion_collapse_tag, (Runnable) () -> {
            if (expanded[0]) {
                expanded[0] = false;
                setExpandedState.run();
                accordionHeader.requestFocus();
            }
        });

        accordionHeader.setOnClickListener(v -> {
            expanded[0] = !expanded[0];
            setExpandedState.run();
        });
    }

    private static void renderLongTextCategory(
            @NonNull Context ctx,
            @NonNull LinearLayout container,
            @NonNull OptionCategory category,
            @NonNull Host host,
            int sectionGap) {
        if (!TextUtils.isEmpty(category.title)) {
            addSectionTitle(ctx, container, category.title);
        }
        SpannableStringBuilder sb = new SpannableStringBuilder();
        if (category.options != null) {
            for (OptionItem opt : category.options) {
                if (!TextUtils.isEmpty(opt.getTitle())) {
                    if (sb.length() > 0) sb.append("\n\n");
                    sb.append(opt.getTitle());
                }
            }
        }

        float density = ctx.getResources().getDisplayMetrics().density;
        int surfaceHigh = ViewUtil.getThemeColor(ctx, R.attr.m3SurfaceContainerHigh, R.color.m3_grey_surface_container_high);
        int secondaryContainer = ViewUtil.getThemeColor(ctx, R.attr.m3SecondaryContainer, R.color.m3_grey_secondary_container);
        int outlineVariant = ViewUtil.getThemeColor(ctx, R.attr.m3OutlineVariant, R.color.m3_grey_outline_variant);
        int outline = ViewUtil.getThemeColor(ctx, R.attr.m3Outline, R.color.m3_grey_outline);
        int onSurface = ViewUtil.getThemeColor(ctx, R.attr.m3OnSurface, R.color.m3_on_surface);
        int primary = ViewUtil.getThemeColor(ctx, R.attr.m3Primary, R.color.m3_grey_primary);
        float cardRadius = ctx.getResources().getDimension(R.dimen.m3_card_corner_radius);
        int hairlinePx = ctx.getResources().getDimensionPixelSize(R.dimen.m3_hairline_stroke_width);
        int focusStrokePx = ViewUtil.getTvFocusStrokePx(ctx);

        TextView textView = new TextView(ctx);
        int pad = Math.round(16 * density);
        textView.setPadding(pad, pad, pad, pad);
        textView.setText(sb);
        textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        textView.setLineSpacing(0f, 1.3f);
        textView.setTextColor(onSurface);
        textView.setLinkTextColor(primary);
        textView.setFocusable(true);
        textView.setFocusableInTouchMode(true);
        M3Motion.applyCardFocusTransition(
                textView, false, secondaryContainer, surfaceHigh,
                outline, outlineVariant, focusStrokePx, hairlinePx, cardRadius, null);
        textView.setOnFocusChangeListener((v, focused) -> {
            M3Motion.animateFocusScale(v, focused, M3Motion.FOCUS_SCALE_SUBTLE);
            M3Motion.applyCardFocusTransition(
                    v,
                    focused,
                    focused ? surfaceHigh : secondaryContainer,
                    focused ? secondaryContainer : surfaceHigh,
                    focused ? outlineVariant : outline,
                    focused ? outline : outlineVariant,
                    focused ? hairlinePx : focusStrokePx,
                    focused ? focusStrokePx : hairlinePx,
                    cardRadius,
                    null);
        });
        LinkifyCompat.addLinks(textView, Linkify.WEB_URLS | Linkify.EMAIL_ADDRESSES);
        host.attachReturnToRailOnLeft(textView);
        addSpacedRow(ctx, container, textView, sectionGap);
    }

    public static void addSectionHeader(
            @NonNull Context ctx,
            @NonNull LinearLayout container,
            @NonNull CharSequence title,
            boolean addTopSpacing) {
        float density = ctx.getResources().getDisplayMetrics().density;
        TextView label = new TextView(ctx);
        label.setText(title);
        label.setAllCaps(true);
        label.setTypeface(TYPEFACE_MEDIUM);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        if (Build.VERSION.SDK_INT >= 21) {
            label.setLetterSpacing(0.06f);
        }
        label.setTextColor(ViewUtil.getThemeColor(ctx, R.attr.m3Primary, R.color.m3_grey_primary));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart(Math.round(8 * density));
        lp.topMargin = Math.round((addTopSpacing ? 14 : 2) * density);
        lp.bottomMargin = Math.round(7 * density);
        container.addView(label, lp);
    }

    private static void addSectionTitle(@NonNull Context ctx, @NonNull LinearLayout container, @NonNull CharSequence title) {
        float density = ctx.getResources().getDisplayMetrics().density;
        TextView label = new TextView(ctx);
        label.setText(title);
        label.setTypeface(TYPEFACE_MEDIUM);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        label.setTextColor(ViewUtil.getThemeColor(ctx, R.attr.m3OnSurfaceVariant, R.color.m3_on_surface_variant));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart(Math.round(8 * density));
        lp.topMargin = Math.round(2 * density);
        lp.bottomMargin = Math.round(6 * density);
        container.addView(label, lp);
    }

    public static void addInfoMessage(@NonNull Context ctx, @NonNull LinearLayout container, @NonNull CharSequence msg) {
        float density = ctx.getResources().getDisplayMetrics().density;
        TextView tv = new TextView(ctx);
        tv.setText(msg);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tv.setTextColor(ViewUtil.getThemeColor(ctx, R.attr.m3OnSurfaceVariant, R.color.m3_on_surface_variant));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart(Math.round(6 * density));
        lp.bottomMargin = Math.round(12 * density);
        container.addView(tv, lp);
    }

    private static void addSpacedRow(
            @NonNull Context ctx,
            @NonNull LinearLayout container,
            @NonNull View view,
            int bottomMarginPx) {
        int sideMarginPx = Math.round(3 * ctx.getResources().getDisplayMetrics().density);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart(sideMarginPx);
        lp.setMarginEnd(sideMarginPx);
        lp.bottomMargin = bottomMarginPx;
        container.addView(view, lp);
    }

    private static void updateRowBottomMargin(@NonNull View view, int bottomMarginPx) {
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        if (lp instanceof LinearLayout.LayoutParams) {
            ((LinearLayout.LayoutParams) lp).bottomMargin = bottomMarginPx;
            view.setLayoutParams(lp);
        }
    }

    @NonNull
    private static CharSequence stripRedundantValueSuffix(@Nullable CharSequence rawTitle, @NonNull CharSequence selectedValue) {
        if (TextUtils.isEmpty(rawTitle)) {
            return "";
        }
        String titleStr = rawTitle.toString();
        String suffix = " (" + selectedValue + ")";
        if (titleStr.endsWith(suffix) && titleStr.length() > suffix.length()) {
            return titleStr.substring(0, titleStr.length() - suffix.length());
        }
        return rawTitle;
    }

    @NonNull
    private static CharSequence resolveSelectedTitle(
            @NonNull Context ctx,
            @NonNull List<OptionItem> options,
            int selectedIndex) {
        if (selectedIndex >= 0 && selectedIndex < options.size()) {
            CharSequence title = options.get(selectedIndex).getTitle();
            if (!TextUtils.isEmpty(title)) {
                return title;
            }
        }
        return ctx.getString(R.string.settings_none_selected);
    }

    @NonNull
    private static String formatCheckedCount(@NonNull Context ctx, @NonNull boolean[] states) {
        int enabled = 0;
        for (boolean s : states) {
            if (s) enabled++;
        }
        return ctx.getString(R.string.settings_selected_count, enabled, states.length);
    }

    private static boolean isOptionChecked(
            @NonNull List<OptionItem> options,
            @NonNull boolean[] states,
            @NonNull OptionItem target) {
        int idx = options.indexOf(target);
        if (idx >= 0 && idx < states.length) {
            return states[idx];
        }
        return target.isSelected();
    }
}
