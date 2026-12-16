// 文件路径: src/main/java/com/v2t/puellamagi/core/network/packets/c2s/投射物拾取请求包.java

package com.v2t.puellamagi.core.network.packets.c2s;

import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.system.pickup.冻结投射物拾取;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 投射物拾取请求包（C2S）—— 右击取走一发<b>被某种能力冻住</b>的投射物。
 *
 * <h2>本包为什么这么薄</h2>
 * 它原先自己扛着三件事：认识时停、判断箭是否静止、把箭塞进背包。于是每加一种
 * 能冻结投射物的能力（现在的屏障悬停，将来的别的），都要回到这里加一个分支，
 * 而"怎么入包"那段与能力无关的代码也被锁在这里出不去。
 *
 * <p>现在本包只做网络层该做的事：<b>把"哪个实体"从客户端带过来</b>。
 * "凭什么能取"由 {@code 冻结投射物注册表} 汇总各能力的判定，
 * "怎么取"由 {@link 冻结投射物拾取} 一处实现。加新能力不必碰本包。</p>
 *
 * <h2>为什么服务端要重新判定一遍</h2>
 * 客户端的射线检测只是<b>发起意图</b>，它可以被改造过的客户端伪造成任意实体 ID。
 * 距离、资格、pickup 模式全部在服务端重判——这是网络包的固有责任，
 * 与"客户端已经判过了"无关。
 */
public class 投射物拾取请求包 implements CustomPacketPayload {
    public static final Type<投射物拾取请求包> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(常量.MOD_ID, "c2s/projectile_pickup"));

    @Override
    public Type<投射物拾取请求包> type() {
        return TYPE;
    }

    private final int entityId;

    public 投射物拾取请求包(int entityId) {
        this.entityId = entityId;
    }

    public static void encode(投射物拾取请求包 packet, FriendlyByteBuf buf) {
        buf.writeVarInt(packet.entityId);
    }

    public static 投射物拾取请求包 decode(FriendlyByteBuf buf) {
        return new 投射物拾取请求包(buf.readVarInt());
    }

    public static void handle(投射物拾取请求包 packet, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player)) {
            return;
        }
        Entity 目标 = player.level().getEntity(packet.entityId);
        if (目标 == null) {
            return;
        }
        // 判定与执行全部收口在通用拾取里（失败无需回包：客户端不会有任何变化）
        冻结投射物拾取.尝试取走(player, 目标);
    }
}
