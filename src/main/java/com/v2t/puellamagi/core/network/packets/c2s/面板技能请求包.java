package com.v2t.puellamagi.core.network.packets.c2s;

import com.v2t.puellamagi.system.skill.技能管理器;
import com.v2t.puellamagi.system.skill.面板操作;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record 面板技能请求包(ResourceLocation 技能, 面板操作 操作, int 目标值) implements CustomPacketPayload {
    public static final Type<面板技能请求包> TYPE = new Type<>(资源工具.本mod("c2s/panel_skill"));

    @Override public Type<面板技能请求包> type() { return TYPE; }

    public void encode(FriendlyByteBuf buf) {
        buf.writeResourceLocation(技能);
        buf.writeEnum(操作);
        buf.writeVarInt(目标值);
    }

    public static 面板技能请求包 decode(FriendlyByteBuf buf) {
        return new 面板技能请求包(buf.readResourceLocation(), buf.readEnum(面板操作.class), buf.readVarInt());
    }

    public static void handle(面板技能请求包 packet, IPayloadContext ctx) {
        if (ctx.player() instanceof ServerPlayer player)
            技能管理器.面板输入(player, packet.技能, packet.操作, packet.目标值);
    }
}
