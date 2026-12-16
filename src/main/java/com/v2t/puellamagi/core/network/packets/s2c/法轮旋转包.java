package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.client.adaptation.客户端法轮缓存;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import java.util.UUID;

/** 服务端通知客户端：某实体完成一轮适应，法轮应旋转一次。 */
public final class 法轮旋转包 implements CustomPacketPayload {
    public static final Type<法轮旋转包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "s2c/dharma_wheel_rotation"));

    @Override
    public Type<法轮旋转包> type() {
        return TYPE;
    }
    private final UUID 实体UUID;
    private final float 旋转角度;

    public 法轮旋转包(UUID 实体UUID, float 旋转角度) {
        this.实体UUID = 实体UUID;
        this.旋转角度 = 旋转角度;
    }
    public static void encode(法轮旋转包 包, FriendlyByteBuf 缓冲) {
        缓冲.writeUUID(包.实体UUID);
        缓冲.writeFloat(包.旋转角度);
    }
    public static 法轮旋转包 decode(FriendlyByteBuf 缓冲) {
        return new 法轮旋转包(缓冲.readUUID(), 缓冲.readFloat());
    }
    public static void handle(法轮旋转包 包, IPayloadContext 上下文) {
        客户端法轮缓存.记录旋转(包.实体UUID, 包.旋转角度);
    }
}
