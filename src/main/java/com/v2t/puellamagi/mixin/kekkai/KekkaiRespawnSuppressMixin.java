package com.v2t.puellamagi.mixin.kekkai;

import com.v2t.puellamagi.kekkai.system.无缝切换标记;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 在无缝切换期间拦掉原版那<b>两个</b>包——「不看见加载地形」与「不顿一下」的最后一道闸。
 *
 * <h2>为什么非拦不可</h2>
 * 服务端搬玩家用的是 {@code ServerPlayer#teleportTo(ServerLevel, ...)}
 * （理由见 {@code 无缝传送服务#搬运玩家}：那套流程已经把实体追踪、区块票据、
 * 玩家列表等六七处状态处理对了，重写一遍风险大得多）。
 *
 * <p>但它会顺带发一个 {@link ClientboundRespawnPacket}。客户端收到它就会
 * <b>丢弃并重建 ClientLevel</b>，然后弹出"正在加载地形"——我们前面做的
 * 世界池、区块预推、指针切换全部白费，因为世界被整个换掉了。</p>
 *
 * <p>所以这里的取舍是：<b>借用原版的搬运流程，精确拦掉它的副作用</b>。
 * 相比"自己实现一套跨维度搬运"，要维护的表面积小得多。</p>
 *
 * <h2>第二个包：{@link ClientboundPlayerPositionPacket} —— 「进门顿一下」的成因</h2>
 * {@code teleportTo} 内部还会调 {@code connection.teleport(...)}，那一步发出这个包。
 * 它对客户端的作用是<b>无条件 setPos 到包里的坐标</b>，而无缝穿越这条路径上，
 * 客户端<b>已经自己走进去了若干帧</b>，包里那个坐标是穿面那一刻算的落点——比它现在
 * 的位置靠后。于是这一次 setPos 就是把人往回拽零点几格。
 *
 * <p>更麻烦的是它的<b>副作用</b>：原版会把该坐标记进
 * {@code awaitingPositionFromClient}，此后 {@code handleMovePlayer} 在收到客户端的
 * {@code AcceptTeleportation} 之前会<b>直接丢弃玩家的全部移动包</b>（最长 20 tick）。
 * 那段时间里服务端根本不认玩家的位移，客户端预测出去又被抹平——这正是
 * 「不是被拉回、而是像被打断一下」的观感来源。</p>
 *
 * <p>拦掉包只解决前半截；那个字段是 {@code connection.teleport} 直接赋值的，
 * 与包发不发无关，故还须由 {@code 无缝传送服务#搬运玩家} 经
 * {@code KekkaiConnectionAwaitAccessor} 显式清掉。两件事必须都做。</p>
 *
 * <p>拦掉之后位置由谁决定？{@code 立即} 路径上是<b>客户端</b>（它是既成事实，
 * 服务端只负责追上）；{@code 握手} 路径上是我们自己的 {@code 无缝切换包}
 * （它与朝向同包送达、在换指针的同一帧生效）。两条路都有唯一真相，
 * 原版这个包在任一条上都只是第二个说法。</p>
 *
 * <h2>为什么拦在发包处，而不是改 teleportTo</h2>
 * {@code teleportTo} 里发包那行的上下文（局部变量、调用顺序）在每个小版本
 * 都可能变，注入点很脆。而"这条连接要发一个 respawn 包"是个稳定得多的事实，
 * 在 {@code send} 的入口判断既简单又不依赖 teleportTo 的内部结构。
 *
 * <h2>为什么按玩家 UUID 而不是一个全局布尔</h2>
 * 多个玩家可能在同一 tick 各自切换（一次群体卷入）。全局布尔会让 A 的切换
 * 窗口误拦到 B 的<b>真正死亡重生</b>包——那会让 B 死后卡在黑屏，
 * 且极难复现（要两人同时操作）。故 {@code 无缝切换标记} 按 UUID 记。
 *
 * <h2>为什么不怕漏拦真正的重生 / 正常的传送修正</h2>
 * 标记的生命周期极短：{@code 无缝传送服务} 用 try/finally 把它严格夹在
 * {@code teleportTo} 调用两侧。窗口内除了这两个包不会有别的 respawn 或位置同步。
 */
@Mixin(ServerCommonPacketListenerImpl.class)
public class KekkaiRespawnSuppressMixin {

    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketSendListener;)V",
            at = @At("HEAD"),
            cancellable = true)
    private void puellamagi$抑制无缝切换的原版包(Packet<?> 包, PacketSendListener 回调, CallbackInfo ci) {
        // respawn 包 → 客户端会重建 ClientLevel 并弹加载屏
        // 位置包   → 客户端会被 setPos 拽回旧落点，且服务端开始丢弃移动包
        // 两者都由 teleportTo 内部发出，都必须在无缝切换期间拦掉（理由见类注释）。
        boolean 该拦 = 包 instanceof ClientboundRespawnPacket
                || 包 instanceof ClientboundPlayerPositionPacket;
        if (!该拦) {
            return;
        }
        if ((Object) this instanceof ServerGamePacketListenerImpl 游戏连接
                && 无缝切换标记.是否切换中(游戏连接.player.getUUID())) {
            // 取消发送：客户端将完全不知道"维度变了"，也不会被回写位置。
            // 它只会收到我们自己的无缝切换包（握手路径），或什么都不收（立即路径），
            // 于是走换指针那条零重建路径。
            ci.cancel();
        }
    }
}
