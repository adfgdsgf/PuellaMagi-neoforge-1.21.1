// 文件路径: src/main/java/com/v2t/puellamagi/core/network/packets/s2c/玩家设置同步包.java

package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.core.registry.ModCapabilities;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 服务端 → 客户端：同步玩家个人设置
 *
 * 个人设置只属于玩家自己、只影响自己，故只发给本人（无需广播）。
 * 客户端收到后写回本地玩家的设置 Capability，UI/HUD 直接读本地镜像渲染。
 *
 * 用整份 NBT 传输（项数少、体积可忽略），新增设置项无需改本包。
 */
public class 玩家设置同步包 implements CustomPacketPayload {
    public static final Type<玩家设置同步包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "s2c/player_settings"));

    @Override
    public Type<玩家设置同步包> type() {
        return TYPE;
    }

    private final CompoundTag 数据;

    public 玩家设置同步包(CompoundTag data) {
        this.数据 = data;
    }

    public static void encode(玩家设置同步包 packet, FriendlyByteBuf buf) {
        buf.writeNbt(packet.数据);
    }

    public static 玩家设置同步包 decode(FriendlyByteBuf buf) {
        return new 玩家设置同步包(buf.readNbt());
    }

    public static void handle(玩家设置同步包 packet, IPayloadContext ctx) {
        客户端处理.应用(packet);
    }

    private static class 客户端处理 {
        private static void 应用(玩家设置同步包 packet) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) return;
            // 个人设置只发给本人，直接写回本地玩家的设置能力镜像
            mc.player.getData(ModCapabilities.玩家设置能力).从NBT读取(packet.数据);
        }
    }
}
