package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.client.adaptation.客户端法轮缓存;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** 服务端同步某个玩家是否显示法轮。 */
public final class 法轮状态包 implements CustomPacketPayload {
    public static final Type<法轮状态包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "s2c/dharma_wheel_state"));

    @Override
    public Type<法轮状态包> type() {
        return TYPE;
    }
    private final UUID 实体UUID;
    private final boolean 显示;

    public 法轮状态包(UUID 实体UUID, boolean 显示) {
        this.实体UUID = 实体UUID;
        this.显示 = 显示;
    }

    public static void encode(法轮状态包 包, FriendlyByteBuf 缓冲) {
        缓冲.writeUUID(包.实体UUID);
        缓冲.writeBoolean(包.显示);
    }

    public static 法轮状态包 decode(FriendlyByteBuf 缓冲) {
        return new 法轮状态包(缓冲.readUUID(), 缓冲.readBoolean());
    }

    public static void handle(法轮状态包 包, IPayloadContext 上下文) {
        客户端法轮缓存.设置显示(包.实体UUID, 包.显示);
    }
}
