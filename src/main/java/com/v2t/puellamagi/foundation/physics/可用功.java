package com.v2t.puellamagi.foundation.physics;

import net.minecraft.world.phys.Vec3;

/** 单次释放的做功上界。对合成冲量求实际动能增量，反向施力不会凭空补充储能。 */
public final class 可用功 {
    private double 剩余;

    public 可用功(double energy) {
        if (energy < 0 || !Double.isFinite(energy)) throw new IllegalArgumentException("Invalid stored energy");
        剩余 = energy;
    }

    public Vec3 取用(Vec3 velocity, Vec3 delta, double inverseMass) {
        if (inverseMass <= 0 || delta.lengthSqr() == 0) return Vec3.ZERO;
        double projection = velocity.dot(delta);
        double work = (.5 * delta.lengthSqr() + projection) / inverseMass;
        if (work <= 0) return delta;
        if (work <= 剩余) {
            剩余 -= work;
            return delta;
        }
        // |v + t·Δv|² = |v|² + 2E/m，只截短本次冲量，不改原速度。
        double scale = (Math.sqrt(projection*projection + 2*剩余*inverseMass*delta.lengthSqr())-projection)
                / delta.lengthSqr();
        剩余 = 0;
        return delta.scale(scale);
    }
}
