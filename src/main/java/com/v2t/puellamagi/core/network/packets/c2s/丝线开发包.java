package com.v2t.puellamagi.core.network.packets.c2s;

import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.system.heartseed.weave.丝线开发;
import com.v2t.puellamagi.system.heartseed.weave.丝线参数;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import java.util.Optional;
import java.util.ArrayList;

/** 只提交名称与有限的滑块刻度，物性和消耗由服务端重算。 */
public record 丝线开发包(ResourceLocation id,String 名称,Optional<丝线参数> 参数) implements CustomPacketPayload {
    public static final Type<丝线开发包> TYPE = new Type<>(资源工具.本mod("c2s/thread_design"));
    @Override public Type<丝线开发包> type() { return TYPE; }

    public void encode(FriendlyByteBuf buf) {
        buf.writeResourceLocation(id);
        buf.writeBoolean(参数.isPresent());
        参数.ifPresent(v -> {
            buf.writeUtf(名称,丝线开发.名称长度);
            v.刻度().forEach(buf::writeShort);
        });
    }

    public static 丝线开发包 decode(FriendlyByteBuf buf) {
        var id = buf.readResourceLocation();
        if (!buf.readBoolean()) return new 丝线开发包(id,"",Optional.empty());
        String name = buf.readUtf(丝线开发.名称长度);
        var values = new ArrayList<Integer>();
        for (var key : 丝线参数.项.values()) values.add((int)buf.readShort());
        return new 丝线开发包(id,name,Optional.of(new 丝线参数(values)));
    }

    public static void handle(丝线开发包 packet,IPayloadContext context) {
        if (context.player() instanceof ServerPlayer p) 丝线开发.编辑(p,packet.id,packet.名称,packet.参数);
    }
}
