package com.v2t.puellamagi.foundation.physics;

import net.minecraft.world.phys.Vec3;

/** 短时碰撞的能量近似。切向不受摩擦，法向可恢复的能量比例随材料余量减小。 */
public record 弹性碰撞(double 轻载恢复系数) {
    public 弹性碰撞 {
        if (!Double.isFinite(轻载恢复系数) || 轻载恢复系数 < 0 || 轻载恢复系数 > 1)
            throw new IllegalArgumentException("Invalid restitution");
    }

    public record 响应(Vec3 速度, boolean 穿透) {}

    public 响应 结算(接触运动 motion, Vec3 inward, double mass, double energy, double capacity) {
        double speed = motion.法向速度();
        if (energy >= capacity) {
            speed = Math.sqrt(2 * Math.max(0,energy-capacity) / mass);
            return new 响应(motion.切向速度().add(inward.scale(speed)),true);
        }
        double rebound = 轻载恢复系数 * Math.sqrt(1-energy/capacity);
        return new 响应(motion.切向速度().subtract(inward.scale(speed*rebound)),false);
    }
}
