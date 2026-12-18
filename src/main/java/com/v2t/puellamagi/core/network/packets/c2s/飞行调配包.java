package com.v2t.puellamagi.core.network.packets.c2s;

import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.system.heartseed.飞行调配;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record 飞行调配包(飞行调配 方案) implements CustomPacketPayload {
    public static final Type<飞行调配包> TYPE = new Type<>(资源工具.本mod("c2s/flight_preference"));
    public static final StreamCodec<io.netty.buffer.ByteBuf, 飞行调配包> CODEC =
            ByteBufCodecs.fromCodec(飞行调配.编码).map(飞行调配包::new, 飞行调配包::方案);

    @Override public Type<飞行调配包> type() { return TYPE; }

    public static void handle(飞行调配包 包, IPayloadContext 上下文) {
        if (上下文.player() instanceof ServerPlayer 玩家) 包.方案().保存(玩家);
    }
}
