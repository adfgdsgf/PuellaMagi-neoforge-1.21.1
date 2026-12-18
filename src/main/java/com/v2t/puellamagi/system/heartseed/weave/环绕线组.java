package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.rope.线束排布;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** 展开时排布一次。保留原材料用量，局部位置供碰撞、挂点和绘制共用。 */
public record 环绕线组(List<线> 各笔, int 实际占用) {
    public 环绕线组(List<线> strokes) { this(strokes,0); }
    public static final 环绕线组 空 = new 环绕线组(List.of());
    public 环绕线组 { 各笔 = List.copyOf(各笔); }

    public record 线(List<Vec3> 局部,double 线长) {
        public 线 { 局部 = List.copyOf(局部); }
        public 悬丝.挂点 挂点() { return new 悬丝.挂点(悬丝.类型.贴身,局部.getFirst(),0); }

        public List<Vec3> 展开(Vec3 base,double radius,double height,double yaw) {
            return 局部.stream().map(point -> 位置(base,radius,height,yaw,point)).toList();
        }
    }

    static Vec3 位置(Vec3 base,double radius,double height,double yaw,Vec3 point) {
        return 环绕图.位置(base,radius+point.z,height,yaw,point.x,point.y);
    }

    public static 环绕线组 布置(环绕图 draft,double radius,double height,double diameter) {
        double period = Math.TAU*radius;
        var paths = draft.各笔().stream().map(stroke -> stroke.点().stream()
                .map(at -> new Vec3(at.u()*period,at.h()*height,0)).toList()).toList();
        var arranged = 线束排布.求解(paths,period,height,diameter);
        var result = new java.util.ArrayList<线>();
        for (int i=0;i<arranged.size();i++) {
            var local = arranged.get(i).stream().map(v -> new Vec3(v.x/period,v.y/height,v.z)).toList();
            result.add(new 线(local,draft.各笔().get(i).长度(radius,height)));
        }
        return new 环绕线组(result);
    }

    public double 总长() { return 各笔.stream().mapToDouble(线::线长).sum(); }
    public static final StreamCodec<FriendlyByteBuf,环绕线组> CODEC = StreamCodec.ofMember(
            (s,b) -> {
                b.writeCollection(s.各笔,(out,line) -> {
                    out.writeCollection(line.局部,(buf,v) -> buf.writeFloat((float)v.x).writeFloat((float)v.y).writeFloat((float)v.z));
                    out.writeDouble(line.线长);
                });
                b.writeVarInt(s.实际占用);
            }, b -> new 环绕线组(b.readList(in -> new 线(in.readList(buf ->
                    new Vec3(buf.readFloat(),buf.readFloat(),buf.readFloat())),in.readDouble())),b.readVarInt()));
}
