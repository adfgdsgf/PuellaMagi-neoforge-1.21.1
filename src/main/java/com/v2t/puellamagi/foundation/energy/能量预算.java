package com.v2t.puellamagi.foundation.energy;

/** 同一结算时段的能量总量与并发出力。仅用于换算，不持有余额或占用。 */
public record 能量预算(double 总量, double 出力) {
    public 能量预算 {
        if (!Double.isFinite(总量) || 总量 < 0 || !Double.isFinite(出力) || 出力 < 0)
            throw new IllegalArgumentException("Invalid energy budget");
    }

    public boolean 容纳(能量预算 demand) {
        return 总量 >= demand.总量 && 出力 >= demand.出力;
    }
}
