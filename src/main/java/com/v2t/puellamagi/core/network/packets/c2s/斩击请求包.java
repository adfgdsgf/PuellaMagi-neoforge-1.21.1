// 文件路径: src/main/java/com/v2t/puellamagi/core/network/packets/c2s/斩击请求包.java

package com.v2t.puellamagi.core.network.packets.c2s;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.system.ability.slash.斩击管理器;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 斩击请求包（C2S）
 *
 * 客户端甩动触发器检测到甩动后发送
 * 包含斩击参数（发射方向、切割角度、划线张开角度）
 * 服务端收到后通过斩击管理器生成斩击
 */
public class 斩击请求包 implements CustomPacketPayload {
    public static final Type<斩击请求包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "c2s/slash"));

    @Override
    public Type<斩击请求包> type() {
        return TYPE;
    }

    /** 发射方向（起止视角中点的正前方） */
    private final float 方向X;
    private final float 方向Y;
    private final float 方向Z;

    /** 切割角度（弧度） */
    private final float 切割角度;

    /** 划线角度（度）：玩家这一甩视角转过的总角度，决定斩击楔形张开多大（与速度无关）。 */
    private final float 划线角度;

    public 斩击请求包(float 方向X, float 方向Y, float 方向Z,
                    float 切割角度, float 划线角度) {
        this.方向X = 方向X;
        this.方向Y = 方向Y;
        this.方向Z = 方向Z;
        this.切割角度 = 切割角度;
        this.划线角度 = 划线角度;
    }

    public static void encode(斩击请求包 packet, FriendlyByteBuf buf) {
        buf.writeFloat(packet.方向X);
        buf.writeFloat(packet.方向Y);
        buf.writeFloat(packet.方向Z);
        buf.writeFloat(packet.切割角度);
        buf.writeFloat(packet.划线角度);
    }

    public static 斩击请求包 decode(FriendlyByteBuf buf) {
        return new 斩击请求包(
                buf.readFloat(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readFloat()
        );
    }

    public static void handle(斩击请求包 packet, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player)) return;

        Vec3 方向 = new Vec3(packet.方向X, packet.方向Y, packet.方向Z).normalize();

        斩击管理器.处理斩击请求(
                player,
                方向,
                packet.切割角度,
                packet.划线角度
        );
    }
}
