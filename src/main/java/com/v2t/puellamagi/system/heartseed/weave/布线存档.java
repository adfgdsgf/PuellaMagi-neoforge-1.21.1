package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.system.heartseed.weave.anchor.线端;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/** 锚点用方块位置或实体 UUID 保存。实体号、手势、拉弓和按键属于旧场景，不跨会话。 */
final class 布线存档 {
    // 旧格式以正股数开头。负数保留给带版本号的记录。
    private static final int 材料版本 = -1, 挂点版本 = -2;
    private static final int 版本 = 挂点版本;
    private record 历史(List<Vec3> 支点, double 延展, 材料帧 形状) {}
    private final Map<Integer,历史> 待接 = new HashMap<>();

    void 写入(丝线 状态, 布线控制 控制, FriendlyByteBuf b) {
        b.writeVarInt(版本);
        b.writeVarInt(状态.出线().股数());
        b.writeVarInt(状态.出线().投入());
        b.writeCollection(状态.连接(), (out,线) -> {
            out.writeVarInt(线.编号());
            out.writeOptional(线.线根(),线端::写入);
            线端.写入(out,线.线头());
            var 轨迹=控制.轨迹(线.编号());
            out.writeDouble(线.随行() && 轨迹.手持() ? 轨迹.目标长度() : 线.目标长度());
            out.writeDouble(线.限长().orElse(0));
            线材存档.写入(out,线.材料());
            悬丝.集合.CODEC.encode(out,new 悬丝.集合(线.垂线()));
            out.writeCollection(控制.固定支点(线.编号()),FriendlyByteBuf::writeVec3);
            out.writeDouble(轨迹.永久应变());
            控制.线形(线.编号()).写入(out);
        });
    }

    Optional<丝线> 读取(ServerPlayer p,FriendlyByteBuf b) {
        待接.clear();
        int tag=b.readVarInt();
        if(tag<版本) throw new IllegalArgumentException("未知的布线存档版本");
        var 出线=new 线材.注入(tag<=材料版本 ? b.readVarInt() : tag,b.readVarInt());
        var 各线=b.readList(in -> {
            int 编号=in.readVarInt();
            var 根=in.readOptional(buf -> 线端.读取(buf,tag<=挂点版本));
            var 头=线端.读取(in,tag<=挂点版本);
            double 长=in.readDouble(),限=in.readDouble();
            var 材料=线材存档.读取(in);
            var 尾=悬丝.集合.CODEC.decode(in).各段();
            待接.put(编号,new 历史(in.readList(FriendlyByteBuf::readVec3),in.readDouble(),
                    tag<=材料版本 ? 材料帧.读取(in) : 材料帧.空));
            var 原=new 连线(编号,根,头,长,连线.收放方式.静置,尾,
                    限>0?OptionalDouble.of(限):OptionalDouble.empty(),材料);
            if (尾.isEmpty()) return 原;
            return 原.保留(尾.stream().map(段 -> 重绑(p,原,段)).toList()).orElseThrow();
        });
        return Optional.of(new 丝线(0,出线,各线));
    }

    private static 悬丝 重绑(ServerPlayer p,连线 线,悬丝 段) {
        if (段.固定().类型值()!=悬丝.类型.实体) return 段;
        var 点=线.解析(p,段.原端()).flatMap(线端.落点::实体);
        var 挂点=悬丝.挂点.实体(点.map(net.minecraft.world.entity.Entity::getId).orElse(0),段.固定().位置());
        return new 悬丝(段.原端(),挂点,段.初形(),段.线长(),段.股数(),段.起始刻(),段.初速());
    }

    void 应用(布线控制 控制) {
        待接.forEach((id,旧) -> 控制.恢复(id,旧.支点,旧.延展,旧.形状));
        待接.clear();
    }
}
