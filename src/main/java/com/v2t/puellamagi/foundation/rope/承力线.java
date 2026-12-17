package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.geometry.路径扫掠;
import com.v2t.puellamagi.foundation.physics.受拉材料;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

/** 沿路径计算同一接触位置的独立过线次数。已有的张力占用同一份材料强度。 */
public final class 承力线 {
    private final List<Vec3> 路径;
    private final AABB 范围;
    private final double 半径, 张力, 线长;
    private final 受拉材料.截面 截面;

    public 承力线(List<Vec3> path, 受拉材料.截面 section, double radius, double tension) {
        路径 = List.copyOf(path);
        截面 = section;
        半径 = radius * Math.sqrt(section.面积());
        张力 = Math.max(0, tension);
        var bounds = new AABB(path.getFirst(), path.getLast());
        double length = 0;
        for (int i = 1; i < path.size(); i++) {
            var point = path.get(i);
            bounds = bounds.minmax(new AABB(point,point));
            length += path.get(i-1).distanceTo(point);
        }
        线长 = length;
        范围 = bounds.inflate(半径);
    }

    public boolean 可能接触(AABB bounds) { return 范围.intersects(bounds); }
    public List<Vec3> 路径() { return 路径; }
    public Optional<路径扫掠.命中> 相交(Vec3 from, Vec3 to, double radius) {
        if (!范围.intersects(new AABB(from,to).inflate(radius))) return Optional.empty();
        return 路径扫掠.首次(from,to,radius + 半径,路径);
    }

    /** 相邻采样属于同一次接触。离开接触区再绕回来才多分担一次，闭合线的首尾在同一区内合并。 */
    public int 接触股数(Vec3 center, double radius) {
        double limit = radius + 半径 + 1e-7;
        double squared = limit * limit;
        boolean inside = 路径.getFirst().distanceToSqr(center) <= squared;
        boolean start = inside;
        int count = inside ? 1 : 0;
        for (int i = 1; i < 路径.size(); i++) {
            Vec3 a = 路径.get(i-1), b = 路径.get(i);
            if (!inside) {
                var v = b.subtract(a);
                double t = Math.clamp(center.subtract(a).dot(v) / Math.max(1e-12,v.lengthSqr()),0,1);
                if (center.distanceToSqr(a.lerp(b,t)) <= squared) count++;
            }
            inside = b.distanceToSqr(center) <= squared;
        }
        if (inside && start && count > 1 && 路径.getFirst().distanceToSqr(路径.getLast()) < 1e-12) count--;
        return Math.max(1,count);
    }

    /** 一条线整段储能只算一次。重叠绕回增加的长度已计入，不能再乘一遍圈数。 */
    public double 剩余功(double modulus) {
        return 线长 > 0 ? 截面.剩余弹性功(modulus,线长,张力) : 0;
    }

    public record 承载(double 面积, double 余力) {
        double 临界压强() { return 余力 / 面积; }
    }

    public 承载 截取(Vec3 center, double radius) {
        int passes = 接触股数(center,radius);
        return new 承载(截面.面积() * passes, Math.max(0,截面.极限拉力() - 张力) * passes);
    }
}
