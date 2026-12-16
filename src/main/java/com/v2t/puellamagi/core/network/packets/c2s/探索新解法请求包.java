package com.v2t.puellamagi.core.network.packets.c2s;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.system.adaptation.适应管理器;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 只指定问题和所见轮次，具体解法由服务端选择。 */
public record 探索新解法请求包(ResourceLocation 现象ID, int 预期轮数) implements CustomPacketPayload {
    public static final Type<探索新解法请求包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "c2s/explore_adaptation"));

    @Override public Type<探索新解法请求包> type() { return TYPE; }

    public void encode(FriendlyByteBuf 缓冲) {
        缓冲.writeResourceLocation(现象ID);
        缓冲.writeVarInt(预期轮数);
    }

    public static 探索新解法请求包 decode(FriendlyByteBuf 缓冲) {
        return new 探索新解法请求包(缓冲.readResourceLocation(), 缓冲.readVarInt());
    }

    public static void handle(探索新解法请求包 包, IPayloadContext 上下文) {
        if (上下文.player() instanceof ServerPlayer 玩家) {
            适应管理器.探索新解法(玩家, 包.现象ID, 包.预期轮数);
        }
    }
}
