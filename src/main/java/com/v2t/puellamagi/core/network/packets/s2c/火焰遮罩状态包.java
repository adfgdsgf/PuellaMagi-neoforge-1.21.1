package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.client.adaptation.客户端火焰遮罩缓存;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 服务端同步本地玩家是否隐藏火焰遮罩。 */
public final class 火焰遮罩状态包 implements CustomPacketPayload {
    public static final Type<火焰遮罩状态包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "s2c/fire_overlay_state"));

    @Override
    public Type<火焰遮罩状态包> type() {
        return TYPE;
    }
    private final boolean 隐藏;

    public 火焰遮罩状态包(boolean 隐藏) {
        this.隐藏 = 隐藏;
    }

    public static void encode(火焰遮罩状态包 包, FriendlyByteBuf 缓冲) {
        缓冲.writeBoolean(包.隐藏);
    }

    public static 火焰遮罩状态包 decode(FriendlyByteBuf 缓冲) {
        return new 火焰遮罩状态包(缓冲.readBoolean());
    }

    public static void handle(火焰遮罩状态包 包, IPayloadContext 上下文) {
        客户端火焰遮罩缓存.设置隐藏(包.隐藏);
    }
}
