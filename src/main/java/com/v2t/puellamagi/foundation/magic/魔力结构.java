package com.v2t.puellamagi.foundation.magic;

import com.v2t.puellamagi.foundation.energy.能量截面;
import com.v2t.puellamagi.foundation.energy.脉冲干涉;
import java.util.Objects;
import com.v2t.puellamagi.foundation.geometry.球组;
import com.v2t.puellamagi.foundation.energy.截面分布;
import java.util.function.IntToDoubleFunction;
import com.v2t.puellamagi.foundation.physics.柔性接触;
import com.v2t.puellamagi.foundation.physics.位置追随;
import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import net.minecraft.world.phys.Vec3;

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

    /** 直接复用显影所依据的局部密度，受压、叠合、分散都会改变下一步的流动性。 */
    public IntToDoubleFunction 流动性(球组 实际) {
        return new IntToDoubleFunction() {
            private java.util.List<截面分布.样本> 分布;
            @Override public double applyAsDouble(int i) {
                if(分布==null) 分布=截面分布.测量(实际,截面);
                double 基准=截面.面密度();
                return 基准/(基准+分布.get(i).局部密度());
            }
        };
    }

    public 柔性接触 随形(碰撞场景 场景,Vec3 从,Vec3 到,球组 当前,球组 原形,球组 期望,位置追随 驱动,double 时长) {
        double 尺度=期望.范围(Vec3.ZERO).getSize()*.5;
        double 回正=驱动.复位比例(尺度,时长*维持比例);
        return new 柔性接触(场景,从,到,当前,原形,期望,回正);
    }

    /** 单位面积上的可见强度。相同投入摊得越开，局部越暗。 */
    public double 相对亮度(double 参考面密度) {
        if (!(参考面密度 > 0 && Double.isFinite(参考面密度))) throw new IllegalArgumentException("参考密度无效");
        return Math.sqrt(截面.面密度() / 参考面密度);
    }
}
