package com.v2t.puellamagi.foundation.physics;

import net.minecraft.world.phys.Vec3;

/** 仅归因于外力的速度。摩擦后不超过真实速度，反向后不再沿用之前的动量。 */
public record 外力余速(Vec3 速度) {
    public static final 外力余速 静止 = new 外力余速(Vec3.ZERO);

    private static double 限制(double original, double current) {
        return original * current <= 0 ? 0 : Math.copySign(Math.min(Math.abs(original), Math.abs(current)), original);
    }

    public 外力余速 跟随(Vec3 actual) {
        return new 外力余速(new Vec3(限制(速度.x, actual.x), 限制(速度.y, actual.y), 限制(速度.z, actual.z)));
    }

    public 外力余速 叠加(Vec3 before, Vec3 delta) {
        return new 外力余速(跟随(before).速度.add(delta)).跟随(before.add(delta));
    }
}
