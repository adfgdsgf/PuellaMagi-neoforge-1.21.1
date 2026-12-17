package com.v2t.puellamagi.foundation.rope;

import net.minecraft.world.phys.Vec3;

import java.util.List;

/** 从绷紧端到各末跨支点的总长度沿运动方向的导数。越过极小值后支线会开始回拉。 */
public final class 弹射行程 {
    private Vec3 上刻;
    private boolean 已加速;

    public 弹射行程(Vec3 start) { 上刻 = start; }

    /** 沿实际拉开的方向观察。两侧末跨提供相反的横向支撑才形成弓，和玩家朝向无关。 */
    public static boolean 两侧支撑(Vec3 point, Vec3 motion, List<Vec3> guides) {
        var axis = motion.normalize();
        if (axis.lengthSqr() == 0) return false;
        var lateral = new java.util.ArrayList<Vec3>(guides.size());
        for (var guide : guides) {
            var arm = guide.subtract(point);
            var span = arm.subtract(axis.scale(axis.dot(arm))).normalize();
            if (span.lengthSqr() == 0) continue;
            for (var prior : lateral) if (prior.dot(span) < 0) return true;
            lateral.add(span);
        }
        return false;
    }

    private static double 变化率(Vec3 point, List<Vec3> guides, Vec3 step) {
        double rate = 0;
        for (var guide : guides) rate += point.subtract(guide).normalize().dot(step);
        return rate;
    }

    public boolean 脱离(Vec3 point, List<Vec3> guides, boolean slack, double restSpeed) {
        var step = point.subtract(上刻);
        // 在同一组支点上比较扫过的两端，第一步直接跨过最低点也能检测到。
        if (变化率(上刻,guides,step) < 0) 已加速 = true;
        上刻 = point;
        return 已加速 && (step.lengthSqr() > 0 && 变化率(point,guides,step) >= 0
                || slack && step.lengthSqr() <= restSpeed*restSpeed);
    }

    /** 储能与拉力平方成正比。仅增加伸长的那部分输入受到阻力，回走和横移保留。 */
    public static Vec3 限制(Vec3 motion, Vec3 pull) {
        var axis = pull.normalize();
        double opposing = Math.min(0,motion.dot(axis));
        return motion.subtract(axis.scale(opposing * Math.min(1,pull.lengthSqr())));
    }
}
