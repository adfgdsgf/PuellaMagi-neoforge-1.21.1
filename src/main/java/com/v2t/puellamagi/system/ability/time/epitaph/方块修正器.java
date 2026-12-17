package com.v2t.puellamagi.system.ability.time.epitaph;

import com.v2t.puellamagi.core.network.packets.s2c.时删方块忽略包;
import com.v2t.puellamagi.foundation.world.实体工具;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockDestructionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.Nullable;
import java.util.*;

/**
 * 方块修正器 — 复刻期间方块/方块实体的确定性还原
 *
 * 职责（地基重浇 R2 后）：
 * - 确定性还原（原"正向修正"）：每帧按方块账本（合并录制数据.方块变化列表）在服务端
 *   把方块设为该帧应有的状态。R2 起这是方块的**唯一权威**——输入回放改方块已被
 *   EpitaphReplayBlockGuardMixin 在 setBlockState 入口拦掉，不再有第二只手，故无需
 *   "反向修正"回退多余变化（4变5/3 病灶已从根上消除）。
 * - 方块实体修正：容器NBT保底 + 玩家背包扣/加（R4 将纳入世界状态层）。
 * - 破坏进度纹理清理。
 *
 * 内部态：
 * - 正在执行帧修正：本类自己 setBlock 时置位，供 EpitaphReplayBlockGuardMixin 放行
 *   （确定性还原自己的写入不能被拦），同款"自循环避免"手法。
 *
 * 与复刻引擎的关系：
 * - 复刻引擎是编排层，tick 流程中调用本类；本类接收会话作参数，不持有会话注册表。
 *
 * <h3>逐帧取数一律走分桶索引（性能约束，不是优化选项）</h3>
 * <p>本类的每帧方法<b>不得</b>再遍历"全场变化列表"再用帧号过滤。那种写法的单帧成本
 * 与"整场已积累的变化总数"成正比，录制越久、破坏越多，每帧就越慢——表现为回放中后段
 * 帧率持续下滑（越玩越卡）。改为向 {@code 合并录制数据.获取本帧xxx(帧号)} 要"本帧那一桶"，
 * 单帧成本只与本帧实际变化数有关，与录制总量无关。</p>
 */
// ════════════════════════════════════════════════════════════════════
// [越界·待重浇] 残留越界（地基重浇·设计文档第13章）
// ────────────────────────────────────────────────────────────────────
// R2 已切断"输入回放改方块"来源，删除了反向修正/回放追踪，确定性还原成为方块唯一权威。
// 剩余待清理：
//   · 正向修正里的"时删段"（命运方块进世界+忽略包+标记撤销） → R5 改命运覆盖表后删除
//   · 方块实体修正 / 调整背包                                → R4 纳入世界状态层（容器随实体帧还原）
// 自检：勿在本类再加"检测不对→纠正"逻辑——方块已是确定性还原，不会偏。
// ════════════════════════════════════════════════════════════════════
public final class 方块修正器 {

    private static final Logger LOGGER = LoggerFactory.getLogger("PuellaMagi/BlockReconciler");

    private 方块修正器() {}

    // ==================== 方块实体修正 ====================

    /**
     * 每帧方块实体修正
     *
     * 容器内容和帧方块保底同样的模式：
     * → 这一帧方块实体应该变→ 看实际变了没
     * → 没变 → 强制设NBT + 扣/加背包
     * → 已变 → 不管
     *
     * <p>取数走分桶索引（只拿本帧那一桶），不再扫全场列表——见类注释的性能约束。</p>
     */
    public static void 执行方块实体修正(复刻引擎.复刻会话 session, ServerLevel level, int frameIndex) {
        for (方块实体变化帧 change : session.录制.获取本帧方块实体变化(frameIndex)) {
            BlockPos pos = change.获取位置();
            net.minecraft.world.level.block.entity.BlockEntity be = level.getBlockEntity(pos);
            if (be == null) continue;

            CompoundTag expected = change.获取新NBT();
            CompoundTag actual = be.saveWithoutMetadata(level.registryAccess());

            if (actual.equals(expected)) continue;

            // 时间删除期间且来源是使用者 → 记录旧NBT用于结算恢复
            // 但仍然执行修正（B的录制世界需要）

            调整玩家背包(session, level, change.获取旧NBT(), expected);

            be.loadWithComponents(expected, level.registryAccess());
            be.setChanged();
        }
    }

    /**
     * 对比两个容器NBT的Items列表差异 → 从玩家背包扣/加
     */
    private static void 调整玩家背包(复刻引擎.复刻会话 session, ServerLevel level, CompoundTag oldNbt, CompoundTag newNbt) {
        // 提取物品列表
        List<net.minecraft.world.item.ItemStack> oldItems = 从NBT提取物品(level, oldNbt);
        List<net.minecraft.world.item.ItemStack> newItems = 从NBT提取物品(level, newNbt);

        // 计算差异：新增的从背包扣，减少的往背包加
        Map<String, Integer> oldCounts = 统计物品数量(oldItems);
        Map<String, Integer> newCounts = 统计物品数量(newItems);

        // 找第一个被锁定的玩家来操作背包
        ServerPlayer target = null;
        for (UUID lockedUUID : session.被锁定玩家) {
            Entity entity = 实体工具.按UUID查找实体(level, lockedUUID);
            if (entity instanceof ServerPlayer sp) {
                target = sp;
                break;
            }
        }
        if (target == null) return;

        // 容器里多了的→ 从背包扣
        for (Map.Entry<String, Integer> entry : newCounts.entrySet()) {
            String key = entry.getKey();
            int newCount = entry.getValue();
            int oldCount = oldCounts.getOrDefault(key, 0);
            int diff = newCount - oldCount;

            if (diff > 0) {
                // 容器多了→ 背包扣
                for (int i = 0; i < diff; i++) {
                    for (net.minecraft.world.item.ItemStack newItem : newItems) {
                        if (物品键(newItem).equals(key)) {
                            int slot = target.getInventory().findSlotMatchingItem(newItem);
                            if (slot >= 0) {
                                target.getInventory().removeItem(slot, 1);
                            }
                            break;
                        }
                    }
                }
            }
        }

        // 容器里少了的 → 背包加
        for (Map.Entry<String, Integer> entry : oldCounts.entrySet()) {
            String key = entry.getKey();
            int oldCount = entry.getValue();
            int newCount = newCounts.getOrDefault(key, 0);
            int diff = oldCount - newCount;

            if (diff > 0) {
                for (net.minecraft.world.item.ItemStack oldItem : oldItems) {
                    if (物品键(oldItem).equals(key)) {
                        net.minecraft.world.item.ItemStack toAdd = oldItem.copy();
                        toAdd.setCount(diff);
                        target.getInventory().add(toAdd);
                        break;
                    }
                }
            }
        }
    }

    private static List<net.minecraft.world.item.ItemStack> 从NBT提取物品(ServerLevel level, CompoundTag nbt) {
        List<net.minecraft.world.item.ItemStack> items = new ArrayList<>();
        if (nbt.contains("Items", 9)) {
            net.minecraft.nbt.ListTag list = nbt.getList("Items", 10);
            for (int i = 0; i < list.size(); i++) {
                items.add(net.minecraft.world.item.ItemStack.parseOptional(level.registryAccess(), list.getCompound(i)));
            }
        }
        return items;
    }

    private static Map<String, Integer> 统计物品数量(List<net.minecraft.world.item.ItemStack> items) {
        Map<String, Integer> counts = new HashMap<>();
        for (net.minecraft.world.item.ItemStack item : items) {
            if (item.isEmpty()) continue;
            String key = 物品键(item);
            counts.merge(key, item.getCount(), Integer::sum);
        }
        return counts;
    }

    private static String 物品键(net.minecraft.world.item.ItemStack item) {
        String id = net.minecraft.core.registries.BuiltInRegistries.ITEM
                .getKey(item.getItem()).toString();
        return id + item.getComponentsPatch();
    }

    // ==================== 确定性还原（方块唯一权威） ====================

    /**
     * 每帧方块确定性还原（§15 世界状态轨：方块唯一权威）
     *
     * G2 起：改世界的 C2S 包已在客户端发包出口（EpitaphReplayC2SGateMixin）拦掉，
     * 服务端不会因回放输入改方块。本方法按账本把本帧方块直接硬置到服务端世界，
     * 是方块的唯一权威——无第二只手，故无需"帧修正标志"给任何拦截放行（Guard 已删）。
     */
    public static void 执行正向修正(复刻引擎.复刻会话 session, ServerLevel level, int frameIndex) {
        帧方块确定性还原内部(session, level, frameIndex);
    }

    private static void 帧方块确定性还原内部(复刻引擎.复刻会话 session, ServerLevel level, int frameIndex) {
        // 按账本还原本帧方块。R5 双视图·方块层：按"触发者是否时删玩家"分两条权威路径——
        //   · 时删玩家操作的方块 → 命运线专属，绝不写世界本体（本体=真实线，A 已跳出命运没做这事）；
        //     只记入 命运方块覆盖表，由 时删命运方块对比发包() 每帧发假包给命运线观察者。
        //     ⇒ 本体从不被命运方块碰过 → 无副作用残留（草变泥土等）、无需结算撤销。
        //   · 其余方块（A 时删前的、非时删玩家的）→ 真实线权威，照旧确定性硬置进本体。
        //
        // 取数走分桶索引（只拿本帧那一桶），不再扫全场列表——见类注释的性能约束。
        for (方块变化帧 change : session.录制.获取本帧方块变化(frameIndex)) {
            BlockPos pos = change.获取位置();
            BlockState expected = change.获取新状态();

            // 触发者是否时删中玩家
            UUID 触发者 = change.获取触发者UUID();
            boolean 时删玩家操作 = session.有时删中玩家()
                    && 触发者 != null
                    && session.时删中玩家.contains(触发者);

            if (时删玩家操作) {
                // 命运线专属：只记命运态，不碰世界本体。后覆盖前=该位置命运线最新态。
                session.命运方块覆盖表.put(pos.immutable(), expected);
                continue;
            }

            // 真实线权威：确定性硬置。已是目标态则跳过。
            BlockState actual = level.getBlockState(pos);
            if (actual.equals(expected)) continue;
            // 不含邻居更新：账本已把每一格显式写成录制态，不需要 vanilla 推导邻居；
            // 若让它推导，两格方块会自毁、附着物会弹落、流体会蔓延，这些后果都不在账本里 → 世界持续发散。
            // 不掉落/不扣背包/不广播破坏：掉落物由实体还原放回、裂纹客户端预测自产、物品消耗归世界状态还原。
            com.v2t.puellamagi.foundation.world.方块硬置工具.硬置(level, pos, expected);
        }

        // R5：命运线观察者按覆盖表对比发假包（真实线观察者不发、看本体）。
        if (session.有时删中玩家() && !session.命运方块覆盖表.isEmpty()) {
            时删命运方块对比发包(session, level);
        }
    }

    /**
     * R5 双视图·方块层核心：把"命运线该呈现的方块"用假包发给命运线观察者，真实线观察者不发。
     *
     * <p><b>无方向、无类型、无因果</b>（这正是杜绝"草/生物/mod"补丁循环的关键）：只问每个覆盖位置
     * "命运态(覆盖表) vs 本体态(真实线) 是否一致"，不一致就给命运线观察者发假包盖成命运态。
     * 不区分"多挖/多放"、不判断方块类型、不追谁触发——任何分歧自动覆盖。</p>
     *
     * <p>观察者分流走 {@link 复刻引擎#观察者视图判定}（唯一收口）：时删中玩家=真实线(看本体本体)，
     * 其余=命运线(收假包)。真实线观察者一个假包都不发，零成本。</p>
     */
    /**
     * 收集「命运态 ≠ 本体态」的分歧位置及其命运态（唯一分歧判定处）
     *
     * <p><b>为什么要公开</b>：这份分歧集合有两个消费方，必须同源以免两边算出不同结果：
     * <ul>
     *   <li>命运线观察者 → {@link #时删命运方块对比发包} 发假包，把他们看到的盖成命运态；</li>
     *   <li>真实线观察者 → {@code 命运虚影发送器} 发虚影包，把同一份分歧画成半透明虚影
     *       （他们的世界本体保持真实态不变，虚影只是画上去的）。</li>
     * </ul>
     * 同一个「命运与现实的分歧」，对两条世界线只是呈现方式不同，判定必须只有一处。</p>
     *
     * <p><b>无方向、无类型、无因果</b>：只问一致与否，不区分多挖/多放、不判断方块类型、不追谁触发。</p>
     *
     * @return 位置 → 命运态；无分歧时返回空表（调用方据此短路）
     */
    public static Map<BlockPos, BlockState> 收集命运分歧(复刻引擎.复刻会话 session, ServerLevel level) {
        Map<BlockPos, BlockState> 分歧表 = new java.util.LinkedHashMap<>();
        for (Map.Entry<BlockPos, BlockState> e : session.命运方块覆盖表.entrySet()) {
            BlockState 命运态 = e.getValue();
            BlockState 本体态 = level.getBlockState(e.getKey());
            if (!本体态.equals(命运态)) {
                分歧表.put(e.getKey(), 命运态);
            }
        }
        return 分歧表;
    }

    private static void 时删命运方块对比发包(复刻引擎.复刻会话 session, ServerLevel level) {
        // 分歧判定收口到 收集命运分歧（与真实线虚影同源，避免两边各算一份）
        Map<BlockPos, BlockState> 分歧表 = 收集命运分歧(session, level);
        if (分歧表.isEmpty()) return;

        List<BlockPos> 分歧位置 = new ArrayList<>(分歧表.keySet());
        List<BlockState> 命运态列表 = new ArrayList<>(分歧表.values());

        // 只发给命运线观察者（时删玩家=真实线，跳过）
        for (ServerPlayer 观察者 : level.players()) {
            if (复刻引擎.观察者视图判定(观察者.getUUID(), session) == 世界线视图.真实线) {
                continue;
            }
            for (int i = 0; i < 分歧位置.size(); i++) {
                观察者.connection.send(new net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket(
                        分歧位置.get(i), 命运态列表.get(i)));
            }
        }
    }

    // ==================== 辅助 ====================

    /**
     * 清除方块变化位置的破坏进度纹理
     * 回放/时删结束后，客户端可能残留挖方块的裂纹贴图
     * 遍历所有方块变化记录中的位置，发送进度=-1的破坏进度包 → 客户端清除该位置的裂纹
     *
     * <p>这里<b>该</b>用全量列表：结束期只跑一次，且语义就是"整场涉及过的每个位置"。
     * 与逐帧推进的性能约束不冲突（约束只针对每帧都跑的路径）。</p>
     */
    public static void 清除方块破坏进度纹理(复刻引擎.复刻会话 session) {
        ServerLevel level = session.维度;
        Set<BlockPos> 已处理位置 = new HashSet<>();

        for (方块变化帧 change : session.录制.获取方块变化列表()) {
            BlockPos pos = change.获取位置();
            if (!已处理位置.add(pos)) continue;

            // 发送进度=-1 → 客户端清除该位置的破坏裂纹
            int breakerId = -pos.hashCode();
            ClientboundBlockDestructionPacket 清除包 =
                    new ClientboundBlockDestructionPacket(breakerId, pos, -1);

            for (ServerPlayer player : level.players()) {
                player.connection.send(清除包);
            }
        }
    }

    /**
     * 回放结束·强制重发方块真实状态给客户端（§15 世界状态轨·结果对齐）
     *
     * 根因：回放期客户端预测放/挖了方块（预测显示），但 C2S 被闸门拦、服务端未改；
     *      回放结束服务端方块是账本权威态，客户端却可能停在预测残留态
     *      （服务端已破坏=air、客户端仍显示方块，需手动更新才消失）。
     * 治法：遍历账本所有涉及位置，把服务端"当前真实方块状态"用 BlockUpdate 包重发给客户端，
     *      强制客户端显示与服务端对齐。无论中间发生什么，结束时一律以服务端真值为准。
     *      遍历去重，与 清除方块破坏进度纹理 同模式（账本位置驱动，不挑方块类型）。
     *
     * <p>同上：结束期一次性收尾，用全量列表是语义正确的。</p>
     */
    public static void 强制重发方块真实状态(复刻引擎.复刻会话 session) {
        ServerLevel level = session.维度;
        Set<BlockPos> 已处理位置 = new HashSet<>();

        for (方块变化帧 change : session.录制.获取方块变化列表()) {
            BlockPos pos = change.获取位置();
            if (!已处理位置.add(pos)) continue;

            // 取服务端当前真实状态（账本已在 tickEnd 硬置到位），重发给客户端对齐
            net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket 更新包 =
                    new net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket(
                            pos, level.getBlockState(pos));

            for (ServerPlayer player : level.players()) {
                player.connection.send(更新包);
            }
        }
    }
}
