package com.v2t.puellamagi.system.ability.time.epitaph;

import com.v2t.puellamagi.core.network.packets.s2c.时删方块忽略包;
import com.v2t.puellamagi.core.network.packets.s2c.背包同步包;
import com.v2t.puellamagi.system.replay.frame.帧驱动器;
import com.v2t.puellamagi.system.replay.input.录制初始状态;
import com.v2t.puellamagi.system.replay.recording.合并录制数据;
import com.v2t.puellamagi.system.replay.recording.录制管理器;
import com.v2t.puellamagi.system.replay.recording.录制组;
import com.v2t.puellamagi.system.replay.recording.录制组管理器;
import com.v2t.puellamagi.foundation.network.存在屏蔽器;
import com.v2t.puellamagi.system.replay.input.输入接管器;
import com.v2t.puellamagi.system.replay.frame.实体帧数据;
import com.v2t.puellamagi.system.replay.snapshot.玩家快照;
import com.v2t.puellamagi.system.replay.snapshot.世界快照;
import com.v2t.puellamagi.foundation.world.实体工具;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.Nullable;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 复刻引擎 — 预知 / 时间删除的核心执行器（业务编排层）。
 *
 * <h2>定位</h2>
 * 本类<b>不是</b>通用回放框架，而是"用 {@code system.replay} 通用框架拼出预知/时删业务"的编排器。
 * 它组合：录制采集（replay.recording）+ 帧回放（replay.frame）+ 快照回滚（replay.snapshot）
 * + 输入控制（replay.input.输入接管器），再叠加预知/时删<b>专属</b>的命运双视图、因果结算、4 阶段状态机。
 *
 * <h2>当前架构 = 帧回放（确定性逐帧驱动）</h2>
 * <ul>
 *   <li><b>怪物 / 投射物 / 掉落物</b>：cancel tick + 每 tick 用帧数据精确设状态（{@code 帧驱动器.驱动实体帧}）。</li>
 *   <li><b>玩家本体</b>：客户端<b>纯帧驱动</b>位置/朝向（{@code 实体帧数据.驱动本体精确}），输入清零、鼠标屏蔽、
 *       物理(travel)挡掉；状态走"路线2 定向同步"（背包/数值/capability，不走 load）；
 *       改世界的 C2S 被 {@code EpitaphReplayC2SGateMixin} 在发包出口拦掉 → 世界不被回放输入污染，
 *       世界状态由"帧驱动 + 快照还原 + 方块确定性还原"硬置。</li>
 *   <li><b>结束</b>：用录制结束快照把范围内实体/方块/玩家状态还原成"录制结束的真实结果"。</li>
 * </ul>
 *
 * <h2>⚠ 输入回放是旧路线（当前未启用）</h2>
 * 早期曾走"输入回放"——服务端不拦 C2S、客户端重放当时键鼠让 MC 自己跑物理/射箭。
 * 该路线已被 {@code 客户端复刻管理器.本体纯帧实验 = true} 关闭，相关代码（玩家输入帧的回放消费、
 * {@code 帧驱动器} 仍下发的输入帧、{@code 预知限制来源} 旧注释提到的"输入回放驱动"）属<b>保留备用</b>，
 * 当前回放流程<b>不走它</b>。看到"输入回放"字样勿误判为现行架构。
 *
 * <h2>流程</h2>
 * 1. 回滚世界到录制起点 → 2. 清除录制期间新增实体 → 3. 每 tick 帧驱动 + 发帧同步包
 * → 4. 时删：释放使用者、其余按命运继续 → 5. 结束：结束快照还原 + 释放锁定。
 */
public final class 复刻引擎 {

    private static final Logger LOGGER = LoggerFactory.getLogger("PuellaMagi/ReplayEngine");

    private static final String 接管来源 = "epitaph";
    private static final String 屏蔽来源 = "epitaph";
    private static final String 淡出屏蔽来源 = "epitaph_fadeout";

    // ==================== 命运位置缓存 ====================
    // 命运位置数据与缓存已抽离为独立类（批次2分层重构）：
    //   - 数据载体：命运位置
    //   - 全局缓存：命运位置缓存
    // 本类通过下方"命运位置查询"区的转发方法对外暴露，调用方签名不变。

    // ==================== 复刻会话 ====================

    /**
     * 复刻会话 — 一个录制组的回放实例
     *
     * 多人预知：一个录制组 = 一个复刻会话
     * 单人预知：退化为录制组中只有一个录制段
     *
     * 被锁定玩家：客户端输入被替换为录制数据，MC自己处理操作
     * 被控制实体：tick被cancel，由帧数据驱动（怪物/投射物等）
     * 时删中玩家：已从被锁定状态脱离，自由活动+因果追踪
     */
    public static class 复刻会话 {
        /** 录制组ID（唯一标识这个复刻会话） */
        public final UUID 组ID;

        /** 合并后的录制数据（替代原来的单个录制会话） */
        public final 合并录制数据 录制;

        /** 维度 */
        public final ServerLevel 维度;

        /** 被锁定玩家集合（输入被回放控制） */
        public final Set<UUID> 被锁定玩家;

        /** 被控制实体集合（帧驱动的怪物等） */
        public final Set<UUID> 被控制实体;

        /** 时删中玩家集合（从被锁定脱离、自由活动的玩家） */
        public final Set<UUID> 时删中玩家 = new HashSet<>();

        /**
         * 命运方块覆盖表（R5 双视图·方块层）：BlockPos → 命运线该呈现的方块状态。
         *
         * <p><b>为什么需要</b>：时删后世界本体=真实线（A 跳出命运、不再改方块），但命运线观察者(B)
         * 应继续看到"A 的残影按录制把方块放/挖了"。旧做法是把命运方块真写进世界本体、事后结算撤销——
         * 漏副作用(草变泥土)、且脱裤子放屁。R5 改为：命运方块<b>绝不写本体</b>，只记入本表，
         * 每帧对比"本表(命运态) vs 世界本体(真实态)"，不一致就<b>只给命运线观察者发假包</b>盖成命运态。</p>
         *
         * <p><b>为什么不会有"草/生物/mod"补丁循环</b>：本表只问"命运态 vs 本体态是否一致"，
         * <b>不追因果、不分类型、不判方向</b>——任何位置只要两线不同就自动覆盖，副作用变化天然纳入。</p>
         *
         * <p>逐帧累积：时删期间每帧把该帧录制的命运方块状态写入（同位置后覆盖前，即命运线最新态）。</p>
         */
        public final Map<BlockPos, net.minecraft.world.level.block.state.BlockState> 命运方块覆盖表 = new HashMap<>();

        /** 所有录制者UUID（录制组中的使用者们） */
        public final Set<UUID> 录制者集合;

        /**
         * 是否有任何玩家在时删中
         * 替代原来的 boolean 时间删除中
         */
        public boolean 有时删中玩家() {
            return !时删中玩家.isEmpty();
        }

        public 复刻会话(UUID groupID, 合并录制数据 mergedData, ServerLevel level) {
            this.组ID = groupID;
            this.录制 = mergedData;
            this.维度 = level;
            this.被锁定玩家 = new HashSet<>();
            this.被控制实体 = new HashSet<>(mergedData.获取被录制实体集合());
            this.录制者集合 = new HashSet<>(mergedData.获取录制者集合());
        }
    }

    /** 活跃的复刻会话：录制组ID → 会话 */
    private static final Map<UUID, 复刻会话> 活跃会话 = new ConcurrentHashMap<>();

    /** 玩家到录制组的反查映射：玩家UUID → 录制组ID（包括录制者和被锁定者） */
    private static final Map<UUID, UUID> 玩家组映射 = new ConcurrentHashMap<>();

    // ==================== 回放查询门面 ====================
    // R2 地基重浇：回放期方块改由"确定性还原（方块唯一权威）"管理，
    // 输入回放改方块已被 EpitaphReplayBlockGuardMixin 切断，
    // 原"记录回放中方块变化 / 清空帧方块追踪"的反向修正追踪机制整体删除。

    /**
     * 查询是否有活跃的复刻会话（供事件监听器 / Guard Mixin 判断）
     */
    public static boolean 有活跃回放() {
        return !活跃会话.isEmpty();
    }

    private 复刻引擎() {}

    // ==================== 核心流程 ====================

    /**
     * 开始复刻（基于合并录制数据）
     *
     * 1. 预更新客户端方块（消除视觉延迟）
     * 2. 回滚世界到录制起点
     * 3. 清除录制期间出现的实体
     * 4. 恢复玩家快照 + 同步背包
     * 5. 标记被锁定玩家 + 从帧驱动中移除玩家（让tick正常跑）
     *
     * @param groupID    录制组ID
     * @param mergedData 合并后的录制数据
     * @return 是否成功
     */
    public static boolean 开始复刻(UUID groupID, 合并录制数据 mergedData) {
        ServerLevel level = mergedData.获取维度();

        // 1. 提前通知客户端方块变化
        帧驱动器.发送方块预更新包(mergedData.获取起点快照(), level);

        // 2. 回滚世界（完整对称回滚：恢复活体 + 复活录制期间死掉的实体）
        int[] result = mergedData.获取起点快照().完整恢复到(level);
        LOGGER.info("世界回滚完成：活体{}, 复活{}, 方块{}", result[0], result[1], result[2]);

        // 3. 清除录制期间出现的实体（防刷物品/刷箭）
        //    与上面的"恢复活体+复活死者"共同构成对称的回滚三件事
        int 清除数量 = 清除录制期间出现的实体(level, mergedData);
        if (清除数量 > 0) {
            LOGGER.info("清除了 {} 个录制期间出现的实体", 清除数量);
        }

        // 4. 恢复玩家快照 + 强制同步背包
        for (Map.Entry<UUID, 玩家快照> entry : mergedData.获取玩家快照表().entrySet()) {
            Entity entity = 实体工具.按UUID查找实体(level, entry.getKey());
            if (entity instanceof ServerPlayer sp) {
                entry.getValue().恢复到(sp);
                网络工具.发送给玩家(sp, 背包同步包.从玩家构建(sp));
            }
        }

        // 5. 创建会话
        复刻会话 session = new 复刻会话(groupID, mergedData, level);

        for (UUID entityUUID : mergedData.获取被录制实体集合()) {
            Entity entity = 实体工具.按UUID查找实体(level, entityUUID);
            if (entity instanceof ServerPlayer sp) {
                sp.connection.teleport(sp.getX(), sp.getY(), sp.getZ(),
                        sp.getYRot(), sp.getXRot());

                session.被控制实体.remove(entityUUID);
                session.被锁定玩家.add(entityUUID);

                // 服务端恢复使用物品状态（每个录制者有自己的初始状态）
                录制初始状态 initState = mergedData.获取初始状态(entityUUID);
                if (initState != null && initState.有进行中的操作()) {
                    initState.恢复到服务端(sp);
                }

                // 通知客户端恢复按键状态（通用，覆盖所有mod）
                List<String> heldKeys = mergedData.获取初始按键(entityUUID);
                boolean leftHeld = initState != null
                        && initState.是否正在破坏方块();
                boolean rightHeld = initState != null
                        && initState.是否正在使用物品();

                if ((heldKeys != null && !heldKeys.isEmpty()) || leftHeld || rightHeld) {
                    网络工具.发送给玩家(sp,
                            com.v2t.puellamagi.core.network.packets.s2c.录制状态通知包.恢复按键(
                                    heldKeys != null ? heldKeys : new ArrayList<>(),
                                    leftHeld,
                                    rightHeld));
                }

                // 注册玩家到录制组映射
                玩家组映射.put(entityUUID, groupID);
            }
        }

        活跃会话.put(groupID, session);
        LOGGER.info("录制组 {} 开始复刻（帧驱动 {} 个实体，输入回放 {} 个玩家）",
                groupID,
                session.被控制实体.size(),
                session.被锁定玩家.size());
        return true;
    }

    /**
     * 兼容旧接口：单个录制会话直接开始复刻
     * 内部包装为合并录制数据
     */
    public static boolean 开始复刻(ServerPlayer user, 录制管理器.录制会话 recording) {
        // 从录制组管理器获取合并数据
        录制组 group = 录制组管理器.获取玩家所在录制组(user.getUUID());
        if (group != null && group.获取合并数据() != null) {
            return 开始复刻(group.获取组ID(), group.获取合并数据());
        }

        // 兜底：如果没有录制组（不应该发生），创建单段合并数据
        LOGGER.warn("玩家 {} 没有录制组，使用兜底单段合并", user.getName().getString());
        return false;
    }

    /**
     * 每tick推进复刻（按录制组ID驱动）
     *
     * 由预知录制事件在ServerTickEvent.START阶段调用
     * 一个录制组 = 一个复刻会话 = 一个tick驱动
     *
     * @param groupID 录制组ID
     * @return 是否仍在复刻中（false = 自然结束）
     */
    public static boolean tick(UUID groupID) {
        复刻会话 session = 活跃会话.get(groupID);
        if (session == null) return false;

        // 取任意一个录制者的状态来获取帧进度
        // 所有录制者共享同一个帧计数（由预知录制事件统一推进）
        预知状态管理.玩家预知状态 state = null;
        for (UUID 录制者 : session.录制者集合) {
            state = 预知状态管理.获取状态(录制者);
            if (state != null) break;
        }
        if (state == null) return false;

        int currentFrame = state.获取当前复刻帧();
        if (currentFrame >= state.获取总复刻帧数()) {
            LOGGER.debug("录制组 {} 复刻自然结束", groupID);
            return false;
        }

        ServerLevel level = session.维度;

        // 只驱动怪物帧（不干预玩家）
        帧驱动器.驱动实体帧(session, level, currentFrame);

        // 注意：帧方块正向修正已移到tickEnd()中执行（Level.tick之后）
        // 这样输入回放产生的方块变化先发生，正向保底再检查有没有漏的
        // 避免正向保底和输入回放同时放方块导致多放

        // 每帧方块实体修正（容器内容保底）
        方块修正器.执行方块实体修正(session, level, currentFrame);

        // 【N2诊断·验证停用】帧实体NBT校验每帧 sp.load 整体覆盖玩家状态，
        // 会把 N2 点火的 swing/useItem 及药水效果一起浇灭（多维度受害，R0已标注待删）。
        // 暂时停用以验证：动画出不出、BUFF正不正常。验证后并入 N3/N4 正式降级。
        // 帧驱动器.帧实体NBT校验(session, level, currentFrame);

        // 发帧同步包给客户端（输入帧 + 怪物帧数据）
        帧驱动器.发送帧同步包给客户端(session, currentFrame);

        // 时删命运虚影下发（只发真实线观察者）。必须在方块修正之后：
        // 虚影方块取的是"命运态 vs 本体态"的分歧，本帧修正跑完两态才都是最终值。
        命运虚影发送器.下发虚影(session, currentFrame);

        // 推进所有录制者的帧计数（多人场景下所有人帧进度同步）
        for (UUID 录制者 : session.录制者集合) {
            预知状态管理.玩家预知状态 录制者状态 = 预知状态管理.获取状态(录制者);
            if (录制者状态 != null) {
                录制者状态.推进复刻帧();
            }
        }
        return true;
    }

    /**
     * 每tick END阶段执行（Level.tick之后，MC已处理完所有C2S包）
     *
     * R2 地基重浇后：方块是确定性还原的唯一权威，输入回放改方块已被
     * EpitaphReplayBlockGuardMixin 拦截，不再有"多余变化"需要回退（反向修正已删）。
     * 这里在 Level.tick 之后按账本把本帧方块还原到位——放在 END 是为了让被锁定玩家
     * 这一帧的动画/交互（表现层）先自然跑完，再由确定性还原确定方块最终态。
     *
     * 时序：START → tick()（帧驱动+发包）→ Level.tick → END → tickEnd()（方块确定性还原）
     */
    public static void tickEnd(UUID groupID) {
        复刻会话 session = 活跃会话.get(groupID);
        if (session == null) return;

        // 取任意录制者的状态获取帧进度
        预知状态管理.玩家预知状态 state = null;
        for (UUID 录制者 : session.录制者集合) {
            state = 预知状态管理.获取状态(录制者);
            if (state != null) break;
        }
        if (state == null) return;

        // 当前帧 = 已推进后的帧 - 1（tick中已推进）
        int lastFrame = state.获取当前复刻帧() - 1;
        if (lastFrame < 0) return;

        // 方块确定性还原：按账本把本帧方块设为应有状态（方块唯一权威）
        方块修正器.执行正向修正(session, session.维度, lastFrame);
    }

    /**
     * 每帧实体NBT校验
     *
     * 通用的状态一致性校验：直接比较实体当前NBT和录制时的NBT
     * 不需要穷举每个字段 — NBT包含实体的所有状态
     *
     * 只校验被锁定玩家（输入回放驱动的玩家可能产生状态偏差）
     * 被控制实体由帧驱动直接设状态，不需要额外校验
     *
     * 工作方式：
     */
    // 帧实体NBT校验 / 查找期望NBT 已抽离至 帧驱动器（批次4分层重构）。

    // 方块修正相关方法（广播破坏效果/放方块扣物品/退还/清理掉落物/清除破坏进度纹理）
    // 已抽离至 方块修正器（批次3分层重构）。

    /**
     * 进入时间删除（Phase 2 → Phase 3）
     *
     * 方案：A真正自由 + sendChanges位置欺骗 + 帧数据驱动命运
     *
     * 服务端：
     * - A从被锁定玩家移除 → A完全自由（正常走路/打开菜单/一切操作）
     * - 不使用存在屏蔽器 → A始终在B的seenBy中 → B客户端上A的实体存在
     * - sendChanges位置欺骗 → B收到的A的位置是命运位置
     * - 帧同步包继续发A的帧数据 → B的客户端用帧数据驱动A的动画
     * - 帧方块修正继续执行（使用者操作直接放方块不扣背包）
     * - 输入接管切换到MOVE_ONLY → A的C2S操作包被拦截（限制系统已禁止攻击等）
     *
     * 客户端（⚠ 当前为帧回放架构，A 本就不走输入回放）：
     * - A 收到时删通知后，被从"被控制实体/被锁定玩家"集合移除 → 客户端 实体是否被控制() 返回 false
     *   → 本体纯帧驱动自动停止 → A 完全自由。（"自由"靠<b>移出集合断开帧驱动</b>实现，非"停输入回放"——
     *   后者是已弃旧路线的说法，勿据此误判时删依赖输入回放。）
     * - A 客户端拦截位置包 → 不被命运位置覆盖真实位置。
     */
    public static boolean 进入时间删除(ServerPlayer user) {
        UUID userUUID = user.getUUID();
        UUID groupID = 玩家组映射.get(userUUID);
        if (groupID == null) return false;
        复刻会话 session = 活跃会话.get(groupID);
        if (session == null) return false;

        // A从被锁定玩家移除 → A获得完全自由
        session.被锁定玩家.remove(userUUID);
        session.被控制实体.remove(userUUID);
        session.时删中玩家.add(userUUID);

        // 不再使用存在屏蔽器
        // 改用sendChanges位置欺骗：A始终在B的seenBy中，但发包时位置被替换为命运位置
        // 这样B客户端上A的实体始终存在，帧数据能正确驱动动画

        // 输入接管切换到MOVE_ONLY模式
        // 移动包正常到达 → A在服务端位置是真实位置
        // 操作包被拦截 → A的攻击/交互不生效（配合限制系统双重保障）
        输入接管器.接管(userUUID, 接管来源, 输入接管器.接管模式.MOVE_ONLY);

        // 通知A的客户端进入时间删除自由状态
        网络工具.发送给玩家(user,
                com.v2t.puellamagi.core.network.packets.s2c.录制状态通知包.时间删除());

        LOGGER.info("玩家 {} 进入时间删除（A自由 + 位置欺骗驱动命运）", user.getName().getString());
        return true;
    }

    /**
     * 跳到结尾（时间删除中按键）
     */
    public static void 跳到结尾(UUID triggerUUID) {
        // 通过玩家组映射找到录制组
        UUID groupID = 玩家组映射.get(triggerUUID);
        if (groupID == null) groupID = triggerUUID;
        // 兼容：如果triggerUUID本身就是groupID
        复刻会话 session = 活跃会话.get(groupID);
        if (session == null) return;

        // 取任意录制者的状态获取帧数
        int lastFrame = -1;
        for (UUID 录制者 : session.录制者集合) {
            预知状态管理.玩家预知状态 state = 预知状态管理.获取状态(录制者);
            if (state != null) {
                lastFrame = state.获取总复刻帧数() - 1;
                break;
            }
        }
        if (lastFrame >= 0) {
            帧驱动器.驱动实体帧(session, session.维度, lastFrame);
            帧驱动器.发送帧同步包给客户端(session, lastFrame);
        }

        LOGGER.info("录制组 {} 复刻跳到结尾（跳到帧 {}）",
                groupID, lastFrame);
        结束复刻(groupID);
    }

    /**
     * 结束复刻（任何原因）
     *
     * 清理顺序：
     * 1. 应用最终帧（确保怪物位置正确）
     * 2. 通知客户端
     * 3. 恢复录制结束快照（结果驱动）
     * 4. 强制同步玩家位置到录制结束时的位置
     * 5. 释放输入锁定
     * 6. 解除使用者隐身/无敌
     */
    /**
     * 防止重入标记：结束复刻过程中的使用者UUID
     * 跳到结尾 → 结束复刻 和 自然结束 → 结束复刻 可能在同一tick内交叉调用
     */
    private static final Set<UUID> 正在结束中 = ConcurrentHashMap.newKeySet();

    /**
     * 结束复刻（按录制组ID）
     * 外部调用统一使用此方法
     */
    public static void 结束复刻(UUID groupID) {
        // 重入保护：防止跳到结尾和自然结束同时触发
        if (!正在结束中.add(groupID)) {
            LOGGER.debug("结束复刻重入保护：录制组 {} 已在结束流程中", groupID);
            return;
        }

        try {
            结束复刻内部(groupID);
        } finally {
            正在结束中.remove(groupID);
        }
    }

    private static void 结束复刻内部(UUID groupID) {
        复刻会话 session = 活跃会话.remove(groupID);
        if (session == null) return;

        // 1. 应用最终帧（取任意录制者的状态获取帧数）
        int lastFrame = -1;
        for (UUID 录制者 : session.录制者集合) {
            预知状态管理.玩家预知状态 state = 预知状态管理.获取状态(录制者);
            if (state != null) {
                lastFrame = state.获取总复刻帧数() - 1;
                break;
            }
        }
        if (lastFrame >= 0) {
            帧驱动器.驱动实体帧(session, session.维度, lastFrame);
        }

        // 1b. 结果还原（§15 世界状态轨）：把范围内实体/方块实体还原成"录制结束的真实结果"。
        //     与回放开始的"起点快照回滚"对称——开始恢复到起点，结束恢复到结果。
        //     完整恢复到：①摆回仍存活实体 ②用NBT复活录制结束时本应存在但已消失的实体
        //                （掉落物/箭矢/生物/容器全量，e->true 采集，不挑类型）。
        //     时删玩家由独立结算处理，其状态不在此还原（职责分离）。
        世界快照 结束世界快照 = session.录制.获取结束世界快照();
        if (结束世界快照 != null) {
            // 排除时删玩家：他们已脱离命运、属真实线，不被"命运结果快照"还原触碰
            // （否则会被 teleportTo 回命运结束位置——架构破口：真实线实体被命运结果覆盖）。
            结束世界快照.完整恢复到(session.维度, session.时删中玩家);
            // 清除"录制结束后才多出来的实体"（不在结束快照里的）——参数化复用起点清理逻辑
            清除快照外的实体(session.维度, session.录制, 结束世界快照);
        }

        // 2. 通知客户端
        帧驱动器.通知客户端复刻结束(session);

        // 清空命运虚影（命运已彻底作废，虚影不该残留在画面上）
        命运虚影发送器.通知清空虚影(session);

        // 时删结束：通知每个时删玩家的客户端清空方块忽略列表
        for (UUID 时删玩家 : session.时删中玩家) {
            Entity entity = 实体工具.按UUID查找实体(session.维度, 时删玩家);
            if (entity instanceof ServerPlayer sp) {
                网络工具.发送给玩家(sp, 时删方块忽略包.清空());
            }
        }

        // 时间删除结算（per-player独立结算）
        for (UUID 时删玩家 : session.时删中玩家) {
            时删结算器.结算(session, 时删玩家);
        }

        // 清除所有方块变化位置的破坏进度纹理
        // 回放/时删结束后，客户端可能残留挖方块的裂纹贴图
        // 发送进度=-1的破坏进度包 → 客户端清除裂纹
        方块修正器.清除方块破坏进度纹理(session);

        // 强制重发方块真实状态给客户端（§15 结果对齐）：
        // 消除"服务端已破坏/已放置、客户端预测残留态未更新"的显示不一致（根因2）。
        方块修正器.强制重发方块真实状态(session);

        // 4. 强制同步位置
        // 时删玩家：同步背包（位置已通过MOVE_ONLY模式正常同步）
        for (UUID 时删玩家 : session.时删中玩家) {
            Entity entity = 实体工具.按UUID查找实体(session.维度, 时删玩家);
            if (entity instanceof ServerPlayer sp) {
                网络工具.发送给玩家(sp, 背包同步包.从玩家构建(sp));
            }
        }

        // 被锁定玩家传送到录制结束时的位置（偏差大于阈值才传送）
        if (lastFrame >= 0) {
            Map<UUID, 实体帧数据> lastFrameData = session.录制.获取帧(lastFrame);
            if (lastFrameData != null) {
                for (UUID lockedUUID : session.被锁定玩家) {
                    实体帧数据 data = lastFrameData.get(lockedUUID);
                    if (data == null) continue;

                    Entity entity = 实体工具.按UUID查找实体(session.维度, lockedUUID);
                    if (entity instanceof ServerPlayer sp) {
                        位置修正(sp, data);
                    }
                }
            }
        }

        // 被锁定玩家·结果恢复（§15 世界状态轨）：用录制结束时的玩家快照把
        // 背包/血量/饥饿/经验/药水效果恢复成"录制结束的真实结果"。
        // 这是治本——回放期玩家操作的世界后果（放方块扣物品/吃金苹果得BUFF）都没真正发生在服务端
        // （C2S 已被闸门拦），服务端状态停在录制起点，必须用结束快照硬置成结果，否则会停在起点值。
        // 玩家快照.恢复到 自带全量客户端同步（背包/经验/血量包），无需再单独发背包同步包。
        // 时删玩家不在此恢复——他们由独立的时删结算处理（职责分离）。
        Map<UUID, 玩家快照> 结束快照表 = session.录制.获取结束快照表();
        for (UUID lockedUUID : session.被锁定玩家) {
            if (session.时删中玩家.contains(lockedUUID)) continue;
            Entity entity = 实体工具.按UUID查找实体(session.维度, lockedUUID);
            if (!(entity instanceof ServerPlayer sp)) continue;

            玩家快照 结束快照 = 结束快照表 != null ? 结束快照表.get(lockedUUID) : null;
            if (结束快照 != null) {
                结束快照.恢复到(sp);  // 含背包/血量/药水/经验全量恢复 + 客户端同步
            } else {
                // 兜底：无结束快照时退回原行为（仅同步当前背包）
                网络工具.发送给玩家(sp, 背包同步包.从玩家构建(sp));
            }
        }

        // 5. 释放输入锁定
        for (UUID lockedUUID : session.被锁定玩家) {
            输入接管器.释放(lockedUUID, 接管来源);
        }
        // 时删中玩家释放MOVE_ONLY接管
        for (UUID 时删玩家 : session.时删中玩家) {
            输入接管器.释放(时删玩家, 接管来源);
        }

        // 6. 清除命运位置缓存
        for (UUID 时删玩家 : session.时删中玩家) {
            命运位置缓存.移除(时删玩家);
        }

        // 7. 时删结束：短暂存在屏蔽让MC的lastSent同步到真实位置
        for (UUID 时删玩家 : session.时删中玩家) {
            存在屏蔽器.屏蔽除外(时删玩家, 淡出屏蔽来源, 时删玩家);
            final UUID finalUUID = 时删玩家;
            session.维度.getServer().tell(new net.minecraft.server.TickTask(
                    session.维度.getServer().getTickCount() + 1,
                    () -> 存在屏蔽器.解除屏蔽(finalUUID, 淡出屏蔽来源)
            ));
        }

        // 8. 清除玩家组映射
        for (UUID playerUUID : session.被锁定玩家) {
            玩家组映射.remove(playerUUID);
        }
        for (UUID playerUUID : session.时删中玩家) {
            玩家组映射.remove(playerUUID);
        }
        for (UUID playerUUID : session.录制者集合) {
            玩家组映射.remove(playerUUID);
        }

        LOGGER.info("录制组 {} 复刻结束", groupID);
    }

    // ==================== 帧驱动逻辑 ====================
    // 驱动实体帧 / 广播动画事件 / 同步玩家状态 / 帧实体NBT校验
    // 网络同步：发送方块预更新包 / 发送帧同步包给客户端 / 通知客户端复刻结束
    // 全部已抽离至 帧驱动器（批次4分层重构）。

    // ==================== 时删结束方法 ===================

    /**
     * 时间删除结算
     *
     * 撤销使用者在时删激活帧之后造成的所有影响
     * 从后往前撤销，避免依赖问题
     *
     * 结算顺序：
     * 1. 回血（撤销伤害）
     * 2. 移除效果
     * 3. 清除方块（标记表）
     * 4. 恢复容器（方块实体变化帧来源=使用者的）
     * 5. 清除掉落物（标记表）
     * 6. 清除玩家背包中标记物品
     * 7. 清除容器内标记物品
     * 8. 复活被杀实体
     * 9. 强制同步
     */
    // 时间删除结算 已抽离至 时删结算器（批次5分层重构）。

    // ==================== 查询接口 ====================

    public static boolean 实体是否被复刻控制(Entity entity) {
        UUID entityUUID = entity.getUUID();
        for (复刻会话 session : 活跃会话.values()) {
            if (session.被控制实体.contains(entityUUID)) {
                return true;
            }
        }
        return false;
    }

    public static List<UUID> 获取维度内活跃使用者(ServerLevel level) {
        List<UUID> result = new ArrayList<>();
        for (Map.Entry<UUID, 复刻会话> entry : 活跃会话.entrySet()) {
            if (entry.getValue().维度 == level) {
                result.add(entry.getKey());
            }
        }
        return result;
    }

    public static List<UUID> 获取所有活跃使用者() {
        return new ArrayList<>(活跃会话.keySet());
    }

    @Nullable
    public static 复刻会话 获取会话(UUID id) {
        // 先按组ID查
        复刻会话 session = 活跃会话.get(id);
        if (session != null) return session;
        // 再按玩家组映射查
        UUID groupID = 玩家组映射.get(id);
        return groupID != null ? 活跃会话.get(groupID) : null;
    }

    public static boolean 玩家是否被锁定(UUID playerUUID) {
        for (复刻会话 session : 活跃会话.values()) {
            if (session.被锁定玩家.contains(playerUUID)) {
                return true;
            }
        }
        return false;
    }

    @Nullable
    public static 实体帧数据 获取当前帧数据(UUID playerUUID) {
        for (复刻会话 session : 活跃会话.values()) {
            if (!session.被控制实体.contains(playerUUID)) continue;

            // 取任意录制者的状态获取帧进度
            for (UUID 录制者 : session.录制者集合) {
                预知状态管理.玩家预知状态 state = 预知状态管理.获取状态(录制者);
                if (state != null) {
                    return session.录制.获取实体帧(state.获取当前复刻帧(), playerUUID);
                }
            }
        }
        return null;
    }

    /**
     * 查找玩家所在的复刻会话
     * 通过玩家组映射反查
     */
    @Nullable
    public static 复刻会话 查找玩家所在会话(UUID playerUUID) {
        UUID groupID = 玩家组映射.get(playerUUID);
        if (groupID == null) return null;
        return 活跃会话.get(groupID);
    }

    /**
     * 是否复刻中（按录制组ID或玩家UUID查询）
     */
    public static boolean 是否复刻中(UUID id) {
        // 先按组ID查
        if (活跃会话.containsKey(id)) return true;
        // 再按玩家组映射查
        UUID groupID = 玩家组映射.get(id);
        return groupID != null && 活跃会话.containsKey(groupID);
    }

    // ==================== 查询方法 ====================

    // ==================== 工具方法 ====================

    private static int 清除录制期间出现的实体(ServerLevel level, 合并录制数据 recording) {
        // 回放开始：清除"不在起点快照里"的实体（录制期间新增的）
        return 清除快照外的实体(level, recording, recording.获取起点快照());
    }

    /**
     * 清除范围内"不在指定快照里"的非玩家实体（参数化，§15 起点/结束共用）
     *
     * 回放开始传起点快照 → 清掉录制期间新增的实体；
     * 回放结束传结束快照 → 清掉录制结束后才多出来的实体（如纯硬置/预测残留产生的）。
     * 按快照成员判定，不挑实体类型——逻辑驱动，不硬编码。
     */
    private static int 清除快照外的实体(ServerLevel level, 合并录制数据 recording, 世界快照 快照) {
        double range = 录制管理器.获取录制范围();
        AABB box = AABB.ofSize(recording.获取录制中心(), range * 2, range * 2, range * 2);
        Set<UUID> 快照实体 = 快照.获取所有实体UUID();

        List<Entity> 待删除 = new ArrayList<>();
        for (Entity entity : level.getEntities().getAll()) {
            if (entity instanceof ServerPlayer) continue;
            if (!box.contains(entity.position())) continue;
            if (快照实体.contains(entity.getUUID())) continue;
            待删除.add(entity);
        }

        for (Entity entity : 待删除) {
            entity.discard();
        }
        return 待删除.size();
    }

    /**
     * 回放结束·运动学交接（位置 + 视角 + 速度）
     *
     * <p><b>职责</b>：把玩家从"回放表演层"无缝交接到"真实物理层"。回放期玩家是被帧驱动的
     * "假运动"（travel 被拦、位置靠 setPos 硬设），结束时必须把<b>位置、视角、速度</b>
     * 三者都交接成"录制最后帧的真实值"，物理才能从这个状态无缝接管。</p>
     *
     * <p><b>位置</b>：偏差小（浮点精度）只同步视角不传送（避免瞬移感）；偏差大（如下落途中结束）
     * 强制传送到录制位置（保底修正）。</p>
     *
     * <p><b>速度（关键·两支统一交接）</b>：诊断铁证——只交接位置不交接速度会出
     * "下落途中结束回放→落到结束点停一下、复位、再重新下落"：teleport/位置同步包会把客户端
     * deltaMovement 清零 → 玩家带着的真实下落速度(如 -1.6481)丢失 → 停顿 + 重力从 0 重新加速。
     * 故末尾<b>无论哪支都</b>把最后帧速度设回并发 {@code ClientboundSetEntityMotionPacket} 同步客户端。
     * 这是"位置交接必须连速度一起交接"的运动学完整性要求，<b>覆盖下落/矿车/载具等一切回放期连续位移</b>。</p>
     *
     * @param sp   目标玩家
     * @param data 录制最后一帧的帧数据
     */
    private static final double 位置修正阈值 = 1.5;

    private static void 位置修正(ServerPlayer sp, 实体帧数据 data) {
        double dx = sp.getX() - data.获取X();
        double dy = sp.getY() - data.获取Y();
        double dz = sp.getZ() - data.获取Z();
        double distSq = dx * dx + dy * dy + dz * dz;

        if (distSq > 位置修正阈值 * 位置修正阈值) {
            // 偏差过大，强制传送修正
            sp.connection.teleport(
                    data.获取X(), data.获取Y(), data.获取Z(),
                    data.获取YRot(), data.获取XRot());
            LOGGER.debug("位置修正：玩家 {} 偏差 {:.2f} 格，已传送修正",
                    sp.getName().getString(), Math.sqrt(distSq));
        } else {
            // 偏差很小，只同步视角（不传送位置）
            sp.setYRot(data.获取YRot());
            sp.setXRot(data.获取XRot());
            sp.yRotO = data.获取YRot();
            sp.xRotO = data.获取XRot();
            sp.setYHeadRot(data.获取YRot());
        }

        // 速度交接（两支统一）：把"录制最后帧的真实速度"设回玩家并强制同步到客户端。
        // 不交接速度的话，上面的 teleport/位置包会把客户端 deltaMovement 清零 → 连续运动(下落/矿车/载具)
        // 在落点停顿+从0重新加速。在 teleport 之后发 Motion 包 → 客户端先处理位置(清速度)、再处理本包(设回速度)，
        // 最终速度正确，物理无缝继续。
        sp.setDeltaMovement(data.获取速度());
        sp.hasImpulse = true;
        sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(sp));
    }


    // ==================== 生命周期 ====================

    public static void 玩家下线(UUID playerUUID) {
        命运位置缓存.移除(playerUUID);
        // 通过玩家组映射找到录制组ID
        UUID groupID = 玩家组映射.get(playerUUID);
        if (groupID != null) {
            结束复刻(groupID);
        }
        玩家组映射.remove(playerUUID);
        输入接管器.玩家下线(playerUUID);
    }

    public static void 清除全部() {
        for (复刻会话 session : 活跃会话.values()) {
            for (UUID lockedUUID : session.被锁定玩家) {
                输入接管器.释放(lockedUUID, 接管来源);
            }
            for (UUID 时删玩家 : session.时删中玩家) {
                输入接管器.释放(时删玩家, 接管来源);
                存在屏蔽器.解除屏蔽(时删玩家, 淡出屏蔽来源);
            }
        }
        活跃会话.clear();
        玩家组映射.clear();
        命运位置缓存.清除全部();
    }

    // ==================== 命运位置查询（供Mixin调用） ====================

    /**
     * 获取时删使用者的命运位置
     *
     * 由 EpitaphReplayServerEntityMixin 在 sendChanges 前调用
     * 返回null表示该实体不需要位置欺骗
     *
     * @param entityUUID 实体UUID
     * @return 命运位置数据，null表示不欺骗
     */
    @Nullable
    public static 命运位置 获取命运位置(UUID entityUUID) {
        return 命运位置缓存.获取(entityUUID);
    }

    /**
     * 检查实体是否正在进行位置欺骗
     *
     * @param entityUUID 实体UUID
     * @return true = 该实体是时删使用者且有命运位置缓存
     */
    public static boolean 是否位置欺骗中(UUID entityUUID) {
        return 命运位置缓存.是否欺骗中(entityUUID);
    }

    /**
     * 检查玩家是否在时删中（已从被锁定状态脱离、自由活动）
     *
     * @param playerUUID 玩家UUID
     * @return true = 该玩家正在时删中自由活动
     */
    public static boolean 玩家是否在时删中(UUID playerUUID) {
        for (复刻会话 session : 活跃会话.values()) {
            if (session.时删中玩家.contains(playerUUID)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 观察者视图判定 — 双视图分发的唯一收口点（见 plans/multi-epitaph-design.md §12.2）
     *
     * 判定某观察者在指定复刻会话中应该看到哪条世界线：
     * - 时删中玩家 → 真实线（服务端世界本体，零成本）
     * - 其余观察者 → 命运线（需发假包覆盖回命运内容）
     *
     * 所有 S2C 内容（位置/方块/动作）的分发统一调用此方法，禁止各层自行散判。
     *
     * @param 观察者UUID 观察者玩家UUID
     * @param session    复刻会话
     * @return 该观察者应看到的世界线视图
     */
    public static 世界线视图 观察者视图判定(UUID 观察者UUID, 复刻会话 session) {
        if (session != null && session.时删中玩家.contains(观察者UUID)) {
            return 世界线视图.真实线;
        }
        return 世界线视图.命运线;
    }

    /**
     * 获取与指定时删使用者同一会话中的其他时删玩家列表
     *
     * 用于位置欺骗的差异化：当A在时删中，需要找到同会话中其他也在时删中的玩家
     * 这些玩家应该看到A的真实位置而非命运位置
     *
     * @param entityUUID 被观察的实体UUID（时删使用者）
     * @return 同会话中其他时删玩家的UUID集合，如果没有则返回空集合
     */
    public static Set<UUID> 获取同会话时删玩家(UUID entityUUID) {
        复刻会话 session = 查找玩家所在会话(entityUUID);
        if (session == null || session.时删中玩家.isEmpty()) {
            return Collections.emptySet();
        }
        // 返回所有时删中的玩家（包括自己，由调用方判断是否排除）
        return Collections.unmodifiableSet(session.时删中玩家);
    }
}

