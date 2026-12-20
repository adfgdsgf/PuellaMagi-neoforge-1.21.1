package com.v2t.puellamagi.core.network.packets.c2s;

import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.system.heartseed.flow.临场造型;
import com.v2t.puellamagi.system.heartseed.flow.塑造过程;
import com.v2t.puellamagi.system.heartseed.flow.魔力造型;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import java.util.Optional;
import net.minecraft.world.phys.Vec3;

public record 临场塑造包(int 槽位,long 编号,塑造过程.操作 动作,Optional<临场造型> 稿,long 目标,Vec3 法向) implements CustomPacketPayload {
    public static final Type<临场塑造包> TYPE=new Type<>(资源工具.本mod("c2s/mana_sculpt"));
    private static final StreamCodec<FriendlyByteBuf,临场造型> 图稿=StreamCodec.composite(
            StreamCodec.of(FriendlyByteBuf::writeVec3,FriendlyByteBuf::readVec3),临场造型::原点,
            ByteBufCodecs.fromCodec(魔力造型.编码),临场造型::形,临场造型::new);
    public static final StreamCodec<FriendlyByteBuf,临场塑造包> 编码=StreamCodec.composite(
            ByteBufCodecs.VAR_INT,临场塑造包::槽位,ByteBufCodecs.VAR_LONG,临场塑造包::编号,
            StreamCodec.of(FriendlyByteBuf::writeEnum,b->b.readEnum(塑造过程.操作.class)),临场塑造包::动作,
            ByteBufCodecs.optional(图稿),临场塑造包::稿,
            ByteBufCodecs.VAR_LONG,临场塑造包::目标,
            StreamCodec.of(FriendlyByteBuf::writeVec3,FriendlyByteBuf::readVec3),临场塑造包::法向,临场塑造包::new);
    @Override public Type<临场塑造包> type() {return TYPE;}

    public static void 接收(临场塑造包 包,IPayloadContext 上下文) {
        if(上下文.player() instanceof ServerPlayer 人) 塑造过程.接收(人,包.槽位,包.编号,包.动作,包.稿,包.目标,包.法向);
    }
}
