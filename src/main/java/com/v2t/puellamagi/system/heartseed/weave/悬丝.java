package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.rope.断裂运动;
import com.v2t.puellamagi.foundation.rope.线体分割;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.ArrayList;
import java.util.Map;

/** 挂住的残段保留原端的身份和应计线长。初始形状只同步一次，之后只跟随这一端。 */
public record 悬丝(线体分割.原端 原端, 挂点 固定, List<Vec3> 初形, double 线长, int 股数, long 起始刻, 断裂运动 初速) {
    public static final StreamCodec<FriendlyByteBuf,断裂运动> 运动编码 = StreamCodec.of(
            (b,v) -> {
                // 旧存档的首项是非负速度。新增材料快照使用负标记，保留旧残段可读性。
                if(v.材料().isPresent()) {
                    var rope=v.材料().get();
                    b.writeDouble(-1);
                    b.writeDouble(rope.截面().面积());
                    线材存档.写物性(b,rope);
                }
                b.writeDouble(v.回弹());
                b.writeVec3(v.压入());
                b.writeDouble(v.作用长度());
            }, b -> {
                double tag=b.readDouble();
                if(tag>=0) return new 断裂运动(tag,b.readVec3(),b.readDouble());
                var rope=线材存档.读物性(b,b.readDouble());
                return new 断裂运动(b.readDouble(),b.readVec3(),b.readDouble(),java.util.Optional.of(rope));
            });

    public enum 类型 { 贴身, 手持, 方块, 实体 }
    public record 挂点(类型 类型值, Vec3 位置, int 实体号) {
        void 写入(FriendlyByteBuf buf) {
            buf.writeEnum(类型值);
            buf.writeVec3(位置);
            buf.writeVarInt(实体号);
        }

        static 挂点 读取(FriendlyByteBuf buf) {
            return new 挂点(buf.readEnum(类型.class),buf.readVec3(),buf.readVarInt());
        }

        public Vec3 贴身位置(Vec3 base,double radius,double height,double yaw) {
            return 环绕线组.位置(base,radius,height,yaw,位置);
        }
        public static 挂点 手持() { return new 挂点(类型.手持,Vec3.ZERO,0); }
        public static 挂点 方块(Vec3 p) { return new 挂点(类型.方块,p,0); }
        public static 挂点 实体(int id,Vec3 local) { return new 挂点(类型.实体,local,id); }
    }
    public 悬丝 { 初形=List.copyOf(初形); }

    /** 失去全部约束的片段也要区分原来的自由端与新断口。 */
    public record 落段(List<Vec3> 路径, boolean 双断口) {}
    record 分离(List<悬丝> 挂住,List<落段> 脱落) {}

    /** 坐标相同不代表两个端点具有相同的约束。只有明确绑定的端点才能悬挂。 */
    record 约束(double 线长, Map<线体分割.原端,挂点> 绑定) {
        约束 { 绑定 = Map.copyOf(绑定); }

        static 约束 环绕(环绕线组.线 stroke) {
            return new 约束(stroke.线长(),Map.of(线体分割.原端.起点,stroke.挂点()));
        }

        static 约束 连线(丝线快照 frame, double length) {
            var start = frame.根实体() != 0 ? 挂点.实体(frame.根实体(),frame.根挂点()) : frame.线根().map(挂点::方块).orElseGet(挂点::手持);
            var end = frame.固定点().map(挂点::方块).orElseGet(() -> 挂点.实体(frame.目标实体(),frame.头挂点()));
            return new 约束(length,Map.of(线体分割.原端.起点,start,线体分割.原端.终点,end));
        }

        分离 分配(List<线体分割.残段> pieces,int strands,long now,断裂运动 velocity) {
            var held = new ArrayList<悬丝>();
            var loose = new ArrayList<落段>();
            for (var piece : pieces) {
                var anchor = 绑定.get(piece.继承());
                if (anchor == null) loose.add(new 落段(piece.路径(),piece.继承()==线体分割.原端.无));
                else held.add(new 悬丝(piece.继承(),anchor,piece.路径(),线长*piece.占比(),strands,now,velocity));
            }
            return new 分离(List.copyOf(held),List.copyOf(loose));
        }
    }

    public record 集合(List<悬丝> 各段) {
        public 集合 { 各段=List.copyOf(各段); }
        public static final 集合 空=new 集合(List.of());
        public double 总长() { return 各段.stream().mapToDouble(悬丝::线长).sum(); }
        public static final StreamCodec<FriendlyByteBuf,集合> CODEC = StreamCodec.ofMember(
                (s,b) -> b.writeCollection(s.各段,(out,line) -> line.写入(out)),
                b -> new 集合(b.readList(悬丝::读取)));
    }

    private void 写入(FriendlyByteBuf buf) {
        buf.writeEnum(原端);
        固定.写入(buf);
        buf.writeCollection(初形,FriendlyByteBuf::writeVec3);
        buf.writeDouble(线长);
        buf.writeVarInt(股数);
        buf.writeLong(起始刻);
        运动编码.encode(buf,初速);
    }
    private static 悬丝 读取(FriendlyByteBuf buf) {
        return new 悬丝(buf.readEnum(线体分割.原端.class),
                挂点.读取(buf),
                buf.readList(FriendlyByteBuf::readVec3),buf.readDouble(),buf.readVarInt(),buf.readLong(),运动编码.decode(buf));
    }
}
