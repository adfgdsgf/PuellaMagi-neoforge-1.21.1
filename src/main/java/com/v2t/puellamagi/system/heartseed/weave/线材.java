package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.foundation.physics.受拉材料;

/** 加股改变截面，注入魔力改变单位强度。两者独立，均按实际维持的线段付费。 */
record 线材(int 股数, int 投入) {
    static int 段数(double length) { return (int)Math.ceil(length / 心之种配置.每段长度.get()); }
    int 占用(int segments) { return (int)Math.min(Integer.MAX_VALUE,(long)segments * 用量() * 心之种配置.每段出力.get()); }
    float 魔耗(int segments) { return (float)segments * 用量() * 心之种配置.每段魔耗.get().floatValue(); }

    double 直径() { return 2 * 截面().半径(心之种配置.丝线半径.get()); }

    int 用量() { return 股数 * 投入; }

    受拉材料.截面 截面(double strength, double bonus, double toughness) {
        var material = new 受拉材料(strength * (1 + (投入 - 1) * bonus), toughness);
        return new 受拉材料.截面(material, 股数);
    }

    受拉材料.截面 截面() {
        return 截面(心之种配置.丝线强度.get(), 心之种配置.强化增幅.get(), 心之种配置.丝线韧性.get());
    }
}
