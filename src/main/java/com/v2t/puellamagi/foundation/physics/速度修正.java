package com.v2t.puellamagi.foundation.physics;

import net.minecraft.world.phys.Vec3;

/** 一次从当前速度到期望速度的调整。只请求差值对应的冲量，供给不足时保留未完成的偏差。 */
public record 速度修正(Vec3 当前, Vec3 目标) {
    /** 沿着期望方向已有的额外速度可以借用。垂直于该方向的速度仍需修正。 */
    public static 速度修正 顺势(Vec3 当前, Vec3 期望) {
        double 长度平方 = 期望.lengthSqr();
        double 顺向 = 当前.dot(期望);
        return new 速度修正(当前, 顺向 > 长度平方 ? 期望.scale(顺向 / 长度平方) : 期望);
    }

    public double 所需冲量(double 质量) { return 质量 * 当前.distanceTo(目标); }

    public Vec3 按比例(double 比例) {
        if (比例 <= 0) return 当前;
        if (比例 >= 1) return 目标;
        return 当前.lerp(目标, 比例);
    }

    public Vec3 施力(double 质量, double 冲量) {
        double 所需 = 所需冲量(质量);
        return 所需 <= 冲量 ? 目标 : 按比例(冲量 / 所需);
    }
}
