package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.geometry.滑移碰撞;
import com.v2t.puellamagi.foundation.geometry.线段扫掠;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 按材料里程二分扫掠包围盒。相邻段共享端点，只对不相邻的截面施加单向接触和库仑摩擦。 */
final class 索段自接触 {
    private final Vec3[] 前,点;
    private final AABB[] 树;
    private final int 段数;
    private int 首动,尾动,间隔;
    private final int[] 节点=new int[4];
    private final double[] 权重=new double[4];
    private double 直径,摩擦,段长;
    private 滑移碰撞 地形;

    索段自接触(Vec3[] previous,Vec3[] points) {
        前=previous;
        点=points;
        段数=点.length-1;
        树=new AABB[段数*4];
    }

    void 求解(int first,int last,double ds,double radius,double friction,滑移碰撞 world) {
        if(段数<3 || radius<=0) return;
        首动=first;
        尾动=last;
        段长=ds;
        直径=2*radius;
        摩擦=friction;
        间隔=1+Math.max(1,(int)Math.ceil(直径/ds));
        地形=world;
        建树(1,0,段数);
        配对(1,0,段数,1,0,段数);
        地形=null;
    }

    private AABB 建树(int node,int lo,int hi) {
        if(hi-lo==1) return 树[node]=new AABB(前[lo],前[hi]).minmax(new AABB(点[lo],点[hi])).inflate(直径*.5);
        int mid=(lo+hi)>>>1;
        return 树[node]=建树(node*2,lo,mid).minmax(建树(node*2+1,mid,hi));
    }

    private void 配对(int left,int a,int b,int right,int c,int d) {
        if(d-1-a<间隔 || !树[left].intersects(树[right])) return;
        if(b-a==1 && d-c==1) {
            分离(a,c);
        } else if(b-a>=d-c) {
            int mid=(a+b)>>>1;
            配对(left*2,a,mid,right,c,d);
            配对(left*2+1,mid,b,right,c,d);
        } else {
            int mid=(c+d)>>>1;
            配对(left,a,b,right*2,c,mid);
            配对(left,a,b,right*2+1,mid,d);
        }
    }

    private boolean 可动(int i) { return i>=首动 && i<=尾动; }

    private void 分离(int i,int j) {
        var hit=线段扫掠.首次(前[i],前[i+1],前[j],前[j+1],点[i],点[i+1],点[j],点[j+1],直径);
        if(hit==null) return;
        double s=hit.甲(),t=hit.乙();
        var n=hit.法向();
        var gap=点[i].lerp(点[i+1],s).subtract(点[j].lerp(点[j+1],t));
        double depth=直径-gap.dot(n);
        if(depth<=0) return;
        节点[0]=i; 节点[1]=i+1; 节点[2]=j; 节点[3]=j+1;
        权重[0]=1-s; 权重[1]=s; 权重[2]=t-1; 权重[3]=-t;
        for(int k=0;k<节点.length;k++) if(!可动(节点[k])) 权重[k]=0;
        var old=前[i].lerp(前[i+1],s).subtract(前[j].lerp(前[j+1],t));
        var move=gap.subtract(old);
        var slip=move.subtract(n.scale(move.dot(n)));
        double overlap=Math.clamp((直径-old.dot(n))/depth,0,1);
        // 地形挡住的节点不能继续分摊法向位移。每轮至少剔除一个受阻节点。
        for(int pass=0;pass<节点.length && depth>1e-8;pass++) {
            double weight=0;
            for(double w:权重) weight+=w*w;
            if(weight<1e-10) return;
            var correction=n.scale(depth);
            if(pass==0 && slip.lengthSqr()>1e-16)
                correction=correction.subtract(slip.scale(Math.min(1,摩擦*depth/slip.length())));
            double applied=0;
            boolean blocked=false;
            for(int k=0;k<节点.length;k++) {
                double w=权重[k];
                if(w==0) continue;
                int index=节点[k];
                var from=点[index];
                var delta=correction.scale(w/weight);
                // 接触点极靠近固定端时，不能将无解的位移放大成远端的弹射。
                if(delta.lengthSqr()>段长*段长) delta=delta.scale(段长/delta.length());
                点[index]=地形.滑动(from,from.add(delta));
                double actual=点[index].subtract(from).dot(n);
                applied+=actual*w;
                // 初始重叠的几何修正不作为新增速度。
                if(overlap>0) 前[index]=前[index].add(n.scale(actual*overlap));
                if((delta.dot(n)-actual)*w>1e-8) {
                    权重[k]=0;
                    blocked=true;
                }
            }
            if(!blocked) return;
            depth-=applied;
        }
    }
}
