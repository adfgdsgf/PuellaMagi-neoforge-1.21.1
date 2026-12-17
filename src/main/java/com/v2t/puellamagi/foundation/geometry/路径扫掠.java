package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

/** 球沿直线扫过折线。每段由圆柱和端球组成，返回最早的接触和沿折线的距离。 */
public final class 路径扫掠 {
    private 路径扫掠() {}
    public record 命中(double 时刻, double 里程, Vec3 位置, Vec3 压入方向, Vec3 截面中心) {}

    /** 前缘首次接触决定碰撞时刻，沿扫掠方向投影到材料所在截面，且不超过本次行程。 */
    private static 命中 接触(double t,double distance,Vec3 pos,Vec3 normal,double depth,Vec3 velocity) {
        double dt = Math.clamp(normal.dot(velocity)*depth/velocity.lengthSqr(),0,1-t);
        return new 命中(t,distance,pos,normal,pos.add(velocity.scale(dt)));
    }

    public static Optional<命中> 首次(Vec3 from, Vec3 to, double radius, List<Vec3> points) {
        Vec3 v = to.subtract(from);
        if (v.lengthSqr() < 1e-12) return Optional.empty();
        AABB bounds = new AABB(from,to).inflate(radius + 1e-8);
        Vec3 normal = Vec3.ZERO;
        double walked = 0, first = Double.POSITIVE_INFINITY, distance = 0;
        for (int i = 1; i < points.size(); i++) {
            Vec3 a = points.get(i-1), b = points.get(i), edge = b.subtract(a);
            double length = edge.length();
            if (length < 1e-9) continue;
            if (bounds.intersects(new AABB(a,b))) {
                Vec3 axis = edge.scale(1 / length);
                Vec3 base = from.subtract(a);
                double s = base.dot(axis), speed = v.dot(axis);
                var nearest = base.subtract(axis.scale(Math.clamp(s,0,length)));
                if (nearest.lengthSqr() <= radius * radius) {
                    if (nearest.dot(v) < 0) return Optional.of(接触(0,walked+Math.clamp(s,0,length),from,nearest.reverse().normalize(),nearest.length(),v));
                    walked += length;
                    continue;
                }
                Vec3 offset = base.subtract(axis.scale(s));
                Vec3 radial = v.subtract(axis.scale(speed));
                var cylinder = 射线球体相交.检测线段与球相交(offset, offset.add(radial), Vec3.ZERO, radius);
                if (cylinder.相交()) {
                    double t = cylinder.参数t(), along = s + t * speed;
                    if (t < first && along >= 0 && along <= length) {
                        first = t;
                        normal = cylinder.球面法向().reverse();
                        distance = walked + along;
                    }
                }
                for (int side = 0; side < 2; side++) {
                    var cap = 射线球体相交.检测线段与球相交(from, to, side == 0 ? a : b, radius);
                    if (cap.相交() && cap.参数t() < first) {
                        first = cap.参数t();
                        normal = cap.球面法向().reverse();
                        distance = walked + side * length;
                    }
                }
            }
            walked += length;
        }
        return Double.isFinite(first) ? Optional.of(接触(first,distance,from.lerp(to,first),normal,radius,v)) : Optional.empty();
    }
}
