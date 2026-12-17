package com.v2t.puellamagi.core.network.packets.c2s;

import com.v2t.puellamagi.foundation.input.划动;
import com.v2t.puellamagi.system.skill.技能管理器;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record 划动请求包(ResourceLocation 技能, 划动 手势) implements CustomPacketPayload {
    public static final Type<划动请求包> TYPE = new Type<>(资源工具.本mod("c2s/stroke"));
    @Override public Type<划动请求包> type() { return TYPE; }
    public void encode(FriendlyByteBuf buf) {
        buf.writeResourceLocation(技能);
        buf.writeFloat(手势.起始偏航());
        buf.writeFloat(手势.起始俯仰());
        buf.writeFloat(手势.结束偏航());
        buf.writeFloat(手势.结束俯仰());
    }

    public static 划动请求包 decode(FriendlyByteBuf buf) {
        return new 划动请求包(buf.readResourceLocation(), new 划动(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat()));
    }

    public static void handle(划动请求包 packet, IPayloadContext ctx) {
        if (ctx.player() instanceof ServerPlayer p) 技能管理器.划动输入(p, packet.技能, packet.手势);
    }
}
