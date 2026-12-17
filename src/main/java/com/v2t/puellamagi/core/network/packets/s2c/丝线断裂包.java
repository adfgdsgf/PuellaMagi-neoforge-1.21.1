package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.client.heartseed.断丝回弹;
import com.v2t.puellamagi.system.heartseed.weave.丝线快照;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 只在材料断裂时发一次。即使同步准备态的包先到，末帧仍能独立重建。 */
public record 丝线断裂包(int 玩家, 丝线快照 末帧, int 受力体) implements CustomPacketPayload {
    public static final Type<丝线断裂包> TYPE = new Type<>(资源工具.本mod("s2c/thread_break"));
    @Override public Type<丝线断裂包> type() { return TYPE; }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(玩家);
        丝线快照.CODEC.encode(buf, 末帧);
        buf.writeVarInt(受力体);
    }

    public static 丝线断裂包 decode(FriendlyByteBuf buf) {
        return new 丝线断裂包(buf.readVarInt(), 丝线快照.CODEC.decode(buf), buf.readVarInt());
    }

    public static void handle(丝线断裂包 packet, IPayloadContext ctx) {
        断丝回弹.触发(packet.玩家, packet.末帧, packet.受力体);
    }
}
