package com.v2t.puellamagi.core.network.packets.c2s;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.system.adaptation.适应管理器;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 客户端请求刷新自己的适应界面数据。 */
public final class 适应界面请求包 implements CustomPacketPayload {
    public static final Type<适应界面请求包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "c2s/adaptation_screen"));

    @Override
    public Type<适应界面请求包> type() {
        return TYPE;
    }
    private final boolean 打开;
    public 适应界面请求包(boolean 打开) { this.打开 = 打开; }
    public static void encode(适应界面请求包 包, FriendlyByteBuf 缓冲) { 缓冲.writeBoolean(包.打开); }
    public static 适应界面请求包 decode(FriendlyByteBuf 缓冲) { return new 适应界面请求包(缓冲.readBoolean()); }
    public static void handle(适应界面请求包 包, IPayloadContext 上下文) {
        if (上下文.player() instanceof ServerPlayer 玩家) 适应管理器.订阅界面(玩家, 包.打开);
    }
}
