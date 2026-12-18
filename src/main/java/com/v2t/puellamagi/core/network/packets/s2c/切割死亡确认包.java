package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.常量;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 只发给本次切割的死者。原版死亡包先到，致死切面稍后同步。 */
public record 切割死亡确认包(int 玩家ID) implements CustomPacketPayload {
    public static final Type<切割死亡确认包> TYPE=new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID,"s2c/cut_death"));

    @Override public Type<切割死亡确认包> type() { return TYPE; }

    public static void encode(切割死亡确认包 msg,FriendlyByteBuf buf) { buf.writeVarInt(msg.玩家ID); }
    public static 切割死亡确认包 decode(FriendlyByteBuf buf) { return new 切割死亡确认包(buf.readVarInt()); }

    public static void handle(切割死亡确认包 msg,IPayloadContext ctx) {
        com.v2t.puellamagi.client.animation.切割死亡镜头.确认(msg.玩家ID);
    }
}
