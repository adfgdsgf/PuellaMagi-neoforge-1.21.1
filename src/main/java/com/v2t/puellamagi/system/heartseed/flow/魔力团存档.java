package com.v2t.puellamagi.system.heartseed.flow;

import com.v2t.puellamagi.foundation.geometry.空间参照;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.Optional;

/** 不重新对准星射线取样。恢复的是原施放参照、锚点与实际世界位置。 */
record 魔力团存档(操纵意图 意图, 在场魔力团.留影 留影) {
    private static void 写坐标(FriendlyByteBuf b, 空间参照 系) {
        b.writeVec3(系.中心());
        b.writeVec3(系.半轴());
        b.writeFloat(系.偏航()).writeFloat(系.俯仰());
    }

    private static 空间参照 读坐标(FriendlyByteBuf b) {
        return new 空间参照(b.readVec3(),b.readVec3(),b.readFloat(),b.readFloat());
    }

    void 写入(FriendlyByteBuf b) {
        var 系=意图.参照();
        ByteBufCodecs.fromCodec(魔力构思.编码).encode(b,系.方案());
        b.writeOptional(系.指定().map(Entity::getUUID),(out,id)->out.writeUUID(id));
        b.writeVec3(系.起点());
        b.writeVec3(系.初向());
        写坐标(b,系.初始());
        b.writeEnum(意图.模式());
        b.writeDouble(意图.距离());
        b.writeVec3(意图.锚点());
        b.writeVec3(留影.位置());
        b.writeVec3(留影.速度());
        b.writeVec3(留影.偏移());
        写坐标(b,留影.姿态().系());
        b.writeVec3(留影.姿态().贴点());
    }

    static Optional<魔力团存档> 读取(ServerPlayer p,FriendlyByteBuf b) {
        var 方案=ByteBufCodecs.fromCodec(魔力构思.编码).decode(b);
        var id=b.readOptional(in->in.readUUID());
        var 指定=id.map(uuid -> uuid.equals(p.getUUID()) ? (Entity)p : p.serverLevel().getEntity(uuid));
        var 系=new 施放参照(方案,指定,b.readVec3(),b.readVec3(),读坐标(b));
        var 意图=new 操纵意图(b.readEnum(操纵意图.方式.class),b.readDouble(),b.readVec3(),系);
        var 位置=b.readVec3();
        var 速度=b.readVec3();
        var 偏移=b.readVec3();
        var 形=new 造型姿态(方案.造型(),读坐标(b),b.readVec3());
        if (id.isPresent() && 指定.isEmpty() && 意图.接手中()) return Optional.empty();
        if (意图.接手中() && 系.平移参照(p,意图.模式())==p.getId()) {
            // 重生或跨维度后从新宿主的相同相对位置继续，不能高速扫过中间地形。
            var 目标=系.读取(p,false,形.形().半径()).目标(意图.距离(),偏移);
            if (位置.distanceTo(目标)>在场魔力团.范围()) 位置=目标;
        }
        return Optional.of(new 魔力团存档(意图,new 在场魔力团.留影(位置,速度,偏移,形)));
    }
}
