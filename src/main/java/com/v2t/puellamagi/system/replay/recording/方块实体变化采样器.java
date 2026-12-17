package com.v2t.puellamagi.system.replay.recording;

import com.v2t.puellamagi.system.ability.time.epitaph.方块实体变化帧;
import com.v2t.puellamagi.foundation.world.实体工具;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * 方块实体变化采样器 —— 录制期「箱子/熔炉/告示牌等内容变了」的采样与归档
 *
 * <h3>治的是什么病</h3>
 * <p>原做法是<b>每 tick 把录制范围内所有方块实体逐个完整序列化</b>再与上次比对。
 * 范围里有多少个方块实体，每 tick 就付多少份序列化成本，而且录制全程持续付费——
 * 与「有没有东西真的变了」完全无关。</p>
 *
 * <p>同一个 mod 里，方块变化走的是<b>另一套</b>：在 {@code setBlockState} 入口被动接住，
 * 变了才记一笔。两类数据本是同一件事（世界状态变化采样），却一个按需、一个轮询，
 * 是范式没统一，不是性能没调优。</p>
 *
 * <h3>治法：与方块变化统一到「变化入口采样」</h3>
 * <p>{@code BlockEntity.setChanged()} 是方块实体内容改动的通知出口——凡是规矩地改内容，
 * 都会经过它。Mixin 在那里只做一件事：<b>把位置记为待查</b>（不序列化、不比对，近乎零成本）。
 * 每 tick 结算时只处理这批待查位置，没有变动的 tick 什么都不做。</p>
 *
 * <p>成本从「范围内方块实体总数 × 每 tick」变成「本 tick 实际被改动的个数」。</p>
 *
 * <h3>为什么仍然需要序列化比对（而不是直接信任 setChanged）</h3>
 * <p>{@code setChanged} 只说明「有人动过我」，不保证内容真的不同（很多逻辑会无条件调它）。
 * 录制账本要的是<b>真实差异</b>，故待查位置仍需与基线比对一次；区别在于比对的是
 * 「被点过名的少数」而非「范围内的全部」。</p>
 *
 * <h3>为什么必须有基线，以及基线在何时拍</h3>
 * <p>差异需要一个「变化前」的参照。{@code setChanged} 是在内容<b>已经改完</b>之后才通知，
 * 此刻现场读到的就是新值——若没有事先存好的旧值，第一次变化将无从比较而被漏记。
 * 故录制开始时把范围内方块实体各拍一份基线（{@link #拍摄基线}），此后每次记档顺带更新基线。</p>
 *
 * <h3>已知边界（有意接受）</h3>
 * <p>若某 mod 绕过 {@code setChanged} 直接篡改方块实体内容，本采样器不会被通知到，
 * 该次变化不会入账。原轮询做法能兜住这种不规范行为，代价是全程付费。
 * 这是「覆盖不规范实现」与「录制不再持续付费」之间的取舍，选后者；
 * 回放结束时的结果还原（结束世界快照）仍会把这类漏记的最终状态纠正回来。</p>
 *
 * <h3>状态为什么挂在本类而不是录制会话上</h3>
 * <p>待查集合与基线拍摄标记都是<b>采样过程</b>的中间态，只有本类关心，
 * 挂进录制会话等于把实现细节暴露给所有读会话的代码。用弱引用表以会话为键，
 * 会话被回收时这些中间态自动消失，无需在各个结束/取消路径上逐个记得清理。</p>
 */
public final class 方块实体变化采样器 {

    /**
     * 会话 → 本 tick 待查位置
     *
     * <p>弱引用：会话生命周期结束即自动脱落，不需要在停止/取消/异常终止各路径手动清理
     * （少一处「忘了清就泄漏」的隐患）。</p>
     */
    private static final Map<录制管理器.录制会话, Set<BlockPos>> 待查表 =
            Collections.synchronizedMap(new WeakHashMap<>());

    /** 已拍过基线的会话（同为弱引用，理由同上） */
    private static final Set<录制管理器.录制会话> 已拍基线 =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    private 方块实体变化采样器() {}

    // ==================== 基线 ====================

    /**
     * 拍摄基线：把录制范围内方块实体的当前内容记为「录制起点态」
     *
     * <p>只在录制开始时跑一次。这是全程唯一一次全范围遍历，
     * 也是「变化入口采样」能成立的前提（见类注释的基线说明）。</p>
     *
     * @param session 刚建立的录制会话
     * @param level   会话所在维度
     */
    public static void 拍摄基线(录制管理器.录制会话 session, ServerLevel level) {
        if (session == null || level == null) {
            return;
        }

        double range = 录制管理器.获取录制范围();
        Vec3 center = session.录制中心;

        遍历范围内方块实体(level, center, range, (pos, be) ->
                session.方块实体NBT缓存.put(pos.immutable(), be.saveWithoutMetadata(be.getLevel().registryAccess())));

        已拍基线.add(session);
    }

    // ==================== 采样入口 ====================

    /**
     * 标记某位置的方块实体「可能变了」（由 Mixin 在 {@code setChanged} 处调用）
     *
     * <p>只登记位置，不做任何序列化或比对——本方法会被非常频繁地调用，
     * 必须廉价到可以忽略，真正的判定推迟到本 tick 结算时。</p>
     *
     * <p>一 tick 内同一位置被点名多次只算一次（集合去重），
     * 因为结算读的是该 tick 末的最终内容，中间过程不影响结果。</p>
     *
     * @param level 方块实体所在维度
     * @param pos   方块实体位置
     */
    public static void 标记变化(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) {
            return;
        }

        double range = 录制管理器.获取录制范围();

        for (UUID 使用者 : 录制管理器.获取所有活跃使用者()) {
            录制管理器.录制会话 session = 录制管理器.获取会话(使用者);
            if (session == null) continue;
            if (session.维度 != level) continue;
            if (!已拍基线.contains(session)) continue;
            if (!在范围内(pos, session.录制中心, range)) continue;

            待查表.computeIfAbsent(session, k -> new LinkedHashSet<>()).add(pos.immutable());
        }
    }

    // ==================== 结算 ====================

    /**
     * 结算本 tick 的待查位置，把真实差异写入账本
     *
     * <p>没有待查位置时立即返回——这正是相对轮询省下来的部分：
     * 一个没人动箱子的 tick，本方法几乎不做事。</p>
     *
     * @param session   录制会话
     * @param level     会话所在维度
     * @param tickIndex 本帧的帧号（账本按帧号回放）
     * @param center    录制范围中心
     * @param range     录制范围半径
     */
    public static void 结算(录制管理器.录制会话 session, ServerLevel level,
                            int tickIndex, Vec3 center, double range) {
        if (session == null || level == null) {
            return;
        }

        Set<BlockPos> 待查 = 待查表.remove(session);
        if (待查 == null || 待查.isEmpty()) {
            return;
        }

        for (BlockPos pos : 待查) {
            // 范围用调用方传入的这一帧的值，与账本其余部分同一判据
            if (!在范围内(pos, center, range)) continue;

            BlockEntity be = level.getBlockEntity(pos);
            if (be == null) continue;

            CompoundTag 现态 = be.saveWithoutMetadata(be.getLevel().registryAccess());
            CompoundTag 基线 = session.方块实体NBT缓存.get(pos);

            if (基线 == null) {
                // 录制开始后新出现的方块实体：此刻记下它的初始态作为基线。
                // 不记差异——它的「出现」属于方块变化账本管的事，不是内容变化。
                session.方块实体NBT缓存.put(pos.immutable(), 现态.copy());
                continue;
            }

            // setChanged 只表示「被动过」，内容未必真的不同，故仍需比对（见类注释）
            if (现态.equals(基线)) continue;

            UUID 触发者 = 查找容器操作者(session, level, pos);
            session.方块实体变化列表.add(new 方块实体变化帧(
                    pos.immutable(), 基线.copy(), 现态.copy(), tickIndex, 触发者));

            // 基线前移：下一次差异以本次结果为参照
            session.方块实体NBT缓存.put(pos.immutable(), 现态.copy());
        }
    }

    // ==================== 内部 ====================

    /**
     * 找出正在操作该方块实体容器的被录制玩家
     *
     * <p>判据是「谁打开的界面里有属于这个方块实体的槽位」——不认方块类型、不认物品，
     * 故任何容器（含 mod 容器）都适用。找不到返回 null（自然变化，如熔炉自己烧完一格）。</p>
     *
     * @return 触发者UUID；无人操作时 null
     */
    @Nullable
    private static UUID 查找容器操作者(录制管理器.录制会话 session, ServerLevel level, BlockPos pos) {
        for (UUID playerUUID : session.被录制实体) {
            Entity entity = 实体工具.按UUID查找实体(level, playerUUID);
            if (!(entity instanceof ServerPlayer sp)) continue;

            // 没开容器（停在自己背包界面）→ 不可能是他
            if (sp.containerMenu == sp.inventoryMenu) continue;

            for (net.minecraft.world.inventory.Slot slot : sp.containerMenu.slots) {
                if (slot.container instanceof BlockEntity slotBE
                        && slotBE.getBlockPos().equals(pos)) {
                    return playerUUID;
                }
            }
        }
        return null;
    }

    /**
     * 遍历范围内已加载的方块实体
     *
     * <p>抽出来是因为「按录制范围找方块实体」这件事将来还会有别的用途；
     * 目前只有拍基线一处调用，但把区块边界换算这类易错细节收在一处比散着写安全。</p>
     */
    private static void 遍历范围内方块实体(ServerLevel level, Vec3 center, double range,
                                            方块实体访问 访问) {
        int minChunkX = (int) Math.floor(center.x - range) >> 4;
        int maxChunkX = (int) Math.floor(center.x + range) >> 4;
        int minChunkZ = (int) Math.floor(center.z - range) >> 4;
        int maxChunkZ = (int) Math.floor(center.z + range) >> 4;

        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                // 不强制加载区块：没加载的区块里也不会有变化发生
                if (!level.hasChunk(cx, cz)) continue;

                var chunk = level.getChunk(cx, cz);
                for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
                    BlockPos pos = entry.getKey();
                    if (!在范围内(pos, center, range)) continue;
                    访问.访问(pos, entry.getValue());
                }
            }
        }
    }

    /** 球形范围判定（与账本其余部分同一判据：到录制中心的直线距离） */
    private static boolean 在范围内(BlockPos pos, Vec3 center, double range) {
        double dx = pos.getX() - center.x;
        double dy = pos.getY() - center.y;
        double dz = pos.getZ() - center.z;
        return dx * dx + dy * dy + dz * dz <= range * range;
    }

    /** 遍历回调（避免为一次遍历先建一个中间集合） */
    @FunctionalInterface
    private interface 方块实体访问 {
        void 访问(BlockPos pos, BlockEntity be);
    }
}
