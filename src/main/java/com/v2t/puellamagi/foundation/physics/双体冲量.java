package com.v2t.puellamagi.foundation.physics;

import net.minecraft.world.phys.Vec3;

/** 沿接触法线交换等量反向冲量。切向不受影响，惯性按参与本次接触的量计算。 */
public record 双体冲量(Vec3 甲速度, Vec3 乙速度) {
    public static 双体冲量 非弹性(Vec3 甲速, double 甲惯性, Vec3 乙速, double 乙惯性, Vec3 甲指向乙) {
        return 交换(甲速,甲惯性,乙速,乙惯性,甲指向乙,0);
    }

    public static 双体冲量 交换(Vec3 甲速,double 甲惯性,Vec3 乙速,double 乙惯性,Vec3 甲指向乙,double 恢复系数) {
        if(!(恢复系数>=0 && 恢复系数<=1)) throw new IllegalArgumentException("无效的恢复系数");
        if (!(甲惯性 > 0 && 乙惯性 > 0 && Double.isFinite(甲惯性 + 乙惯性)))
            throw new IllegalArgumentException("惯性必须为有限正数");
        double 距离 = 甲指向乙.length();
        if (距离 == 0) return new 双体冲量(甲速, 乙速);
        var 法向 = 甲指向乙.scale(1 / 距离);
        double 接近速度 = 接触运动.计算(甲速, 乙速, 法向).法向速度();
        if (接近速度 <= 0) return new 双体冲量(甲速, 乙速);
        接近速度 *= 1+恢复系数;
        double 总惯性 = 甲惯性 + 乙惯性;
        return new 双体冲量(甲速.subtract(法向.scale(接近速度 * 乙惯性 / 总惯性)),
                乙速.add(法向.scale(接近速度 * 甲惯性 / 总惯性)));
    }
}
