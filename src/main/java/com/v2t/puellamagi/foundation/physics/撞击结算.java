package com.v2t.puellamagi.foundation.physics;

/** 硬度是游戏内的材料近似。硬墙把更多冲击留给运动物体，软墙吸能并更容易出现裂纹。 */
public record 撞击结算(double 安全速度, double 伤害倍率, double 等分硬度, double 破坏功) {
    public record 结果(float 实体伤害, double 方块损伤) {}

    public 结果 求解(接触运动 motion, double mass, double hardness) {
        double energy = motion.撞停能量(mass, 安全速度);
        if (energy <= 0) return new 结果(0, 0);
        if (hardness < 0) return new 结果((float) (energy * 伤害倍率), 0);
        double absorbed = energy * 等分硬度 / (hardness + 等分硬度);
        double cracks = hardness == 0 ? 1 : absorbed / (hardness * 破坏功);
        return new 结果((float) ((energy - absorbed) * 伤害倍率), cracks);
    }
}
