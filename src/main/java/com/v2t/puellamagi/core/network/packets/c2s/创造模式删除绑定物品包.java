// 文件路径: src/main/java/com/v2t/puellamagi/core/network/packets/c2s/创造模式删除绑定物品包.java

package com.v2t.puellamagi.core.network.packets.c2s;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.api.item.I绑定物品;
import com.v2t.puellamagi.foundation.item.绑定物品工具;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;

/**
 * 创造模式删除绑定物品通知包
 *
 * 客户端检测到绑定物品在创造模式背包界面被删除时发送
 * 通用设计，支持所有实现 I绑定物品 接口的物品
 *
 * 验证机制：
 * - 服务端验证玩家是否处于创造模式
 * - 服务端验证物品类型是否实现了 I绑定物品
 */
public class 创造模式删除绑定物品包 implements CustomPacketPayload {
    public static final Type<创造模式删除绑定物品包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "c2s/creative_bound_item_delete"));

    @Override
    public Type<创造模式删除绑定物品包> type() {
        return TYPE;
    }

    private static final Logger LOGGER = LoggerFactory.getLogger("PuellaMagi/CreativeDelete");

    private final ResourceLocation 物品ID;
    private final UUID 所有者UUID;
    private final long 时间戳;

    public 创造模式删除绑定物品包(ResourceLocation itemId, UUID ownerUUID, long timestamp) {
        this.物品ID = itemId;
        this.所有者UUID = ownerUUID;
        this.时间戳 = timestamp;
    }

    //==================== 编解码 ====================

    public static void encode(创造模式删除绑定物品包 packet, FriendlyByteBuf buf) {
        buf.writeResourceLocation(packet.物品ID);
        buf.writeUUID(packet.所有者UUID);
        buf.writeLong(packet.时间戳);
    }

    public static 创造模式删除绑定物品包 decode(FriendlyByteBuf buf) {
        return new 创造模式删除绑定物品包(
                buf.readResourceLocation(),
                buf.readUUID(),
                buf.readLong()
        );
    }

    // ==================== 处理 ====================

    public static void handle(创造模式删除绑定物品包 packet, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer sender)) return;

        // 验证：发送者必须是创造模式
        if (!sender.isCreative()) {
            LOGGER.warn("非创造模式玩家 {} 发送了创造删除包，忽略",
                    sender.getName().getString());
            return;
        }

        // 获取物品类型
        Item item = BuiltInRegistries.ITEM.getOptional(packet.物品ID).orElse(null);
        if (item == null) {
            LOGGER.warn("未知物品类型: {}", packet.物品ID);
            return;
        }

        // 验证：必须是绑定物品
        if (!(item instanceof I绑定物品 绑定物品)) {
            LOGGER.warn("物品 {} 不是绑定物品", packet.物品ID);
            return;
        }

        // 委托给绑定物品工具处理
        绑定物品工具.处理创造模式删除(
                sender,
                绑定物品,
                packet.所有者UUID,
                packet.时间戳
        );
    }
}
