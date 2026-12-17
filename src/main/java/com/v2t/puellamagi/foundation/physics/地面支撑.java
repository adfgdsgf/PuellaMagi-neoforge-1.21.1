package com.v2t.puellamagi.foundation.physics;

import net.minecraft.world.phys.Vec3;

/** 借力只抵消本次外力的水平增速。原版继续处理行走、惯性、滑动和起跳。 */
public final class 地面支撑 {
    private 地面支撑() {}

    public static Vec3 分担(Vec3 delta, double gravity, double slip, double grip) {
        double horizontal = delta.horizontalDistance();
        if (horizontal == 0) return delta;
        // MC 方块的 friction 越接近 1 越滑。上提减轻脚下压力，离地时完全失去支撑。
        double pressure = Math.max(0, gravity - delta.y);
        double budget = pressure * (1 - Math.clamp(slip, 0, 1)) * grip;
        double share = Math.min(1, budget / horizontal);
        return delta.multiply(1 - share, 1, 1 - share);
    }
}
