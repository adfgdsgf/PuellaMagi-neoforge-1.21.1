package com.v2t.puellamagi.foundation.physics;

import net.minecraft.world.phys.Vec3;

/** 短时碰撞的能量近似。切向不受摩擦，法向可恢复的能量比例随材料余量减小。 */
public record 弹性碰撞(double 轻载恢复系数) {
    public 弹性碰撞 {
        if (!Double.isFinite(轻载恢复系数) || 轻载恢复系数 < 0 || 轻载恢复系数 > 1)
            throw new IllegalArgumentException("Invalid restitution");
    }

    /** 恢复系数是速度比，混合时按各部分承担的功加权平均能量比。 */
    public static final class 合成 {
        private double 总量, 可恢复;

        public void 加入(弹性碰撞 response, double weight) { 加入(response,weight,1); }
        public void 加入(弹性碰撞 response, double weight, double recoverable) {
            if (!(weight >= 0 && Double.isFinite(weight))) throw new IllegalArgumentException("Invalid weight");
            总量 += weight;
            可恢复 += weight * recoverable * response.轻载恢复系数 * response.轻载恢复系数;
        }

        public 弹性碰撞 结果() {
            return new 弹性碰撞(总量 > 0 ? Math.sqrt(Math.min(1,可恢复/总量)) : 0);
        }
    }

    public record 响应(Vec3 速度, boolean 穿透) {}

    public 响应 结算(接触运动 motion, Vec3 inward, double mass, double energy, double capacity) {
        // 输入动能已经扣除前面断裂材料吸收的功，不能再用撞击前的法向速度。
        double speed = Math.sqrt(2 * energy / mass);
        if (energy >= capacity) {
            speed = Math.sqrt(2 * Math.max(0,energy-capacity) / mass);
            return new 响应(motion.切向速度().add(inward.scale(speed)),true);
        }
        double rebound = 轻载恢复系数 * Math.sqrt(1-energy/capacity);
        return new 响应(motion.切向速度().subtract(inward.scale(speed*rebound)),false);
    }
}
