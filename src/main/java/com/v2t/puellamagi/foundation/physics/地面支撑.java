package com.v2t.puellamagi.foundation.physics;

import net.minecraft.world.phys.Vec3;

/** 只处理接触面的水平冲量。方块的 friction 越接近 1，表面越滑。 */
public final class 地面支撑 {
    private 地面支撑() {}

    static double 摩擦预算(double gravity, double slip) {
        return Math.max(0,gravity) * (1 - Math.clamp(slip,0,1));
    }

    private static Vec3 抵消(Vec3 velocity,double budget) {
        double horizontal = velocity.horizontalDistance();
        if (horizontal == 0 || budget <= 0) return velocity;
        double kept = Math.max(0,1 - budget/horizontal);
        return velocity.multiply(kept,1,kept);
    }

    /** 法向修正给出本步摩擦预算。预算足以抵消切向位移时静止，否则只扣除可抵消的部分。 */
    public static Vec3 接地(Vec3 delta,double normal,double slip,double grip) {
        return 抵消(delta,摩擦预算(normal,slip)*grip);
    }

    /** 上提减轻脚下压力，离地时不再借力。 */
    public static Vec3 分担(Vec3 delta, double gravity, double slip, double grip) {
        return 接地(delta,gravity-delta.y,slip,grip);
    }

    /** 每刻最多扣除摩擦能抵消的速度，低速时精确停在零，不反向也不无限滑行。 */
    public static Vec3 滑动(Vec3 velocity, double gravity, double slip) {
        return 抵消(velocity,摩擦预算(gravity,slip));
    }

    public static Vec3 起滑(Vec3 delta,double gravity,double slip) {
        if (delta.horizontalDistance() > 摩擦预算(gravity-delta.y,slip)) return delta;
        return new Vec3(0,delta.y,0);
    }
}
