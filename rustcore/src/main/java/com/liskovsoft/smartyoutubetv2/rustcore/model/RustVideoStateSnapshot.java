package com.liskovsoft.smartyoutubetv2.rustcore.model;

import java.util.List;

/**
 * Immutable persisted {@code VideoStateService} snapshot decoded by Rust.
 */
public final class RustVideoStateSnapshot {
    public final boolean isHistoryBroken;
    public final List<RustVideoStateEntry> entries;

    public RustVideoStateSnapshot(boolean isHistoryBroken, List<RustVideoStateEntry> entries) {
        this.isHistoryBroken = isHistoryBroken;
        this.entries = entries;
    }
}
