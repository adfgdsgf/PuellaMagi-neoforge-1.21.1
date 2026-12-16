package com.v2t.puellamagi.mixin.kekkai.access;

import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 开一个口子写 {@code ServerGamePacketListenerImpl#awaitingPositionFromClient}
 * —— 「进门顿一下」的最后一环。
 *
 * <h2>那个字段是什么</h2>
 * 原版每次 {@code connection.teleport(...)} 都会做三件事：发一个
 * {@code ClientboundPlayerPositionPacket}、把目标位置记进
 * {@code awaitingPositionFromClient}、并记下当时的 tick。此后
 * {@code handleMovePlayer} 的第一件事就是：
 *
 * <pre>
 * if (this.awaitingPositionFromClient != null) {
 *     if (this.tickCount - this.awaitingTeleportTime &gt; 20) {
 *         this.awaitingTeleportTime = this.tickCount;
 *         this.teleport(awaitingPositionFromClient...);   // 再发一遍
 *     }
 *     return;                                            // ← 本次移动直接丢弃
 * }
 * </pre>
 *
 * <p>也就是说：在客户端回一个 {@code ServerboundAcceptTeleportationPacket}
 * 之前，服务端<b>丢弃玩家的全部移动包</b>，最长 20 tick（1 秒）。这就是
 * 「顿一下」——不是渲染卡，是那一小段时间里服务端根本不认玩家的位移，
 * 客户端预测的位移随后被服务端的权威位置抹平。</p>
 *
 * <h2>为什么必须能手工清掉它</h2>
 * 无缝穿越的前提是<b>客户端的位置就是真相</b>（它已经走进去了，服务端在追赶）。
 * 这条路径下服务端不该发位置包、也不该进入「等客户端确认」状态。
 *
 * <p>只要不调 {@code connection.teleport} 这个字段本来就是 null，但
 * 「本来就是」不等于「一定是」：玩家可能在穿越前刚被别的东西（指令、
 * 坐骑上下、其它模组）传送过，那次的等待状态还挂着。留着它，我们这次
 * 无缝搬运之后的第一批移动包仍会被丢弃，症状与没改一样。</p>
 *
 * <p>沉浸式传送门为同一件事开了同一个口子
 * （{@code IEServerPlayNetworkHandler#cancelTeleportRequest}，在
 * {@code ServerTeleportationManager#teleportPlayer} 里换维度后立刻调用）。
 * 这不是取巧，是这类方案的固有形状：既然绕开了原版的传送流程，
 * 就得把它留下的那个状态位一起负责掉。</p>
 *
 * <h2>为什么是 Accessor 而不是把整段逻辑注入进去</h2>
 * 字段名在版本间稳定，而 {@code handleMovePlayer} 的内部结构不稳定。
 * 只写一个字段的改动面最小，也不会与其它模组的移动处理注入相互干扰。
 */
@Mixin(ServerGamePacketListenerImpl.class)
public interface KekkaiConnectionAwaitAccessor {

    /**
     * 写 {@code awaitingPositionFromClient}。
     *
     * @param 位置 传 {@code null} 即「不再等待客户端确认」
     */
    @Accessor("awaitingPositionFromClient")
    void puellamagi$setAwaitingPositionFromClient(@Nullable Vec3 位置);
}
