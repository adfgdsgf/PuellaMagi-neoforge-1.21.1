// 文件路径: src/main/java/com/v2t/puellamagi/core/network/packets/s2c/契约能力同步包.java

package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.system.contract.契约管理器;
import com.v2t.puellamagi.常量;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 服务端→ 客户端：同步契约状态
 * 使用完整NBT传输，支持灵魂宝石等扩展字段
 */
public class 契约能力同步包 implements CustomPacketPayload {
    public static final Type<契约能力同步包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "s2c/contract_capability"));

    @Override
    public Type<契约能力同步包> type() {
        return TYPE;
    }

    private final CompoundTag 数据;

    public 契约能力同步包(CompoundTag data) {
        this.数据 = data;
    }

    // ==================== 编码 ====================

    public static void encode(契约能力同步包 packet, FriendlyByteBuf buf) {
        buf.writeNbt(packet.数据);
    }

    // ==================== 解码 ====================

    public static 契约能力同步包 decode(FriendlyByteBuf buf) {
        CompoundTag data = buf.readNbt();
        return new 契约能力同步包(data != null ? data : new CompoundTag());
    }

    // ==================== 处理（客户端）====================

    public static void handle(契约能力同步包 packet, IPayloadContext ctx) {
        客户端处理.应用(packet);
    }

    private static class 客户端处理 {
        private static void 应用(契约能力同步包 packet) {
            var player = Minecraft.getInstance().player;
            if (player == null) return;

            契约管理器.获取契约(player).ifPresent(contract -> {
                contract.从NBT读取(packet.数据);
            });
        }
    }
}
