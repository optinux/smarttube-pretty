package com.liskovsoft.smartyoutubetv2.common.updater;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Pure-Java helper that filters noisy git merge subjects, formats concise release notes,
 * and formats download sizes and transfer speeds for the in-app updater UI.
 */
public final class UpdateChangelogFormatter {
    private static final Pattern LEADING_BULLET_PATTERN = Pattern.compile("^[\\s•\\-*]+");
    private static final Pattern MERGE_BRANCH_PATTERN =
            Pattern.compile("(?i)^merge\\s+(remote-tracking\\s+)?branch\\b.*");
    private static final Pattern MERGE_PR_PATTERN =
            Pattern.compile("(?i)^merge\\s+pull\\s+request\\s+#\\d+.*");
    private static final Pattern MERGE_TAG_PATTERN =
            Pattern.compile("(?i)^merge\\s+tag\\b.*");

    private UpdateChangelogFormatter() {}

    /**
     * Trims entries, strips leading bullet markers, removes automated git merge commit subjects,
     * and deduplicates case-insensitively while preserving order.
     */
    public static List<String> filterMeaningful(List<String> rawEntries) {
        List<String> result = new ArrayList<>();
        if (rawEntries == null || rawEntries.isEmpty()) {
            return result;
        }

        Set<String> seen = new HashSet<>();
        for (String raw : rawEntries) {
            if (raw == null) {
                continue;
            }
            String cleaned = LEADING_BULLET_PATTERN.matcher(raw.trim()).replaceFirst("").trim();
            if (cleaned.isEmpty() || isAutomatedMergeEntry(cleaned)) {
                continue;
            }
            String key = cleaned.toLowerCase(Locale.ROOT);
            if (seen.add(key)) {
                result.add(cleaned);
            }
        }
        return result;
    }

    /**
     * Filters release notes for display, optionally falling back to {@code fallbackEntry} when
     * raw entries were present but contained only automated merge commits.
     */
    public static List<String> formatForDisplay(
            List<String> rawEntries,
            int maxItems,
            int maxCharsPerLine,
            String fallbackEntry) {
        List<String> filtered = filterMeaningful(rawEntries);
        if (filtered.isEmpty() && hasAnyNonEmptyEntry(rawEntries)
                && fallbackEntry != null && !fallbackEntry.trim().isEmpty()) {
            filtered.add(fallbackEntry.trim());
        }

        int count = (maxItems > 0) ? Math.min(filtered.size(), maxItems) : filtered.size();
        List<String> display = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String entry = filtered.get(i);
            display.add(maxCharsPerLine > 0 ? truncateLine(entry, maxCharsPerLine) : entry);
        }
        return display;
    }

    /**
     * Truncates a single line near a word boundary and appends an ellipsis when it exceeds {@code maxChars}.
     */
    public static String truncateLine(String text, int maxChars) {
        if (text == null) {
            return "";
        }
        String trimmed = text.trim();
        if (maxChars <= 0 || trimmed.length() <= maxChars) {
            return trimmed;
        }
        if (maxChars == 1) {
            return "…";
        }
        int limit = maxChars - 1;
        int spaceIdx = trimmed.lastIndexOf(' ', limit);
        int cut = spaceIdx >= (limit * 6) / 10 ? spaceIdx : limit;
        return trimmed.substring(0, cut).trim() + "…";
    }

    public static String formatBytes(long bytes) {
        if (bytes < 0L) {
            bytes = 0L;
        }
        if (bytes < 1024L) {
            return bytes + " B";
        }
        double mb = bytes / (1024.0 * 1024.0);
        if (mb >= 1.0) {
            return String.format(Locale.US, "%.1f MB", mb);
        }
        double kb = bytes / 1024.0;
        return String.format(Locale.US, "%.0f KB", kb);
    }

    public static String formatSpeed(double bytesPerSec) {
        if (bytesPerSec <= 0.0) {
            return "";
        }
        double mbPerSec = bytesPerSec / (1024.0 * 1024.0);
        if (mbPerSec >= 1.0) {
            return String.format(Locale.US, "%.1f MB/s", mbPerSec);
        }
        double kbPerSec = bytesPerSec / 1024.0;
        if (kbPerSec >= 1.0) {
            return String.format(Locale.US, "%.0f KB/s", kbPerSec);
        }
        return "";
    }

    private static boolean isAutomatedMergeEntry(String text) {
        return MERGE_BRANCH_PATTERN.matcher(text).matches()
                || MERGE_PR_PATTERN.matcher(text).matches()
                || MERGE_TAG_PATTERN.matcher(text).matches();
    }

    private static boolean hasAnyNonEmptyEntry(List<String> rawEntries) {
        if (rawEntries == null || rawEntries.isEmpty()) {
            return false;
        }
        for (String raw : rawEntries) {
            if (raw != null && !raw.trim().isEmpty()) {
                return true;
            }
        }
        return false;
    }
}
