package com.v2t.puellamagi.core.network.packets.c2s;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.system.adaptation.适应管理器;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 成果为空时批量修改当前现象。 */
public record 适应出力请求包(ResourceLocation 现象ID, ResourceLocation 成果ID, int 百分比) implements CustomPacketPayload {
    public static final Type<适应出力请求包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "c2s/adaptation_output"));

    @Override public Type<适应出力请求包> type() { return TYPE; }

    public void encode(FriendlyByteBuf 缓冲) {
        缓冲.writeResourceLocation(现象ID);
        缓冲.writeBoolean(成果ID != null);
        if (成果ID != null) 缓冲.writeResourceLocation(成果ID);
        缓冲.writeByte(百分比);
    }

    public static 适应出力请求包 decode(FriendlyByteBuf 缓冲) {
        return new 适应出力请求包(缓冲.readResourceLocation(),
                缓冲.readBoolean() ? 缓冲.readResourceLocation() : null, 缓冲.readUnsignedByte());
    }

    public static void handle(适应出力请求包 包, IPayloadContext 上下文) {
        if (上下文.player() instanceof ServerPlayer 玩家) {
            适应管理器.设置出力(玩家, 包.现象ID, 包.成果ID, 包.百分比);
        }
    }
}
