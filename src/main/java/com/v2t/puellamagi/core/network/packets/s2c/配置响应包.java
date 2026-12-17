package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.client.gui.服务端设置界面;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Map;
import java.util.UUID;

public record 配置响应包(UUID 请求, 结果 状态, Map<String,String> 值) implements CustomPacketPayload {
    public enum 结果 { 读取, 保存, 冲突, 拒绝, 失败 }
    public static final Type<配置响应包> TYPE = new Type<>(资源工具.本mod("s2c/config"));
    @Override public Type<配置响应包> type() { return TYPE; }

    public static void encode(配置响应包 data, FriendlyByteBuf buf) {
        buf.writeUUID(data.请求);
        buf.writeEnum(data.状态);
        buf.writeMap(data.值, (b, k) -> b.writeUtf(k), (b, v) -> b.writeUtf(v));
    }

    public static 配置响应包 decode(FriendlyByteBuf buf) {
        return new 配置响应包(buf.readUUID(), buf.readEnum(结果.class),
                buf.readMap(b -> b.readUtf(), b -> b.readUtf()));
    }

    public static void handle(配置响应包 data, IPayloadContext ctx) {
        服务端设置界面.接收(data);
    }
}
