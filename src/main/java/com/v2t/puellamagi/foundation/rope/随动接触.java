package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.geometry.切割带;
import com.v2t.puellamagi.foundation.geometry.区间;
import com.v2t.puellamagi.foundation.geometry.接触面;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.List;
import java.util.Optional;

/** 两帧之间由外部维持形状的折线。各小段按中点位移近似，沿线滑动不产生横向压入。 */
public record 随动接触(Vec3 表面,Vec3 切向,Vec3 法向,double 速度,double 时刻,double 里程) {
    public double 压入() { return 速度*(1-时刻); }

    public static Optional<随动接触> 首次(List<Vec3> before,List<Vec3> now,AABB box,Vec3 motion,double radius) {
        if (before.size()!=now.size()) return Optional.empty();
        随动接触 first = null;
        double walked = 0;
        for (int i=1;i<now.size();i++) {
            var a=now.get(i-1);
            var b=now.get(i);
            double length=a.distanceTo(b);
            double start=walked;
            walked+=length;
            if (length<1e-9) continue;
            var middle=a.lerp(b,.5);
            var delta=motion.subtract(middle.subtract(before.get(i-1).lerp(before.get(i),.5)));
            if (delta.lengthSqr()<1e-12 || !new AABB(a,b).inflate(radius).intersects(box.expandTowards(delta.reverse()))) continue;
            var axis=b.subtract(a).scale(1/length);
            var normal=delta.subtract(axis.scale(delta.dot(axis))).normalize();
            if (normal.lengthSqr()==0) continue;
            var face=new 接触面(middle,normal);
            double t=face.进入时刻(box,delta);
            if (t>=1 || first!=null && t>=first.时刻) continue;
            var surface=middle.add(delta.scale(1-t));
            var band=new 切割带(surface,axis,normal,radius,radius);
            var hit=band.扫过(box,new 区间(-length*.5,length*.5));
            if (hit.isEmpty()) continue;
            double offset=(hit.get().左()+hit.get().右())*.5;
            first=new 随动接触(surface.add(axis.scale(offset)),axis,normal,delta.dot(normal),t,start+length*.5+offset);
        }
        return Optional.ofNullable(first);
    }

    /** 将接触两侧的有效跨度展开为局部对称跨，和锚点布线使用相同的侧压与冲量求解。 */
    public 张力.约束 采样(张力 spring,double span,int id,double inverseMass) {
        var center=表面.subtract(法向.scale(压入()));
        var offset=切向.scale(span*.5);
        var left=center.subtract(offset);
        var right=center.add(offset);
        var in=表面.subtract(left).normalize();
        var out=right.subtract(表面).normalize();
        var point=new 受载路径.受力点(new 横向接触(0,id,false),法向,in.subtract(out).length(),
                left.distanceTo(表面),1,1,in,out);
        return spring.采样(new 张力.端(left,Vec3.ZERO,0),new 张力.端(right,Vec3.ZERO,0),
                List.of(表面),span,List.of(point.侧压(法向.scale(速度),inverseMass)),0,绳摆.静止);
    }
}
