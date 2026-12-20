package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** 把整段柔索作为一条连续曲线。地面托住的部分可以侧移，只有两端和实际承重点固定。 */
final class 贴地余长 {
    private final List<Vec3> 落点 = new ArrayList<>();
    private final List<Double> 抬升 = new ArrayList<>();
    private double 最大抬升;

    贴地余长(Vec3 start) { 添加(start,start.y); }
    int 末点() { return 落点.size()-1; }

    void 添加(Vec3 point,double freeY) {
        double lift=Math.max(0,point.y-freeY);
        最大抬升=Math.max(最大抬升,lift);
        落点.add(point);
        抬升.add(lift);
    }

    void 铺入(List<Vec3> out,double length,double radius,碰撞场景 world) {
        if (最大抬升>1e-6 && 末点()>1) {
            var force=new Vec3[落点.size()];
            force[0]=force[末点()]=Vec3.ZERO;
            for(int i=1;i<末点();i++) {
                var tangent=落点.get(i+1).subtract(落点.get(i-1));
                force[i]=new Vec3(-tangent.z,0,tangent.x).normalize().scale(抬升.get(i));
            }
            // 相邻材料分担弯曲。平滑基线和位移场，保留原来的高度及两端约束。
            var base=落点.toArray(Vec3[]::new);
            for(int pass=0;pass<6;pass++) {
                松弛(base);
                松弛(force);
            }
            // 曲率只能在无障碍的范围内扩散。逐次缩小平滑位移，每次重新满足弧长约束。
            for (double weight=1;weight>=1.0/64;weight*=.5) {
                double positive=候选(base,force,length,1);
                double negative=候选(base,force,length,-1);
                if (Math.abs(negative)<positive) {
                    double swap=positive;
                    positive=negative;
                    negative=swap;
                }
                if (铺设(base,force,positive,radius,world) || 铺设(base,force,negative,radius,world)) break;
                for (int i=1;i<末点();i++) base[i]=base[i].lerp(落点.get(i),.5);
            }
        }
        out.addAll(落点.subList(1,末点()));
    }

    private void 松弛(Vec3[] values) {
        var prev=values[0];
        for(int i=1;i<末点();i++) {
            var p=values[i];
            if (抬升.get(i)>0) {
                var mean=prev.lerp(values[i+1],.5);
                values[i]=new Vec3((p.x+mean.x)*.5,p.y,(p.z+mean.z)*.5);
            }
            prev=p;
        }
    }

    /** 给定横移方向，沿整条折线求满足弧长约束的最小位移。 */
    private double 候选(Vec3[] base,Vec3[] force,double length,double sign) {
        double variation=0;
        for(int i=1;i<=末点();i++) variation+=force[i].distanceTo(force[i-1]);
        if (variation<1e-8) return 0;
        double lo=0,hi=2*length/variation;
        for(int step=0;step<23;step++) {
            double scale=sign*(lo+hi)*.5;
            double total=0;
            for(int i=1;i<=末点();i++) {
                double x=base[i].x-base[i-1].x+scale*(force[i].x-force[i-1].x);
                double y=base[i].y-base[i-1].y;
                double z=base[i].z-base[i-1].z+scale*(force[i].z-force[i-1].z);
                total+=Math.sqrt(x*x+y*y+z*z);
            }
            if (total<length) lo=Math.abs(scale);
            else hi=Math.abs(scale);
        }
        return sign*lo;
    }

    private boolean 铺设(Vec3[] base,Vec3[] force,double scale,double radius,碰撞场景 world) {
        if (scale==0) return false;
        var result=new Vec3[base.length];
        result[0]=base[0];
        for(int i=1;i<=末点();i++) {
            var p=base[i].add(force[i].scale(scale));
            if (抬升.get(i)>0 && (world.首个(p,p.add(0,-radius-1e-5,0)).isEmpty()
                    || world.首个(落点.get(i),p).isPresent())) return false;
            if ((抬升.get(i)>0 || 抬升.get(i-1)>0) && world.首个(result[i-1],p).isPresent()) return false;
            result[i]=p;
        }
        for(int i=1;i<末点();i++) 落点.set(i,result[i]);
        return true;
    }
}