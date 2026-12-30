package com.liskovsoft.smartyoutubetv2.rustcore.model;

import androidx.annotation.Nullable;

public final class RustCacheResult<T> {
    public enum Status {
        MISS,
        NEGATIVE_HIT,
        HIT
    }

    private static final RustCacheResult<?> MISS_INSTANCE = new RustCacheResult<>(Status.MISS, null);
    private static final RustCacheResult<?> NEGATIVE_INSTANCE = new RustCacheResult<>(Status.NEGATIVE_HIT, null);

    public final Status status;
    @Nullable
    public final T value;

    private RustCacheResult(Status status, @Nullable T value) {
        this.status = status;
        this.value = value;
    }

    @SuppressWarnings("unchecked")
    public static <T> RustCacheResult<T> miss() {
        return (RustCacheResult<T>) MISS_INSTANCE;
    }

    @SuppressWarnings("unchecked")
    public static <T> RustCacheResult<T> negativeHit() {
        return (RustCacheResult<T>) NEGATIVE_INSTANCE;
    }

    public static <T> RustCacheResult<T> hit(T value) {
        return new RustCacheResult<>(Status.HIT, value);
    }
}
