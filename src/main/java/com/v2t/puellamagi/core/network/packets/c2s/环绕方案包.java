package com.v2t.puellamagi.core.network.packets.c2s;

import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.system.heartseed.weave.环绕图;
import com.v2t.puellamagi.system.heartseed.weave.环绕方案;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record 环绕方案包(环绕方案 方案) implements CustomPacketPayload {
    public static final Type<环绕方案包> TYPE = new Type<>(资源工具.本mod("c2s/thread_patterns"));
    @Override public Type<环绕方案包> type() { return TYPE; }
    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(方案.选中());
        for (var draft : 方案.图稿()) 环绕图.CODEC.encode(buf,draft);
    }
    public static 环绕方案包 decode(FriendlyByteBuf buf) {
        int index = buf.readVarInt();
        var drafts = new java.util.ArrayList<环绕图>();
        for (int i = 0; i < 环绕方案.数量; i++) drafts.add(环绕图.CODEC.decode(buf));
        return new 环绕方案包(new 环绕方案(index,drafts));
    }
    public static void handle(环绕方案包 packet, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer p) packet.方案.保存(p);
    }
}
