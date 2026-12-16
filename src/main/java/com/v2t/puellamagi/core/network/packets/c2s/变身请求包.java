// 文件路径: src/main/java/com/v2t/puellamagi/core/network/packets/c2s/变身请求包.java

package com.v2t.puellamagi.core.network.packets.c2s;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.system.transformation.变身演出;
import net.minecraft.network.chat.Component;
import com.v2t.puellamagi.system.transformation.变身管理器;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 客户端 → 服务端：请求变身或解除变身
 *
 * 变身时服务端从契约获取类型，客户端只需发送意图
 */
public class 变身请求包 implements CustomPacketPayload {
    public static final Type<变身请求包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "c2s/transform"));

    @Override
    public Type<变身请求包> type() {
        return TYPE;
    }

    private final 变身演出 演出;
    private final boolean 是变身请求;  // true=变身, false=解除

    /**
     * 变身请求
     */
    public 变身请求包(boolean isTransform) {
        this(isTransform, 变身演出.无);
    }

    public 变身请求包(boolean isTransform, 变身演出 style) {
        this.演出 = isTransform ? style : 变身演出.无;
        this.是变身请求 = isTransform;
    }

    /**
     * 解除变身请求
     */
    public 变身请求包() {
        this(false);
    }

    // ==================== 编码 ====================

    public static void encode(变身请求包 packet, FriendlyByteBuf buf) {
        buf.writeBoolean(packet.是变身请求);
        if (packet.是变身请求) {
            buf.writeUtf(packet.演出.model().toString(), 96);
            buf.writeEnum(packet.演出.motion());
        }
    }

    // ==================== 解码 ====================

    public static 变身请求包 decode(FriendlyByteBuf buf) {
        boolean isTransform = buf.readBoolean();
        if (!isTransform) return new 变身请求包();
        var id = ResourceLocation.tryParse(buf.readUtf(96));
        var motion = buf.readEnum(变身演出.动画.class);
        return new 变身请求包(true, id == null ? 变身演出.无 : new 变身演出(id, motion));
    }

    //==================== 处理（服务端）====================

    public static void handle(变身请求包 packet, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player)) return;

        String result = 变身管理器.处理变身意图(player, packet.是变身请求, packet.演出);
        var message = Component.translatable(result);
        long ticks = 变身管理器.剩余冷却(player);
        if (packet.是变身请求 && ticks > 0) message.append(" (" + ((ticks + 19) / 20) + "s)");
        player.displayClientMessage(message, true);
    }
}
