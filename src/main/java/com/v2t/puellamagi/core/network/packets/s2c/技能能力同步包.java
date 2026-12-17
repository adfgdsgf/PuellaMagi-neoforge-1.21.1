// 文件路径: src/main/java/com/v2t/puellamagi/core/network/packets/s2c/技能能力同步包.java

package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.system.ability.玩家能力;
import com.v2t.puellamagi.常量;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/**
 * 服务端→ 客户端：同步技能能力数据
 */
public class 技能能力同步包 implements CustomPacketPayload {
    public static final Type<技能能力同步包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "s2c/skill_capability"));

    @Override
    public Type<技能能力同步包> type() {
        return TYPE;
    }

    private final UUID 玩家UUID;
    private final CompoundTag 数据;

    public 技能能力同步包(UUID playerUUID, CompoundTag data) {
        this.玩家UUID = playerUUID;
        this.数据 = data;
    }

    public static void encode(技能能力同步包 packet, FriendlyByteBuf buf) {
        buf.writeUUID(packet.玩家UUID);
        buf.writeNbt(packet.数据);
    }

    public static 技能能力同步包 decode(FriendlyByteBuf buf) {
        UUID uuid = buf.readUUID();
        CompoundTag data = buf.readNbt();
        return new 技能能力同步包(uuid, data);
    }

    public static void handle(技能能力同步包 packet, IPayloadContext ctx) {
        客户端处理.应用(packet);
    }

    private static class 客户端处理 {
        private static void 应用(技能能力同步包 packet) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;

            Player player = mc.level.getPlayerByUUID(packet.玩家UUID);
            if (player == null) return;

            玩家能力.获取技能能力(player).ifPresent(cap -> {
                cap.从NBT读取(packet.数据);
            });
        }
    }
}
