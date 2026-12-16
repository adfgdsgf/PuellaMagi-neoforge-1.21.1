package com.v2t.puellamagi.client.prediction;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 预测握手修复器 —— 修复「我们拦掉了带序号的操作包」所破坏的原版协议不变量
 *
 * <h3>被破坏的不变量是什么（源码依据，非推测）</h3>
 * <p>MC 1.19+ 的方块预测是<b>两段式握手</b>：</p>
 * <ol>
 *   <li>客户端 {@code MultiPlayerGameMode.startPrediction} 里 {@code startPredicting()} 自增序号，
 *       随后在预测期本地改方块；本地一改，{@code BlockStatePredictionHandler.retainKnownServerState}
 *       就把「改之前的原状态」按位置记进账本，标上当前序号。</li>
 *   <li>服务端处理完该操作后回一个<b>同序号的确认包</b>，客户端
 *       {@code endPredictionsUpTo(序号)} 才把账本上的状态真正写回世界、并删掉账目。</li>
 * </ol>
 *
 * <p>关键在于：账目未结算期间，<b>服务端发来的权威态会被吞掉</b>——
 * {@code ClientLevel.setServerVerifiedBlockState} 的逻辑是
 * 「{@code updateKnownServerState} 返回 true（说明该位置有悬空账目）→ 只更新账本、<b>不写世界</b>」。</p>
 *
 * <h3>我们破坏了它，症状是什么</h3>
 * <p>回放期 {@code EpitaphReplayC2SGateMixin} 为「世界不被回放输入改」而 cancel 掉操作包。
 * 服务端从未收到 → <b>确认包永不到达</b> → 账目永久悬空 → 该位置的权威更新被<b>无限吞掉</b>。
 * 于是客户端预测出的错状态（例如朝向不对的原木）一直挂着，服务端硬置的正确态明明发过来了却写不进去。</p>
 *
 * <p>「过一会儿或方块更新后就自己好了」也是同一机制：{@code endPredictionsUpTo} 是
 * 「结算到序号N为止」，之后<b>任何</b>一次未被拦的交互被服务端确认，都会连带把这条陈年账目一起结算。</p>
 *
 * <h3>修法（还原不变量，而非对抗原版）</h3>
 * <p>既然是「我们让确认永远不来」，那就<b>由我们自己补上这次确认</b>：
 * 拦包时登记该包的序号，待预测期结束后立刻本地结算。
 * 这不是猜原版行为再加补丁，是把被我们单方面掐断的握手补完整。</p>
 *
 * <h3>为什么必须等「预测期结束后」才补（踩过的坑）</h3>
 * <p>{@code connection.send} 发生在 {@code startPrediction} 的 try-with-resources <b>内部</b>，
 * 此刻 {@code isPredicting} 仍为 true。若在拦包当场补确认，结算时回写方块会<b>再次触发记账</b>
 * （预测期内 set 方块就记账），生成一条「把错误态当成服务端态」的新悬空账目——比不修更糟。</p>
 *
 * <p>故补确认的触发点选在 {@code BlockStatePredictionHandler.close()} 的 TAIL：
 * try 块刚关闭、{@code isPredicting} 已置 false，回写不再记账。
 * 且此时仍在同一 tick、渲染之前 → 错状态存在时长为 0 帧，<b>肉眼不可见</b>。</p>
 *
 * <h3>职责边界</h3>
 * <p>本类是业务逻辑（判断+执行），Mixin 只负责拦截与转发：
 * {@code EpitaphReplayC2SGateMixin} 在 cancel 时调 {@link #登记被拦包}，
 * {@code BlockPredictionHandshakeMixin} 在预测期结束时调 {@link #取出待修复序号}。</p>
 *
 * <p>不为「回放」写特判：任何被拦掉的带序号包都该补确认，这是协议层面的通用要求，
 * 与拦它的理由（回放/时删/未来任何机制）无关。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class 预测握手修复器 {

    /** 表示「没有待修复的序号」 */
    private static final int 无序号 = -1;

    /**
     * 待本地结算的序号。
     *
     * <p>原版一次只开一条预测（try-with-resources 包住），故正常只会有一个值；
     * 仍取较大值保底，因为「结算到N为止」的语义下取大者才不会漏结算。</p>
     */
    private static int 待修复序号 = 无序号;

    private 预测握手修复器() {}

    // ==================== 登记（拦包侧调用） ====================

    /**
     * 登记一个被拦掉的包：若它带预测序号，则该序号需要我们自己补确认。
     *
     * <p>不带序号的包（例如纯挥手）无需处理，直接忽略。</p>
     *
     * @param packet 刚被 cancel 掉的 C2S 包
     */
    public static void 登记被拦包(Packet<?> packet) {
        int 序号 = 从包提取序号(packet);
        if (序号 < 0) {
            return;
        }
        if (序号 > 待修复序号) {
            待修复序号 = 序号;
        }
    }

    /**
     * 从包中取出预测序号。
     *
     * <p>vanilla 中「带预测序号的 C2S 包」是<b>封闭有限集合</b>，集中列在此处一个方法内，
     * 与 {@code EpitaphReplayC2SGateMixin.改世界包类型} 同一范式：类型知识集中一处，
     * 调用方不需要认识具体包类型。</p>
     *
     * @return 序号；该包不带序号时返回 -1
     */
    private static int 从包提取序号(Packet<?> packet) {
        if (packet instanceof ServerboundUseItemOnPacket p) {
            return p.getSequence();
        }
        if (packet instanceof ServerboundUseItemPacket p) {
            return p.getSequence();
        }
        if (packet instanceof ServerboundPlayerActionPacket p) {
            return p.getSequence();
        }
        return 无序号;
    }

    // ==================== 取用（预测期结束侧调用） ====================

    /**
     * 取出并清空待修复序号。
     *
     * <p>取出即清空：一次预测只需补一次确认，避免重复结算。</p>
     *
     * @return 待结算的序号；无待修复时返回 -1
     */
    public static int 取出待修复序号() {
        int 序号 = 待修复序号;
        待修复序号 = 无序号;
        return 序号;
    }

    /**
     * 清空（断开连接/世界卸载时调用，防止跨世界残留一个陈旧序号）
     */
    public static void 清除() {
        待修复序号 = 无序号;
    }
}
