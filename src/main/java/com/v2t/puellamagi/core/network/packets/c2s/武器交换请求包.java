package com.v2t.puellamagi.core.network.packets.c2s;

import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.system.skill.技能武器;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 只描述玩家点了哪一格、当时看到哪两种物品。服务端不接收客户端物品栈。 */
public record 武器交换请求包(int 格, int 版本, Item 预期, Item 原件) implements CustomPacketPayload {
    public static final Type<武器交换请求包> TYPE = new Type<>(资源工具.本mod("c2s/skill_weapon"));

    @Override public Type<武器交换请求包> type() { return TYPE; }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(格);
        buf.writeVarInt(版本);
        buf.writeVarInt(BuiltInRegistries.ITEM.getId(预期));
        buf.writeVarInt(BuiltInRegistries.ITEM.getId(原件));
    }

    public static 武器交换请求包 decode(FriendlyByteBuf buf) {
        return new 武器交换请求包(buf.readVarInt(), buf.readVarInt(),
                BuiltInRegistries.ITEM.byId(buf.readVarInt()), BuiltInRegistries.ITEM.byId(buf.readVarInt()));
    }

    public static void handle(武器交换请求包 包, IPayloadContext 上下文) {
        if (上下文.player() instanceof ServerPlayer 玩家 &&
                !技能武器.交换(玩家, 包.格, 包.版本, 包.预期, 包.原件)) {
            玩家.inventoryMenu.broadcastFullState();
            玩家.displayClientMessage(Component.translatable("gui.puellamagi.weapon.retry"), true);
        }
    }
}
