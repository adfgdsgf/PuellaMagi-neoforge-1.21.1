package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.rope.弧长路径;
import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import com.v2t.puellamagi.foundation.geometry.滑移碰撞;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** 服务端求解后的空间曲线。只同步位置，不让客户端重新推断材质、摩擦和弯曲历史。 */
public record 材料帧(List<Vec3> 点) {
    public static final 材料帧 空=new 材料帧(List.of());
    private static final double 精度=4096;

    public 材料帧 {
        点=List.copyOf(点);
        if(点.size()==1) throw new IllegalArgumentException("线形缺少端点");
    }

    static 材料帧 采样(List<Vec3> points) {
        if(points.isEmpty()) return 空;
        var data=new ArrayList<Vec3>(points.size());
        for(var p:points) data.add(new Vec3(取整(p.x),取整(p.y),取整(p.z)));
        return new 材料帧(data);
    }

    private static double 取整(double value) { return Math.rint(value*精度)/精度; }

    void 写入(FriendlyByteBuf buf) {
        buf.writeVarInt(点.size());
        if(点.isEmpty()) return;
        buf.writeVec3(点.getFirst());
        for(int i=1;i<点.size();i++) {
            var d=点.get(i).subtract(点.get(i-1));
            写轴(buf,d.x);
            写轴(buf,d.y);
            写轴(buf,d.z);
        }
    }

    private static void 写轴(FriendlyByteBuf buf,double value) {
        long delta=Math.round(value*精度);
        buf.writeVarLong((delta<<1)^(delta>>63));
    }

    private static double 读轴(FriendlyByteBuf buf) {
        long bits=buf.readVarLong();
        return ((bits>>>1)^-(bits&1))/精度;
    }

    static 材料帧 读取(FriendlyByteBuf buf) {
        int n=buf.readVarInt();
        if(n==0) return 空;
        if(n<2 || n>buf.readableBytes()/3) throw new IllegalArgumentException("线形数据不完整");
        var points=new ArrayList<Vec3>(n);
        points.add(buf.readVec3());
        for(int i=1;i<n;i++) points.add(points.getLast().add(读轴(buf),读轴(buf),读轴(buf)));
        return new 材料帧(points);
    }

    List<Vec3> 内点(Vec3 a,Vec3 b,碰撞场景 world) {
        return 接续(点.getFirst(),点.subList(1,点.size()-1),点.getLast(),a,b,world);
    }

    /** 客户端的手、目标和材料快照可能来自不同采样时刻。按材料里程消化端差，
     * 避免让第一段折回旧端点。过渡长度取两倍位差，使平滑权重的最大位移梯度小于一。 */
    public static List<Vec3> 接续(Vec3 root,List<Vec3> inside,Vec3 end,
                                  Vec3 start,Vec3 target,碰撞场景 world) {
        if(inside.isEmpty()) return inside;
        var a=start.subtract(root);
        var b=target.subtract(end);
        double left=2*a.length(),right=2*b.length();
        if(left+right<1e-6) return inside;
        double length=com.v2t.puellamagi.foundation.rope.绕线路径.长度(root,end,inside);
        var result=new ArrayList<Vec3>(inside.size());
        var space=new 滑移碰撞(world,0);
        double s=0;
        var prev=root;
        for(var point:inside) {
            s+=prev.distanceTo(point);
            prev=point;
            double wa=权重(s,Math.min(length,left)),wb=权重(length-s,Math.min(length,right));
            var p=point;
            if(wa>0) p=p.add(a.scale(wa));
            if(wb>0) p=p.add(b.scale(wb));
            result.add(space.出口(p));
        }
        return result;
    }

    private static double 权重(double s,double range) {
        if(s>=range || range<=0) return 0;
        double t=Math.max(0,s/range);
        return (1-t)*(1-t)*(1+2*t);
    }

    public 材料帧 插值(材料帧 old,double t) {
        if(t>=1 || old==this || old.点.isEmpty() || 点.isEmpty()) return this;
        var result=new ArrayList<Vec3>(点.size());
        // 转角细分后点距不再相等。按实际里程找同一段材料，避免增减一个弧点就拉动整条线。
        var prior=new 弧长路径(old.点);
        var next=new 弧长路径(点);
        double scale=next.长度()>0 ? prior.长度()/next.长度() : 0;
        for(int i=0;i<点.size();i++) {
            var a=prior.位置(next.里程(i)*scale);
            result.add(a.lerp(点.get(i),t));
        }
        return new 材料帧(result);
    }
}
