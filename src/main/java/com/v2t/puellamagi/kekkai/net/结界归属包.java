// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/net/结界归属包.java

package com.v2t.puellamagi.kekkai.net;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.kekkai.client.客户端结界缓存;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/**
 * 结界归属包（S2C，只发给本人）—— 「你现在在哪个结界里」。
 *
 * <h2>为什么这件事要单独一个包，而不是塞进结界同步包</h2>
 * {@code 结界同步包} 描述的是<b>结界</b>这个客体，会广播给附近所有人。
 * 而"我在不在里面"是<b>接收者自己</b>的属性——把它塞进广播包，就得让包里带上
 * 成员名单，等于把"谁被拉进了那个结界"这种信息发给无关玩家。
 *
 * <p>拆开后：结界的样子广播，个人的归属点对点。这也让归属可以在
 * 不重发整个结界描述的情况下单独变化（例如被单独送出结界）。</p>
 *
 * <h2>客户端拿它做什么</h2>
 * 只有一件事：<b>不要给自己所在的结界画窥视窗口</b>。人已经在里面了，
 * 那扇窗会正好糊在脸上。判定逻辑见 {@code 客户端结界缓存#求可窥视结界}。
 */
public class 结界归属包 implements CustomPacketPayload {
    public static final Type<结界归属包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "kekkai/s2c/barrier_ownership"));

    @Override
    public Type<结界归属包> type() {
        return TYPE;
    }

    /** 所属结界；{@code null} 表示"已不在任何结界内"。 */
    private final UUID 结界ID;

    public 结界归属包(UUID 结界ID) {
        this.结界ID = 结界ID;
    }

    /** 离开结界时用的便捷构造，避免调用方写 {@code new 结界归属包(null)} 这种容易误读的形式。 */
    public static 结界归属包 已离开() {
        return new 结界归属包(null);
    }

    public static void encode(结界归属包 packet, FriendlyByteBuf buf) {
        buf.writeBoolean(packet.结界ID != null);
        if (packet.结界ID != null) {
            buf.writeUUID(packet.结界ID);
        }
    }

    public static 结界归属包 decode(FriendlyByteBuf buf) {
        return new 结界归属包(buf.readBoolean() ? buf.readUUID() : null);
    }

    public static void handle(结界归属包 packet, IPayloadContext ctx) {
        客户端结界缓存.设置自身所属(packet.结界ID);
    }
}
