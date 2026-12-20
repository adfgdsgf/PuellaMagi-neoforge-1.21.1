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

    /** 硬表面只改变法向速度。脱离表面的数值余量也计入总路程。 */
    public java.util.Optional<直线行程> 反弹(Vec3 接触点, Vec3 外法向) {
        if (外法向 == null || 外法向.lengthSqr() < 1e-12) return java.util.Optional.empty();
        var 相对 = 接触运动.计算(方向, Vec3.ZERO, 外法向);
        if (相对.法向速度() >= -1e-9) return java.util.Optional.empty();
        double 离面 = 1e-7;
        double 剩余 = 全长 - 起点.distanceTo(接触点) - 离面;
        if (剩余 <= 0) return java.util.Optional.empty();
        var 起步 = 接触点.add(外法向.normalize().scale(离面));
        return java.util.Optional.of(new 直线行程(起步, 相对.离面速度(外法向, 1), 剩余, 速度));
    }
}
