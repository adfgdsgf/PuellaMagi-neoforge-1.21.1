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
    public double 面积() { return Math.PI * 半径() * 半径(); }
    public double 面密度() { return 份量 / 面积(); }

    /** 中心浓、边缘渐隐。半径内的面积积分恰为原份量，重叠处可直接相加。 */
    public double 局部面密度(double 距离平方) {
        return 3*面密度()*相对密度(距离平方);
    }

    public double 相对密度(double 距离平方) {
        double 半径=半径();
        if(距离平方>=半径*半径) return 0;
        double 余=1-距离平方/(半径*半径);
        return 余*余;
    }

    /** 同一份能量改变分布，不影响份量。与损耗、分流的等密度缩小不同。 */
    public 能量截面 展至(double 新半径) {
        return new 能量截面(份量, 新半径 / 尺度());
    }

    /** 汇入给定区域。叠在原处与并排摊开有相同总量、不同面密度。 */
    public 能量截面 汇入(能量截面 另一份, double 目标半径) {
        double 总量 = 份量 + 另一份.份量;
        return new 能量截面(总量, 目标半径 / Math.sqrt(总量));
    }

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
