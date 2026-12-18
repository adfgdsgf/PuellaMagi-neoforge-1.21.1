package com.v2t.puellamagi.system.heartseed.meditation;

import com.v2t.puellamagi.foundation.growth.修习过程;
import com.v2t.puellamagi.foundation.growth.修习记录;
import com.v2t.puellamagi.system.heartseed.growth.心之种成长;
import net.minecraft.SharedConstants;

/** 灵魂承载与魔力储量是两项独立条件。掌控只影响运用，余额只影响能否维持变身。 */
public record 本相构建(double 储量, double 灵魂) {
    static final String 灵魂通道 = "soul";
    private static final double 静修负荷 = .06;
    private static final double 承载要求 = .5;
    private static final int 同调刻数 = 4 * SharedConstants.TICKS_PER_SECOND;

    public static 本相构建 读取(修习记录 记录) {
        return new 本相构建(记录.程度(心之种成长.储量), 记录.程度(灵魂通道));
    }

    static void 灵思负荷(修习过程 过程) {
        过程.承受(心之种成长.储量, 静修负荷);
        过程.承受(灵魂通道, 1);
    }

    private double 承载() {
        return Math.min(储量 / 静修负荷, 灵魂) / 承载要求;
    }

    public boolean 可构建() { return 承载() >= 1; }

    /** 余裕越大越容易同调，完成后保持稳定，松手不需要卡某一帧。 */
    public double 同调(double 持续刻数) {
        return 可构建() ? Math.clamp(持续刻数 * 承载() / 同调刻数, 0, 1) : 0;
    }
}
