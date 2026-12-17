package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.client.heartseed.断丝回弹;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

/** 外来打击沿实际路径切开。只在断裂事件发生时发送一次。 */
public record 线体断裂包(int 玩家, List<Vec3> 路径, double 里程, int 股数) implements CustomPacketPayload {
    public static final Type<线体断裂包> TYPE = new Type<>(资源工具.本mod("s2c/thread_impact_break"));
    @Override public Type<线体断裂包> type() { return TYPE; }
    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(玩家);
        buf.writeCollection(路径,FriendlyByteBuf::writeVec3);
        buf.writeDouble(里程);
        buf.writeVarInt(股数);
    }
    public static 线体断裂包 decode(FriendlyByteBuf buf) {
        return new 线体断裂包(buf.readVarInt(),buf.readList(FriendlyByteBuf::readVec3),buf.readDouble(),buf.readVarInt());
    }
    public static void handle(线体断裂包 packet, IPayloadContext context) {
        断丝回弹.击断(packet.玩家, packet.路径, packet.里程, packet.股数);
    }
}
