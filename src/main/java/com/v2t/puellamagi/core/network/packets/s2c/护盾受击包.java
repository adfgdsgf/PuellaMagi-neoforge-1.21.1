// 文件路径: src/main/java/com/v2t/puellamagi/core/network/packets/s2c/护盾受击包.java

package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.client.barrier.客户端护盾缓存;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 护盾受击包（S2C）—— 一次受击 = 一个脉冲事件
 *
 * <h2>为什么受击必须是事件包，而不是状态包里的字段</h2>
 * 受击是<b>离散事件</b>（某一刻、某个方向、发生了一次），而 {@link 护盾状态同步包} 表达的是
 * <b>连续状态</b>（过热度多少、各单元崩坏多深）。本项目曾把受击塞进状态包里当字段传
 * （命中方向 + 命中时刻），由客户端每帧拿 {@code 当前时刻 - 命中时刻} 反推"这次受击进行到哪了"。
 * 那个形状有三个各自独立的致命问题：
 * <ol>
 *     <li><b>跨时钟比较</b>：字段里存的是<b>服务端</b> gameTime，而渲染器用<b>客户端</b> gameTime
 *         去减它。两者是各自推进的独立计数器，客户端只要落在服务端后面，差值即为负 →
 *         浮现强度判负归零 → 扩散阈值随之给出"永不满足"的 2.0 → <b>一个单元都不亮</b>，
 *         且全程不报错。本项目实测的"受击完全不现形"正是此因（开盾现形不受影响，
 *         因为它的时刻是客户端本地打的戳，见 {@code 客户端护盾缓存.护盾显示状态.开盾时刻}）。</li>
 *     <li><b>事件无法叠加</b>：方向与时刻各只有一份，第二发直接覆盖第一发 →
 *         连击只剩最后一圈涟漪；同一 tick 内的多段伤害（爆炸 + 弹片）只留一次。</li>
 *     <li><b>幂等靠巧合</b>：状态包在散热期间每几 tick 就补发一次，每次都重复携带同一个
 *         命中时刻，客户端等于"又看见"同一次受击。没出乱子只是因为那个值恰好没变，
 *         而非语义上表达了"这是条旧事件"。</li>
 * </ol>
 *
 * <h2>改成脉冲包后，三个问题同时消失</h2>
 * 本包只说"刚刚被打了一下，来向是这个"，<b>不带任何时刻</b>——时刻由客户端在收到的那一刻
 * 用自己的 gameTime 打戳（见 {@code 客户端护盾缓存.加入受击}）。于是：
 * 时间轴自始至终只有一个时钟；每个包各自建立一个独立的现形实例，天然可叠加；
 * 包只在受击那一刻发一次，不存在补发，也就无从重复触发。
 *
 * <p>代价是"网络抖动会让现形起点晚几 tick"，但这正是<b>正确</b>的行为：
 * 观察者本来就是在收到消息的那一刻才知道这件事发生的。用服务端时刻反而会让
 * 延迟高的客户端把动画的前半段直接跳掉（甚至整段跳掉，即本次的 bug）。</p>
 *
 * <h2>为什么方向用 float 而非 double</h2>
 * 它只用来决定"球面上哪一片亮起"，最终落到 92 个离散单元上；float 的精度远超所需，
 * 而每包省 12 字节。受击包在激战中是高频包（每次挨打一个），这个省法有意义。
 *
 * <h2>为什么要带"核心格数"</h2>
 * 光斑大小由<b>来袭物体有多大</b>决定（箭矢只点亮一格，大史莱姆糊上一片），
 * 而客户端拿不到攻击者——本包只说来向，不说是谁打的。故尺寸必须由服务端
 * 在结算时从碰撞箱换算好一起发过来（见 {@code 护盾管理器.拦截结果.核心格数}）。
 *
 * <p>用"格数"而不是角度作为过网单位：它与蜂巢密度无关，两端各自按自己的
 * {@code 蜂巢频率} 换算成角度即可，配置若有一端不一致也只是光斑大小略有差异，
 * 不会出现"亮错位置"这种硬错误。</p>
 */
public class 护盾受击包 implements CustomPacketPayload {
    public static final Type<护盾受击包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "s2c/shield_hit"));

    @Override
    public Type<护盾受击包> type() {
        return TYPE;
    }

    private final int 实体ID;

    /** 来袭方向（球心 → 命中点的单位向量）。 */
    private final float 方向X;
    private final float 方向Y;
    private final float 方向Z;

    /** 冲击核心该覆盖几格（由来袭物体碰撞箱换算，1 = 只有命中那一格）。 */
    private final float 核心格数;

    public 护盾受击包(int 实体ID, float 方向X, float 方向Y, float 方向Z, float 核心格数) {
        this.实体ID = 实体ID;
        this.方向X = 方向X;
        this.方向Y = 方向Y;
        this.方向Z = 方向Z;
        this.核心格数 = 核心格数;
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

    public float 获取核心格数() {
        return 核心格数;
    }

    // ==================== 编解码 ====================

    public static void encode(护盾受击包 packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.实体ID);
        buf.writeFloat(packet.方向X);
        buf.writeFloat(packet.方向Y);
        buf.writeFloat(packet.方向Z);
        buf.writeFloat(packet.核心格数);
    }

    public static 护盾受击包 decode(FriendlyByteBuf buf) {
        return new 护盾受击包(
                buf.readVarInt(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readFloat());
    }

    // ==================== 处理 ====================

    /**
     * 处理受击脉冲：在<b>客户端本地时刻</b>建立一个受击现形实例。
     *
     * <p>时刻在此处取（而非由包携带、也非由缓存自己去摸 {@code Minecraft.getInstance()}）：
     * 本类已是明确的客户端网络处理点，取本地世界时间是它的分内之事，而缓存得以
     * 保持为纯数据容器。这也是"整条时间轴只用一个时钟"这一不变式的落点。</p>
     *
     * <p>世界为 null（登录过程中的边缘时序）时直接丢弃：此时没有任何护盾在渲染，
     * 这个脉冲无处可去，留着反而会在世界就绪后凭空闪一下。</p>
     */
    public static void handle(护盾受击包 packet, IPayloadContext ctx) {
        客户端处理.应用(packet);
    }

    private static class 客户端处理 {
        private static void 应用(护盾受击包 packet) {
            net.minecraft.client.multiplayer.ClientLevel level =
                    net.minecraft.client.Minecraft.getInstance().level;
            if (level == null) {
                return;
            }
            客户端护盾缓存.加入受击(
                    packet.获取实体ID(),
                    packet.获取方向X(), packet.获取方向Y(), packet.获取方向Z(),
                    packet.获取核心格数(),
                    level.getGameTime());
        }
    }
}
