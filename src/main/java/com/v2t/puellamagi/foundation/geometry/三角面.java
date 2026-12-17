package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 两条共享端点的线段连续变化时扫过的面。用三角形与轴对齐盒的分离轴测试，包含面内命中。 */
public record 三角面(Vec3 a, Vec3 b, Vec3 c) {
    public AABB 包围盒() {
        return new AABB(a,b).minmax(new AABB(a,c));
    }

    public boolean 相交(AABB box) {
        // 世界三轴先做粗筛。其余投影在盒中心的局部坐标中计算，避免远离原点时损失精度。
        if (!包围盒().intersects(box)) return false;
        var origin = box.getCenter();
        var u = a.subtract(origin);
        var v = b.subtract(origin);
        var w = c.subtract(origin);
        var ab = b.subtract(a);
        var ac = c.subtract(a);
        return !分离(ab.cross(ac),box,u,v,w) && !边分离(ab,box,u,v,w)
                && !边分离(ac,box,u,v,w) && !边分离(c.subtract(b),box,u,v,w);
    }

    private static boolean 边分离(Vec3 edge, AABB box, Vec3 u, Vec3 v, Vec3 w) {
        return 分离(new Vec3(0,edge.z,-edge.y),box,u,v,w)
                || 分离(new Vec3(-edge.z,0,edge.x),box,u,v,w)
                || 分离(new Vec3(edge.y,-edge.x,0),box,u,v,w);
    }

    private static boolean 分离(Vec3 axis, AABB box, Vec3 u, Vec3 v, Vec3 w) {
        double r = 接触面.投影半径(box,axis);
        double x = u.dot(axis), y = v.dot(axis), z = w.dot(axis);
        return Math.min(x,Math.min(y,z)) > r || Math.max(x,Math.max(y,z)) < -r;
    }
}
