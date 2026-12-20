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
            var 平衡=new 柔索平衡(落点,抬升,world,radius);
            double step=length/末点();
            压力(nodes,force,平衡,step);
            // 新落地时才决定方向。近似直线有两个等价解，选定后保持到余量耗尽。
            if(side==0) {
                double left=平衡.候选(nodes,force,length,1),right=平衡.候选(nodes,force,length,-1);
                side=代价(nodes,force,left,world)<=代价(nodes,force,right,world) ? 1 : -1;
            }
            铺设(nodes,force,平衡,side,length,radius,world);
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
            绕线路径.求解(落点.get(i-1),落点.get(i),List.of(),world).ifPresent(out::addAll);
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

    /** 取投影面积对节点位置的梯度。两侧线段的投影越短，分到的横向压力越小。 */
    private void 压力(Vec3[] nodes,Vec3[] force,柔索平衡 平衡,double step) {
        force[0]=force[末点()]=Vec3.ZERO;
        for(int i=1;i<末点();i++) {
            var edge=nodes[i+1].subtract(nodes[i-1]);
            force[i]=new Vec3(-edge.z,0,edge.x).scale(抬升.get(i)/step);
        }
        平衡.平面松弛(force,step);
    }

    /** 在实际铺开的材料上分散弯曲，再把缩短的余量还给可滑动的节点。 */
    private void 铺设(Vec3[] nodes,Vec3[] force,柔索平衡 平衡,int side,double length,double radius,碰撞场景 world) {
        var contact=滑移碰撞.水平截面(world,radius);
        var last=new Vec3[nodes.length];
        var arc=new double[nodes.length];
        double step=length/末点();
        // 逐步放出余长，再在定长下平衡接触。半步松弛防止碰撞和弯曲来回过冲。
        double initial=0;
        for(int i=1;i<nodes.length;i++) initial+=nodes[i].distanceTo(nodes[i-1]);
        int stages=6;
        for(int pass=0;pass<2*stages;pass++) {
            System.arraycopy(nodes,0,last,0,nodes.length);
            if(pass>0) {
                // 换采样位置沿原线走，不把重采样当作材料横穿空间的一次位移。
                等距(nodes,last,arc);
                索段运动.避障(nodes,contact,抬升);
                System.arraycopy(nodes,0,last,0,nodes.length);
                压力(nodes,force,平衡,step);
                平衡.平面松弛(nodes,step);
            }
            double fraction=Math.min(1.0,(pass+1.0)/stages);
            double target=initial+(length-initial)*fraction;
            double scale=平衡.候选(nodes,force,target,side);
            for(int i=1;i<末点();i++) nodes[i]=last[i].lerp(nodes[i].add(force[i].scale(scale)),.5);
            约束(nodes,last,contact);
            索段运动.避障(nodes,contact,抬升);
        }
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
            nodes[i]=p;
        }
        平衡.求解(nodes,last,force,arc,length,Math.min(最大抬升,length-initial));
        for(int i=1;i<末点();i++) 落点.set(i,nodes[i]);
    }

    /** 沿同一支撑面上的原折线等弧长采样，跨越棱边的短弦仍需参与接触约束。 */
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
                if(span>1e-9) nodes[j]=last[edge-1].lerp(last[edge],(d-arc[edge-1])/span);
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
                if(support==Vec3.ZERO && correction[i-1]==Vec3.ZERO && correction[i+1]==Vec3.ZERO) continue;
                var mean=correction[i-1].lerp(correction[i+1],.5);
                correction[i]=support==Vec3.ZERO ? mean :
                        support.add(滑移碰撞.沿面分量(mean.subtract(support),support.normalize()));
            }
        }
        for(int i=1;i<末点();i++) {
            if (抬升.get(i)<=0) continue;
            if(correction[i]==Vec3.ZERO) continue;
            var p=contact.滑动(last[i],nodes[i].add(correction[i]));
            nodes[i]=new Vec3(p.x,last[i].y,p.z);
        }
    }
}
