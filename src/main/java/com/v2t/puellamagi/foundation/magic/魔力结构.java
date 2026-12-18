package com.v2t.puellamagi.foundation.magic;

import com.v2t.puellamagi.foundation.energy.能量截面;
import com.v2t.puellamagi.foundation.energy.脉冲干涉;
import java.util.Objects;

/**
 * 一份魔力占据的空间与受扰时能自行维持的部分。份量只参与相对惯性，
 * 不隐含重量、热量或不透明度。能量分布与接触解算分别由能量层、物理层负责。
 */
public record 魔力结构(能量截面 截面, double 维持比例) {
    public 魔力结构 {
        Objects.requireNonNull(截面);
        if (!(维持比例 >= 0 && 维持比例 <= 1)) throw new IllegalArgumentException("维持比例越界");
    }

    /** 两部分共享同一次冲量交换。受维持部分可随碰撞改向，游离部分按前向余量逸散。 */
    public double 剩余比例(脉冲干涉.响应 接触) {
        return 维持比例 + (1 - 维持比例) * 接触.保留比例();
    }

    /** 单位面积上的可见强度。相同投入摊得越开，局部越暗。 */
    public double 相对亮度(double 参考面密度) {
        if (!(参考面密度 > 0 && Double.isFinite(参考面密度))) throw new IllegalArgumentException("参考密度无效");
        return Math.sqrt(截面.面密度() / 参考面密度);
    }
}
