package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.client.heartseed.魔力弹特效;
import com.v2t.puellamagi.system.heartseed.魔力弹道;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;

/** 有弹道时为起始事件，命中只回传同一条弹道上的截断距离。 */
public record 魔力弹事件包(int id, @Nullable 魔力弹道 弹道, double 距离) implements CustomPacketPayload {
    public static final Type<魔力弹事件包> TYPE = new Type<>(资源工具.本mod("s2c/mana_bolt"));
    @Override public Type<魔力弹事件包> type() { return TYPE; }

    public static 魔力弹事件包 起始(int id, 魔力弹道 path) { return new 魔力弹事件包(id, path, 0); }
    public static 魔力弹事件包 命中(int id, double distance) { return new 魔力弹事件包(id, null, distance); }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(id);
        buf.writeBoolean(弹道 != null);
        if (弹道 == null) {
            buf.writeDouble(距离);
            return;
        }
        buf.writeVec3(弹道.起点());
        buf.writeVec3(弹道.方向());
        buf.writeDouble(弹道.射程());
        buf.writeDouble(弹道.弹速());
        buf.writeDouble(弹道.投入());
        buf.writeBoolean(弹道.左手());
    }

    public static 魔力弹事件包 decode(FriendlyByteBuf buf) {
        int id = buf.readVarInt();
        if (!buf.readBoolean()) return 命中(id, buf.readDouble());
        return 起始(id, new 魔力弹道(buf.readVec3(), buf.readVec3(), buf.readDouble(), buf.readDouble(),
                buf.readDouble(), buf.readBoolean()));
    }

    public static void handle(魔力弹事件包 packet, IPayloadContext ctx) {
        if (packet.弹道 != null) 魔力弹特效.生成(packet.id, packet.弹道);
        else 魔力弹特效.命中(packet.id, packet.距离);
    }
}
