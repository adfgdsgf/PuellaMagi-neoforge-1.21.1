package com.v2t.puellamagi.core.network.packets.c2s;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.core.config.配置目录;
import com.v2t.puellamagi.core.network.packets.s2c.配置响应包;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.*;

public record 配置请求包(UUID 请求, Map<String,String> 原值, Map<String,String> 修改) implements CustomPacketPayload {
    public static final Type<配置请求包> TYPE = new Type<>(资源工具.本mod("c2s/config"));
    @Override public Type<配置请求包> type() { return TYPE; }

    public static void encode(配置请求包 data, FriendlyByteBuf buf) {
        buf.writeUUID(data.请求);
        buf.writeVarInt(data.修改.size());
        data.修改.forEach((key, value) -> {
            buf.writeUtf(key);
            buf.writeUtf(data.原值.get(key));
            buf.writeUtf(value);
        });
    }

    public static 配置请求包 decode(FriendlyByteBuf buf) {
        var id = buf.readUUID();
        int size = buf.readVarInt();
        if (size < 0 || size > 1024) throw new IllegalArgumentException("配置项数量超限");
        var before = new HashMap<String,String>();
        var changes = new HashMap<String,String>();
        for (int i = 0; i < size; i++) {
            String key = buf.readUtf(512);
            before.put(key, buf.readUtf(2048));
            changes.put(key, buf.readUtf(2048));
        }
        return new 配置请求包(id, before, changes);
    }

    public static void handle(配置请求包 data, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player)) return;
        if (!player.hasPermissions(2) && !player.server.isSingleplayerOwner(player.getGameProfile())) {
            ctx.reply(new 配置响应包(data.请求, 配置响应包.结果.拒绝, Map.of()));
            return;
        }
        try {
            var 目录 = 配置目录.读取(true);
            var 状态 = data.修改.isEmpty() ? 配置响应包.结果.读取
                    : 目录.提交(data.原值, data.修改) ? 配置响应包.结果.保存 : 配置响应包.结果.冲突;
            ctx.reply(new 配置响应包(data.请求, 状态, 目录.快照()));
        } catch (RuntimeException e) {
            PuellaMagi.LOGGER.error("处理配置请求失败", e);
            ctx.reply(new 配置响应包(data.请求, 配置响应包.结果.失败, Map.of()));
        }
    }
}
