package com.v2t.puellamagi.core.network.packets.c2s;

import com.v2t.puellamagi.api.settings.玩家设置项;
import com.v2t.puellamagi.system.settings.玩家设置管理器;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Map;

/** 一次保存只回传一次个人设置镜像。 */
public record 玩家设置更新包(Map<String,String> 修改) implements CustomPacketPayload {
    public static final Type<玩家设置更新包> TYPE = new Type<>(资源工具.本mod("c2s/player_settings_update"));
    @Override public Type<玩家设置更新包> type() { return TYPE; }

    public static void encode(玩家设置更新包 packet, FriendlyByteBuf buf) {
        buf.writeMap(packet.修改, (b, k) -> b.writeUtf(k), (b, v) -> b.writeUtf(v));
    }

    public static 玩家设置更新包 decode(FriendlyByteBuf buf) {
        return new 玩家设置更新包(buf.readMap(FriendlyByteBuf.limitValue(java.util.HashMap::new,
                玩家设置项.values().length), b -> b.readUtf(256), b -> b.readUtf(256)));
    }

    public static void handle(玩家设置更新包 packet, IPayloadContext ctx) {
        if (ctx.player() instanceof ServerPlayer player) 玩家设置管理器.批量设置并同步(player, packet.修改);
    }
}
