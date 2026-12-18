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

    public boolean 相接(凸体 other, double epsilon) {
        if (!bounds.inflate(epsilon).intersects(other.bounds)) return false;
        for (var n:normals) if (分离(n,other,epsilon)) return false;
        for (var n:other.normals) if (分离(n,other,epsilon)) return false;
        for (var a:edges) for (var b:other.edges) {
            var n=a.cross(b);
            if (n.lengthSqr()>1e-12 && 分离(n,other,epsilon*n.length())) return false;
        }
        return true;
    }

    private boolean 分离(Vec3 axis, 凸体 other, double tolerance) {
        double lo=Double.POSITIVE_INFINITY, hi=Double.NEGATIVE_INFINITY;
        for (var p:points) {
            double d=p.dot(axis);
            lo=Math.min(lo,d);
            hi=Math.max(hi,d);
        }
        boolean before=true, after=true;
        for (var p:other.points) {
            double d=p.dot(axis);
            before &= d<lo-tolerance;
            after &= d>hi+tolerance;
            if (!before && !after) return false;
        }
        return true;
    }
}
