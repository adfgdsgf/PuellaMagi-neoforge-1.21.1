package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** 空间中的有限切割带。沿长轴扫过一个矩形，以分离轴投影求出真正接触的长轴区间。 */
public final class 切割带 {
    private static final List<Vec3> 世界轴 = List.of(new Vec3(1,0,0), new Vec3(0,1,0), new Vec3(0,0,1));
    private record 投影(Vec3 轴, double 位移率, double 半径) {}
    private final Vec3 中心, 长轴, 前向, 法线;
    private final double 半深, 半厚;
    private final List<投影> 检测轴 = new ArrayList<>();

    public 切割带(Vec3 center, Vec3 along, Vec3 forward, double depth, double thickness) {
        中心 = center;
        前向 = forward.normalize();
        法线 = along.cross(前向).normalize();
        长轴 = 前向.cross(法线).normalize();
        if (法线.lengthSqr() == 0 || !(depth > 0 && thickness > 0))
            throw new IllegalArgumentException("Invalid cutting frame");
        半深 = depth;
        半厚 = thickness;
        世界轴.forEach(this::添加轴);
        for (var axis : List.of(长轴, 前向, 法线)) {
            添加轴(axis);
            for (var world : 世界轴) 添加轴(axis.cross(world));
        }
    }

    private void 添加轴(Vec3 axis) {
        if (axis.lengthSqr() < 1e-12) return;
        var unit = axis.normalize();
        检测轴.add(new 投影(unit, 长轴.dot(unit), 半深 * Math.abs(前向.dot(unit)) + 半厚 * Math.abs(法线.dot(unit))));
    }

    public Optional<区间> 扫过(AABB box, 区间 span) {
        var delta = box.getCenter().subtract(中心);
        double left = span.左(), right = span.右();
        for (var p : 检测轴) {
            double d = delta.dot(p.轴);
            double radius = p.半径 + 接触面.投影半径(box, p.轴);
            if (Math.abs(p.位移率) < 1e-9) {
                if (Math.abs(d) >= radius) return Optional.empty();
            } else {
                double mid = d / p.位移率;
                double half = radius / Math.abs(p.位移率);
                left = Math.max(left, mid - half);
                right = Math.min(right, mid + half);
                if (right - left <= 1e-9) return Optional.empty();
            }
        }
        return Optional.of(new 区间(left, right));
    }

    public AABB 包围盒(区间 span) {
        var a = 中心.add(长轴.scale(span.左()));
        var b = 中心.add(长轴.scale(span.右()));
        return new AABB(a, b).inflate(投影半径(0), 投影半径(1), 投影半径(2));
    }

    private double 投影半径(int i) {
        var axis = 世界轴.get(i);
        return 半深 * Math.abs(前向.dot(axis)) + 半厚 * Math.abs(法线.dot(axis));
    }

    /** 刀面必须真正经过该点，有效段要覆盖穿过它的完整截线。遮挡分开的两段不能拼起来。 */
    public boolean 横贯(AABB box,Vec3 point,区间 span) {
        Vec3 offset=point.subtract(中心);
        if (Math.abs(offset.dot(法线))>1e-6 || Math.abs(offset.dot(前向))>半深+1e-6) return false;
        double along=offset.dot(长轴);
        double lo=Double.NEGATIVE_INFINITY,hi=Double.POSITIVE_INFINITY;
        for (var axis:世界轴) {
            double rate=axis.dot(长轴);
            if (Math.abs(rate)<1e-9) continue;
            double a=axis.dot(box.getMinPosition().subtract(point))/rate;
            double b=axis.dot(box.getMaxPosition().subtract(point))/rate;
            lo=Math.max(lo,Math.min(a,b));
            hi=Math.min(hi,Math.max(a,b));
        }
        return lo<hi && span.左()<=along+lo+1e-6 && span.右()>=along+hi-1e-6;
    }

    public Vec3 前向() { return 前向; }
    public Vec3 法线() { return 法线; }
    public Vec3 投影(Vec3 target) { return target.subtract(法线.scale(target.subtract(中心).dot(法线))); }

    /** 同一份分界确定保留方向与覆盖范围。落在切面上的基点优先保留体积较大的一侧。 */
    public record 分界(Vec3 平面点,Vec3 保留方向,AABB 覆盖) {}

    public static Vec3 朝向基点(Vec3 normal,Vec3 plane,Vec3 root,Vec3 center) {
        double distance=root.subtract(plane).dot(normal);
        if (Math.abs(distance)<=1e-7) distance=center.subtract(plane).dot(normal);
        if (Math.abs(distance)<=1e-7) {
            // 对称切分时不依赖划动的先后顺序。
            distance=Math.abs(normal.y)>1e-7 ? normal.y : Math.abs(normal.x)>1e-7 ? normal.x : normal.z;
        }
        return distance<0 ? normal.reverse() : normal;
    }

    public 分界 划分(AABB target, 区间 contact, Vec3 root) {
        Vec3 center=target.getCenter();
        Vec3 plane=投影(center);
        Vec3 keep=朝向基点(法线,plane,root,center);
        double extent=接触面.投影半径(target,keep)-center.subtract(plane).dot(keep);
        var range=包围盒(contact).expandTowards(keep.scale(-Math.max(0,extent-半厚))).intersect(target);
        return new 分界(plane,keep,range);
    }
}
