// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/net/就绪询问包.java

package com.v2t.puellamagi.kekkai.net;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 就绪询问包（S2C）—— 三步握手的<b>第二步收尾</b>：「区块我发完了，收到没有」。
 *
 * <h2>为什么需要问一句，而不是让客户端自己数区块</h2>
 * 让客户端数需要它<b>预先知道会来几个区块</b>，于是预热包里得带一个"待收数量"，
 * 而这个数量必须与服务端实际推的数量严丝合缝。一旦某个区块因为生成失败被跳过，
 * 客户端就会永远等那个凑不满的计数，切换再也不会发生——玩家卡在外面，
 * 技能已消耗，症状还是"偶发"的（取决于地形）。
 *
 * <h2>本包为什么天然可靠</h2>
 * 同一条通道上的包<b>按序到达</b>。服务端的发送顺序是
 * 预热 → 区块×N → 本包，故客户端收到本包时，前面那些必然已经处理完毕。
 * 于是客户端<b>无需任何判断</b>，收到就回报即可——"是否齐了"这件事
 * 由通道的顺序性保证，而不是由某个可能算错的计数保证。
 *
 * <h2>序号的作用</h2>
 * 玩家可能在极短时间内被要求切换两次（例如刚被卷入就被强行送出）。
 * 携带序号让服务端能识别"这是对哪一次请求的回报"，
 * 迟到的旧回报会被直接丢弃，不会触发一次早已作废的切换。
 */
public class 就绪询问包 implements CustomPacketPayload {
    public static final Type<就绪询问包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "kekkai/s2c/readiness_query"));

    @Override
    public Type<就绪询问包> type() {
        return TYPE;
    }

    private final int 序号;

    public 就绪询问包(int 序号) {
        this.序号 = 序号;
    }

    public static void encode(就绪询问包 packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.序号);
    }

    public static 就绪询问包 decode(FriendlyByteBuf buf) {
        return new 就绪询问包(buf.readVarInt());
    }

    /**
     * 原样回报序号。
     *
     * <p>不做任何检查是刻意的（理由见类注释）：客户端在这里能做的唯一
     * "聪明事"就是判断世界池里有没有目标世界，但那个判断已经在
     * {@code 无缝切换包} 里做了，且那里做才有意义——真正要用世界的是它。
     * 在这里重复判断只会多一处可能与那边不一致的逻辑。</p>
     */
    public static void handle(就绪询问包 packet, IPayloadContext ctx) {
        if (FMLEnvironment.dist != Dist.CLIENT) {
            return;
        }
        网络工具.发送到服务端(new 区块就绪回报包(packet.序号));
    }
}
