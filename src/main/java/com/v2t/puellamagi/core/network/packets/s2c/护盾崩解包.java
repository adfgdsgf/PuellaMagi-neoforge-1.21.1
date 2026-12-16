// 文件路径: src/main/java/com/v2t/puellamagi/core/network/packets/s2c/护盾崩解包.java

package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.client.barrier.客户端护盾缓存;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 护盾崩解包（S2C）—— 耐久耗尽，整面盾从这一点开始瓦解
 *
 * <h2>为什么崩解要单独一个事件包</h2>
 * 崩解是<b>一次性事件</b>：某一刻、某个落点、发生了一次，随后播一段动画就结束。
 * 它与 {@link 护盾状态同步包} 承载的连续状态（还剩多少耐久）性质完全不同——
 * 后者会按固定间隔反复补发，任何塞进去的事件都会被重复触发一次
 * （本项目在受击现形上已经栽过这个坑，详见 {@link 护盾受击包} 类注释）。
 *
 * <p>更要紧的是<b>时序</b>：崩解发生时护盾同时也失效了，于是状态包会发一个"已关闭"，
 * 而客户端收到关闭包就会移除该实体的护盾缓存。若崩解动画依附在护盾状态上，
 * 它会在播放前一瞬间被连带清掉——玩家只看到盾"啪"地消失，看不到瓦解。
 * 故客户端把崩解存在<b>独立的表</b>里，与护盾状态的生死无关（见
 * {@code 客户端护盾缓存.加入崩解}）。</p>
 *
 * <h2>为什么带落点方向</h2>
 * 瓦解从<b>最后那一击的落点</b>开始，一格接一格向外碎裂剥落，玩家因此看得出
 * "是这一发打爆了我的盾"。若整球同时消失，就只剩"盾没了"这一个信息，
 * 读不出因果，也失去了这一击应有的分量。
 *
 * <p>方向不必归一化（客户端负责），用 float 而非 double：它只用来决定
 * 球面上哪些格先碎，最终落到 92 个离散单元上，float 精度远超所需。</p>
 *
 * <h2>为什么不带时刻</h2>
 * 与受击脉冲同理：时刻由客户端在收包那一刻用<b>自己的</b> gameTime 打戳。
 * 两端时钟各自推进，客户端拿本地时钟去减服务端时刻可能得到负值，
 * 从而把整段动画判为"还没开始"而一帧都不画。整条时间轴只用一个时钟。
 */
public class 护盾崩解包 implements CustomPacketPayload {
    public static final Type<护盾崩解包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "s2c/shield_break"));

    @Override
    public Type<护盾崩解包> type() {
        return TYPE;
    }

    private final int 实体ID;

    /** 崩解中心方向（球心 → 最后一击的落点）。 */
    private final float 方向X;
    private final float 方向Y;
    private final float 方向Z;

    public 护盾崩解包(int 实体ID, float 方向X, float 方向Y, float 方向Z) {
        this.实体ID = 实体ID;
        this.方向X = 方向X;
        this.方向Y = 方向Y;
        this.方向Z = 方向Z;
    }

    public int 获取实体ID() {
        return 实体ID;
    }

    public float 获取方向X() {
        return 方向X;
    }

    public float 获取方向Y() {
        return 方向Y;
    }

    public float 获取方向Z() {
        return 方向Z;
    }

    // ==================== 编解码 ====================

    public static void encode(护盾崩解包 packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.实体ID);
        buf.writeFloat(packet.方向X);
        buf.writeFloat(packet.方向Y);
        buf.writeFloat(packet.方向Z);
    }

    public static 护盾崩解包 decode(FriendlyByteBuf buf) {
        return new 护盾崩解包(
                buf.readVarInt(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readFloat());
    }

    // ==================== 处理 ====================

    /**
     * 登记一次崩解：在<b>客户端本地时刻</b>建立崩解动画实例。
     *
     * <p>世界为 null（登录过程中的边缘时序）时直接丢弃：此时没有任何护盾在渲染，
     * 这个事件无处可去，留着反而会在世界就绪后凭空碎一遍。</p>
     */
    public static void handle(护盾崩解包 packet, IPayloadContext ctx) {
        客户端处理.应用(packet);
    }

    private static class 客户端处理 {
        private static void 应用(护盾崩解包 packet) {
            net.minecraft.client.multiplayer.ClientLevel level =
                    net.minecraft.client.Minecraft.getInstance().level;
            if (level == null) {
                return;
            }
            客户端护盾缓存.加入崩解(
                    packet.获取实体ID(),
                    packet.获取方向X(), packet.获取方向Y(), packet.获取方向Z(),
                    level.getGameTime());
        }
    }
}
