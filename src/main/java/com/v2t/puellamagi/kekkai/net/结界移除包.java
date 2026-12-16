// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/net/结界移除包.java

package com.v2t.puellamagi.kekkai.net;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.kekkai.client.客户端结界缓存;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/**
 * 结界移除包（S2C）—— 这个结界没了，清掉客户端缓存。
 *
 * <h2>为什么不靠「同步一个已结束阶段」来表达</h2>
 * 完全可以发一个 {@code 阶段=已结束} 的 {@code 结界同步包} 让客户端自己清。
 * 但那样客户端缓存里就会短暂存在"已结束的结界"这种状态，而每个读缓存的地方
 * 都得记得跳过它。用一个显式的移除包，缓存里就只有<b>活着的</b>结界，
 * 读取方不必携带这个额外知识。
 *
 * <p>这也是为什么 {@code 结界快照} 虽然能表达 {@code 已结束}，
 * 但正常流程下客户端永远不会持有那样的快照。</p>
 *
 * <h2>为什么不需要"补发"</h2>
 * 与移除相反的操作（{@code 结界同步包}）是幂等全量包，会按间隔补发给
 * 新进入视野的玩家。而移除是<b>离散事件</b>：漏收的后果只是客户端多留一个
 * 不存在的结界，这会由"服务端不再补发它的同步包"这一事实兜住——
 * 客户端可据此超时清理（见 {@code 客户端结界缓存}）。
 */
public class 结界移除包 implements CustomPacketPayload {
    public static final Type<结界移除包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "kekkai/s2c/remove_barrier"));

    @Override
    public Type<结界移除包> type() {
        return TYPE;
    }

    private final UUID id;

    public 结界移除包(UUID id) {
        this.id = id;
    }

    public static void encode(结界移除包 packet, FriendlyByteBuf buf) {
        buf.writeUUID(packet.id);
    }

    public static 结界移除包 decode(FriendlyByteBuf buf) {
        return new 结界移除包(buf.readUUID());
    }

    public static void handle(结界移除包 packet, IPayloadContext ctx) {
        客户端结界缓存.移除(packet.id);
    }
}
