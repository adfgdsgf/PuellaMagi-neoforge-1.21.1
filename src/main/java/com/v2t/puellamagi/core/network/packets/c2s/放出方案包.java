package com.v2t.puellamagi.core.network.packets.c2s;

import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.system.heartseed.放出阵列;
import com.v2t.puellamagi.system.heartseed.魔力放出器;
import com.v2t.puellamagi.system.skill.技能条目;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import java.util.Optional;

public record 放出方案包(ResourceLocation id,String 名称,Optional<放出阵列> 参数) implements CustomPacketPayload {
    public static final Type<放出方案包> TYPE=new Type<>(资源工具.本mod("c2s/burst_design"));
    public static final StreamCodec<FriendlyByteBuf,放出方案包> CODEC=StreamCodec.composite(
            ResourceLocation.STREAM_CODEC,放出方案包::id,
            ByteBufCodecs.stringUtf8(技能条目.名称长度),放出方案包::名称,
            ByteBufCodecs.optional(ByteBufCodecs.fromCodec(放出阵列.编码)),放出方案包::参数,放出方案包::new);
    @Override public Type<放出方案包> type() { return TYPE; }

    public static void handle(放出方案包 包,IPayloadContext 上下文) {
        if (上下文.player() instanceof ServerPlayer p) 魔力放出器.方案库.编辑(p,包.id,包.名称,包.参数);
    }
}
