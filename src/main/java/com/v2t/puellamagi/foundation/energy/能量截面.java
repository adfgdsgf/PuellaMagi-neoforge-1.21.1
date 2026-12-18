package com.v2t.puellamagi.foundation.energy;

import java.util.ArrayList;
import java.util.List;

/** 同一束中每份能量占据相同的截面积。分流守恒，损耗按当前余量缩小截面，不假设质量。 */
public record 能量截面(double 份量, double 单位半径) {
    public 能量截面 {
        if (!(份量 > 0) || !Double.isFinite(份量) || !(单位半径 > 0) || !Double.isFinite(单位半径))
            throw new IllegalArgumentException("份量和单位半径必须为有限正数");
    }

    public double 尺度() { return Math.sqrt(份量); }
    public double 半径() { return 单位半径 * 尺度(); }

    /** 比例基于当前剩余量。完全耗尽的脉冲由持有者移除。 */
    public 能量截面 保留(double 比例) {
        if (!(比例 > 0 && 比例 <= 1)) throw new IllegalArgumentException("无效的保留比例");
        return 比例 == 1 ? this : new 能量截面(份量 * 比例, 单位半径);
    }

    /** 一次性分摊同一份投入。末支承接余数，分支数量不会放大总量。 */
    public List<能量截面> 分流(int... 权重) {
        if (权重.length == 0) throw new IllegalArgumentException("缺少分支");
        long 合计 = 0;
        for (int 权 : 权重) {
            if (权 <= 0) throw new IllegalArgumentException("权重必须为正");
            合计 += 权;
        }
        if (权重.length == 1) return List.of(this);
        var 分支 = new ArrayList<能量截面>(权重.length);
        double 剩余 = 份量;
        for (int 权 : 权重) {
            double 分得 = 剩余 * ((double) 权 / 合计);
            分支.add(new 能量截面(分得, 单位半径));
            剩余 -= 分得;
            合计 -= 权;
        }
        return List.copyOf(分支);
    }
}
