// 文件路径: src/main/java/com/v2t/puellamagi/kekkai/net/穿越上报包.java

package com.v2t.puellamagi.kekkai.net;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.kekkai.system.结界管理器;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/**
 * 穿越上报包（C2S）—— 「我刚穿过了那张面」。
 *
 * <h2>为什么方向是客户端 → 服务端，这是本系统最反直觉的一处</h2>
 * 本模组其余一切判定都是服务端权威。<b>唯独穿越不是</b>，而这不是妥协，
 * 是「无缝」这个需求的数学结论。
 *
 * <p>原先的做法是服务端每 tick 用脚底坐标判穿越，判到了就走
 * {@code 无缝传送服务} 的三步握手（推区块 → 问就绪 → 等回报 → 切）。
 * 那套握手要花几十 tick，而在那期间：</p>
 * <ul>
 *   <li>玩家的移动<b>由客户端预测</b>，摄像机早已进到盒子里</li>
 *   <li>客户端仍认为自己在宿主世界，每帧照常渲染宿主地形</li>
 *   <li>而摄像机在盒内时六张朝外的窗口面全被法向剔除，一片都不画</li>
 * </ul>
 *
 * <p>净结果是「踏进去的瞬间先闪回外面一帧，再变成里面」——那一"帧"实际上
 * 是<b>整个网络往返</b>。这个症状无法用渲染手段修好，因为它的成因是
 * "看到的世界" 与 "所在的世界" 在一段真实存在的时间里不一致。</p>
 *
 * <h2>所以：客户端当帧切，服务端事后校验</h2>
 * 这与原版<b>移动</b>的权威模型完全一致——客户端预测位移、服务端事后校验
 * 并在不合理时拉回。穿越只是位移的一种，理应用同一个模型。
 *
 * <p>沉浸式传送门也正是如此：{@code ClientTeleportationManager#teleportPlayer}
 * 里先 {@code changePlayerDimension} 当场换世界，之后才
 * {@code player.connection.send(createCtsTeleport(...))} 通知服务端。</p>
 *
 * <h2>为什么送「线段」而不是送「落点」</h2>
 * 送落点等于让客户端决定自己出现在哪，那是可以直接伪造的。
 *
 * <p>本包送的是<b>两个眼位</b>（上一帧、这一帧），服务端拿它<b>自己重跑一遍</b>
 * {@code 穿越检测器}：面集是服务端自己算的，落点也是服务端自己算的。
 * 客户端能影响的只有"从哪走到哪"这条线段，而那条线段还要过两道校验
 * （起点必须在玩家附近、必须真的穿过某张面）。</p>
 *
 * <p>于是最坏情况下的伪造能力，与玩家自己走过去<b>完全等价</b>——
 * 也就是没有多出任何能力。</p>
 *
 * <h2>为什么带结界ID</h2>
 * 服务端可以遍历全部结界来找，但带上 ID 让它能<b>先定位再校验</b>：
 * 一次 O(1) 查表替代一次全量遍历，且日志里能直接看出客户端认为自己进的是哪个。
 * ID 不构成信任——那个结界的面集仍由服务端现算。
 *
 * @param 结界ID   客户端认为自己穿进了哪个结界
 * @param 上一帧眼位 穿越前那一帧的眼睛位置（<b>宿主维度</b>坐标）
 * @param 本帧眼位  穿越后那一帧的眼睛位置（仍是宿主维度坐标，未映射）
 */
public class 穿越上报包 implements CustomPacketPayload {
    public static final Type<穿越上报包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "kekkai/c2s/crossing_report"));

    @Override
    public Type<穿越上报包> type() {
        return TYPE;
    }

    private final UUID 结界ID;
    private final Vec3 上一帧眼位;
    private final Vec3 本帧眼位;

    public 穿越上报包(UUID 结界ID, Vec3 上一帧眼位, Vec3 本帧眼位) {
        this.结界ID = 结界ID;
        this.上一帧眼位 = 上一帧眼位;
        this.本帧眼位 = 本帧眼位;
    }

    public static void encode(穿越上报包 packet, FriendlyByteBuf buf) {
        buf.writeUUID(packet.结界ID);
        写向量(buf, packet.上一帧眼位);
        写向量(buf, packet.本帧眼位);
    }

    public static 穿越上报包 decode(FriendlyByteBuf buf) {
        UUID id = buf.readUUID();
        Vec3 上 = 读向量(buf);
        Vec3 本 = 读向量(buf);
        return new 穿越上报包(id, 上, 本);
    }

    private static void 写向量(FriendlyByteBuf buf, Vec3 v) {
        buf.writeDouble(v.x);
        buf.writeDouble(v.y);
        buf.writeDouble(v.z);
    }

    private static Vec3 读向量(FriendlyByteBuf buf) {
        return new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
    }

    /**
     * 交给管理器校验并落实。
     *
     * <p>本方法自己<b>不做任何判断</b>：校验规则属于结界系统的语义
     * （谁能进、进到哪、算不算合理），全部收在
     * {@code 结界管理器#落实客户端穿越} 一处。网络层只负责把消息带到。</p>
     */
    public static void handle(穿越上报包 packet, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer 玩家)) {
            return;
        }
        结界管理器.落实客户端穿越(
                玩家, packet.结界ID, packet.上一帧眼位, packet.本帧眼位);
    }
}
