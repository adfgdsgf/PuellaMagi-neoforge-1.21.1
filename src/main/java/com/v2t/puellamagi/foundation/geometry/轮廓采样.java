package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;
import static java.lang.Math.*;

/** 把截面路径或圆面离散为相交的球。密度按实际半径计算，和屏幕缩放无关。 */
public final class 轮廓采样 {
    private 轮廓采样() {}

    /** 用相邻弦长限制两端切线。插值经过全部控制点，短段不会被长邻段拉成回环。 */
    public static Vec3 曲线(List<球组.球> 点,int i,double t) {
        var a=点.get(i).偏移();
        var b=点.get(i+1).偏移();
        var 轴=b.subtract(a);
        double 长=轴.length();
        var 起=i==0 ? 轴 : b.subtract(点.get(i-1).偏移()).normalize().scale(长);
        var 末=i+2==点.size() ? 轴 : 点.get(i+2).偏移().subtract(a).normalize().scale(长);
        double u=1-t;
        return a.lerp(b,t*t*(3-2*t)).add(起.scale(t*u*u)).subtract(末.scale(u*t*t));
    }

    public static 球组 沿线(List<球组.球> 点) {
        var 结果=new ArrayList<球组.球>();
        结果.add(点.getFirst());
        for(int i=0;i+1<点.size();i++) {
            var a=点.get(i);
            var b=点.get(i+1);
            double 长=a.偏移().distanceTo(b.偏移());
            int 段数=max(1,(int)ceil(长/min(a.半径(),b.半径())));
            for(int j=1;j<段数;j++) {
                double t=(double)j/段数;
                结果.add(new 球组.球(曲线(点,i,t),a.半径()+(b.半径()-a.半径())*t));
            }
            结果.add(b);
        }
        var 权重=new double[结果.size()];
        for(int i=1;i<结果.size();i++) {
            double 半程=结果.get(i).偏移().distanceTo(结果.get(i-1).偏移())*.5;
            权重[i-1]+=半程;
            权重[i]+=半程;
        }
        return new 球组(结果,权重);
    }

    /** 取贴合处的切面。无边界时沿直线铺开，有边界时每一步把切向投回新的接触面。 */
    public static 球组 铺开(double 半径,double 范围,Vec3 法向,Vec3 起点,AABB 边界) {
        var 结果=new ArrayList<球组.球>();
        结果.add(new 球组.球(Vec3.ZERO,半径));
        var 横=法向.cross(abs(法向.y)<.9 ? new Vec3(0,1,0) : new Vec3(0,0,1)).normalize();
        var 纵=法向.cross(横);
        int 圈数=max(1,(int)ceil(范围/(1.16*半径)));
        double 步=范围/圈数;
        // 环带面积与半径平方差成正比。外圈只计到实际边缘。
        var 权重=new ArrayList<Double>();
        权重.add(.25);
        for (int i=1;i<=圈数;i++) {
            int n=(int)ceil(TAU*i);
            double 外=min(圈数,i+.5),内=i-.5;
            for(int j=0;j<n;j++) {
                权重.add((外*外-内*内)/n);
                double 角=TAU*(j+.5*(i%2))/n;
                var 向=横.scale(cos(角)).add(纵.scale(sin(角)));
                var 偏移=边界==null ? 向.scale(步*i) : 贴行(边界,起点,向,半径,步/3,i*3);
                结果.add(new 球组.球(偏移,半径));
            }
        }
        return new 球组(结果,权重.stream().mapToDouble(Double::doubleValue).toArray());
    }

    private static Vec3 贴行(AABB 盒,Vec3 起点,Vec3 方向,double 半径,double 步,int 次数) {
        var 点=起点;
        for(int i=0;i<次数;i++) {
            var 到=点.add(方向.scale(步));
            var 外=球体扫掠.离盒向量(到,盒);
            var 法=外.normalize();
            点=到.subtract(外).add(法.scale(半径));
            方向=方向.subtract(法.scale(方向.dot(法))).normalize();
        }
        return 点.subtract(起点);
    }
}
