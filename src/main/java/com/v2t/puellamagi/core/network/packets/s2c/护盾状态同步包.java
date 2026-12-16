// 文件路径: src/main/java/com/v2t/puellamagi/core/network/packets/s2c/护盾状态同步包.java

package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.client.barrier.客户端护盾缓存;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 护盾状态同步包（S2C）—— 只承载护盾的<b>连续状态</b>
 *
 * <h2>为什么按"实体ID"而不是玩家UUID</h2>
 * 护盾<b>所有人都看得见</b>（不像灾厄标记是私人视角），故本包发给「追踪该玩家的所有客户端 + 他本人」。
 * 接收端要把状态挂到某个具体实体上去渲染，用实体网络ID可直接 {@code level.getEntity(id)} 取到，
 * 比 UUID 查找更快且与 Forge 的 TRACKING_ENTITY 分发天然匹配。
 *
 * <h2>本包只管连续量，受击与崩解事件不在此</h2>
 * 包内只有耐久度——它是<b>随时间连续变化的量</b>，每次收包整体覆盖即可，
 * 旧值无保留价值，重复收到同一份也无副作用（幂等）。
 *
 * <p>"受击"则是<b>离散事件</b>，走独立的 {@link 护盾受击包}。曾经它是本包的字段
 * （命中方向 + 命中时刻），那个设计有三个各自致命的问题——跨端时钟比较导致<b>受击完全不现形</b>、
 * 事件互相覆盖导致连击退化成单发、以及散热补发包重复触发同一次受击。
 * 详见 {@link 护盾受击包} 的类注释。</p>
 *
 * <p>判据很简单：<b>会被重复发送的包只能装幂等的状态，不能装事件</b>。本包按固定间隔补发
 * （见 {@code 护盾同步器.补发间隔}），故它天然只配装连续量。</p>
 *
 * <h2>为什么只剩一个 float</h2>
 * 护盾的强弱是<b>单一标量</b>：耐久度 1 = 完好，0 = 崩解（见 {@code 护盾数据}）。
 * 本包曾额外携带一个「逐单元崩坏度」数组（默认 92 个 float），因为当时护盾有两笔
 * 互不相干的账。合并成一条耐久线后，"崩坏"退回纯视觉——由崩解脉冲驱动客户端自行
 * 播放逐格瓦解动画，无需同步任何逐格状态。于是本包从几百字节缩到几字节。
 */
public class 护盾状态同步包 implements CustomPacketPayload {
    public static final Type<护盾状态同步包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "s2c/shield_state"));

    @Override
    public Type<护盾状态同步包> type() {
        return TYPE;
    }

    private final int 实体ID;
    private final boolean 已开启;
    private final float 耐久度;

    public 护盾状态同步包(int 实体ID, boolean 已开启, float 耐久度) {
        this.实体ID = 实体ID;
        this.已开启 = 已开启;
        this.耐久度 = 耐久度;
    }

    // ==================== 访问器（客户端缓存写入用）====================

    public int 获取实体ID() {
        return 实体ID;
    }

    public boolean 是否开启() {
        return 已开启;
    }

    public float 获取耐久度() {
        return 耐久度;
    }

    // ==================== 编解码 ====================

    public static void encode(护盾状态同步包 packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.实体ID);
        buf.writeBoolean(packet.已开启);
        buf.writeFloat(packet.耐久度);
    }

    public static 护盾状态同步包 decode(FriendlyByteBuf buf) {
        return new 护盾状态同步包(
                buf.readVarInt(),
                buf.readBoolean(),
                buf.readFloat());
    }

    // ==================== 处理 ====================

    /**
     * 处理同步包。
     *
     * <p>把"当前 gameTime"从这里取出后传给缓存，而不是让缓存自己去摸
     * {@code Minecraft.getInstance()}：缓存因此保持为纯数据容器（无客户端单例依赖），
     * 而本类已经是明确的客户端侧网络处理点，取世界时间是它的分内之事。
     * 该时刻只用于"首次看到这面盾"的开盾打戳，见 {@code 客户端护盾缓存.更新}。</p>
     *
     * <p>世界为 null（登录过程中的边缘时序）时取 0：此时不会有护盾在渲染，
     * 该值不会被用到，仅为避免空指针。</p>
     */
    public static void handle(护盾状态同步包 packet, IPayloadContext ctx) {
        客户端处理.应用(packet);
    }

    private static class 客户端处理 {
        private static void 应用(护盾状态同步包 packet) {
            net.minecraft.client.multiplayer.ClientLevel level =
                    net.minecraft.client.Minecraft.getInstance().level;
            客户端护盾缓存.更新(packet, level == null ? 0L : level.getGameTime());
        }
    }
}
