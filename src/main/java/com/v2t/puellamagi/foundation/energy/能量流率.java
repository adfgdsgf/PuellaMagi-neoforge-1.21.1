package com.v2t.puellamagi.foundation.energy;

/** 把出力刻度换成单位时间的能量。供给时间与扣款频率、冷却时间彼此独立。 */
public record 能量流率(double 每秒一单位能量所需出力) {
    public 能量流率 {
        if (!(每秒一单位能量所需出力 > 0) || !Double.isFinite(每秒一单位能量所需出力))
            throw new IllegalArgumentException("出力换算必须为有限正数");
    }

    public 能量预算 持续(double 出力) { return 供给(出力, 1); }

    public 能量预算 供给(double 出力, double 秒数) {
        if (!(秒数 > 0) || !Double.isFinite(秒数)) throw new IllegalArgumentException("供给时间必须为有限正数");
        return new 能量预算(出力 * 秒数 / 每秒一单位能量所需出力, 出力);
    }
}
