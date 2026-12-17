package com.v2t.puellamagi.foundation.geometry;

import java.util.Optional;

/** 连续区间。相切不算有面积的交集。 */
public record 区间(double 左, double 右) {
    public 区间 {
        if (!(左 < 右)) throw new IllegalArgumentException("Empty interval");
    }

    public Optional<区间> 交集(区间 other) {
        double left = Math.max(左, other.左), right = Math.min(右, other.右);
        return left < right ? Optional.of(new 区间(left, right)) : Optional.empty();
    }
}
