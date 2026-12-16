package com.v2t.puellamagi.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 时间删除客户端处理器
 *
 * <p><b>职责（已收窄）</b>：只管<b>时删专属</b>的客户端状态——方块忽略列表
 * （时删期间 A 不看到自己触发的命运方块变化）。</p>
 *
 * <p><b>"本体交还"动作已迁出</b>：原先这里做的"恢复光标/同步朝向/重置方块破坏/清按键"
 * 是"本体从回放虚拟控制交还给真实玩家"的通用动作，与时删非强绑定，已统一收归
 * {@link com.v2t.puellamagi.system.replay.client.客户端复刻管理器#交还本体控制()}
 * （唯一触发时机：脱离回放那一刻，每条路只调一次）。本类不再重复这些，避免"交还散落多处"。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class 时间删除客户端处理器 {

    private 时间删除客户端处理器() {}

    // ==================== 方块忽略列表 ====================

    /**
     * 被忽略的方块位置集合
     *
     * 时删期间，服务端帧方块修正执行A的操作后，
     * 通过S2C包通知A的客户端将这些方块位置加入此列表。
     * 当MC原版方块更新包到达时，Mixin检查此列表：
     * - 在列表中 → 不执行方块变化（A看到方块还在原来的状态）
     * - 不在列表中 → 正常执行
     *
     * 时删结束时通过清空通知包清空此列表。
     */
    private static final Set<BlockPos> 忽略方块集合 = new HashSet<>();

    /**
     * 添加方块位置到忽略列表
     * 由时删方块忽略包的IGNORE操作调用
     *
     * @param positions 需要忽略的方块位置列表
     */
    public static void 添加忽略方块(List<BlockPos> positions) {
        for (BlockPos pos : positions) {
            忽略方块集合.add(pos.immutable());
        }
    }

    /**
     * 清空忽略列表
     * 由时删方块忽略包的CLEAR操作调用（时删结束时）
     */
    public static void 清空忽略方块() {
        忽略方块集合.clear();
    }

    /**
     * 检查是否有任何忽略方块（快速短路判断）
     *
     * @return true = 忽略列表非空
     */
    public static boolean 有忽略方块() {
        return !忽略方块集合.isEmpty();
    }

    /**
     * 检查指定位置是否在忽略列表中
     *
     * @param pos 方块位置
     * @return true = 该位置的方块变化应被A忽略
     */
    public static boolean 是否忽略方块(BlockPos pos) {
        return 忽略方块集合.contains(pos);
    }

    /**
     * 检查区段方块更新包中是否包含需要忽略的方块
     *
     * 遍历包中的所有方块更新，检查位置是否在忽略列表中
     *
     * @param packet 区段方块更新包
     * @return true = 包中至少有一个方块需要忽略
     */
    public static boolean 区段包含忽略方块(ClientboundSectionBlocksUpdatePacket packet) {
        // 用boolean数组作为闭包捕获
        boolean[] 结果 = {false};
        packet.runUpdates((pos, state) -> {
            if (忽略方块集合.contains(pos)) {
                结果[0] = true;
            }
        });
        return 结果[0];
    }

    /**
     * 过滤区段方块更新包：跳过忽略列表中的方块，其余正常应用
     *
     * 当区段包中混合了忽略和非忽略方块时：
     * - cancel原包（Mixin已做）
     * - 手动遍历，只应用不在忽略列表中的方块变化
     *
     * @param packet 被cancel的区段方块更新包
     */
    public static void 过滤并应用区段方块更新(ClientboundSectionBlocksUpdatePacket packet) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;

        packet.runUpdates((pos, state) -> {
            // 在忽略列表中 → 跳过（A看不到这个变化）
            if (忽略方块集合.contains(pos)) return;

            // 不在忽略列表中 → 正常应用
            level.setBlock(pos, state, 19);
        });
    }

    // ==================== 进入时删处理 ====================

    /**
     * 进入时间删除时的<b>时删专属</b>客户端处理。
     *
     * <p>"本体交还"（光标/朝向/方块破坏/清键）已由 {@code 客户端复刻管理器.交还本体控制()}
     * 在进入时删时统一调用，不在此重复。本方法仅保留时删专属处理的接入点
     * （当前方块忽略列表由 S2C 忽略包按需填充，进入时无需预处理，故方法体为空，留作扩展点）。</p>
     */
    public static void 处理进入时删() {
        // 时删专属进入处理（预留）。本体交还见 客户端复刻管理器.交还本体控制()。
    }
}
