package com.v2t.puellamagi.client.destruction;

import com.v2t.puellamagi.api.destruction.破坏切面;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import java.util.ArrayList;
import java.util.List;

/** 一个凸块的一次切割。两个半空间共用交线，下一刀只接收这一刀留下的几何（含盖板）。 */
final class 定型切割 {
    record 结果(List<残缺多边形> 保留, List<残缺多边形> 掉落) {}

    static 结果 分开(List<残缺多边形> mesh, 破坏切面 cut, Matrix4f world) {
        if (mesh.isEmpty()) return new 结果(mesh,List.of());
        Matrix4f stored=new Matrix4f().rotateY((float)Math.toRadians(-cut.存储偏航())).mul(world);
        if (!包围盒(mesh,stored).inflate(.02).intersects(cut.本地覆盖()))
            return new 结果(mesh,List.of());
        var plane=部件空间换算器.切面转部件空间(cut,stored);
        Vector3f n=plane.本地法线(), back=new Vector3f(n).negate();
        boolean positive=false, negative=false;
        for (var face:mesh) for (var v:face.顶点列表) {
            float distance=n.x*v.x+n.y*v.y+n.z*v.z+plane.D();
            positive |= distance>残缺裁剪工具.EPSILON;
            negative |= distance< -残缺裁剪工具.EPSILON;
        }
        if (!negative) return new 结果(mesh,List.of());
        if (!positive) return new 结果(List.of(),mesh);
        var kept=new ArrayList<残缺多边形>();
        var dropped=new ArrayList<残缺多边形>();
        var seam=new ArrayList<残缺顶点>();
        for (var f:mesh) {
            if (f.顶点列表.stream().allMatch(v->n.x*v.x+n.y*v.y+n.z*v.z+plane.D()>=-残缺裁剪工具.EPSILON)) {
                kept.add(f);
                continue;
            }
            var front=残缺裁剪工具.裁剪并收集交点(f.顶点列表,n,plane.D());
            var other=残缺裁剪工具.裁剪并收集交点(f.顶点列表,back,-plane.D());
            if (front.保留顶点.size()>=3) kept.add(new 残缺多边形(front.保留顶点,f.法线));
            if (other.保留顶点.size()>=3) dropped.add(new 残缺多边形(other.保留顶点,f.法线));
            seam.addAll(front.交点列表);
        }
        if (dropped.isEmpty()) return new 结果(mesh,List.of());
        var lid=截面盖板生成器.构建盖板(seam,back);
        if (lid!=null && !kept.isEmpty()) {
            kept.add(lid);
            dropped.add(new 残缺多边形(lid.顶点列表.reversed(),n));
        }
        return new 结果(kept,dropped);
    }

    static AABB 包围盒(List<残缺多边形> mesh, Matrix4f transform) {
        var low=new Vector3f(Float.POSITIVE_INFINITY);
        var high=new Vector3f(Float.NEGATIVE_INFINITY);
        var point=new Vector3f();
        for (var face:mesh) for(var v:face.顶点列表) {
            transform.transformPosition(point.set(v.x,v.y,v.z));
            low.min(point);
            high.max(point);
        }
        return new AABB(low.x,low.y,low.z,high.x,high.y,high.z);
    }

    /** 在原模型重绘掉落件时仅复用贴图和渲染层，不再继承来源实体后来的动作。 */
    static List<残缺多边形> 冻结(List<残缺多边形> mesh,Matrix4f transform) {
        var normal=transform.normal(new Matrix3f());
        var result=new ArrayList<残缺多边形>();
        for (var face:mesh) {
            var vertices=new ArrayList<残缺顶点>();
            for (var v:face.顶点列表) {
                var p=transform.transformPosition(new Vector3f(v.x,v.y,v.z));
                vertices.add(new 残缺顶点(p.x,p.y,p.z,v.u,v.v));
            }
            result.add(new 残缺多边形(vertices,normal.transform(new Vector3f(face.法线)).normalize()));
        }
        return result;
    }
}
