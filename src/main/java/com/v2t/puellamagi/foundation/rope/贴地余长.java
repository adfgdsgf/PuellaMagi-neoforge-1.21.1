package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import com.v2t.puellamagi.foundation.geometry.滑移碰撞;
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

    int 铺入(List<Vec3> out,List<Integer> turns,double length,double radius,碰撞场景 world,int side) {
        if (最大抬升>1e-6 && 末点()>1) {
            var nodes=落点.toArray(Vec3[]::new);
            var force=new Vec3[nodes.length];
            var weights=new double[nodes.length];
            double step=length/末点();
            压力(nodes,force,weights,step);
            // 新落地时才决定方向。近似直线有两个等价解，选定后保持到余量耗尽。
            if(side==0) {
                double left=候选(nodes,force,length,1),right=候选(nodes,force,length,-1);
                side=代价(nodes,force,left,world)<=代价(nodes,force,right,world) ? 1 : -1;
            }
            铺设(nodes,force,weights,side,length,radius,world);
        } else side=0;
        if (side==0) out.addAll(落点.subList(1,末点()));
        else 接续(out,turns,world);
        return side;
    }

    /** 两个节点分处棱的两侧时，只为跨过该棱的短段补绕点，保持原材料的经过顺序。 */
    private void 接续(List<Vec3> out,List<Integer> turns,碰撞场景 world) {
        int start=out.size();
        int cursor=turns.size();
        while(cursor>0 && turns.get(cursor-1)>start) cursor--;
        for(int i=1;i<=末点();i++) {
            if(抬升.get(i)>0 || 抬升.get(i-1)>0) {
                var local=绕线路径.求解(落点.get(i-1),落点.get(i),List.of(),world);
                local.ifPresent(out::addAll);
            }
            if (i<末点()) out.add(落点.get(i));
            if (cursor<turns.size() && turns.get(cursor)==start+i) turns.set(cursor++,out.size());
        }
    }

    /** 初次贴地优先选择位移小、障碍少的一侧，后续移动只调整已选一侧的线形。 */
    private double 代价(Vec3[] nodes,Vec3[] force,double scale,碰撞场景 world) {
        double cost=0;
        for(int i=1;i<末点();i++) {
            if(抬升.get(i)<=0) continue;
            var delta=force[i].scale(scale);
            var blocked=world.首个(nodes[i],nodes[i].add(delta)).isPresent();
            cost+=delta.lengthSqr()*(blocked ? 2 : 1);
        }
        return cost;
    }

    /** 法向取自当前弧段。切向在松弛段内平均，避免沿原始棱角的两条固定法向挤出折痕。 */
    private void 压力(Vec3[] nodes,Vec3[] force,double[] weights,double step) {
        force[0]=force[末点()]=Vec3.ZERO;
        double range=Math.max(1,最大抬升/step);
        for(int i=1;i<末点();i++) {
            var tangent=取点(nodes,i+range).subtract(取点(nodes,i-range));
            force[i]=new Vec3(-tangent.z,0,tangent.x).normalize().scale(抬升.get(i));
        }
        松弛(force,weights,step);
    }

    private static Vec3 取点(Vec3[] nodes,double index) {
        if (index<=0) return nodes[0];
        if (index>=nodes.length-1) return nodes[nodes.length-1];
        int i=(int)index;
        return nodes[i].lerp(nodes[i+1],index-i);
    }

    /** 隐式求解相邻节点的弯曲平衡。可侧移的余量越多，弯曲在越长的材料上分担。 */
    private void 松弛(Vec3[] values,double[] weights,double step) {
        for(int i=1;i<末点();i++) {
            double k=抬升.get(i)/step;
            double inverse=1/(1+k*(2-weights[i-1]));
            weights[i]=k*inverse;
            if (k==0) continue;
            var p=values[i];
            var prev=values[i-1];
            values[i]=new Vec3((p.x+k*prev.x)*inverse,p.y,(p.z+k*prev.z)*inverse);
        }
        for(int i=末点()-1;i>0;i--) {
            if(weights[i]==0) continue;
            var p=values[i];
            var next=values[i+1];
            values[i]=new Vec3(p.x+weights[i]*next.x,p.y,p.z+weights[i]*next.z);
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

    /** 在实际铺开的材料上分散弯曲，再把缩短的余量还给可滑动的节点。 */
    private void 铺设(Vec3[] nodes,Vec3[] force,double[] weights,int side,double length,double radius,碰撞场景 world) {
        var contact=滑移碰撞.水平截面(world,radius);
        var last=new Vec3[nodes.length];
        var arc=new double[nodes.length];
        double step=length/末点();
        // 分步释放余量，让障碍反力先传到相邻材料，避免一次大跨度推过转角。
        double initial=0;
        for(int i=1;i<nodes.length;i++) initial+=nodes[i].distanceTo(nodes[i-1]);
        int iterations=6;
        for(int pass=0;pass<iterations;pass++) {
            System.arraycopy(nodes,0,last,0,nodes.length);
            if(pass>0) {
                等距(nodes,last,arc);
                松弛(nodes,weights,step);
                压力(nodes,force,weights,step);
            }
            double target=initial+(length-initial)*(pass+1)/iterations;
            double scale=候选(nodes,force,target,side);
            for(int i=1;i<末点();i++) nodes[i]=nodes[i].add(force[i].scale(scale));
            约束(nodes,last,contact);
        }
        // 接触投影也会改变弧长。用实际可达的位移重新分配材料，不把反力误当成新增的线。
        for(int i=0;i<=末点();i++) {
            last[i]=落点.get(i);
            force[i]=nodes[i].subtract(last[i]);
        }
        double amount=候选(last,force,length,1);
        for(int i=1;i<末点();i++) {
            last[i]=nodes[i];
            nodes[i]=nodes[i].add(force[i].scale(amount-1));
        }
        约束(nodes,last,contact);
        // 缺少支撑时只限制当前节点的位移。不能因一处缺口撤销整段的解。
        for(int i=1;i<末点();i++) {
            if(抬升.get(i)<=0) continue;
            var p=nodes[i];
            if(world.首个(p,p.add(0,-radius-1e-5,0)).isEmpty()) {
                var start=落点.get(i);
                double lo=0,hi=1;
                for(int j=0;j<12;j++) {
                    double mid=(lo+hi)*.5;
                    var next=start.lerp(p,mid);
                    if(world.首个(next,next.add(0,-radius-1e-5,0)).isEmpty()) hi=mid;
                    else lo=mid;
                }
                p=start.lerp(p,lo);
            }
            落点.set(i,p);
        }
    }
    /** 按真实里程重新分配同一支撑面上的采样点，避免弯曲集中在原折线的一两个点。 */
    private void 等距(Vec3[] nodes,Vec3[] last,double[] arc) {
        for(int i=1;i<末点();i++) {
            if(抬升.get(i)<=0) continue;
            int first=i;
            arc[i]=0;
            while(i+1<末点() && 抬升.get(i+1)>0 && last[i].y==last[i+1].y) {
                arc[i+1]=arc[i]+last[i].distanceTo(last[i+1]);
                i++;
            }
            int edge=first+1;
            for(int j=first+1;j<i;j++){
                double d=arc[i]*(j-first)/(i-first);
                while(edge<i && arc[edge]<d) edge++;
                double span=arc[edge]-arc[edge-1];
                if(span>1e-9) nodes[j]=last[j].lerp(last[edge-1].lerp(last[edge],(d-arc[edge-1])/span),.25);
            }
        }
    }

    /** 接触反力也会传给相邻材料，避免一个点贴住墙、相邻点却向墙后急折。 */
    private void 约束(Vec3[] nodes,Vec3[] last,滑移碰撞 contact) {
        Vec3[] correction=null;
        for(int i=1;i<末点();i++) {
            if (抬升.get(i)<=0) continue;
            var p=contact.滑动(last[i],nodes[i]);
            var delta=p.subtract(nodes[i]).multiply(1,0,1);
            if(delta.lengthSqr()<1e-14) continue;
            if(correction==null) {
                correction=new Vec3[nodes.length];
                java.util.Arrays.fill(correction,Vec3.ZERO);
            }
            correction[i]=delta;
        }
        if(correction==null) return;
        for(int pass=0;pass<6;pass++){
            for(int i=1;i<末点();i++) {
                if(抬升.get(i)<=0) continue;
                var support=correction[i];
                var mean=correction[i-1].lerp(correction[i+1],.5);
                correction[i]=support.add(滑移碰撞.沿面分量(mean.subtract(support),support.normalize()));
            }
        }
        for(int i=1;i<末点();i++) {
            if (抬升.get(i)<=0) continue;
            var p=contact.滑动(last[i],nodes[i].add(correction[i]));
            nodes[i]=new Vec3(p.x,last[i].y,p.z);
        }
    }
}
