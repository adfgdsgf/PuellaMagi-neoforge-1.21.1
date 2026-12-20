package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.rope.弧长路径;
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

    public 材料帧 插值(材料帧 old,double t) {
        if(t>=1 || old==this || old.点.isEmpty() || 点.isEmpty()) return this;
        var result=new ArrayList<Vec3>(点.size());
        var prior=old.点.size()==点.size() ? null : new 弧长路径(old.点);
        for(int i=0;i<点.size();i++) {
            var a=prior==null ? old.点.get(i) : prior.位置(prior.长度()*i/(点.size()-1));
            result.add(a.lerp(点.get(i),t));
        }
        return new 材料帧(result);
    }
}
