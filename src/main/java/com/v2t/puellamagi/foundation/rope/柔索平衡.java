package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import com.v2t.puellamagi.foundation.geometry.滑移碰撞;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** 一跨材料的弯曲和长度约束。端点固定，内部点按相邻弧段长度分担转向。 */
final class 柔索平衡 {
    private static final double 容差平方=1e-12;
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
        double range2=半径*Math.max(0,slack);
        弯曲平衡(nodes,last,force,arc,range2);
        // 只有法向位移能一阶改变弧长。切向分量只移动采样点，放大会把贴墙的折角拖到空处。
        force[0]=force[末点()]=Vec3.ZERO;
        for(int i=1;i<末点();i++) {
            var offset=nodes[i].subtract(落点.get(i)).multiply(1,0,1);
            var tangent=nodes[i+1].subtract(nodes[i-1]).multiply(1,0,1).normalize();
            force[i]=offset.subtract(tangent.scale(tangent.dot(offset)));
        }
        平面松弛(force,length/末点());
        for(int i=0;i<=末点();i++) last[i]=nodes[i].subtract(force[i]);
        var reaction=new Vec3[nodes.length];
        for(int pass=0;pass<4;pass++){
            double amount=候选(last,force,length,1);
            if(Math.abs(amount-1)<1e-6) break;
            // 校长前的整条路径供接触求解读取，固定端也必须保留真实坐标。
            for(int i=0;i<=末点();i++) {
                var p=nodes[i];
                if(i>0 && i<末点()) nodes[i]=p.add(force[i].scale(amount-1));
                force[i]=p;
            }
            if(!接触平衡(nodes,force,reaction,range2)) break;
            for(int i=0;i<=末点();i++) force[i]=nodes[i].subtract(last[i]);
        }
    }

    /** 地面限制向下的位移，但不固定切线。按实际段长把转向分给接触两侧的材料。 */
    private void 弯曲平衡(Vec3[] nodes,Vec3[] last,Vec3[] reaction,double[] arc,double range2) {
        // 余长趋零时过渡区随之收缩，远离接触处只保留线径尺度。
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
            接触平衡(nodes,last,reaction,range2);
        }
    }

    /** 接触点的实际让位量是边界条件。用相邻材料的弯曲约束传递反力，防止只推开一条短弦形成折点。 */
    private boolean 接触平衡(Vec3[] nodes,Vec3[] last,Vec3[] reaction,double range2) {
        System.arraycopy(nodes,0,reaction,0,nodes.length);
        if(!投影(reaction,last)) return false;
        reaction[0]=reaction[末点()]=Vec3.ZERO;
        for(int i=1;i<末点();i++) {
            var delta=reaction[i].subtract(nodes[i]);
            double span2=last[i].distanceToSqr(last[i-1])+last[i].distanceToSqr(last[i+1]);
            double k=delta.lengthSqr()>容差平方 ? 0 : range2/Math.max(容差平方,span2);
            reaction[i]=delta;
            消元(reaction,i,k,k,false);
        }
        回代(reaction,false);
        for(int i=1;i<末点();i++) nodes[i]=nodes[i].add(reaction[i]);
        投影(nodes,last);
        return true;
    }

    private boolean 投影(Vec3[] nodes,Vec3[] previous) {
        boolean blocked=false;
        for(int i=1;i<末点();i++) {
            var p=碰撞.滑动(previous[i],nodes[i]);
            blocked|=nodes[i].distanceToSqr(p)>容差平方;
            nodes[i]=p;
        }
        return 约束线段(nodes,碰撞) || blocked;
    }

    boolean 约束线段(Vec3[] nodes,滑移碰撞 space) {
        boolean blocked=false;
        for(int i=1;i<=末点();i++) {
            if(space.仅水平() && 抬升.get(i)<=0 && 抬升.get(i-1)<=0) continue;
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
        // 弧长是横移量的凸函数。从上界沿切线收敛，导数退化时回到区间二分。
        double lo=0,hi=2*length/variation,amount=hi;
        for(int step=0;step<23;step++) {
            double scale=sign*amount;
            double total=0,slope=0;
            for(int i=1;i<=末点();i++) {
                double dx=force[i].x-force[i-1].x,dz=force[i].z-force[i-1].z;
                double x=base[i].x-base[i-1].x+scale*dx;
                double y=base[i].y-base[i-1].y;
                double z=base[i].z-base[i-1].z+scale*dz;
                double span=Math.sqrt(x*x+y*y+z*z);
                total+=span;
                if(span>1e-12) slope+=(x*dx+z*dz)/span;
            }
            double error=total-length;
            if(Math.abs(error)<1e-7) return scale;
            if(error<0) lo=amount;
            else hi=amount;
            double next=sign*slope>1e-10 ? amount-error/(sign*slope) : lo;
            amount=next>lo && next<hi ? next : (lo+hi)*.5;
        }
        return sign*lo;
    }

}
