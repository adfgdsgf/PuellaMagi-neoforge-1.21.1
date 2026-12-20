package com.v2t.puellamagi.core.network.packets.c2s;

import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.system.heartseed.flow.临场造型;
import com.v2t.puellamagi.system.heartseed.flow.魔力造型;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record 临场塑造包(int 槽位,Vec3 原点,魔力造型 形) implements CustomPacketPayload {
    public static final Type<临场塑造包> TYPE=new Type<>(资源工具.本mod("c2s/mana_sculpt"));
    public static final StreamCodec<FriendlyByteBuf,临场塑造包> 编码=StreamCodec.composite(
            ByteBufCodecs.VAR_INT,临场塑造包::槽位,StreamCodec.of(FriendlyByteBuf::writeVec3,FriendlyByteBuf::readVec3),临场塑造包::原点,
            ByteBufCodecs.fromCodec(魔力造型.编码),临场塑造包::形,临场塑造包::new);
    @Override public Type<临场塑造包> type() {return TYPE;}

    public static void 接收(临场塑造包 包,IPayloadContext 上下文) {
        if(上下文.player() instanceof ServerPlayer 人) new 临场造型(包.原点,包.形).提交(人,包.槽位);
    }
}
