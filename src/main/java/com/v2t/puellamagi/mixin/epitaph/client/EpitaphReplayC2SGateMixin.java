package com.v2t.puellamagi.mixin.epitaph.client;

import com.v2t.puellamagi.client.prediction.预测握手修复器;
import com.v2t.puellamagi.system.replay.client.客户端复刻管理器;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

/**
 * C2S 闸门（设计文档 §15 · 最终动画方案的世界侧）
 *
 * 职责：回放期本地玩家，放过客户端预测（动画的唯一来源），只在发包出口拦掉
 *       "会改世界"的 C2S 请求 → 世界不被回放输入改，世界改由世界状态轨硬置。
 *
 * 范式（§15.3）：
 *   动画归预测、世界归帧驱动，从"客户端发包"这唯一闸门切开。
 *   预测照跑 → 挥手/拉弓/裂纹等动画自然产生（含任意 mod 动画，因为是游戏自己演的）；
 *   改世界包被拦 → 服务端世界不被输入污染。
 *
 * 清单驱动（非散列 if，符合【逻辑驱动】）：
 *   "会改世界且有动画"的包是 vanilla **封闭有限集合**，集中声明在 {@link #改世界包类型}。
 *   判断逻辑只有一处（包类型 ∈ 集合 ? 拦 : 放）。新增/调整只改集合，不动判断逻辑。
 *   这是数据驱动的状态判断，非硬编码——集合对具体包一视同仁、按类型归类，不为单一包写特判。
 *
 * 范围（§15 G2，用户确认）：只拦"有动画的世界交互"——
 *   放方块/对方块右键、对空使用物品(拉弓/吃/喝/扔)、攻击或交互实体、挖方块起止、丢物。
 *   **不拦** 纯挥手包(ServerboundSwingPacket，本就是表现)、容器点击(纯数据无动画，归世界状态轨)、
 *   手持槽位切换(有观众但走选中槽位机制，不经这些包)。
 *
 * ServerboundPlayerActionPacket 的 Action 级细分（避免误伤表现链）：
 *   该包一包多用。挖方块起止/丢物 = 改世界，拦；
 *   RELEASE_USE_ITEM(松手结束使用) = 表现链收尾，**放行**（否则拉弓松手的收弓动画断）。
 */
@Mixin(ClientCommonPacketListenerImpl.class)
public class EpitaphReplayC2SGateMixin {

    /**
     * "会改世界且有动画"的 C2S 包类型封闭清单（§15 G2）。
     * 集合即数据：判断只问"包类型是否在此集合"，新增动作只改此集合。
     */
    private static final Set<Class<?>> 改世界包类型 = Set.of(
            ServerboundUseItemOnPacket.class,   // 对方块右键：放方块/开容器外的右键交互/用锄等
            ServerboundUseItemPacket.class,     // 对空使用：拉弓/吃/喝/扔药水等
            ServerboundInteractPacket.class     // 攻击实体 / 交互实体（喂养/上船等）
            // ServerboundPlayerActionPacket 不在此集合 —— 它一包多用，需 Action 级细分（见下）
    );

    @Inject(method = "send", at = @At("HEAD"), cancellable = true)
    private void puellamagi$gateC2SDuringReplay(Packet<?> packet, CallbackInfo ci) {
        // 仅回放期本地玩家：非回放期一律放行，零影响
        if (!客户端复刻管理器.本地玩家是否输入回放中()) return;

        // 清单驱动：包类型 ∈ 改世界集合 → 拦
        if (改世界包类型.contains(packet.getClass())) {
            puellamagi$拦下(packet, ci);
            return;
        }

        // PlayerActionPacket 一包多用，按 Action 细分：改世界的拦、表现链收尾的放行
        if (packet instanceof ServerboundPlayerActionPacket actionPacket) {
            if (puellamagi$是改世界动作(actionPacket.getAction())) {
                puellamagi$拦下(packet, ci);
            }
        }
    }

    /**
     * 拦下一个包（唯一拦截出口）
     *
     * <p>拦包不只是"不发出去"——若该包带方块预测序号，服务端就永远不会回确认，
     * 客户端那条预测会永久悬空、把该位置后续所有权威更新<b>吞掉</b>
     * （{@code ClientLevel.setServerVerifiedBlockState} 见悬空账目就只记账不写世界）。
     * 症状即"客户端预测出的错方块一直挂着、服务端硬置的正确态写不进去"。</p>
     *
     * <p>故拦包必须同时登记序号，由 {@link 预测握手修复器} 在预测期结束后补上本地确认。
     * 两处 cancel 都走本方法，保证"拦了必登记"不会漏（漏一处就复发）。</p>
     */
    private static void puellamagi$拦下(Packet<?> packet, CallbackInfo ci) {
        预测握手修复器.登记被拦包(packet);
        ci.cancel();
    }

    /**
     * 判断 PlayerAction 是否"改世界"（需拦），区别于"表现链收尾"（放行）。
     *
     * 改世界：START/STOP/ABORT_DESTROY_BLOCK(挖方块起止)、DROP_ITEM/DROP_ALL_ITEMS(丢物)。
     * 放行：RELEASE_USE_ITEM(松手结束使用，表现链收尾，放行让收弓/停吃动画自然结束)、
     *       SWAP_ITEM_WITH_OFFHAND(换手，物品栏操作非世界改动，且有手持表现)。
     */
    private static boolean puellamagi$是改世界动作(ServerboundPlayerActionPacket.Action action) {
        return switch (action) {
            case START_DESTROY_BLOCK, STOP_DESTROY_BLOCK, ABORT_DESTROY_BLOCK,
                 DROP_ITEM, DROP_ALL_ITEMS -> true;
            case RELEASE_USE_ITEM, SWAP_ITEM_WITH_OFFHAND -> false;
        };
    }
}
