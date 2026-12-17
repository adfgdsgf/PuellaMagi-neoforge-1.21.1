package com.v2t.puellamagi.system.replay.frame;

import com.v2t.puellamagi.core.network.packets.s2c.复刻帧同步包;
import com.v2t.puellamagi.core.network.packets.s2c.方块批量更新包;
import com.v2t.puellamagi.system.ability.time.epitaph.世界线视图;
import com.v2t.puellamagi.system.ability.time.epitaph.命运位置;
import com.v2t.puellamagi.system.ability.time.epitaph.命运位置缓存;
import com.v2t.puellamagi.system.ability.time.epitaph.复刻引擎;
import com.v2t.puellamagi.system.replay.input.玩家输入帧;
import com.v2t.puellamagi.system.replay.snapshot.世界快照;
import com.v2t.puellamagi.system.replay.snapshot.方块快照;
import com.v2t.puellamagi.foundation.world.实体工具;
import com.v2t.puellamagi.foundation.network.网络工具;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 帧驱动器 — 复刻期间把录制帧应用到世界 + 向客户端发同步包
 *
 * 职责（从复刻引擎抽离，批次4分层重构）：
 * - 驱动实体帧：把录制的完整状态应用到被控制实体（怪物等）
 * - 广播动画事件：NBT应用前后对比，检测挥手/受击/死亡边沿并广播
 * - 帧实体NBT校验：被锁定玩家的状态一致性校验（通用，不穷举字段）
 * - 网络同步：方块预更新包 / 帧同步包 / 复刻结束通知
 *
 * 与复刻引擎的关系：
 * - 复刻引擎是编排层，tick流程中调用本类各方法
 * - 本类接收会话作为参数，不持有会话注册表
 * - 命运位置写入走 命运位置缓存（批次2已独立），本类只负责在驱动帧时更新它
 */
public final class 帧驱动器 {

    private static final Logger LOGGER = LoggerFactory.getLogger("PuellaMagi/FrameDriver");

    private 帧驱动器() {}

    // ==================== 帧驱动 ====================

    /**
     * 驱动实体帧：将录制的完整状态应用到实体
     *
     * 被锁定玩家：设位置、朝向和装备（操作由MC根据输入自己处理）
     * 被控制实体（怪物等）：完整帧驱动（NBT + 手动字段）
     * 时删期间额外功能：缓存使用者的命运帧位置（供sendChanges位置欺骗使用）
     */
    public static void 驱动实体帧(复刻引擎.复刻会话 session, ServerLevel level, int frameIndex) {
        Map<UUID, 实体帧数据> frame = session.录制.获取帧(frameIndex);
        if (frame == null) return;

        Map<UUID, 实体帧数据> prevFrame = frameIndex > 0
                ? session.录制.获取帧(frameIndex - 1) : null;

        // 时删期间：缓存每个时删玩家的命运帧位置（供sendChanges位置欺骗使用）
        if (session.有时删中玩家()) {
            for (UUID 时删玩家UUID : session.时删中玩家) {
                实体帧数据 时删帧 = frame.get(时删玩家UUID);
                if (时删帧 != null) {
                    命运位置缓存.更新(时删玩家UUID, new 命运位置(
                            时删帧.获取X(), 时删帧.获取Y(), 时删帧.获取Z(),
                            时删帧.获取YRot(), 时删帧.获取XRot(),
                            时删帧.获取身体YRot(), 时删帧.获取头部YRot()
                    ));
                }
            }
        }

        // 被控制实体（怪物等）：完整帧驱动
        for (Map.Entry<UUID, 实体帧数据> entry : frame.entrySet()) {
            UUID entityUUID = entry.getKey();
            实体帧数据 当前帧 = entry.getValue();

            if (!session.被控制实体.contains(entityUUID)) continue;

            实体帧数据 上一帧 = (prevFrame != null) ? prevFrame.get(entityUUID) : null;

            Entity entity = 实体工具.按UUID查找实体(level, entityUUID);

            // §15 世界状态轨·录制期新生实体重现：
            // 箭矢/掉落物/经验球等是录制中途才出现的世界实体，回放开始世界回滚后并不存在。
            // 找不到 → 在它"出现的这一帧"按帧NBT生成出来，之后照常逐帧驱动其位置/状态，
            // 直到它在某帧不再出现（帧里没有它）→ 自然停止驱动 + 结束清理移除。
            // 仅非玩家可生成（玩家无法 loadEntityRecursive，也不应被生成）。
            if (entity == null) {
                entity = 尝试生成帧实体(level, 当前帧);
                if (entity == null) continue;
            }

            if (entity instanceof LivingEntity living) {
                // 记录应用前的动画状态（用于边沿检测）
                boolean 应用前挥手 = living.swinging;
                int 应用前受击 = living.hurtTime;
                int 应用前死亡 = living.deathTime;

                当前帧.应用到活体(living, 上一帧);

                // 应用后对比检测动画边沿 → 广播动画事件
                广播动画事件(level, living, 应用前挥手, 应用前受击, 应用前死亡);
            } else {
                当前帧.应用到普通实体(entity, 上一帧);
            }
        }
    }

    /**
     * 按帧数据生成"录制期新生实体"（§15 世界状态轨·录制期新生实体重现）
     *
     * 用帧NBT（含类型id）+ 手动字段精确位置，通过 EntityType.loadEntityRecursive 生成实体，
     * 保持原 UUID 一致（这样后续帧能继续按 UUID 找到并驱动它）。
     *
     * 仅非玩家：玩家无法 loadEntityRecursive，返回 null 跳过（玩家本就不该被生成）。
     * 与世界快照复活逻辑同源，不挑实体类型——逻辑驱动。
     *
     * @return 生成并加入世界的实体；无法生成（无NBT/玩家/类型未知）返回 null
     */
    @Nullable
    private static Entity 尝试生成帧实体(ServerLevel level, 实体帧数据 帧) {
        if (!帧.有状态NBT()) return null;
        CompoundTag nbt = 帧.获取状态NBT();

        Entity restored = net.minecraft.world.entity.EntityType.loadEntityRecursive(
                nbt, level, e -> {
                    // 用帧的手动字段设精确位置/朝向（NBT 已移除 Pos/Rotation）
                    e.moveTo(帧.获取X(), 帧.获取Y(), 帧.获取Z(), 帧.获取YRot(), 帧.获取XRot());
                    // 保持 UUID 一致，后续帧才能按 UUID 找到它继续驱动
                    e.setUUID(帧.获取UUID());
                    return e;
                });
        if (restored == null) return null;  // 玩家或未知类型

        level.addFreshEntity(restored);
        return restored;
    }

    /**
     * 广播动画事件给客户端（NBT应用前后对比检测）
     *
     * 改为在应用NBT前后对比实体的实际状态 → 自动适配所有动画状态，无需穷举字段
     */
    private static void 广播动画事件(ServerLevel level, LivingEntity entity,
                                     boolean 应用前挥手, int 应用前受击, int 应用前死亡) {
        // 挥手：从不挥手变成挥手 → 广播挥手包
        if (entity.swinging && !应用前挥手) {
            level.getChunkSource().broadcastAndSend(entity,
                    new ClientboundAnimatePacket(entity, 0));
        }

        // 受击红闪：从0变成大于0 → 广播受击包
        if (entity.hurtTime > 0 && 应用前受击 == 0) {
            level.getChunkSource().broadcastAndSend(entity,
                    new ClientboundHurtAnimationPacket(entity));
        }

        // 死亡：从0变成大于0 → 广播死亡事件
        if (entity.deathTime > 0 && 应用前死亡 == 0) {
            level.broadcastEntityEvent(entity, (byte) 3);
        }
    }

    /**
     * 同步被锁定玩家的位置到服务端内部系统
     *
     * [越界·待重浇 R3] 当前无人调用（死代码）。重浇后被锁定玩家的位置改由世界状态层
     * 按 NBT 帧硬置（确定性还原），此方法是其雏形零件。R3 时正式接入或删除。
     */
    public static void 同步玩家状态(复刻引擎.复刻会话 session, ServerLevel level, int frameIndex) {
        Map<UUID, 实体帧数据> frame = session.录制.获取帧(frameIndex);
        if (frame == null) return;

        for (UUID playerUUID : session.被锁定玩家) {
            实体帧数据 data = frame.get(playerUUID);
            if (data == null) continue;

            Entity entity = 实体工具.按UUID查找实体(level, playerUUID);
            if (!(entity instanceof ServerPlayer sp)) continue;

            sp.absMoveTo(data.获取X(), data.获取Y(), data.获取Z(),
                    data.获取YRot(), data.获取XRot());
            sp.connection.resetPosition();
        }
    }

    // ==================== 帧实体NBT校验 ====================

    /**
     * 每帧实体NBT校验
     *
     * 通用的状态一致性校验：直接比较实体当前NBT和录制时的NBT
     * 不需要穷举每个字段 — NBT包含实体的所有状态
     * 只校验被锁定玩家（输入回放驱动的玩家可能产生状态偏差）
     *
     * [越界·待重浇 R3] 本方法是"玩家世界状态被输入回放管理"的半越界纠偏：
     *   输入回放让被锁定玩家自己模拟，可能跑偏 → 这里事后"检测不一致就 sp.load 整体回灌"。
     *   重浇后玩家位置/血量等世界状态改为"按 NBT 帧硬置（直接写入，不再检测纠正）"，
     *   "校验"语义降级为"还原写入"，本方法的对比分支删除。
     */
    public static void 帧实体NBT校验(复刻引擎.复刻会话 session, ServerLevel level, int frameIndex) {
        for (UUID playerUUID : session.被锁定玩家) {
            Entity entity = 实体工具.按UUID查找实体(level, playerUUID);
            if (!(entity instanceof ServerPlayer sp)) continue;

            // 查找当前帧对应的录制期望NBT（从当前帧向前查找最近一次有NBT的帧数据）
            CompoundTag 期望NBT = 查找期望NBT(session, frameIndex, playerUUID);
            if (期望NBT == null) continue;

            // 采集当前实际NBT
            CompoundTag 实际NBT = 实体帧数据.采集状态NBT(sp);

            // 比较 → 一致则跳过
            if (实体帧数据.NBT相同(实际NBT, 期望NBT)) continue;

            // 不一致 → 恢复录制时的NBT
            sp.load(期望NBT);

            // 覆盖位置朝向（NBT中的位置不精确，使用帧数据中的精确位置）
            实体帧数据 帧 = session.录制.获取实体帧(frameIndex, playerUUID);
            if (帧 != null) {
                sp.setPos(帧.获取X(), 帧.获取Y(), 帧.获取Z());
                sp.setYRot(帧.获取YRot());
                sp.setXRot(帧.获取XRot());
            }

            LOGGER.debug("帧实体NBT校验：玩家 {} 帧 {} NBT不一致，已恢复", playerUUID, frameIndex);
        }
    }

    /**
     * 从帧数据中查找指定帧的期望NBT
     *
     * 由于NBT只在变化时存储（差分策略），某些帧的帧数据中NBT为null
     * 需要从当前帧向前查找最近一次有NBT的帧数据
     */
    @Nullable
    private static CompoundTag 查找期望NBT(复刻引擎.复刻会话 session, int frameIndex, UUID entityUUID) {
        // 从当前帧向前查找最近一次有NBT的帧
        for (int i = frameIndex; i >= 0; i--) {
            实体帧数据 帧 = session.录制.获取实体帧(i, entityUUID);
            if (帧 != null && 帧.有状态NBT()) {
                return 帧.获取状态NBT();
            }
        }

        // 没找到任何帧有NBT → 使用录制时的初始NBT缓存
        return session.录制.获取上次状态NBT缓存().get(entityUUID);
    }

    // ==================== 网络同步 ====================

    /**
     * 回滚前发送方块预更新包
     */
    public static void 发送方块预更新包(世界快照 snapshot, ServerLevel level) {
        List<BlockPos> positions = new ArrayList<>();
        List<BlockState> states = new ArrayList<>();

        for (方块快照 block : snapshot.获取所有方块快照()) {
            positions.add(block.获取位置());
            states.add(block.获取方块状态());
        }

        if (positions.isEmpty()) return;

        方块批量更新包 packet = 方块批量更新包.从配对构建(positions, states);
        for (ServerPlayer player : level.players()) {
            网络工具.发送给玩家(player, packet);
        }
    }

    /**
     * 发送帧同步包给客户端（双视图分发，见 §12.4 动作层）
     *
     * 同一帧对两类观察者发不同内容：
     * - 命运线观察者（非时删玩家）：收完整帧（含时删玩家的命运帧）
     *   → 客户端用命运帧驱动时删玩家的残影（看他"按命运继续行动"）
     * - 真实线观察者（时删玩家）：收剔除时删玩家命运帧的版本
     *   → 不被命运帧驱动成残影，改看真实实体本体（真实位置由位置层的teleport包保证）
     *
     * 向后兼容：无时删玩家时两版完全相同，且所有观察者都判定为命运线，等价于原广播。
     */
    public static void 发送帧同步包给客户端(复刻引擎.复刻会话 session, int frameIndex) {
        Map<UUID, 实体帧数据> frame = session.录制.获取帧(frameIndex);
        if (frame == null) return;

        Map<UUID, 实体帧数据> prevFrame = frameIndex > 0
                ? session.录制.获取帧(frameIndex - 1) : null;

        // 构建两版帧列表：命运版（全部）+ 真实版（剔除时删玩家命运帧）
        List<实体帧数据> 命运当前 = new ArrayList<>();
        List<实体帧数据> 命运上一 = new ArrayList<>();
        List<实体帧数据> 真实当前 = new ArrayList<>();
        List<实体帧数据> 真实上一 = new ArrayList<>();

        for (Map.Entry<UUID, 实体帧数据> entry : frame.entrySet()) {
            UUID entityUUID = entry.getKey();

            // 被控制实体（怪物等）：帧数据驱动（客户端cancel tick）
            // 时删使用者：帧数据用于命运位置欺骗（命运线客户端驱动其残影）
            // 被锁定玩家：帧数据发给其他客户端用于平滑位置插值
            boolean 需要包含 = session.被控制实体.contains(entityUUID)
                    || session.时删中玩家.contains(entityUUID)
                    || session.被锁定玩家.contains(entityUUID);

            if (!需要包含) continue;

            实体帧数据 prev = (prevFrame != null) ? prevFrame.get(entityUUID) : null;

            // 命运版：全部包含
            命运当前.add(entry.getValue());
            if (prev != null) 命运上一.add(prev);

            // 真实版：剔除时删玩家（真实线观察者看真实实体本体，不被命运帧驱动成残影）
            if (!session.时删中玩家.contains(entityUUID)) {
                真实当前.add(entry.getValue());
                if (prev != null) 真实上一.add(prev);
            }
        }

        // 输入帧：时删中不发送使用者的输入帧（客户端已自由）— 两版共用
        Map<UUID, 玩家输入帧> 输入帧 = new HashMap<>();
        for (Map.Entry<UUID, List<玩家输入帧>> entry : session.录制.获取玩家输入表().entrySet()) {
            // 时删中的玩家不发送输入帧（客户端已自由）
            if (session.时删中玩家.contains(entry.getKey())) {
                continue;
            }
            List<玩家输入帧> inputs = entry.getValue();
            if (frameIndex < inputs.size()) {
                玩家输入帧 input = inputs.get(frameIndex);
                if (input != null) {
                    输入帧.put(entry.getKey(), input);
                }
            }
        }

        // 高密度朝向采样：按 frameIndex 取出该 tick 每个被包含玩家的渲染帧样本组下发。
        // 与帧/输入帧严格对齐（合并时已按帧偏移对齐到全局时间线）。空组也允许下发，客户端据此判退化回插值。
        Map<UUID, List<float[]>> 鼠标样本 = new HashMap<>();
        for (Map.Entry<UUID, List<List<float[]>>> entry : session.录制.获取鼠标样本表().entrySet()) {
            UUID 玩家UUID = entry.getKey();
            // 只发本帧需要的玩家（被控制/被锁定），与帧数据包含口径一致；时删玩家不发（已自由）。
            if (session.时删中玩家.contains(玩家UUID)) continue;
            List<List<float[]>> 全程 = entry.getValue();
            if (全程 != null && frameIndex < 全程.size()) {
                List<float[]> 组 = 全程.get(frameIndex);
                if (组 != null && !组.isEmpty()) {
                    鼠标样本.put(玩家UUID, 组);
                }
            }
        }

        // 按观察者视图分发：每人按 观察者视图判定 收对应版本
        for (ServerPlayer player : session.维度.players()) {
            世界线视图 视图 = 复刻引擎.观察者视图判定(player.getUUID(), session);
            List<实体帧数据> 当前 = (视图 == 世界线视图.真实线) ? 真实当前 : 命运当前;
            List<实体帧数据> 上一 = (视图 == 世界线视图.真实线) ? 真实上一 : 命运上一;

            if (当前.isEmpty() && 输入帧.isEmpty()) continue;

            复刻帧同步包 packet = new 复刻帧同步包(
                    session.组ID, 当前, 上一, 输入帧, 鼠标样本,
                    session.被锁定玩家);
            网络工具.发送给玩家(player, packet);
        }
    }

    /**
     * 通知客户端复刻结束（发送空帧列表）
     */
    public static void 通知客户端复刻结束(复刻引擎.复刻会话 session) {
        复刻帧同步包 packet = new 复刻帧同步包(
                session.组ID, new ArrayList<>(), new ArrayList<>());

        for (ServerPlayer player : session.维度.players()) {
            网络工具.发送给玩家(player, packet);
        }
    }
}
