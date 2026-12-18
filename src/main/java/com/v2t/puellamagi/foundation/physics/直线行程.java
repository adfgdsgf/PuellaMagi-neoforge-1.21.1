package com.v2t.puellamagi.foundation.physics;

import net.minecraft.world.phys.Vec3;

/** 有限行程的匀速运动。时间以刻计，里程以格计。起步前与到达后都不外推。 */
public record 直线行程(Vec3 起点, Vec3 方向, double 全长, double 速度) {
    public 直线行程 {
        double 长度 = 方向.length();
        if (!Double.isFinite(起点.lengthSqr()) || !(长度 > 0) || !Double.isFinite(长度)
                || !(全长 > 0) || !Double.isFinite(全长) || !(速度 > 0) || !Double.isFinite(速度))
            throw new IllegalArgumentException("无效的运动参数");
        if (Math.abs(长度 - 1) > 1e-12) 方向 = 方向.scale(1 / 长度);
    }

    public double 里程(double 已行时间) { return Math.clamp(已行时间 * 速度, 0, 全长); }
    public double 耗时(double 里程) { return Math.clamp(里程, 0, 全长) / 速度; }
    public Vec3 位置(double 里程) { return 起点.add(方向.scale(Math.clamp(里程, 0, 全长))); }
}
