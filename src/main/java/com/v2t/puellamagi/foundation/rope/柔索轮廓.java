package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** 用相切的二次曲线连接相邻材料段。只在现有净空内弯曲，端点与支撑的归属保持不变。 */
final class 柔索轮廓 {
    private static final double 转向阈值=Math.cos(Math.toRadians(20));
    private 柔索轮廓() {}

    static List<Vec3> 弯曲(List<Vec3> points,绳材 material,double tension,碰撞场景 world) {
        if(points.size()<3) return points;
        double radius=material.半径(),extent=material.弯曲长度(tension);
        var obstacles=new ArrayList<AABB>();
        var arc=new ArrayList<Vec3>();
        ArrayList<Vec3> result=null;
        for(int i=1;i<points.size()-1;i++) {
            var pivot=points.get(i);
            var left=points.get(i-1).subtract(pivot);
            var right=points.get(i+1).subtract(pivot);
            double a=left.length(),b=right.length();
            double size=Math.min(extent,Math.min(a,b)*.5);
            arc.clear();
            if(size>0) 过渡(pivot,left.scale(1/a),right.scale(1/b),size,radius,world,obstacles,arc);
            if(arc.isEmpty()) {
                if(result!=null) result.add(pivot);
                continue;
            }
            if(result==null) result=new ArrayList<>(points.subList(0,i));
            for(var p:arc) if(result.getLast().distanceToSqr(p)>1e-14) result.add(p);
        }
        if(result==null) return points;
        result.add(points.getLast());
        return List.copyOf(result);
    }

    private static void 过渡(Vec3 pivot,Vec3 left,Vec3 right,double size,double radius,碰撞场景 world,
                           ArrayList<AABB> boxes,ArrayList<Vec3> arc) {
        double deviation=left.add(right).length()*.25;
        if(deviation*size<=radius/8) return;
        boxes.clear();
        world.收集(AABB.ofSize(pivot,2*size,2*size,2*size).inflate(radius),b -> boxes.add(b.inflate(radius)));
        // 逐次缩短切距，保留被挤压处实际允许的转弯半径。
        while(deviation*size>radius/32) {
            var p=pivot.add(left.scale(size));
            var q=pivot.add(right.scale(size));
            arc.add(p);
            if(细分(p,pivot,q,radius,boxes,arc)) return;
            arc.clear();
            size*=.5;
        }
    }

    /** 用切向夹角与弦高共同限制误差。急弯中部的切向变化更快，需要更多采样。 */
    private static boolean 细分(Vec3 a,Vec3 control,Vec3 b,double radius,List<AABB> boxes,ArrayList<Vec3> arc) {
        var u=control.subtract(a);
        var v=b.subtract(control);
        double error=u.subtract(v).lengthSqr()/16;
        if(error>radius*radius/64 || error>1e-10 && u.dot(v)<转向阈值*Math.sqrt(u.lengthSqr()*v.lengthSqr())) {
            var p=a.lerp(control,.5);
            var q=control.lerp(b,.5);
            var mid=p.lerp(q,.5);
            return 细分(a,p,mid,radius,boxes,arc) && 细分(mid,q,b,radius,boxes,arc);
        }
        for(var box:boxes) if(box.contains(a) || box.contains(b) || box.clip(a,b).isPresent()) return false;
        arc.add(b);
        return true;
    }
}
