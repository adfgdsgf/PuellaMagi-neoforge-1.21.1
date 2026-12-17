// 文件路径: src/main/java/com/v2t/puellamagi/core/network/packets/c2s/布局更新请求包.java

package com.v2t.puellamagi.core.network.packets.c2s;

import com.v2t.puellamagi.system.ability.玩家能力;
import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.system.skill.布局配置;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 客户端 → 服务端：更新技能栏布局
 */
public class 布局更新请求包 implements CustomPacketPayload {
    public static final Type<布局更新请求包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "c2s/layout_update"));

    @Override
    public Type<布局更新请求包> type() {
        return TYPE;
    }

    private final CompoundTag 布局数据;

    public 布局更新请求包(布局配置 layout) {
        this.布局数据 = layout.写入NBT();
    }

    private 布局更新请求包(CompoundTag data) {
        this.布局数据 = data;
    }

    public static void encode(布局更新请求包 packet, FriendlyByteBuf buf) {
        buf.writeNbt(packet.布局数据);
    }

    public static 布局更新请求包 decode(FriendlyByteBuf buf) {
        return new 布局更新请求包(buf.readNbt());
    }

    public static void handle(布局更新请求包 packet, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player) || packet.布局数据 == null) return;

        玩家能力.获取技能能力(player).ifPresent(cap -> {
            布局配置 layout = 布局配置.从NBT读取(packet.布局数据);
            cap.获取当前预设().设置布局(layout);
        });
    }
}
