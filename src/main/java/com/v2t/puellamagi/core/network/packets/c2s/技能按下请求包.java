package com.v2t.puellamagi.core.network.packets.c2s;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.system.skill.技能管理器;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 客户端 → 服务端：技能键按下
 * 用于蓄力、引导、蓄力切换类型技能
 * 携带Ctrl修饰键状态，用于组合键操作（如Ctrl+技能键取消录制）
 */
public class 技能按下请求包 implements CustomPacketPayload {
    public static final Type<技能按下请求包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "c2s/skill_press"));

    @Override
    public Type<技能按下请求包> type() {
        return TYPE;
    }

    private final int 槽位索引;
    private final boolean 修饰键按下;

    public 技能按下请求包(int slotIndex, boolean ctrlDown) {
        this.槽位索引 = slotIndex;
        this.修饰键按下 = ctrlDown;
    }

    public static void encode(技能按下请求包 packet, FriendlyByteBuf buf) {
        buf.writeInt(packet.槽位索引);
        buf.writeBoolean(packet.修饰键按下);
    }

    public static 技能按下请求包 decode(FriendlyByteBuf buf) {
        return new 技能按下请求包(buf.readInt(), buf.readBoolean());
    }

    public static void handle(技能按下请求包 packet, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player)) return;

        技能管理器.槽位按下(player, packet.槽位索引, packet.修饰键按下);
    }
}
