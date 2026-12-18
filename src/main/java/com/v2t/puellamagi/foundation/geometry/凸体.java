package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/** 由凸多面体的面环构造。外包盒只用于排除，接触还需通过面法线和棱叉积的分离轴检验。 */
public final class 凸体 {
    private final List<Vec3> points;
    private final List<Vec3> normals = new ArrayList<>();
    private final List<Vec3> edges = new ArrayList<>();
    private final AABB bounds;
    private final 体积矩 measure;

    public 凸体(List<List<Vec3>> faces) {
        var vertices = new LinkedHashSet<Vec3>();
        for (var face : faces) {
            vertices.addAll(face);
            if (face.size()<3) continue;
            Vec3 normal = Vec3.ZERO;
            for (int i=0;i<face.size();i++) {
                Vec3 a=face.get(i), b=face.get((i+1)%face.size());
                加轴(edges,b.subtract(a));
                normal=normal.add(a.subtract(face.getFirst()).cross(b.subtract(face.getFirst())));
            }
            加轴(normals,normal);
        }
        points=List.copyOf(vertices);
        measure=体积矩.计算(faces);
        var box=new AABB(points.getFirst(),points.getFirst());
        for (var point:points) box=box.minmax(new AABB(point,point));
        bounds=box;
    }

    private static void 加轴(List<Vec3> axes, Vec3 v) {
        double len=v.length();
        if (len<1e-12) return;
        var unit=v.scale(1/len);
        for (var axis:axes) if (Math.abs(axis.dot(unit))>1-1e-12) return;
        axes.add(unit);
    }

    public double 体积() { return measure.体积(); }
    public AABB 包围盒() { return bounds; }

    /** 从体内沿给定方向到表面的参数。体外起点没有出口，包围盒不能代替实际面。 */
    public java.util.OptionalDouble 出射(Vec3 origin, Vec3 direction) {
        if (!bounds.inflate(1e-6).contains(origin)) return java.util.OptionalDouble.empty();
        double exit=Double.POSITIVE_INFINITY;
        for (var n:normals) {
            double min=Double.POSITIVE_INFINITY, max=Double.NEGATIVE_INFINITY;
            for (var point:points) {
                double d=point.dot(n);
                min=Math.min(min,d);
                max=Math.max(max,d);
            }
            double at=origin.dot(n), speed=direction.dot(n);
            if (at<min-1e-6 || at>max+1e-6) return java.util.OptionalDouble.empty();
            if (Math.abs(speed)>1e-9) exit=Math.min(exit,((speed>0 ? max : min)-at)/speed);
        }
        return Double.isFinite(exit) ? java.util.OptionalDouble.of(Math.max(0,exit)) : java.util.OptionalDouble.empty();
    }

    public boolean 相接(凸体 other, double epsilon) {
        return 检验(other,epsilon,false);
    }

    /** 面接或穿入可传递支撑。两条独立分离轴上同时只有零厚度时，最多只剩一条边。 */
    public boolean 有接面(凸体 other, double epsilon) {
        return 检验(other,epsilon,true);
    }

    private boolean 检验(凸体 other,double epsilon,boolean requireArea) {
        if (!bounds.inflate(epsilon).intersects(other.bounds)) return false;
        var test=new 接面检验(other,epsilon,requireArea);
        for (var n:normals) if (!test.通过(n)) return false;
        for (var n:other.normals) if (!test.通过(n)) return false;
        for (var a:edges) for (var b:other.edges) {
            var n=a.cross(b);
            if (n.lengthSqr()>1e-12 && !test.通过(n.scale(1/n.length()))) return false;
        }
        return true;
    }

    private final class 接面检验 {
        private final 凸体 other;
        private final double tolerance;
        private final boolean requireArea;
        private Vec3 tangentNormal;

        接面检验(凸体 other,double tolerance,boolean requireArea) {
            this.other=other;
            this.tolerance=tolerance;
            this.requireArea=requireArea;
        }

        boolean 通过(Vec3 axis) {
            double minA=Double.POSITIVE_INFINITY, maxA=Double.NEGATIVE_INFINITY;
            double minB=Double.POSITIVE_INFINITY, maxB=Double.NEGATIVE_INFINITY;
            for (var p:points) {
                double d=p.dot(axis);
                minA=Math.min(minA,d);
                maxA=Math.max(maxA,d);
            }
            for (var p:other.points) {
                double d=p.dot(axis);
                minB=Math.min(minB,d);
                maxB=Math.max(maxB,d);
            }
            double width=Math.min(maxA,maxB)-Math.max(minA,minB);
            if (width < -tolerance) return false;
            if (requireArea && width<=tolerance) {
                if (tangentNormal!=null && tangentNormal.cross(axis).lengthSqr()>1e-10) return false;
                tangentNormal=axis;
            }
            return true;
        }
    }
}
