package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.foundation.rope.断裂运动;
import com.v2t.puellamagi.client.heartseed.断丝回弹;
import com.v2t.puellamagi.system.heartseed.weave.悬丝;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

/** 有原端的片段经附件同步，只有完全脱离的片段需要一次性下落事件。 */
public record 丝线断裂包(int 玩家, List<悬丝.落段> 脱落, int 股数, 断裂运动 初速) implements CustomPacketPayload {
    public static final Type<丝线断裂包> TYPE=new Type<>(资源工具.本mod("s2c/thread_break"));
    @Override public Type<丝线断裂包> type() { return TYPE; }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(玩家);
        buf.writeCollection(脱落,(out,part) -> {
            out.writeCollection(part.路径(),FriendlyByteBuf::writeVec3);
            out.writeBoolean(part.双断口());
        });
        buf.writeVarInt(股数);
        悬丝.运动编码.encode(buf,初速);
    }
    public static 丝线断裂包 decode(FriendlyByteBuf buf) {
        return new 丝线断裂包(buf.readVarInt(),buf.readList(b -> new 悬丝.落段(b.readList(FriendlyByteBuf::readVec3),b.readBoolean())),buf.readVarInt(),悬丝.运动编码.decode(buf));
    }
    public static void handle(丝线断裂包 packet,IPayloadContext context) {
        断丝回弹.脱落(packet.玩家,packet.脱落,packet.股数,packet.初速);
    }
}
