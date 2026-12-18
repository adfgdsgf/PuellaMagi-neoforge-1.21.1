package com.v2t.puellamagi.foundation.growth;

/** 负荷和修习程度使用同一尺度。重复相同条件只逼近其需求，低负荷不冲掉旧能力。 */
public final class 修习规律 {
    private 修习规律() {}

    /** 时长以标准修习时长为单位。已有修习越深，响应同样差值需要的时间越长。 */
    public static double 推进(double 已有, double 需求, double 时长) {
        if (!(需求 > 已有 && 时长 > 0) || !Double.isFinite(需求) || !Double.isFinite(时长)) return 已有;
        double 响应 = -Math.expm1(-时长 * Math.exp(-已有));
        return Math.min(需求, 已有 + (需求 - 已有) * 响应);
    }

    /** 逼近完全掌握，不能超过一。 */
    public static double 掌握(double 修习程度) {
        return 修习程度 / (1 + 修习程度);
    }

    /** 高于或低于自然值都要求额外控制，零值也有有限的难度。 */
    public static double 偏离(double 倍率) {
        return Math.abs(倍率 - 1) / (倍率 + 1);
    }
}
