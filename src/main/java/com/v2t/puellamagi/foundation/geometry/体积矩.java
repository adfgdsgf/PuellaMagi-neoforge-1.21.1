package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.Vec3;
import java.util.List;

/** 以内部点将闭合凸块拆成四面体，绝对体积允许镜像后的面环方向相反。 */
public record 体积矩(double 体积, Vec3 形心) {
    public static 体积矩 计算(List<List<Vec3>> faces) {
        var points = faces.stream().flatMap(List::stream).distinct().toList();
        if (points.size()<4) return new 体积矩(0,Vec3.ZERO);
        var origin=points.stream().reduce(Vec3.ZERO,Vec3::add).scale(1.0/points.size());
        double volume=0;
        Vec3 moment=Vec3.ZERO;
        for (var loop:faces) {
            for (int i=2;i<loop.size();i++) {
                Vec3 a=loop.getFirst().subtract(origin);
                Vec3 b=loop.get(i-1).subtract(origin);
                Vec3 c=loop.get(i).subtract(origin);
                double weight=Math.abs(a.dot(b.cross(c)))/6;
                volume+=weight;
                moment=moment.add(a.add(b).add(c).scale(weight/4));
            }
        }
        return new 体积矩(volume,volume>0 ? moment.scale(1/volume).add(origin) : origin);
    }
}
