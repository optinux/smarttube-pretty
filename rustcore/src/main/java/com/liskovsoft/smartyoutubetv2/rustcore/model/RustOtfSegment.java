package com.liskovsoft.smartyoutubetv2.rustcore.model;

/**
 * Immutable OTF segment duration/repeat entry parsed by Rust {@code otf::parse_otf_segments}.
 */
public final class RustOtfSegment {
    public final String duration;
    public final String repeatCount;

    public RustOtfSegment(String duration, String repeatCount) {
        this.duration = duration;
        this.repeatCount = repeatCount;
    }
}
