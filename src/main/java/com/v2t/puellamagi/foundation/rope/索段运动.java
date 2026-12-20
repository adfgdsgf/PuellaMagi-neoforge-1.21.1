package com.v2t.puellamagi.foundation.rope;

import net.minecraft.world.phys.Vec3;
import com.v2t.puellamagi.foundation.geometry.滑移碰撞;
import java.util.List;

/** 游离段和挂接段共用的惯性积分与距离约束。质量按每个节点代表的材料长度集中。 */
final class 索段运动 {
    private 索段运动() {}

    static boolean 避障(Vec3[] nodes,滑移碰撞 space) { return 避障(nodes,space,null); }

    static boolean 避障(Vec3[] nodes,滑移碰撞 space,List<Double> 抬升) {
        return 避障(nodes,space,1,nodes.length-2,抬升);
    }

    static boolean 避障(Vec3[] nodes,滑移碰撞 space,int first,int last,List<Double> 抬升) {
        boolean blocked=false;
        for(int i=1;i<=nodes.length-1;i++) {
            if(抬升!=null && 抬升.get(i)<=0 && 抬升.get(i-1)<=0) continue;
            var shift=space.线段分离(nodes[i-1],nodes[i]);
            if(shift.lengthSqr()==0) continue;
            blocked=true;
            if(i>first) nodes[i-1]=space.滑动(nodes[i-1],nodes[i-1].add(shift));
            if(i<=last) nodes[i]=space.滑动(nodes[i],nodes[i].add(shift));
        }
        return blocked;
    }

    static Vec3 预测(Vec3 now,Vec3 before,double keep,double dt) {
        return now.add(now.subtract(before).scale(keep)).add(0,-线形.重力*dt*dt,0);
    }

}
