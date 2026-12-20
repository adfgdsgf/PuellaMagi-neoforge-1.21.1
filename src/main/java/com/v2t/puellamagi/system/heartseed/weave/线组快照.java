package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.rope.绕线路径;
import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.foundation.rope.悬链线;
import com.v2t.puellamagi.foundation.rope.垂度;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;

public record 线组快照(List<条目> 各线, boolean 操纵中, Vec3 拉弓阻力) {
    public 线组快照(List<条目> lines, boolean active) { this(lines,active,Vec3.ZERO); }
    public 线组快照(List<条目> lines) { this(lines,true); }
    public record 条目(int 编号, 丝线快照 轨迹, boolean 甩动中, boolean 多支点, 垂度.帧 下落, 材料帧 线形) {
        public 条目(int id, 丝线快照 frame, boolean active,boolean multi,垂度.帧 fall) {
            this(id,frame,active,multi,fall,材料帧.空);
        }
        public 条目(int id, 丝线快照 frame, boolean active,boolean multi) {
            this(id,frame,active,multi,垂度.帧.平衡);
        }
        /** 选取和显示从同一收放时钟、相同的受载支点还原材料位置。 */
        public double 松弛长度(double now,Vec3 a,Vec3 b) {
            double span = 绕线路径.长度(a,b,轨迹.支点());
            return 轨迹.松弛长度(now,span,甩动中);
        }

        public List<Vec3> 展开(Vec3 a,Vec3 b,List<Vec3> pivots,double length,
                             碰撞场景 world,垂度.帧 fall) {
            return 展开(a,b,pivots,length,world,fall,线形);
        }

        public List<Vec3> 展开(Vec3 a,Vec3 b,List<Vec3> pivots,double length,
                             碰撞场景 world,垂度.帧 fall,材料帧 frame) {
            var points=frame.点();
            if(points.size()>2) {
                var inside=材料帧.接续(points.getFirst(),points.subList(1,points.size()-1),points.getLast(),a,b,world);
                var safe=绕线路径.补齐(a,b,inside,world);
                if(safe.isPresent()) return safe.get();
            }
            double radius = 心之种配置.丝线半径.get()*轨迹.线径倍率();
            return 悬链线.展开(a,b,pivots,length,radius,world,fall,1);
        }

        public 条目(int id, 丝线快照 frame, boolean active) { this(id,frame,active,false); }
        public 条目(int id, 丝线快照 frame) { this(id, frame, false); }
    }
    public 线组快照 { 各线 = List.copyOf(各线); }
    public static final 线组快照 准备 = new 线组快照(List.of(new 条目(0,丝线快照.准备)));
    public 丝线快照 当前() { return 各线.getLast().轨迹; }
    public static final StreamCodec<FriendlyByteBuf,线组快照> CODEC = StreamCodec.ofMember(线组快照::写入,线组快照::读取);

    private void 写入(FriendlyByteBuf buf) {
        buf.writeBoolean(操纵中);
        buf.writeBoolean(拉弓阻力.lengthSqr() > 0);
        if (拉弓阻力.lengthSqr() > 0) buf.writeVec3(拉弓阻力);
        buf.writeVarInt(各线.size());
        for (var entry : 各线) {
            buf.writeVarInt(entry.编号);
            丝线快照.CODEC.encode(buf,entry.轨迹);
            buf.writeBoolean(entry.甩动中);
            buf.writeBoolean(entry.多支点);
            boolean moving = !entry.下落.equals(垂度.帧.绷紧);
            buf.writeBoolean(moving);
            if (moving) {
                buf.writeDouble(entry.下落.上刻());
                buf.writeDouble(entry.下落.本刻());
            }
            entry.线形.写入(buf);
        }
    }

    private static 线组快照 读取(FriendlyByteBuf buf) {
        boolean active = buf.readBoolean();
        var resistance = buf.readBoolean() ? buf.readVec3() : Vec3.ZERO;
        int count = buf.readVarInt();
        if (count < 1 || count > buf.readableBytes()) throw new IllegalArgumentException("Invalid thread count");
        var list = new ArrayList<条目>(count);
        for (int i = 0; i < count; i++) list.add(new 条目(buf.readVarInt(),丝线快照.CODEC.decode(buf),buf.readBoolean(),buf.readBoolean(),
                buf.readBoolean() ? new 垂度.帧(buf.readDouble(),buf.readDouble()) : 垂度.帧.绷紧,
                材料帧.读取(buf)));
        return new 线组快照(list,active,resistance);
    }
}
