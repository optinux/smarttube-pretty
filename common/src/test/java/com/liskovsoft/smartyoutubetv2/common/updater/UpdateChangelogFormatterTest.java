package com.liskovsoft.smartyoutubetv2.common.updater;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class UpdateChangelogFormatterTest {

    @Test
    public void filtersMergeCommitsStripsBulletsAndDeduplicates() {
        List<String> raw = Arrays.asList(
                "Merge remote-tracking branch 'upstream/master'",
                "Merge branch 'fix/foo' of https://github.com/example/repo",
                "Merge pull request #123 from user/branch",
                "Merge tag 'v33.07'",
                "• fix(DIAL): api 17 fix",
                "-  fix(DIAL): api 17 fix  ",
                "* chore: update SharedModules",
                "   ",
                null,
                "bump 33.07"
        );

        List<String> filtered = UpdateChangelogFormatter.filterMeaningful(raw);
        assertEquals(
                Arrays.asList("fix(DIAL): api 17 fix", "chore: update SharedModules", "bump 33.07"),
                filtered
        );
    }

    @Test
    public void usesFallbackWhenOnlyMergeCommitsArePresent() {
        List<String> raw = Arrays.asList(
                "Merge remote-tracking branch 'upstream/master'",
                "Merge branch 'contrib/something'"
        );

        List<String> display = UpdateChangelogFormatter.formatForDisplay(
                raw, 10, 120, "General improvements and bug fixes");
        assertEquals(Collections.singletonList("General improvements and bug fixes"), display);
    }

    @Test
    public void returnsEmptyListWhenRawInputIsEmpty() {
        List<String> display = UpdateChangelogFormatter.formatForDisplay(
                Collections.emptyList(), 10, 120, "Fallback");
        assertTrue(display.isEmpty());
    }

    @Test
    public void truncatesAtWordBoundaryAndRespectsMaxItems() {
        List<String> raw = Arrays.asList(
                "First update entry that is intentionally long enough to require clean word boundary truncation",
                "Second item",
                "Third item"
        );

        List<String> display = UpdateChangelogFormatter.formatForDisplay(raw, 2, 40, null);
        assertEquals(2, display.size());
        assertEquals("First update entry that is…", display.get(0));
        assertEquals("Second item", display.get(1));
    }

    @Test
    public void formatsBytesAndSpeeds() {
        assertEquals("0 B", UpdateChangelogFormatter.formatBytes(-5));
        assertEquals("512 B", UpdateChangelogFormatter.formatBytes(512));
        assertEquals("12 KB", UpdateChangelogFormatter.formatBytes(12 * 1024));
        assertEquals("29.8 MB", UpdateChangelogFormatter.formatBytes(Math.round(29.8 * 1024 * 1024)));

        assertEquals("", UpdateChangelogFormatter.formatSpeed(0));
        assertEquals("", UpdateChangelogFormatter.formatSpeed(500));
        assertEquals("450 KB/s", UpdateChangelogFormatter.formatSpeed(450 * 1024));
        assertEquals("4.2 MB/s", UpdateChangelogFormatter.formatSpeed(4.2 * 1024 * 1024));
    }
}
