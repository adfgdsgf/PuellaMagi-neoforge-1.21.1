package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.geometry.碰撞场景;
import com.v2t.puellamagi.foundation.animation.操作手位;
import com.v2t.puellamagi.foundation.geometry.表面坐标;
import com.v2t.puellamagi.foundation.rope.受载路径;
import com.v2t.puellamagi.foundation.rope.横向接触;
import com.v2t.puellamagi.foundation.rope.绕线路径;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;
import java.util.function.IntFunction;

/** 实体位置复用原版跟踪，只有连接、收放曲线、接触关系或地形支点变化才发快照。 */
public record 丝线快照(Optional<Vec3> 线根, Optional<Vec3> 固定点, int 目标实体, List<Vec3> 支点,
                   double 起始长度, double 目标长度, double 速度, long 开始时刻, List<横向接触> 接触, int 股数,
                   int 根实体, double 限长, double 永久应变, Vec3 根挂点, Vec3 头挂点) {
    public 丝线快照(Optional<Vec3> root, Optional<Vec3> end, int entity, List<Vec3> pivots,
                double start, double length, double speed, long tick, List<横向接触> contacts, int strands,
                int rootId, double limit, double strain) {
        this(root,end,entity,pivots,start,length,speed,tick,contacts,strands,rootId,limit,strain,Vec3.ZERO,Vec3.ZERO);
    }

    public 丝线快照(Optional<Vec3> root, Optional<Vec3> end, int entity, List<Vec3> pivots,
                double start, double length, double speed, long tick, List<横向接触> contacts, int strands,
                int rootId, double limit) {
        this(root,end,entity,pivots,start,length,speed,tick,contacts,strands,rootId,limit,0);
    }

    public 丝线快照(Optional<Vec3> root, Optional<Vec3> end, int entity, List<Vec3> pivots,
                double start, double length, double speed, long tick, List<横向接触> contacts, int strands) {
        this(root,end,entity,pivots,start,length,speed,tick,contacts,strands,0,Double.MAX_VALUE);
    }

    public 丝线快照(Optional<Vec3> root, Optional<Vec3> end, int entity, List<Vec3> pivots,
                double start, double length, double speed, long tick) {
        this(root, end, entity, pivots, start, length, speed, tick, List.of(), 1);
    }

    public static final int 接触上限 = 16;
    public static final 丝线快照 准备 = new 丝线快照(Optional.empty(), Optional.empty(), 0, List.of(), 0, 0, 0, 0);
    public static final StreamCodec<FriendlyByteBuf, 丝线快照> CODEC =
            StreamCodec.ofMember(丝线快照::写入, 丝线快照::读取);

    public 丝线快照 {
        if (!(限长 > 0 && Double.isFinite(限长)) || 根实体 != 0 && (线根.isPresent() || 目标实体 == 根实体))
            throw new IllegalArgumentException("Invalid thread anchors or limit");
        if (永久应变 < 0 || !Double.isFinite(永久应变)) throw new IllegalArgumentException("Invalid strain");
        if (股数 <= 0) throw new IllegalArgumentException("Invalid strand count");
        支点 = List.copyOf(支点);
        接触 = List.copyOf(接触);
        if (!接触.isEmpty()) {
            if (接触.size() > 接触上限 || (固定点.isPresent() == (目标实体 != 0)))
                throw new IllegalArgumentException("Invalid thread support");
            var ids = new java.util.HashSet<Integer>();
            for (var c : 接触) {
                if (c.线段() < 0 || c.线段() > 支点.size() || c.实体()==目标实体 || c.实体()==根实体 || !ids.add(c.实体()))
                    throw new IllegalArgumentException("Invalid contact span or duplicate entity");
            }
        }
        if (支点.size() > 绕线路径.支点上限) throw new IllegalArgumentException("Too many thread bends");
    }

    /** 选线和绘制共用已同步的绕点。客户端插值只替换实体的碰撞箱和仍在接触的对象。 */
    public 受载路径 重建(Vec3 start, Vec3 end, List<横向接触> contacts, IntFunction<AABB> boxes, 碰撞场景 world) {
        return 受载路径.求解(start,end,支点,contacts,boxes,world).orElseGet(() -> 受载路径.空载(start,end,支点));
    }

    public double 长度(double now) {
        double step = Math.max(0, now - 开始时刻) * 速度;
        double delta = 目标长度 - 起始长度;
        return step >= Math.abs(delta) ? 目标长度 : 起始长度 + Math.copySign(step, delta);
    }

    public 线端场景 场景(Player p,float partial) {
        return new 线端场景(线端场景.箱(p,根实体,partial),线端场景.箱(p,目标实体,partial));
    }

    public Optional<Vec3> 起点(Player p, float partial) {
        if (根实体 == 0) return 线根.or(() -> Optional.of(操作手位.出线(p,partial)));
        var e = p.level().getEntity(根实体);
        return e == null ? Optional.empty() : Optional.of(表面坐标.位置(e,根挂点,partial));
    }

    public Optional<Vec3> 终点(Player p, float partial) {
        if (目标实体 == 0) return 固定点;
        var e = p.level().getEntity(目标实体);
        return e == null ? Optional.empty() : Optional.of(表面坐标.位置(e,头挂点,partial));
    }

    public boolean 手持() { return 根实体 == 0 && 线根.isEmpty() && (目标实体 != 0 || 固定点.isPresent()); }

    /** 手中静置的线按地形路径放出，实体压弯的额外长度仍然产生张力。 */
    double 工作长度(double now, double span, boolean 甩动中) {
        return 甩动中 ? 长度(now) : 工作长度(now,span);
    }

    public double 工作长度(double now, double span) {
        double deployed = 长度(now);
        if (!手持() || 收紧中(now)) return deployed;
        // 随行只补足缺口。靠近、绕点消失或局部卸载不会把放出去的材料收回手里。
        return Math.min(限长,Math.max(deployed,span));
    }

    boolean 随行(long now, double span) {
        boolean slack = 目标长度 > 起始长度 && span < 目标长度;
        return 手持() && !收紧中(now) && !slack;
    }

    boolean 收紧中(double now) {
        return 长度(now - 1) > 目标长度;
    }

    public double 松弛长度(double now,double span) { return 松弛长度(now,span,false); }
    double 松弛长度(double now,double span,boolean 甩动中) { return 工作长度(now,span,甩动中)*(1+永久应变); }
    丝线快照 延展(double strain) {
        return 永久应变 == strain ? this : new 丝线快照(线根,固定点,目标实体,支点,起始长度,目标长度,速度,开始时刻,接触,股数,根实体,限长,strain,根挂点,头挂点);
    }

    丝线快照 定长(double length, long now) {
        return new 丝线快照(线根, 固定点, 目标实体, 支点, length, length, 速度, now, 接触, 股数, 根实体, 限长,永久应变,根挂点,头挂点);
    }

    public float 线径倍率() { return (float) Math.sqrt(股数); }

    丝线快照 限制(double max) {
        return max == 限长 ? this : new 丝线快照(线根,固定点,目标实体,支点,起始长度,目标长度,速度,开始时刻,接触,股数,根实体,max,永久应变,根挂点,头挂点);
    }

    public 丝线快照 并股(int count) {
        return 股数 == count ? this : new 丝线快照(线根, 固定点, 目标实体, 支点, 起始长度, 目标长度, 速度, 开始时刻, 接触, count, 根实体, 限长,永久应变,根挂点,头挂点);
    }

    /** 单次滚动按基准速度。连续滚动尚未收完的距离越大，收得越快，至牵引限速为止。 */
    丝线快照 收放(double length, double baseSpeed, double step, double limit, long now) {
        double pending = (长度(now) - length) / step;
        double speed = baseSpeed * Math.sqrt(Math.max(1, pending));
        return 收放(length, Math.min(speed, Math.max(baseSpeed, limit)), now);
    }

    丝线快照 收放(double length, double speed, long now) {
        return new 丝线快照(线根, 固定点, 目标实体, 支点, 长度(now), length, speed, now, 接触, 股数, 根实体, 限长,永久应变,根挂点,头挂点);
    }

    丝线快照 绕过(List<Vec3> pivots, List<横向接触> contact) {
        return new 丝线快照(线根, 固定点, 目标实体, pivots, 起始长度, 目标长度, 速度, 开始时刻, contact, 股数, 根实体, 限长,永久应变,根挂点,头挂点);
    }

    private void 写入(FriendlyByteBuf buf) {
        buf.writeOptional(线根, FriendlyByteBuf::writeVec3);
        buf.writeOptional(固定点, FriendlyByteBuf::writeVec3);
        buf.writeVarInt(目标实体);
        buf.writeVarInt(支点.size());
        支点.forEach(buf::writeVec3);
        buf.writeDouble(起始长度);
        buf.writeDouble(目标长度);
        buf.writeDouble(速度);
        buf.writeLong(开始时刻);
        buf.writeCollection(接触, (out, c) -> {
            out.writeVarInt(c.线段());
            out.writeVarInt(c.实体());
            out.writeBoolean(c.反向());
        });
        buf.writeVarInt(股数);
        buf.writeVarInt(根实体);
        buf.writeDouble(限长);
        buf.writeDouble(永久应变);
        if (根实体!=0) buf.writeVec3(根挂点);
        if (目标实体!=0) buf.writeVec3(头挂点);
    }

    private static 丝线快照 读取(FriendlyByteBuf buf) {
        var root = buf.readOptional(FriendlyByteBuf::readVec3);
        var end = buf.readOptional(FriendlyByteBuf::readVec3);
        int entity = buf.readVarInt();
        int count = buf.readVarInt();
        if (count < 0 || count > 绕线路径.支点上限) throw new IllegalArgumentException("Invalid thread bends");
        var points = new java.util.ArrayList<Vec3>(count);
        for (int i = 0; i < count; i++) points.add(buf.readVec3());
        double start = buf.readDouble(), length = buf.readDouble(), speed = buf.readDouble();
        long tick = buf.readLong();
        int size = buf.readVarInt();
        if (size < 0 || size > 接触上限) throw new IllegalArgumentException("Invalid thread contact count");
        var contacts = new java.util.ArrayList<横向接触>(size);
        for (int i = 0; i < size; i++) contacts.add(new 横向接触(buf.readVarInt(), buf.readVarInt(), buf.readBoolean()));
        int strands=buf.readVarInt(), rootId=buf.readVarInt();
        return new 丝线快照(root, end, entity, points, start, length, speed, tick, contacts, strands,rootId,
                buf.readDouble(),buf.readDouble(),rootId!=0 ? buf.readVec3() : Vec3.ZERO,entity!=0 ? buf.readVec3() : Vec3.ZERO);
    }
}
