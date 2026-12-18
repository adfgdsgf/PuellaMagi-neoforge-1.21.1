package com.v2t.puellamagi.core.network.packets.c2s;

import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.system.heartseed.flow.星图册;
import com.v2t.puellamagi.system.heartseed.flow.魔力构型;
import com.v2t.puellamagi.system.skill.技能条目;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Optional;

public record 魔力构型包(ResourceLocation 编号,String 名称,Optional<魔力构型> 方案) implements CustomPacketPayload {
    public static final Type<魔力构型包> TYPE = new Type<>(资源工具.本mod("c2s/mana_pattern"));
    public static final StreamCodec<ByteBuf,魔力构型包> CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC,魔力构型包::编号,
            ByteBufCodecs.stringUtf8(技能条目.名称长度),魔力构型包::名称,
            ByteBufCodecs.optional(ByteBufCodecs.fromCodec(魔力构型.编码)),魔力构型包::方案,魔力构型包::new);
    @Override public Type<魔力构型包> type() { return TYPE; }

    public static void handle(魔力构型包 包, IPayloadContext 上下文) {
        if (上下文.player() instanceof ServerPlayer 玩家) 星图册.读取(玩家).编辑(玩家,包.编号,包.名称,包.方案);
    }
}
