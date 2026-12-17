package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 法向指向挤压方向。持续接触期间保持同一侧，越过面中心也不会突然反向。 */
public record 接触面(Vec3 原点, Vec3 法向) {
    public 接触面 {
        法向 = 法向.normalize();
        if (法向.lengthSqr() == 0) throw new IllegalArgumentException("Zero contact normal");
    }

    public static double 投影半径(AABB box, Vec3 axis) {
        return .5 * (Math.abs(axis.x) * box.getXsize() + Math.abs(axis.y) * box.getYsize()
                + Math.abs(axis.z) * box.getZsize());
    }

    public double 压入(AABB box) {
        return box.getCenter().subtract(原点).dot(法向) + 投影半径(box, 法向);
    }

    /** 本刻箱体前缘第一次接触平面的时间比例。已重叠且继续靠近时从刻初算起。 */
    public double 进入时刻(AABB box, Vec3 delta) {
        double speed = delta.dot(法向);
        double depth = 压入(box);
        if (speed <= 0 || depth <= 0 || depth - speed > 投影半径(box, 法向)) return Double.POSITIVE_INFINITY;
        return Math.max(0, 1 - depth / speed);
    }
}
