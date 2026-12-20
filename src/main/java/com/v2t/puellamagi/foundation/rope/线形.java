package com.v2t.puellamagi.foundation.rope;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** 两个固定支撑之间的实际折线。按物体上一刻相对折线的位置选受压方向，允许物体和线都在运动。 */
public record 线形(List<Vec3> 点) {
    static final double 采样间距 = .14;
    static final double 重力 = .08;

    public 线形 { 点 = List.copyOf(点); }

    public AABB 搜索范围(double reach) {
        var area = new AABB(点.getFirst(), 点.getLast());
        for (int i = 1; i + 1 < 点.size(); i++) area = area.minmax(new AABB(点.get(i), 点.get(i)));
        return area.inflate(reach, 1e-6, reach);
    }

    public record 方位(boolean 反向, double 间距) {}

    /** 在旧折线上寻找水平最近点，区分两侧。偏移后接触的物体无需再次经过初始直线。 */
    public 方位 方位(AABB box) {
        var center = box.getCenter();
        var along = 点.getLast().subtract(点.getFirst()).multiply(1, 0, 1).normalize();
        var normal = new Vec3(-along.z, 0, along.x);
        double best = Double.POSITIVE_INFINITY;
        boolean reverse = false;
        for (int i = 1; i < 点.size(); i++) {
            var edge = 点.get(i).subtract(点.get(i - 1)).multiply(1, 0, 1);
            var delta = center.subtract(点.get(i - 1)).multiply(1, 0, 1);
            double t = Math.clamp(delta.dot(edge) / Math.max(1e-12, edge.lengthSqr()), 0, 1);
            var separation = delta.subtract(edge.scale(t));
            if (separation.lengthSqr() < best) {
                best = separation.lengthSqr();
                reverse = separation.dot(normal) > 0;
            }
        }
        return new 方位(reverse, Math.sqrt(best) - 横向接触.半径(box));
    }
}
