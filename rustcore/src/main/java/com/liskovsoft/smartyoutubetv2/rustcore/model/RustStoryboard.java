package com.liskovsoft.smartyoutubetv2.rustcore.model;

import androidx.annotation.Nullable;

/**
 * Immutable storyboard selection parsed by Rust {@code storyboard::parse_storyboard_spec}.
 */
public final class RustStoryboard {
    public final int width;
    public final int height;
    public final int cols;
    public final int rows;
    public final int durationEachMs;
    public final int startNum;
    public final int groupDurationMs;
    public final String urlTemplate;
    @Nullable
    public final String signature;

    public RustStoryboard(
            int width,
            int height,
            int cols,
            int rows,
            int durationEachMs,
            int startNum,
            int groupDurationMs,
            String urlTemplate,
            @Nullable String signature
    ) {
        this.width = width;
        this.height = height;
        this.cols = cols;
        this.rows = rows;
        this.durationEachMs = durationEachMs;
        this.startNum = startNum;
        this.groupDurationMs = groupDurationMs;
        this.urlTemplate = urlTemplate;
        this.signature = signature;
    }

    public String formatGroupUrl(int imgNum) {
        String link = urlTemplate.replace("$M", String.valueOf(imgNum + startNum));
        if (signature != null) {
            link += (link.contains("?") ? "&" : "?") + "sigh=" + signature;
        }
        return link;
    }
}
