// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/net/区块就绪回报包.java

package com.v2t.puellamagi.kekkai.net;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.kekkai.system.无缝传送服务;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 区块就绪回报包（C2S）—— 「目标维度的世界已建好、预推的区块我收到了，可以切了」。
 *
 * <h2>为什么必须有这一步握手</h2>
 * 无缝的全部难点在于<b>时序</b>：切换指针的那一帧，目标世界必须已经有地形。
 * 服务端无法知道"客户端解析完那批区块包了没有"——网络延迟、客户端卡顿、
 * 区块解析本身耗时，都不在服务端的可观测范围内。
 *
 * <p>若服务端推完区块就立刻切，玩家会看到脚下一片虚空、随后地形突然出现，
 * 也就是"加载新地形"那种破功的观感——正是本系统要消除的东西。
 *
 * <p>故必须由客户端主动说一声。这一个包就是那声"好了"。</p>
 *
 * <h2>为什么带序号</h2>
 * 玩家可能在一次切换尚未完成时又触发第二次（连续被两个结界卷入、或展开失败重试）。
 * 若不带序号，第一次切换的迟到回报会被当成第二次的确认，于是服务端用<b>旧目标</b>
 * 的坐标执行<b>新一次</b>切换，人就落到错误的地方。
 *
 * <p>序号由服务端在发起时分配，客户端只是原样回抄，故不存在客户端伪造的价值
 * ——伪造一个无效序号只会让自己的切换请求被丢弃。</p>
 */
public class 区块就绪回报包 implements CustomPacketPayload {
    public static final Type<区块就绪回报包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "kekkai/c2s/chunk_ready"));

    @Override
    public Type<区块就绪回报包> type() {
        return TYPE;
    }

    private final int 序号;

    public 区块就绪回报包(int 序号) {
        this.序号 = 序号;
    }

    public static void encode(区块就绪回报包 packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.序号);
    }

    public static 区块就绪回报包 decode(FriendlyByteBuf buf) {
        return new 区块就绪回报包(buf.readVarInt());
    }

    /**
     * 交给 {@code 无缝传送服务} 判断这个序号是否是它正在等的那一次。
     *
     * <p>本包<b>不</b>自行执行切换：切换需要动 ServerLevel、ChunkMap、实体归属，
     * 那些是传送服务的职责。网络包只负责把"客户端说好了"这条消息带到。</p>
     */
    public static void handle(区块就绪回报包 packet, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player)) {
            return;
        }
        无缝传送服务.收到就绪回报(player, packet.序号);
    }
}
