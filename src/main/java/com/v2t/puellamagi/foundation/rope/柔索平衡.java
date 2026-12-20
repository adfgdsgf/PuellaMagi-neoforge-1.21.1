package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import com.v2t.puellamagi.foundation.geometry.滑移碰撞;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** 一跨材料的弯曲和长度约束。端点固定，内部点按相邻弧段长度分担转向。 */
final class 柔索平衡 {
    private final List<Double> 抬升;
    private final List<Vec3> 落点;
    private final 滑移碰撞 碰撞;
    private final double 半径;
    private final double[] 右权;

    柔索平衡(List<Vec3> base,List<Double> lift,碰撞场景 world,double radius) {
        落点=base;
        半径=radius;
        碰撞=new 滑移碰撞(world,radius);
        抬升=lift;
        右权=new double[lift.size()];
    }

    private int 末点() { return 右权.length-1; }

    /** 已知支撑高度时只求水平分量，压力向量与位置共用同一组弯曲约束。 */
    void 平面松弛(Vec3[] values,double step) {
        for(int i=1;i<末点();i++) {
            double k=抬升.get(i)/step;
            消元(values,i,k,k,true);
        }
        回代(values,true);
    }

    /** 每一行只依赖左右两个邻点，按材料顺序消元，再从另一端回代。 */
    private void 消元(Vec3[] values,int i,double left,double right,boolean horizontal) {
        double inverse=1/(1+right+left*(1-右权[i-1]));
        右权[i]=right*inverse;
        if(left==0 && right==0) return;
        var p=values[i];
        var prev=values[i-1];
        values[i]=new Vec3((p.x+left*prev.x)*inverse,horizontal ? p.y : (p.y+left*prev.y)*inverse,
                (p.z+left*prev.z)*inverse);
    }

    private void 回代(Vec3[] values,boolean horizontal) {
        for(int i=末点()-1;i>0;i--) {
            double k=右权[i];
            if(k==0) continue;
            var p=values[i];
            var next=values[i+1];
            values[i]=new Vec3(p.x+k*next.x,horizontal ? p.y : p.y+k*next.y,p.z+k*next.z);
        }
    }

    void 求解(Vec3[] nodes,Vec3[] last,Vec3[] force,double[] arc,double length,double slack) {
        弯曲平衡(nodes,last,arc,slack);
        // 用实际可达的横移补回弯曲缩短的弧长。高度已由重力与接触共同确定。
        for(int i=0;i<=末点();i++) {
            var base=落点.get(i);
            last[i]=new Vec3(base.x,nodes[i].y,base.z);
            force[i]=nodes[i].subtract(last[i]);
        }
        for(int pass=0;pass<4;pass++){
            double amount=候选(last,force,length,1);
            if(Math.abs(amount-1)<1e-6) break;
            for(int i=1;i<末点();i++) {
                var p=nodes[i];
                nodes[i]=p.add(force[i].scale(amount-1));
                force[i]=p;
            }
            if(!投影(nodes,force)) break;
            for(int i=1;i<末点();i++) force[i]=nodes[i].subtract(last[i]);
        }
    }

    /** 地面限制向下的位移，但不固定切线。按实际段长把转向分给接触两侧的材料。 */
    private void 弯曲平衡(Vec3[] nodes,Vec3[] last,double[] arc,double spare) {
        // 这里采用近似的弯曲尺度。余长趋零时过渡区随之收缩，远离接触处只保留线径尺度。
        double range2=半径*Math.max(0,spare);
        if(range2<=0) return;
        double range=Math.sqrt(range2);
        double section=Math.min(4*半径*半径,range2);
        // 平面内的弯曲已在铺设时求解。离接地处越远，越接近原有的悬链或平面平衡。
        arc[0]=Double.POSITIVE_INFINITY;
        for(int i=1;i<=末点();i++){
            double ds=nodes[i-1].distanceTo(nodes[i]);
            arc[i]=(抬升.get(i)>0)!=(抬升.get(i-1)>0) ? ds*.5 : arc[i-1]+ds;
        }
        for(int i=末点()-1;i>0;i--) {
            double ds=nodes[i+1].distanceTo(nodes[i]);
            arc[i]=Math.min(arc[i],(抬升.get(i)>0)!=(抬升.get(i+1)>0) ? ds*.5 : arc[i+1]+ds);
        }
        for(int i=1;i<末点();i++) arc[i]=section+(range2-section)*Math.exp(-arc[i]/range);
        for(int pass=0;pass<2;pass++) {
            System.arraycopy(nodes,0,last,0,nodes.length);
            double before=last[0].distanceTo(last[1]);
            for(int i=1;i<末点();i++) {
                double after=last[i].distanceTo(last[i+1]);
                double k=arc[i]/Math.max(1e-12,before+after);
                double l=k/Math.max(1e-6,before), r=k/Math.max(1e-6,after);
                消元(nodes,i,l,r,false);
                before=after;
            }
            回代(nodes,false);
            投影(nodes,last);
        }
    }

    private boolean 投影(Vec3[] nodes,Vec3[] previous) {
        boolean blocked=false;
        for(int i=1;i<末点();i++) {
            var p=碰撞.滑动(previous[i],nodes[i]);
            blocked|=nodes[i].distanceToSqr(p)>1e-12;
            nodes[i]=p;
        }
        return 约束线段(nodes,碰撞) || blocked;
    }

    boolean 约束线段(Vec3[] nodes,滑移碰撞 space) {
        boolean blocked=false;
        for(int i=1;i<=末点();i++) {
            var shift=space.线段分离(nodes[i-1],nodes[i]);
            if(shift.lengthSqr()==0) continue;
            blocked=true;
            if(i>1) nodes[i-1]=space.滑动(nodes[i-1],nodes[i-1].add(shift));
            if(i<末点()) nodes[i]=space.滑动(nodes[i],nodes[i].add(shift));
        }
        return blocked;
    }

    /** 给定横移方向，沿整条折线求满足弧长约束的最小位移。 */
    double 候选(Vec3[] base,Vec3[] force,double length,double sign) {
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

}
