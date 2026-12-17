package com.v2t.puellamagi.system.replay.recording;

import com.v2t.puellamagi.mixin.access.ServerPlayerGameModeAccessor;
import com.v2t.puellamagi.system.ability.time.epitaph.*;
import com.v2t.puellamagi.system.replay.frame.实体帧数据;
import com.v2t.puellamagi.system.replay.input.录制初始状态;
import com.v2t.puellamagi.system.replay.input.玩家输入帧;
import com.v2t.puellamagi.system.replay.snapshot.世界快照;
import com.v2t.puellamagi.system.replay.snapshot.方块快照;
import com.v2t.puellamagi.system.replay.snapshot.玩家快照;
import com.v2t.puellamagi.foundation.world.实体工具;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.Nullable;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 录制管理器
 *
 * 职责：
 * - 管理预知能力的录制流程（开始/停止/采集）
 * - 存储录制数据（实体帧 + 玩家输入帧 + 方块变化）
 * - 管理世界快照（回滚用）
 * - 管理NBT变化检测（每tick比较，只在变化时存储NBT）
 *
 * 纯输入回放架构：
 * - 不录制任何C2S包
 * - 玩家操作由客户端输入注入驱动，MC自己处理
 * - 结束快照保证最终结果正确
 *
 * 世界状态采样的统一范式（两类数据同源）：
 * - 方块变化：由 {@code EpitaphRecordBlockChangeMixin} 在 {@code setBlockState} 处接住 → {@link #捕获方块变化}
 * - 方块实体内容变化：由 {@code EpitaphRecordBlockEntityChangeMixin} 在 {@code setChanged} 处接住
 *   → {@link 方块实体变化采样器}，本类只负责"录制开始拍基线"与"每帧结算"两处接线
 * 两者都是<b>在变化发生处被动接住</b>，不做全区域轮询——录制期不为"没变的东西"付费。
 */
public final class 录制管理器 {

    private static final Logger LOGGER = LoggerFactory.getLogger("PuellaMagi/EpitaphRecorder");

    /** 默认录制范围（方块） */
    private static final double 录制范围 = 128.0;

    public static double 获取录制范围() {
        return 录制范围;
    }

    public static boolean 玩家是否在录制中(UUID playerUUID) {
        for (录制会话 session : 活跃会话.values()) {
            if (session.被录制实体.contains(playerUUID)) {
                return true;
            }
        }
        return false;
    }

    // ==================== 录制会话 ====================

    /**
     * 单个使用者的录制会话
     */
    public static class 录制会话 {
        /** 通用帧数据（实体位置/朝向/动画+ 状态NBT） */
        public final 录制数据 帧数据;

        /** 玩家输入帧（20Hz移动方向） */
        public final Map<UUID, List<玩家输入帧>> 玩家输入表;

        /** 方块变化记录 */
        public final List<方块变化帧> 方块变化列表;

        /** 录制起点世界快照（回滚用） */
        public final 世界快照 起点快照;

        /** 录制范围中心*/
        public final Vec3 录制中心;

        /** 所在维度 */
        public final ServerLevel 维度;

        /** 被录制的实体UUID集合 */
        public final Set<UUID> 被录制实体;

        /** 每个实体上一次存储的状态NBT（用于变化检测） */
        public final Map<UUID, CompoundTag> 上次状态NBT缓存;

        /**
         * 玩家鼠标增量数据（高密度朝向采样）
         *
         * <p>按 tick 分组：外层 List 按本地 tick（帧）索引，内层 {@code List<float[]>} 是
         * 该 tick 内所有渲染帧的视角样本，每个 {@code float[]={yaw角度增量, pitch角度增量}}。</p>
         * <p>客户端每 tick 上报一次"本 tick 的渲染帧样本组"，到达顺序即 tick 顺序。</p>
         */
        public final Map<UUID, List<List<float[]>>> 鼠标样本表 = new HashMap<>();

        /** 玩家最新输入缓冲区（覆盖式） */
        public final Map<UUID, 玩家输入帧> 最新输入缓冲 = new HashMap<>();

        /** 被录制玩家的快照（录制开始时拍的） */
        public final Map<UUID, 玩家快照> 玩家快照表;

        /** 录制结束时的玩家快照（结果驱动恢复用） */
        public Map<UUID, 玩家快照> 结束快照表;

        /**
         * 录制结束时的世界快照（§15 世界状态轨·结果还原）
         * 与"起点快照"对称：起点快照用于回放开始时回滚到录制起点，
         * 本快照用于回放结束时把范围内实体/方块实体还原成"录制结束的真实结果"。
         * 全量采集（不挑类型），故掉落物/箭矢/生物等一切实体变化都按结果还原。
         */
        public 世界快照 结束世界快照;

        /** 录制开始时的初始状态 */
        public 录制初始状态 初始状态 = null;

        /** 方块实体变化记录 */
        public final List<方块实体变化帧> 方块实体变化列表 = new ArrayList<>();

        /**
         * 方块实体NBT基线（差异比对的"变化前"参照）
         *
         * <p>录制开始由 {@link 方块实体变化采样器#拍摄基线} 填满，此后每记一笔变化就前移一次。
         * 因为通知（{@code setChanged}）发生在内容已改完之后，没有事先存好的旧值就无从比较。</p>
         */
        public final Map<BlockPos, CompoundTag> 方块实体NBT缓存 = new HashMap<>();

        public final Map<UUID, List<String>> 玩家初始按键 = new HashMap<>();

        /** 影响标记表（时间删除用） */
        public final 影响标记表 标记表 = new 影响标记表();

        /** 影响记录（时间删除用） */
        public final 影响记录 影响 = new 影响记录();

        public 录制会话(录制数据 data, 世界快照 snapshot, Vec3 center,ServerLevel level, Set<UUID> entities) {
            this.帧数据 = data;
            this.玩家输入表 = new HashMap<>();
            this.方块变化列表 = new ArrayList<>();
            this.起点快照 = snapshot;
            this.录制中心 = center;
            this.维度 = level;
            this.被录制实体 = entities;
            this.上次状态NBT缓存 = new HashMap<>();
            this.玩家快照表 = new HashMap<>();
        }
    }

    /** 活跃的录制会话：使用者UUID → 会话 */
    private static final Map<UUID, 录制会话> 活跃会话 = new ConcurrentHashMap<>();

    /**
     * 当前方块操作者（地基重浇 R1）
     *
     * 由 EpitaphRecordOperatorMixin 在玩家"破坏方块/使用物品"期间写入，
     * 供 EpitaphRecordBlockChangeMixin 在 setBlockState 拦截时读取触发者。
     * ThreadLocal：服务端方块操作都在主线程，避免多会话/多线程串扰。
     * 操作结束即清空 → 自然方块变化（随机tick等）读到 null，触发者天然为 null。
     */
    private static final ThreadLocal<UUID> 当前方块操作者 = new ThreadLocal<>();

    private 录制管理器() {}

    // ==================== 方块操作者关联（R1） ====================

    /** 是否存在任何活跃录制会话（Mixin 性能保护：无录制时立即返回） */
    public static boolean 有活跃录制() {
        return !活跃会话.isEmpty();
    }

    /** 设置当前方块操作者（玩家破坏/使用物品开始时由 Mixin 调用） */
    public static void 设置当前操作者(UUID playerUUID) {
        当前方块操作者.set(playerUUID);
    }

    /**
     * 获取当前方块操作者（R2 回放拦截用）
     *
     * EpitaphReplayBlockGuardMixin 据此判断这次 setBlockState 是否被锁定玩家造成。
     * 玩家操作期间有值，自然变化/无操作时为 null。
     */
    @Nullable
    public static UUID 获取当前操作者() {
        return 当前方块操作者.get();
    }

    /** 清除当前方块操作者（玩家操作结束时由 Mixin 调用） */
    public static void 清除当前操作者() {
        当前方块操作者.remove();
    }

    // ==================== 录制控制 ====================

    /**
     * 开始录制
     */
    public static boolean 开始录制(ServerPlayer user, int maxFrames) {
        UUID userUUID = user.getUUID();

        if (活跃会话.containsKey(userUUID)) {
            LOGGER.warn("玩家 {} 已有活跃录制会话", user.getName().getString());
            return false;
        }

        ServerLevel level = user.serverLevel();
        Vec3 center = user.position();
        long gameTime = level.getGameTime();

        // 确定录制范围内的实体
        Set<UUID> entities = 收集范围内实体UUID(level, center);

        // 拍摄世界快照
        世界快照 snapshot = new 世界快照(gameTime);
        snapshot.采集范围内实体(level, center, 录制范围);
        snapshot.采集范围内方块实体(level, center, 录制范围);

        // 确保正在被挖的方块被快照记录
        for (UUID entityUUID : entities) {
            Entity entity = 实体工具.按UUID查找实体(level, entityUUID);
            if (entity instanceof ServerPlayer sp) {
                ServerPlayerGameModeAccessor gameMode =
                        (ServerPlayerGameModeAccessor) sp.gameMode;

                if (gameMode.puellamagi$isDestroyingBlock()) {
                    BlockPos pos = gameMode.puellamagi$getDestroyPos();
                    if (pos != null && !snapshot.包含方块(pos)) {
                        BlockState state = level.getBlockState(pos);
                        if (!state.isAir()) {
                            snapshot.添加方块(new 方块快照(pos, state, null));
                        }
                    }
                }
            }
        }

        // 创建录制数据
        录制数据 data = new 录制数据(gameTime, maxFrames);

        // 创建会话
        录制会话 session = new 录制会话(data, snapshot, center, level, entities);

        // 方块实体内容基线：全程唯一一次全范围遍历，之后改由变化入口按需采样
        // （没有基线，第一次内容变化就无从比较 → 会被漏记。详见 方块实体变化采样器）
        方块实体变化采样器.拍摄基线(session, level);

        // 初始化每个玩家的输入帧列表
        for (UUID entityUUID : entities) {
            Entity entity = 实体工具.按UUID查找实体(level, entityUUID);
            if (entity instanceof ServerPlayer) {
                session.玩家输入表.put(entityUUID, new ArrayList<>());
            }
        }

        // 给每个范围内的玩家拍快照
        for (UUID entityUUID : entities) {
            Entity entity = 实体工具.按UUID查找实体(level, entityUUID);
            if (entity instanceof ServerPlayer sp) {
                session.玩家快照表.put(entityUUID, 玩家快照.从玩家采集(sp));
            }
        }

        // 采集录制开始时的初始状态
        session.初始状态 = 录制初始状态.从玩家采集(user);

        活跃会话.put(userUUID, session);

        // 加入录制组（多人录制自动合并的关键对接点）
        录制组管理器.加入或创建录制组(userUUID, session, gameTime, level);

        // 通知被录制的玩家客户端开始录制
        // 区分录制者和被录制者：录制者收到"开始录制_录制者"，其他人收到"开始录制_被录制"
        // 客户端用这个标记判断是否应该触发过渡保护
        for (UUID entityUUID : entities) {
            Entity entity = 实体工具.按UUID查找实体(level, entityUUID);
            if (entity instanceof ServerPlayer sp) {
                boolean 是录制者 = entityUUID.equals(userUUID);
                网络工具.发送给玩家(sp,
                        是录制者
                                ? com.v2t.puellamagi.core.network.packets.s2c.录制状态通知包.开始录制_录制者()
                                : com.v2t.puellamagi.core.network.packets.s2c.录制状态通知包.开始录制_被录制());
            }
        }

        LOGGER.info("玩家 {} 开始录制（范围内{} 个实体，最大{} 帧）",
                user.getName().getString(), entities.size(), maxFrames);
        return true;
    }

    /**
     * 采集一帧（每tick调用）
     */
    public static boolean 采集帧(UUID userUUID) {
        录制会话 session = 活跃会话.get(userUUID);
        if (session == null) return false;

        ServerLevel level = session.维度;

        Map<UUID, 实体帧数据> frameData = new HashMap<>();
        AABB box = AABB.ofSize(session.录制中心, 录制范围 * 2, 录制范围 * 2, 录制范围 * 2);

        for (Entity entity : level.getEntities((Entity) null, box, e ->
                e instanceof LivingEntity
                        || e instanceof net.minecraft.world.entity.projectile.Projectile
                        || e instanceof net.minecraft.world.entity.item.ItemEntity)) {

            UUID entityUUID = entity.getUUID();
            session.被录制实体.add(entityUUID);

            // 精简后：直接使用实体帧数据的静态工厂方法
            // 每帧都采集完整NBT，不再差分
            if (entity instanceof LivingEntity living) {
                frameData.put(entityUUID, 实体帧数据.从实体采集(living));
            } else {
                frameData.put(entityUUID, 实体帧数据.从普通实体采集(entity));
            }

            // 更新NBT缓存（帧实体NBT校验的查找期望NBT方法仍使用此缓存作为fallback）
            CompoundTag currentNBT = 实体帧数据.采集状态NBT(entity);
            session.上次状态NBT缓存.put(entityUUID, currentNBT);
        }

        boolean added = session.帧数据.添加帧(frameData);
        if (added) {
            预知状态管理.玩家预知状态 state = 预知状态管理.获取状态(userUUID);
            if (state != null) {
                state.增加录制帧();
            }

            for (Map.Entry<UUID, 玩家输入帧> entry : session.最新输入缓冲.entrySet()) {
                session.玩家输入表.computeIfAbsent(entry.getKey(), k -> new ArrayList<>())
                        .add(entry.getValue());
            }
        }

        // 方块实体内容变化：只结算"本 tick 被点名过的位置"，没人动容器的 tick 几乎零成本。
        // 采样入口在 EpitaphRecordBlockEntityChangeMixin（setChanged），判定全在采样器里。
        if (added) {
            方块实体变化采样器.结算(session, level,
                    session.帧数据.获取总帧数() - 1, session.录制中心, 录制范围);
        }

        return added;
    }

    // ==================== 方块变化 ====================

    @Nullable
    private static CompoundTag 获取方块实体NBT(ServerLevel level, BlockPos pos, BlockState oldState) {
        if (!oldState.hasBlockEntity()) {
            return null;
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (be != null) {
            return be.saveWithoutMetadata(be.getLevel().registryAccess());
        }
        return null;
    }

    /**
     * 捕获方块变化（地基重浇 R1 · 真值采样入口）
     *
     * 由 EpitaphRecordBlockChangeMixin 在 LevelChunk.setBlockState 拦截时调用，
     * 捕获录制期间区域内的"任何"方块变化——玩家操作、随机tick（草变泥土）、
     * 活塞、水流、红石连锁等全部覆盖。
     *
     * 触发者从 ThreadLocal 读取：玩家操作期间 EpitaphRecordOperatorMixin 已写入，
     * 自然变化期间为 null（本就该如此），用于时删结算判定方块归属。
     *
     * 真正的记录工作复用 记录方块变化() 内核，本方法只负责"取触发者"这一层。
     */
    public static void 捕获方块变化(ServerLevel level, BlockPos pos, BlockState oldState, BlockState newState) {
        记录方块变化(level, pos, oldState, newState, 当前方块操作者.get());
    }

    /**
     * 记录方块变化（内核）
     *
     * 把一次方块变化写入所有匹配的录制会话（维度+范围命中）。
     * 调用来源：捕获方块变化()（R1 真值采样入口）。
     *
     * @param triggerUUID 触发者UUID，null表示非玩家触发（自然变化等）
     */
    public static void 记录方块变化(ServerLevel level, BlockPos pos,BlockState oldState, BlockState newState,
                                    @Nullable UUID triggerUUID) {
        for (Map.Entry<UUID, 录制会话> entry : 活跃会话.entrySet()) {
            录制会话 session = entry.getValue();

            if (session.维度 != level) continue;
            if (pos.distSqr(BlockPos.containing(session.录制中心)) > 录制范围 * 录制范围) {
                continue;
            }

            int tickIndex = session.帧数据.获取总帧数();
            session.方块变化列表.add(new 方块变化帧(pos, oldState, newState, tickIndex, triggerUUID));

            if (!session.起点快照.包含方块(pos)) {
                session.起点快照.添加方块(new 方块快照(pos, oldState,
                        获取方块实体NBT(level, pos, oldState)));
            }
        }
    }

    // ==================== 停止/取消录制 ====================

    /**
     * 停止录制
     *
     * @return 录制会话（用于复刻），null表示不存在
     */
    @Nullable
    public static 录制会话 停止录制(UUID userUUID) {
        录制会话 session = 活跃会话.remove(userUUID);

        if (session != null) {
            // 通知客户端停止录制
            for (UUID entityUUID : session.被录制实体) {
                Entity entity = 实体工具.按UUID查找实体(session.维度, entityUUID);
                if (entity instanceof ServerPlayer sp) {
                    网络工具.发送给玩家(sp,
                            com.v2t.puellamagi.core.network.packets.s2c.录制状态通知包.停止录制());
                }
            }

            // 拍录制结束时的玩家快照（结果驱动恢复用）
            session.结束快照表 = new HashMap<>();
            for (UUID entityUUID : session.被录制实体) {
                Entity entity = 实体工具.按UUID查找实体(session.维度, entityUUID);
                if (entity instanceof ServerPlayer sp) {
                    session.结束快照表.put(entityUUID, 玩家快照.从玩家采集(sp));
                }
            }

            // 拍录制结束时的世界快照（§15 世界状态轨·结果还原，与起点快照对称）
            // 全量采集范围内实体+方块实体，回放结束时按此还原"录制结束的真实结果"
            session.结束世界快照 = new 世界快照(session.维度.getGameTime());
            session.结束世界快照.采集范围内实体(session.维度, session.录制中心, 录制范围);
            session.结束世界快照.采集范围内方块实体(session.维度, session.录制中心, 录制范围);

            // 通知录制组管理器该录制段结束
            录制组管理器.标记录制段结束(userUUID, session.维度.getGameTime());

            LOGGER.info("玩家 {} 停止录制（共{} 帧，{} 个方块变化）",
                    userUUID, session.帧数据.获取总帧数(),
                    session.方块变化列表.size());
        }
        return session;
    }

    /**
     * 取消录制（不保留数据）
     */
    public static void 取消录制(UUID userUUID) {
        录制会话 removed = 活跃会话.remove(userUUID);
        if (removed != null) {
            for (UUID entityUUID : removed.被录制实体) {
                Entity entity = 实体工具.按UUID查找实体(removed.维度, entityUUID);
                if (entity instanceof ServerPlayer sp) {
                    网络工具.发送给玩家(sp,
                            com.v2t.puellamagi.core.network.packets.s2c.录制状态通知包.停止录制());
                }
            }

            // 通知录制组管理器取消
            录制组管理器.取消录制段(userUUID);
        }
    }

    // ==================== 客户端输入接收 ====================

    /**
     * 接收客户端上报的输入帧（覆盖式缓冲）
     */
    public static void 接收客户端输入(UUID playerUUID, 玩家输入帧 input) {
        for (录制会话 session : 活跃会话.values()) {
            if (session.被录制实体.contains(playerUUID)) {
                session.最新输入缓冲.put(playerUUID, input);
                return;
            }
        }
    }

    // ==================== 客户端鼠标接收 ====================

    /**
     * 接收客户端上报的鼠标增量样本（高密度朝向采样）
     *
     * <p>每 tick 调用一次：{@code 本tick样本组} 是该 tick 内所有渲染帧的视角增量。
     * 按到达顺序 add 进外层 List，外层索引即为该玩家的本地 tick 号。</p>
     *
     * @param playerUUID  被录制玩家
     * @param 本tick样本组 该 tick 内所有渲染帧的样本（可空，空 tick 也要占位以保持帧对齐）
     */
    public static void 接收客户端鼠标样本(UUID playerUUID, List<float[]> 本tick样本组) {
        for (录制会话 session : 活跃会话.values()) {
            if (session.被录制实体.contains(playerUUID)) {
                session.鼠标样本表.computeIfAbsent(playerUUID, k -> new ArrayList<>())
                        .add(本tick样本组 != null ? 本tick样本组 : new ArrayList<>());
                return;
            }
        }
    }

    /**
     * 接收客户端上报的初始按键状态
     *录制开始时每个被录制的玩家上报自己按住的键
     */
    public static void 接收按键状态上报(UUID playerUUID, List<String> heldKeys) {
        for (录制会话 session : 活跃会话.values()) {
            if (session.被录制实体.contains(playerUUID)) {
                session.玩家初始按键.put(playerUUID, new ArrayList<>(heldKeys));
                LOGGER.info("收到玩家 {} 的初始按键上报：{} 个键按住", playerUUID, heldKeys.size());
                return;
            }
        }}

    // ==================== 查询====================

    @Nullable
    public static 录制会话 获取会话(UUID userUUID) {
        return 活跃会话.get(userUUID);
    }

    public static boolean 是否录制中(UUID userUUID) {
        return 活跃会话.containsKey(userUUID);
    }

    public static List<UUID> 获取所有活跃使用者() {
        return new ArrayList<>(活跃会话.keySet());
    }

    // ==================== Builder构建工具（精简后不再需要） ====================
    // 实体帧数据精简后，采集逻辑已移到实体帧数据.从实体采集()和从普通实体采集()
    // 不再需要手动构建30+个字段的Builder

    // ==================== 工具方法 ====================

    private static Set<UUID> 收集范围内实体UUID(ServerLevel level, Vec3 center) {
        Set<UUID> result = new HashSet<>();
        AABB box = AABB.ofSize(center, 录制范围 * 2, 录制范围 * 2, 录制范围 * 2);

        for (Entity entity : level.getEntities((Entity) null, box, e ->
                e instanceof LivingEntity
                        || e instanceof net.minecraft.world.entity.projectile.Projectile
                        || e instanceof net.minecraft.world.entity.item.ItemEntity)) {
            result.add(entity.getUUID());
        }
        return result;
    }


    // ==================== 生命周期 ====================

    public static void 玩家下线(UUID playerUUID) {
        取消录制(playerUUID);
    }

    public static void 清除全部() {
        活跃会话.clear();
    }
}
