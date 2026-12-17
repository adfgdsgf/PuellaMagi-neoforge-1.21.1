package com.v2t.puellamagi.foundation.physics;

import net.minecraft.world.phys.Vec3;

/** 在接触处取两侧的瞬时速度，正方向由调用方指定。法向保留符号，切向保留方向。 */
public record 接触运动(double 法向速度, Vec3 切向速度) {
    public static 接触运动 计算(Vec3 moving, Vec3 surface, Vec3 normal) {
        var axis = normal.normalize();
        if (axis.lengthSqr() == 0) throw new IllegalArgumentException("Zero contact normal");
        var relative = moving.subtract(surface);
        double speed = relative.dot(axis);
        return new 接触运动(speed, relative.subtract(axis.scale(speed)));
    }

    /** 非弹性撞停时能耗散的法向动能。低速接触和离开表面的运动不产生撞击。 */
    public double 撞停能量(double mass, double safeSpeed) {
        if (法向速度 <= safeSpeed) return 0;
        return .5 * mass * (法向速度 * 法向速度 - safeSpeed * safeSpeed);
    }
}
