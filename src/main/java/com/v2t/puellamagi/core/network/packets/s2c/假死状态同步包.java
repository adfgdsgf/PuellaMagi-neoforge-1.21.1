// 文件路径: src/main/java/com/v2t/puellamagi/core/network/packets/s2c/假死状态同步包.java

package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.system.soulgem.effect.假死状态处理器;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/**
 * 假死状态同步包
 *
 * 服务端→ 客户端
 * 支持两种模式：
 * 1. 同步自己的假死状态（targetUUID == null）
 * 2. 同步其他玩家的假死状态（targetUUID != null）
 */
public class 假死状态同步包 implements CustomPacketPayload {
    public static final Type<假死状态同步包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "s2c/feigned_death_state"));

    @Override
    public Type<假死状态同步包> type() {
        return TYPE;
    }

    private final boolean 是否假死;
    private final UUID 目标玩家UUID;

    /**
     * 同步自己的假死状态
     */
    public 假死状态同步包(boolean 是否假死) {
        this.是否假死 = 是否假死;
        this.目标玩家UUID = null;
    }

    /**
     * 同步其他玩家的假死状态
     */
    public 假死状态同步包(boolean 是否假死, UUID 目标玩家UUID) {
        this.是否假死 = 是否假死;
        this.目标玩家UUID = 目标玩家UUID;
    }

    public static void encode(假死状态同步包 msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.是否假死);
        buf.writeBoolean(msg.目标玩家UUID != null);
        if (msg.目标玩家UUID != null) {
            buf.writeUUID(msg.目标玩家UUID);
        }
    }

    public static 假死状态同步包 decode(FriendlyByteBuf buf) {
        boolean 是否假死 = buf.readBoolean();
        boolean 有目标 = buf.readBoolean();
        UUID 目标UUID = 有目标 ? buf.readUUID() : null;

        if (目标UUID != null) {
            return new 假死状态同步包(是否假死, 目标UUID);
        } else {
            return new 假死状态同步包(是否假死);
        }
    }

    public static void handle(假死状态同步包 msg, IPayloadContext ctx) {
        if (msg.目标玩家UUID != null) {
            假死状态处理器.设置其他玩家假死状态(msg.目标玩家UUID, msg.是否假死);
        } else {
            假死状态处理器.设置客户端假死状态(msg.是否假死);
        }
    }
}
