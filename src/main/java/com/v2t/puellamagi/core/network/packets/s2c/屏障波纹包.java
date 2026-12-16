// 文件路径: src/main/java/com/v2t/puellamagi/core/network/packets/s2c/屏障波纹包.java

package com.v2t.puellamagi.core.network.packets.s2c;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.client.barrier.客户端波纹缓存;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 屏障波纹包（S2C）—— 一圈从接触点荡开的涟漪。
 *
 * <h2>为什么不用原版粒子</h2>
 * 原版粒子是<b>一张贴图 + 一段位移</b>：它只能表达"一堆小东西飘散"，
 * 而涟漪要表达的是"一圈以接触点为心、沿盾面向外扩张的环"。
 * 用粒子拼环必然是若干散点绕成一圈，放大看就是一串马赛克方块——
 * 无论怎么调数量与大小都改不掉，因为形状根本不是环。
 *
 * <p>故波纹改由客户端<b>逐帧程序化绘制</b>（见 {@code 屏障波纹渲染器}）：
 * 环是真的环，半径连续扩张、边缘连续变淡，与护盾蜂巢用的是同一套加法混合，
 * 观感自然统一。本包只负责把"在哪、朝哪、多大"送到客户端。</p>
 *
 * <h2>为什么带世界坐标而不是"球面方向"</h2>
 * 受击脉冲（{@code 护盾受击包}）传方向即可，因为它点亮的是球面上的<b>单元</b>，
 * 位置由球心 + 方向唯一确定。波纹不同：它可能在悬停点持续重播，
 * 而悬停点<b>钉在世界坐标</b>、不随持有者移动（见 {@code 悬停登记表}）。
 * 若传方向，玩家一走动，波纹就会跟着人跑到别处去。
 *
 * <h2>为什么不带时刻</h2>
 * 与受击脉冲同理：时刻由客户端收包那一刻用本地 gameTime 打戳。
 * 服务端时刻与客户端时钟各自推进，跨时钟相减可能得负值，
 * 会把整段动画判为"还没开始"而一帧不画（本项目在受击现形上实测过此坑）。
 */
public class 屏障波纹包 implements CustomPacketPayload {
    public static final Type<屏障波纹包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "s2c/barrier_ripple"));

    @Override
    public Type<屏障波纹包> type() {
        return TYPE;
    }

    /** 涟漪中心（世界坐标）。 */
    private final double 中心X;
    private final double 中心Y;
    private final double 中心Z;

    /** 盾面法向（中心处向外的单位向量），决定涟漪所在平面的朝向。 */
    private final float 法向X;
    private final float 法向Y;
    private final float 法向Z;

    /**
     * 涟漪最终扩到多大（方块）。
     *
     * <p>由服务端按来袭物体大小换算：箭矢荡开一小圈，火球荡开一大片。
     * 客户端拿不到"是谁撞的"，故必须随包送来。</p>
     */
    private final float 扩张半径;

    /**
     * 整体浓度倍率（0~1）。
     *
     * <p>由触发场合决定：撞上那一下浓，悬停期间的重播淡。它属于"这一圈"的属性
     * 而非全局设定，故随包走而不是让客户端去猜是哪种场合。</p>
     */
    private final float 强度;

    public 屏障波纹包(double 中心X, double 中心Y, double 中心Z,
                      float 法向X, float 法向Y, float 法向Z,
                      float 扩张半径, float 强度) {
        this.中心X = 中心X;
        this.中心Y = 中心Y;
        this.中心Z = 中心Z;
        this.法向X = 法向X;
        this.法向Y = 法向Y;
        this.法向Z = 法向Z;
        this.扩张半径 = 扩张半径;
        this.强度 = 强度;
    }

    // ==================== 编解码 ====================

    public static void encode(屏障波纹包 packet, FriendlyByteBuf buf) {
        buf.writeDouble(packet.中心X);
        buf.writeDouble(packet.中心Y);
        buf.writeDouble(packet.中心Z);
        buf.writeFloat(packet.法向X);
        buf.writeFloat(packet.法向Y);
        buf.writeFloat(packet.法向Z);
        buf.writeFloat(packet.扩张半径);
        buf.writeFloat(packet.强度);
    }

    public static 屏障波纹包 decode(FriendlyByteBuf buf) {
        return new 屏障波纹包(
                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readFloat(), buf.readFloat(), buf.readFloat(),
                buf.readFloat(), buf.readFloat());
    }

    // ==================== 处理 ====================

    /**
     * 在<b>客户端本地时刻</b>建立一圈波纹。
     *
     * <p>时长不随包传而是客户端现读配置：它是"波纹这种特效播多久"的<b>全局视觉设定</b>，
     * 与这一次接触无关。随包传只会让同一份设定在两端各存一次，改了配置还要等下一发才生效。</p>
     */
    public static void handle(屏障波纹包 packet, IPayloadContext ctx) {
        客户端处理.应用(packet);
    }

    private static class 客户端处理 {
        private static void 应用(屏障波纹包 packet) {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            if (level == null) {
                return;
            }
            客户端波纹缓存.加入(
                    new net.minecraft.world.phys.Vec3(packet.中心X, packet.中心Y, packet.中心Z),
                    new net.minecraft.world.phys.Vec3(packet.法向X, packet.法向Y, packet.法向Z),
                    level.getGameTime(),
                    com.v2t.puellamagi.core.config.力场护盾配置.获取波纹时长(),
                    packet.扩张半径,
                    packet.强度);
        }
    }
}
